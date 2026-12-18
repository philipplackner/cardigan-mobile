# Slices: mob-auth-connect

**Delivery**: Stack of 3 pull requests — about 1,000 changed lines without tests, all of it security code, with three parts a reviewer can judge on their own
**Base branch**: PR-prep

PR-prep isn't on origin yet. It has to be pushed, with all its commits, before the first pull request can be opened.

## S1 — feat(auth): store the session encrypted on the device

- **Branch**: `mob-auth-connect/encrypted-storage`
- **Purpose**: Adds the encrypted, device-only storage for the refresh token and the email, with KSafe behind our own interface.
- **Why separate**: high risk, and a foundation the session manager builds on
- **Task groups**: "Storage setup", "Session storage"
- **Delivers**:
  - `session-tokens` > The stored session is encrypted > Reading the store file (checked by hand in S3)
  - `session-tokens` > The stored session stays on this device > New device from a backup (checked by hand in S3)
  - The storage part of `session-tokens` > An ended session leaves nothing behind > Stored session can't be cleared
- **Tests**: C01-C06
- **Paths**: `core/domain/.../session/SessionStorage.kt`, `core/data/.../session/{SecureStore,MarkedSessionStorage,KSafeSecureStore}.kt`, `core/data/src/{androidMain,iosMain}/.../di/`
- **Ships**: unreachable until S3: the storage is bound in Koin, but nothing resolves it
- **Reviewer focus**: Can a token end up unencrypted, in a backup, or still on the device after a clear?
- **Risk**: high — stores login tokens on the device
- **If it goes wrong**: Nobody notices before S3 is merged. After that, tokens could leak or users could be signed out at every start.
- **Undo**: revert the pull request
- **Estimated size**: ~230 changed lines, excluding the synced API snapshot (~590) and the change folder

## S2 — feat(auth): add the session manager and the signed-in http client

- **Branch**: `mob-auth-connect/session-manager`
- **Purpose**: Adds the one owner of the session and the HTTP client that attaches the access token and shares one refresh after a 401.
- **Why separate**: high risk with a lot of concurrency, and every later connect change builds on it
- **Builds on**: S1 — `SessionStorage`, `StoredSession` and their Koin binding
- **Task groups**: "Session manager", "Signed-in HTTP client"
- **Delivers**:
  - `session-tokens` > Tokens are refreshed only after a 401 or at app start
  - `session-tokens` > Waiting requests share one refresh and its result
  - `session-tokens` > A late second 401 keeps a renewed session
  - `session-tokens` > Leaving a screen doesn't stop a refresh
  - `session-tokens` > A refreshed token that can't be saved ends the session
  - `session-tokens` > An ended session leaves nothing behind
  - `session-tokens` > The server is told about a logout once
- **Tests**: C07-C31, C40-C50
- **Paths**: `core/domain/.../session/{SessionStarter,SessionManager}.kt`, `core/data/.../session/{AccessTokens,SessionApi,DefaultSessionManager}.kt`, `core/data/.../networking/`, `core/data/.../di/`
- **Ships**: unreachable until S3: no screen sends a protected request, nothing starts a session, and `SessionManager` isn't bound to the new class yet
- **Reviewer focus**: Can any order of refresh, logout, login and cancellation send a refresh token twice, or end or revive the wrong session?
- **Risk**: high — tokens, plus shared state with a lot of parallelism
- **If it goes wrong**: Nobody notices before S3 is merged. After that, users could be signed out at random or stay signed in after a logout.
- **Undo**: revert the pull request
- **Estimated size**: ~460 changed lines

## S3 — feat(auth): connect login and register to the backend

- **Branch**: `mob-auth-connect/backend-login`
- **Purpose**: Replaces the temporary debug login with real login, register, restore and logout in every build.
- **Why separate**: high risk, and the only part users can see
- **Builds on**: S2 — `SessionStarter`, `PublicHttpClient` and the session manager
- **Task groups**: "Acceptance tests", "Login, register and app wiring", "Manual check", "Adversarial pass", "Integration"
- **Delivers**:
  - `session-tokens` > A login that can't be saved fails
  - `session-tokens` > A reinstalled app starts signed out
  - `session-lifecycle` > Unreadable stored session at start
  - `session-lifecycle` > Splash on a slow connection
  - `test-coverage` > Excluded code (wording only)
- **Tests**: C32-C39, A01-A29
- **Paths**: `feature/auth/data/`, `composeApp/`, `androidApp/src/debug/AndroidManifest.xml`
- **Ships**: user-visible
- **Reviewer focus**: Does every answer of the backend lead to the right screen and message, and is the debug login gone from every build?
- **Risk**: high — login and register
- **If it goes wrong**: Nobody can log in or register, or users see the wrong error. No version is released yet, so only developers are affected.
- **Undo**: revert the pull request
- **Estimated size**: ~310 changed lines, over half of them deletions

## Shared files

| File | S1 adds | S2 adds | S3 adds |
|---|---|---|---|
| `core/data/.../di/CoreDataModule.kt` | `SecureStore` and `SessionStorage` bindings | app-wide scope, `SessionApi`, `DefaultSessionManager` as `SessionStarter` and `AccessTokens`, the public and the signed-in client | `SessionManager` as a third type of the same single |
| `CLAUDE.md` (`AGENTS.md`) | KSafe as the session storage | the two HTTP clients, no Ktor token cache; removes the open item and the bullet about the body-based refresh token | current state; removes the bullet "Temporary auth fixture" |
| `composeApp/.../di/HttpLoggingAppModulesTest.kt` | — | fake `SessionStorage` override | — |
| `composeApp/src/commonTest/.../fakes/` | — | fake `SessionStorage` | fake auth backend |

`SessionManager` waits for S3 on purpose. The debug fixture binds it until then, and `AppModulesTest.releaseBuildHasNoAuthFixture` asserts that release builds bind none.
