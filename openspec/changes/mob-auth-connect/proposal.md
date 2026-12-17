# Proposal

## Why

Login, register and the session are fake today: a debug-only fixture signs anyone in, and release builds have no session at all. The backend's auth endpoints are now in the API contract, so chunk `mob-auth-connect` can connect them. Every later connect change needs the signed-in HTTP client this adds.

## What Changes

- **Login and register** call the backend and map its error codes to the errors the screens already show.
- **Stored session** (D2, D8, D9, D10): the refresh token and the email are stored encrypted with KSafe, on this device only and outside backups. The access token stays in memory.
- **Signed-in HTTP client** (D3, D4, D5): attaches the access token, refreshes once after a 401 and retries the request. All waiting requests and the app start share one refresh, including its failure.
- **Restore at app start** (D6, D8): refreshes the stored session behind the splash. An unreadable stored session opens login with the expired banner.
- **Session end** (D5, D7): a rejected refresh, a second 401 after the retry (exception: D17), or a failed save ends the session.
- **Logout** (D12): clears the device first, then tells the server in the background.
- **Removed** (D14): the auth fixture, the debug overlay, and their bindings and tests. Debug builds then need a running local backend.
- **New dependency** (D2): `eu.anifantakis:ksafe:3.3.2`. CLAUDE.md's storage rule is updated to match.

Not breaking for users: no released version has a session.

## Capabilities

### New Capabilities
- `session-tokens`: how the mobile app keeps a session's tokens: what is stored where, when tokens are refreshed, how requests share a refresh, and what happens when a token can't be saved or a session ends while requests run.

### Modified Capabilities
- `session-lifecycle`: adds what the app shows when a stored session can't be read, and how long the splash waits on a slow connection.
- `test-coverage`: "Excluded code" no longer names the deleted `DebugSessionOverlay` as an example. Wording only.

### Shared-spec requirements

This change implements:
- cardigan-shared-specs `api-auth-tokens`: "Protected requests use a bearer access token", "Access tokens are opaque to clients", "Refresh rotates the refresh token" (client side), "Mobile uses the body transport", "Clients refresh once on an unauthenticated response", "Logout ends only the current session" (client side), "Clients end the session on a rejected refresh", "Other refresh failures are temporary".

It depends on:
- cardigan-shared-specs `api-auth-tokens`: "Client chooses the refresh token transport", "Reusing a rotated refresh token revokes the session", "Auth endpoints are rate limited".
- cardigan-shared-specs `api-errors`: "Top-level error codes", "Field error codes", "Login failures look the same", "Uniqueness clashes are conflicts", "Clients handle unknown error codes by status".
- cardigan-shared-specs `domain-user`: "Email is stored lowercased and identifies one user".

## Impact

- `:core:domain`: contracts for the stored session and for starting a session.
- `:core:data`: session manager, refresh coordinator, KSafe storage with one platform module each, auth calls, a second HTTP client for the public auth endpoints.
- `:feature:auth:data`: the real `AuthRepository`; the `fixture` package goes away.
- `:composeApp`: Koin modules, `App.kt` without the overlay, tests.
- `gradle/libs.versions.toml`: KSafe. It brings androidx DataStore along.
- `CLAUDE.md`: authentication, local storage, current state, open items.
- `api/openapi.json`: synced with the backend snapshot, which adds card endpoints. The auth part doesn't change.
- `androidApp` debug manifest: `ACCESS_LOCAL_NETWORK`, so debug builds reach a local backend on Android 17.
- No change to the screens or the navigation.
- `mob-boards-connect` and `mob-labels-connect` depend on this change.
