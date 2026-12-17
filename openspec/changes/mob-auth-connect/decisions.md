# Decisions: mob-auth-connect

The user confirmed on 2026-12-17 that this change reuses all decisions of the earlier `mob-auth-connect` (archived on branch `26-auth-and-board-functionality`, decided on 2026-12-16). That branch isn't a base for this change, and its code isn't used. This change plans the same work again as a stack of pull requests, mainly to try out the pull request workflow. The `[Qn]` and `[adversary]` tags name where each decision came up in the earlier change.

**Workflow**: Test-first (careful-planning-tdd-stacked) — login/register error mapping, shared refresh, restore, logout and session end have scenarios a fake HTTP engine and fake storage can observe. Test-first for our own logic; not for the KSafe wiring, removing the temporary debug login, and docs.

## Summary

Replaces the temporary auth fixture with the real session: login, register, refresh and logout against the backend, an encrypted stored session, and an HTTP client that attaches the access token and refreshes it once after a 401. The existing screens and session-gated navigation stay as they are. Every later connect change uses this client.

## Decisions

### D1 — Workflow [Q1]
- **Question**: Should this change use the test-first workflow?
- **Decision**: Test-first for our own logic. KSafe wiring, fixture removal and docs are plain tasks.
- **Alternatives**: Plain.
- **Why**: Decided once for all wave 4 changes. Confirmed again for this change on 2026-12-17.
- **Depends on**: —

### D2 — Secure storage [Q2, Q13]
- **Question**: How does the app store the refresh token and the signed-in email?
- **Decision**: With the KSafe library, `eu.anifantakis:ksafe:3.3.2`. The access token stays in memory only. A task in this change updates CLAUDE.md, which says "platform APIs, ask before adding a library".
- **Alternatives**: Own code on Keystore and Keychain; another library.
- **Why**: User choice.
- **Depends on**: —

### D3 — When to refresh [Q3]
- **Question**: When does the running app refresh the access token?
- **Decision**: Only after a 401, then the request is retried once. If the retry also gets a 401, the session ends with the expired banner (exception: D17). The app-start restore also refreshes. `accessTokenExpiresAt` isn't used.
- **Alternatives**: Also shortly before expiry.
- **Why**: One code path, independent of the device clock. Web made the same choice.
- **Depends on**: —

### D4 — Sharing one refresh [Q4]
- **Question**: How do parallel requests share one refresh?
- **Decision**: Ktor's bearer plugin attaches the token and retries. Our own coordinator runs the refresh in an app-wide scope. Requests with a 401 and the app-start restore share it, and waiting requests share a failure.
- **Alternatives**: Ktor's plugin only, with `nonCancellableRefresh = true`.
- **Why**: One refresh for 401s and the app start, and one shared failure. Cancellation is not the reason: the user knew that `nonCancellableRefresh` alone solves that.
- **Depends on**: D3

### D5 — Which refresh failures end the session [Q13]
- **Question**: What ends the session?
- **Decision**: Only a refresh rejected with 401 `INVALID_REFRESH_TOKEN`, a second 401 after the retry (D3) (exception: D17), or a failed save (D7). Any other refresh failure keeps the session and fails the waiting requests with that error.
- **Alternatives**: —
- **Why**: `api-auth-tokens` "Other refresh failures are temporary".
- **Depends on**: D4

### D6 — Slow start [Q5]
- **Question**: How long may the splash stay up while the session restores?
- **Decision**: Until the restore finishes or its request times out (30 seconds). Then the board list opens as signed in, unless the session was rejected.
- **Alternatives**: At most 5 seconds; don't wait at all.
- **Why**: User choice. No jump from the board list to login, no spec change.
- **Depends on**: —

### D7 — Failed save [Q6]
- **Question**: What happens when a new refresh token can't be saved?
- **Decision**: Login or register fails with the existing connection banner; after a register the account exists and the user has to log in. During a refresh the session ends with the expired banner. In both cases the app asks the server to end the session.
- **Alternatives**: Keep going in memory.
- **Why**: `api-auth-tokens` "Mobile uses the body transport" forbids further requests before the save.
- **Depends on**: D2

### D8 — Unreadable stored session [Q7, Q13]
- **Question**: What shows when a stored session can't be read at start?
- **Decision**: The app deletes it and opens login with the session expired banner. KSafe reports an unreadable entry like a missing one, so the app stores an unencrypted "a session exists" marker next to it. If the whole file is damaged, the marker is gone too and plain login shows.
- **Alternatives**: Plain login.
- **Why**: The user was signed in and didn't log out.
- **Depends on**: D2

### D9 — This device only [Q8]
- **Question**: Does a login carry over through a backup or device transfer?
- **Decision**: No. The file is in Android's no-backup folder, and on iOS in an own folder excluded from backups. A new device starts with plain login.
- **Alternatives**: Yes, where possible.
- **Why**: Two devices with one refresh token would end each other's session.
- **Depends on**: D2

### D10 — iOS reinstall [Q9]
- **Question**: Is the user still signed in after deleting and reinstalling the iOS app?
- **Decision**: No. KSafe's data file is deleted with the app, so no cleanup code is needed. An unused key stays in the Keychain.
- **Alternatives**: Stay signed in.
- **Why**: Same as Android.
- **Depends on**: D2

### D11 — iOS suspend during a refresh [Q10]
- **Question**: Does the iOS app ask for extra time when it's left during a refresh?
- **Decision**: No. In rare cases the user sees the expired banner.
- **Alternatives**: A short iOS background task.
- **Why**: Small window, and no background work in this project.
- **Depends on**: —

### D12 — Logout [Q13]
- **Question**: How does logout treat the server call and a running refresh?
- **Decision**: The app clears everything on the device first and shows login at once. The server call is sent once in the background and its result is ignored. A refresh that finishes after the logout is thrown away.
- **Alternatives**: —
- **Why**: Already the contract of `SessionManager.logout()`. The backend ends the session even when the token sent was just rotated.
- **Depends on**: D4

### D13 — Proof [Q11, Q12, Q13]
- **Question**: How is the change proven?
- **Decision**: Tests with a fake HTTP engine and fake storage. No device tests and no tests of KSafe itself. By hand against the local backend on both platforms: register, login, restart, logout, plus reinstall on iOS. The check that release builds log no HTTP traffic, postponed by `mob-api-client` task 7.3, is done here too. The 401 path gets its first real check in `mob-boards-connect`.
- **Alternatives**: A temporary debug button; Android device tests; an iOS test host app.
- **Why**: A library's behavior is its authors' job (user). No screen calls a protected endpoint yet.
- **Depends on**: D2, D4

### D14 — Temporary debug login [Q13]
- **Question**: What happens to the auth fixture and the debug overlay?
- **Decision**: Both are removed with their bindings and tests. Debug builds then need a running local backend.
- **Alternatives**: —
- **Why**: CLAUDE.md requires it from the change that binds the real session.
- **Depends on**: —

### D15 — App reopened during the restore [Q14]
- **Question**: What happens when an Android user presses back during the splash and opens the app again while the session is still restoring?
- **Decision**: The restore keeps running app-wide, and the reopened app waits for the same one. One refresh request is sent.
- **Alternatives**: Start a new restore.
- **Why**: A cancelled restore may already have used up the refresh token on the server. Found by the test plan.
- **Depends on**: D4, D6

### D16 — Late 401 while a newer refresh runs [Q15]
- **Question**: Does a request whose 401 arrives during a newer refresh wait for that refresh?
- **Decision**: Yes, as the `session-tokens` spec says. A running refresh is joined first; tokens are compared only when none runs.
- **Alternatives**: Retry at once with the current token.
- **Why**: The current token was just rejected, so a retry would wrongly end a healthy session. Found by the test plan.
- **Depends on**: D4

### D17 — Late 401 on a retry after a newer refresh [adversary]
- **Question**: Does a retry's 401 end the session when a newer refresh runs or has already replaced the token the retry carried?
- **Decision**: No. Only that request fails, with its 401. The session is kept, and the request isn't sent again. A 401 on a retry that carried the current access token, with no refresh running, still ends the session (D3).
- **Alternatives**: End the session on every second 401.
- **Why**: User choice. The 401 is about a replaced token, so it says nothing about the renewed session (same reason as D16). This is a narrow exception to the shared `api-auth-tokens` "Clients end the session on a rejected refresh", which still has to be updated.
- **Depends on**: D3, D16

## Facts

- The auth endpoints are in the contract with the `BODY` transport, and their part of `api/openapi.json` equals the backend snapshot. The snapshot also has card endpoints that the committed copy lacks, so `checkOpenApiSpec` blocks commits to `:core:data` until the copy is synced. `AuthSessionDto` has the user's email, `AuthTokensDto` (refresh) doesn't. — source: `api/openapi.json` compared with the backend checkout, `.prism/prism.yml`
- The backend's logout also ends the session for a token that was already rotated. — source: backend `AuthService.logout`
- Register, login, refresh and logout are public; the backend ignores `Authorization` there. — source: backend spec `request-authentication` "Public routes are listed explicitly"
- Ktor 3.6.1's bearer plugin runs a refresh in the context of the request that triggered it, behind a lock. After a failed refresh, each waiting request runs its own. — source: `AuthTokenHolder.setToken`, `BearerAuthProvider.refreshToken` in the ktor-client-auth 3.6.1 sources
- KSafe 3.3.2: Apache 2.0, Android API 23+, iOS 13+, built with Kotlin 2.3.21, depends on androidx DataStore 1.2.1, artifacts for `iosArm64` and `iosSimulatorArm64`. It built and linked for both platforms on branch 26. — source: branch 26 tasks 2.1 and 8.1 to 8.3, Maven Central, KSafe `README.md` and `gradle/libs.versions.toml`
- KSafe's suspending `put` throws on a failed write. `get` returns the default for a missing or undecryptable entry and throws on a temporary Keystore or Keychain failure. — source: `KSafe.kt`
- The store location can be set with `baseDir` (Android) and `directory` (iOS). Neither default location is excluded from backups. — source: KSafe `docs/SETUP.md`, `docs/SECURITY_MODEL.md`
- Android 17 blocks local addresses such as 10.0.2.2 without `ACCESS_LOCAL_NETWORK`, so a debug build there can't reach the local backend. — source: commit 7fc160f on branch 26
- No feature calls a protected endpoint yet; boards, labels and cards bind stand-ins that fail. — source: the feature data Koin modules

## Out of scope

- Board, label, card and transfer calls
- New login designs, `GET /users/me`, a production URL
- Sending a failed logout again later; the server session then runs out after at most 30 days
- Extra time from iOS for a running refresh (D11)

## Deferred

- (none)
