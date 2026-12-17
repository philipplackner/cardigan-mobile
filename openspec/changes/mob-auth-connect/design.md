# Design

## Context

See proposal.md for why. Current state that shapes the approach:

- `SessionManager` and `SessionState` (`:core:domain`, `core.domain.session`) and `AuthRepository` and `AuthError` (`:feature:auth:domain`) exist, with their contracts in KDoc. `AppViewModel`, `SessionGate`, the splash and the auth screens already use them and don't change.
- The only bindings are the debug fixture's. Release builds bind neither interface.
- `:core:data` has one `HttpClient` (`HttpClientFactory.create(engine, logHttp)`), the safe call helpers returning `Result<T, NetworkError>`, and generated DTOs in `core.data.generated.dto` with enums as `String`.
- No feature sends a protected request yet, so nothing in the app reaches the 401 path until `mob-boards-connect`.
- Ktor 3.6.1 runs `refreshTokens` behind a lock, in the calling request's context. After a failed refresh, every waiting request runs the callback again.

## Goals / Non-Goals

**Goals:**
- One class owns the session, so restore, refresh, login and logout can't disagree about which session is current.
- Data sources in later changes inject the normal `HttpClient` and do nothing else for auth.
- Everything except the KSafe adapter runs in common tests with fakes.

**Non-Goals:**
- Proactive refresh, retrying a failed logout, queueing requests while signed out.
- Tests of KSafe.

## Decisions

### 1. Contracts in `:core:domain` (`core.domain.session`)

```kotlin
/** What is kept on the device between app starts. */
data class StoredSession(val refreshToken: String, val email: String)

sealed interface StoredSessionState {
    data object None : StoredSessionState
    /** A session was stored but can't be read any more. */
    data object Unreadable : StoredSessionState
    data class Found(val session: StoredSession) : StoredSessionState
}

data object SessionStorageError : Error

/**
 * Encrypted storage for the one session of this device. Never throws, except on cancellation.
 * Only for `:core:data`; features use the `HttpClient` and don't inject this.
 */
interface SessionStorage {
    suspend fun read(): StoredSessionState
    suspend fun save(session: StoredSession): EmptyResult<SessionStorageError>
    suspend fun clear()
}

/** A session the backend has just issued. */
data class NewSession(val accessToken: String, val refreshToken: String, val email: String)

interface SessionStarter {
    /**
     * Saves [session] and then sets `SignedIn`. On an error nothing is kept, the state stays
     * signed out, and the server is asked to end the session.
     */
    suspend fun start(session: NewSession): EmptyResult<SessionStorageError>
}
```

`SessionManager` keeps its signature. `SessionStarter` is separate from `SessionManager`, so the classes that only watch or end the session don't get a function to start one. By convention only `:feature:auth:data` injects it; nothing enforces that. `SessionStorage` is in `:core:domain` because CLAUDE.md asks for it there, and it is public so that tests in `:composeApp` can replace it. `AccessTokens` and `RefreshOutcome` (§4) are public for the same reason, and because the public `HttpClientFactory.create` takes `AccessTokens`. Features must not inject `SessionStorage` or `AccessTokens`; they use `HttpClient`. *Alternative:* putting login and register into `:core:data`. Rejected, because they belong to the auth feature and its error types.

### 2. Session storage in `:core:data` (`core.data.session`)

Two layers, so our logic is testable without KSafe (D13):

```kotlin
/** The few store operations the session needs. Every function may throw. */
internal interface SecureStore {
    /** Null when the value is missing or can't be decrypted. */
    suspend fun readEncrypted(key: String): String?
    suspend fun writeEncrypted(key: String, value: String)
    suspend fun readFlag(key: String): Boolean
    suspend fun writeFlag(key: String, value: Boolean)
    suspend fun clear()
    /** Deletes the files of the store. Used only when [clear] failed, for example on a full disk. */
    suspend fun deleteFile()
}

internal class MarkedSessionStorage(private val store: SecureStore) : SessionStorage {
    companion object {
        const val KEY_SESSION = "session"
        const val KEY_MARKER = "session_exists"
    }
}

internal class KSafeSecureStore(private val ksafe: KSafe) : SecureStore
```

- The session is one JSON string `{"refreshToken":"…","email":"…"}`, so token and email can't get out of step.
- `save` writes the session first, then the marker. If either write throws, it returns the error; the caller clears.
- `read`: a session that decodes is `Found`, with or without the marker. A value that is there but doesn't decode is `Unreadable`. When the value is missing or reading it throws, the marker decides: true gives `Unreadable`; false, or a marker that can't be read, gives `None`.
- `clear` calls `SecureStore.clear()`. If that throws, it calls `SecureStore.deleteFile()`, which needs no free space, so a full disk can't keep a session the user logged out of. Only a failure of both is swallowed. `CancellationException` is always rethrown.
- `KSafeSecureStore` only forwards: encrypted values use `put` and `get` with KSafe's default mode, the flag uses `KSafeWriteMode.Plain`, and `clear` uses `clearAll()`, which wipes the file in one commit. The suspending functions are used throughout, because `putDirect` reports failures only through a callback. `deleteFile` deletes every file in the session folder, which holds nothing but this store and KSafe's copies of a damaged one. The platform module passes it the same folder as KSafe. `restore` reads the store only once per process, so a value KSafe still holds in memory isn't read again.

The `KSafe` instance comes from `coreDataPlatformModule`, with `fileName = "session"`:

- **Android:** `baseDir = File(context.noBackupFilesDir, "session")`. The context comes from Koin, so `:core:data` androidMain gets `koin-android` (already in the catalog).
- **iOS:** `directory = <Application Support>/session`. The app creates the folder and sets `NSURLIsExcludedFromBackupKey` on the folder before it creates the store. The flag goes on the folder because DataStore replaces the file on every write, which would drop a flag on the file.

### 3. Auth calls and the two HTTP clients

```kotlin
// core.data.networking
object HttpClientFactory {
    fun create(engine: HttpClientEngine, logHttp: Boolean = false, accessTokens: AccessTokens? = null): HttpClient
}

// core.data.di
/** The client for the public auth endpoints: no access token, no refresh. */
val PublicHttpClient: Qualifier   // named("public")

// core.data.session
internal class SessionApi(private val httpClient: HttpClient) {
    suspend fun refresh(refreshToken: String): Result<RefreshedTokens, NetworkError>
    suspend fun logout(refreshToken: String): EmptyResult<NetworkError>
}
internal data class RefreshedTokens(val accessToken: String, val refreshToken: String)
```

`coreDataModule(logHttp)` binds `HttpClient` (with `accessTokens`) and `HttpClient` under `PublicHttpClient` (without). Both share the engine and the configuration. Register, login, refresh and logout use the public one, so a 401 `INVALID_CREDENTIALS` can't start a refresh and a refresh can't wait for itself. *Alternative:* one client that marks auth requests with Ktor's `AuthCircuitBreaker`. Rejected, because each call site would have to remember it.

Both calls send `refreshTokenTransport` `"BODY"`. A refresh answer without a `refreshToken` is a contract break and becomes `NetworkError(DataError.Network.SERIALIZATION)`.

### 4. `DefaultSessionManager` owns the session (`core.data.session`)

```kotlin
/** What the HTTP client needs to know about the session. Features use the `HttpClient` and don't inject this. */
interface AccessTokens {
    /** Identifies the running session, or null when signed out. A new login gets a new id. */
    val sessionId: Long?
    val accessToken: String?

    /**
     * Called for a 401 of a request sent in session [sessionId] with [rejectedToken] (null when it
     * carried none). Joins the running refresh or starts one.
     */
    suspend fun refresh(sessionId: Long?, rejectedToken: String?): RefreshOutcome

    /**
     * Called when the request retried after a refresh got a 401 again. Ends that session, unless a
     * newer refresh runs or has replaced [rejectedToken].
     */
    suspend fun onRetryRejected(sessionId: Long?, rejectedToken: String?)
}

sealed interface RefreshOutcome {
    /** There is a newer access token; retry. */
    data object Ready : RefreshOutcome
    /** The request's session is over; don't retry. */
    data object SessionEnded : RefreshOutcome
    /** The session is kept; the request fails with [error]. */
    data class Failed(val error: DataError.Network) : RefreshOutcome
}

internal class DefaultSessionManager(
    private val storage: SessionStorage,
    private val api: SessionApi,
    private val scope: CoroutineScope,
) : SessionManager, SessionStarter, AccessTokens
```

This is the coordinator of D4. It holds at most one active session (id, email, refresh token, access token, running refresh) and changes it only under a `Mutex`. Network calls run outside the lock, storage writes inside it. So a save can't land after the clear of a logout. `scope` is an app-wide `SupervisorJob` scope from `coreDataModule`.

- **`refresh`** checks in this order (D16). A cancelled caller only stops waiting.
  1. No active session, or another session id → `SessionEnded`.
  2. The session has a running refresh → await it, whatever `rejectedToken` is. The current access token is the one that refresh is replacing, so retrying with it would only bring a second 401 and end the session.
  3. There is a current access token and it differs from `rejectedToken` → `Ready` without a call.
  4. Otherwise start a refresh with `scope.async` and await it.
- **The refresh itself**: when the answer arrives and the session is no longer the active one, the result is dropped. Otherwise:

  | Answer | Effect |
  |---|---|
  | Success, save works | new tokens become current → `Ready` |
  | Success, save fails | clear, `SignedOut(Expired)`, logout call with the **new** refresh token → `SessionEnded` |
  | 401 with `INVALID_REFRESH_TOKEN` | clear, `SignedOut(Expired)` → `SessionEnded` |
  | Anything else | session kept → `Failed(type)` |

- **`restore`**: runs once per process, in `scope` (D15). A cancelled caller only stops waiting, and a call while it runs waits for the same restore. Calls after it has finished do nothing. `None` → `SignedOut(NoSession)`. `Unreadable` → clear, `SignedOut(Expired)`. `Found` → the session becomes active without an access token, and the same refresh runs. The state stays `Restoring` until it ends. `Ready` and `Failed` → `SignedIn(email)`, if the session is still active.
- **`start`**: saves, then sets the session active and `SignedIn(email)`. On a failed save: clear, logout call in `scope`, error. It runs in `NonCancellable`, so a closing screen can't leave a saved session without the matching state.
- **`logout`**: drops the active session, clears the storage, sets `SignedOut(LoggedOut)`, then sends the logout call in `scope`. Without an active session it does nothing. All of it, including the wait for the lock, runs in `NonCancellable`: `AppViewModel` calls it in `viewModelScope`, which ends when the user leaves the app, and a cancelled logout must not leave a stored session.
- **`onRetryRejected`**: same id as the active session, no running refresh, and `rejectedToken` is the current access token → clear, `SignedOut(Expired)`. Otherwise nothing changes (D17). It also runs in `NonCancellable`, because Ktor calls it in the request's coroutine, which ends with the screen. No logout call: D7 asks for one only after a failed save.

*Alternative:* a separate refresher class next to the session manager. Rejected, because both would need the same lock and the same idea of the current session.

### 5. Wiring into Ktor's bearer plugin

`HttpClientFactory.create` with `accessTokens` installs two plugins:

1. A small client plugin, installed before `Auth`, that stores `accessTokens.sessionId` in the request's attributes. The retried request keeps it, because Ktor copies the attributes.
2. `Auth` with `bearer`, `cacheTokens = false`, and `loadTokens` and `refreshTokens` both returning the current access token. With no cache in Ktor, logout has nothing to clear there.

Both plugins and the hook are in their own file, `SessionAuth.kt` (`core.data.networking`), as `internal fun HttpClientConfig<*>.installSessionAuth(accessTokens: AccessTokens)`. `create` only calls it. Mutation testing leaves out the config lambdas of `HttpClientFactory.create` by name (`mutation-testing` "Runtime-bound members are not mutated"), and this logic has to stay in.

The shared refresh is called from `reAuthorizeOnResponse`, not from `refreshTokens`. That hook runs before Ktor takes its lock, so all waiting requests reach `AccessTokens.refresh` at the same time and share one result. Inside `refreshTokens` they would arrive one after the other, and each would start a new refresh after a failure.

```
response status is not 401                  → false
request has AuthCircuitBreaker (the retry)  → onRetryRejected(sessionId, rejectedToken); false
Ready                                       → true, the plugin retries
SessionEnded                                → false, the caller gets the original 401
Failed(error)                               → throw SessionRefreshException(error)
```

- Ktor calls the hook twice for the first 401. The second call finds a newer access token and returns `Ready` at once.
- `rejectedToken` is read from the failed request's own `Authorization` header, for the retry too, because Ktor's `oldTokens` is the current token and not the one that was sent.
- The request's own 30-second limit covers the first try, the wait for the refresh and the retry together (`api-client` "Requests time out the same on both platforms"). When it passes during the wait, the request fails with `REQUEST_TIMEOUT`, at the latest when the wait ends, and isn't retried. The refresh keeps running, and the session is kept unless the refresh itself ends it. Ktor cancels the request's execution context at the limit and the retry would reuse that context, so the hook has to check it: the caller must get `REQUEST_TIMEOUT`, never a `CancellationException`.
- `SessionRefreshException` is internal. `toCommonNetworkError()` maps it to its `DataError.Network`, so data sources see for example `NO_INTERNET`. The refresh's problem details are not passed on, because a feature could mistake them for an answer to its own request.

*Alternative:* an own `HttpSend` interceptor without the `Auth` plugin. It would be about the same size, but D4 keeps the plugin for attaching and retrying.

### 6. Auth repository in `:feature:auth:data`

```kotlin
class KtorAuthRepository(
    private val httpClient: HttpClient,          // PublicHttpClient
    private val sessionStarter: SessionStarter,
) : AuthRepository

internal fun NetworkError.toAuthError(): AuthError

val authDataModule: Module
```

It posts `LoginRequest` to `/auth/login` and `RegisterRequest` to `/auth/register` with the email and password as typed and `refreshTokenTransport` `"BODY"`. On success it calls `SessionStarter.start` with the tokens and `user.email` from the response. `toAuthError` checks in this order:

| Failure | `AuthError` |
|---|---|
| Category `TOO_MANY_REQUESTS` | `RateLimited(retryAfter in whole seconds, or null)` |
| Code `INVALID_CREDENTIALS` | `InvalidCredentials` |
| Code `CONFLICT` with field error `email`/`ALREADY_USED` | `EmailAlreadyUsed` |
| Code `VALIDATION_FAILED` | `InvalidFields`; `email` and `password` map to their field, any other field to `Other`; codes without a counterpart map to `Other` |
| Anything else | `Unavailable` |

A success without a `refreshToken` and a failed `start` also give `Unavailable`. The feature's own `FieldErrorCode` stays; replacing it with the core enum would change the presentation module for no gain here.

### 7. App wiring and fixture removal (`:composeApp`)

- `appModules` always includes `authDataModule`. `coreDataModule` binds `DefaultSessionManager` as one single for `SessionManager`, `SessionStarter` and `AccessTokens`, and `MarkedSessionStorage` as `SessionStorage`.
- `SessionManager` is bound only together with the fixture's removal. Until then, `coreDataModule` binds the same single for `SessionStarter` and `AccessTokens` only. Debug builds would otherwise have two `SessionManager` bindings, and release builds would get a session without a login.
- Deleted: the `fixture` package with its test, `DebugSessionOverlay`, `DebugFixtureOverlay` in `App.kt`, and `AppBuildInfo`, which only the overlay uses. `isDebug` still switches HTTP logging.
- Host tests that resolve an `HttpClient` or the `SessionManager` from `appModules` or `coreDataModule` override `SessionStorage` with a fake, because the real one needs an Android context.
- CLAUDE.md's check `grep -rn "Fixture\|DebugOverlay" feature/auth composeApp` also finds the private test class `LabelFixture` in `HttpLoggingAppModulesTest`. The check for this change is therefore `grep -rnE "FixtureAuth|InMemorySessionManager|DebugSessionOverlay|DebugFixtureOverlay|fixtureAuthModule"`.

## Risks / Trade-offs

- [KSafe is new to this code line: it ships Swift crypto code for iOS and needs DataStore] → The first setup task adds it and links the iOS framework and the iOS tests before anything depends on it. If that fails, stop and ask the user.
- [One more third-party dependency, mostly one maintainer, in a sensitive place] → It sits behind `SecureStore`, so replacing it touches one class and two platform modules. The version is pinned.
- [A temporary Keystore failure at start counts as unreadable and deletes the session] → Follows D8. The user logs in again.
- [After `deleteFile`, KSafe still holds the old content in memory. On Android its data key, wrapped by the Keystore key, is stored in the same file, so a login in the same process may not be readable at the next start] → Accepted: it needs a failed clear first, and the user only sees the expired banner once and logs in again. Read from the KSafe source, not tried out.
- [Both the clear and `deleteFile` fail] → The session may still be there at the next start. Accepted.
- [A refresh whose answer is lost has already used up the old token] → The next refresh is rejected and the user sees the expired banner. The shared spec accepts this (D11).
- [A login whose screen is closed before the answer leaves an unused session on the server] → It runs out after at most 30 days.
- [Ktor's hook order is an implementation detail of 3.6.1] → The tests for shared success and shared failure go through the real client, so an update that changes it fails them.
- [Debug builds log tokens and passwords] → Already decided in `mob-api-client`: debug builds use test accounts, and release builds don't log.
- [The 401 path isn't reached by the app yet] → Covered by `MockEngine` tests; first real use in `mob-boards-connect` (D13).

## Migration Plan

No stored data exists, so nothing is migrated. Rolling back means reverting the commits; a stored file left behind is ignored.
