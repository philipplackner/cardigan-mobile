# Test plan: mob-auth-connect

<!-- Written by the tdd-test-designer agent from the change's planning
     artifacts only. Every test states where its expected result comes from.
     A test that asserts something no artifact states is a bug in this plan. -->

Notes for the test writer:

- **Scope** (decisions.md, Workflow line): test-first covers our own logic. The KSafe wiring (`KSafeSecureStore`, the platform modules, backup exclusion), removing the fixture and the overlay, and docs are plain tasks and get no tests here.
- **Two acceptance levels** (project.md > Acceptance tests):
  - *App UI*: `:composeApp` commonTest, `runComposeUiTest` with the real `App`, real `AppViewModel` and `appModules(isDebug = false)`. Build it like `SessionGateUiTest`, but don't override `SessionManager` or `AuthRepository`. Override only `HttpClientEngine` (a `MockEngine`), `SessionStorage` (a fake) and the board, card, label and transfer boundaries that `SessionGateUiTest` fakes. No screen calls a protected endpoint yet, so a test sends one itself: `koin.get<HttpClient>().get<…>("/users/me")`, launched outside the composition.
  - *Client integration*: the 401 path has no UI yet, so it is tested in `:core:data` commonTest through Koin: `coreDataModule(logHttp = false)` plus a module with the `MockEngine` and the fake `SessionStorage`. Use only public types: `SessionManager`, `SessionStarter`, `SessionStorage`, `HttpClient`.
- **Fake `SessionStorage`**: in memory, with a settable start state, a settable save result, optional gates that suspend `read`, `save` and `clear` (the waits are cancellable), and a record of calls in a list the `MockEngine` handler also writes to, so order can be asserted. **A failing `save` must still leave the session in the fake**, because design.md §2 says the caller clears after a partial write. `clear` sets the state to `None`. It must be safe to use from several threads.
- **Fake `SecureStore`**: in memory, records writes in order, and can throw from each function separately. `deleteFile` removes everything.
- **`MockEngine` answers** follow `api/openapi.json`: login 200 and register 201 with `AuthSessionDto` (`accessToken`, `accessTokenExpiresAt`, `refreshToken`, `user` with `id`, `email`, `createdAt`); refresh 200 with `AuthTokensDto` (`accessToken`, `accessTokenExpiresAt`, `refreshToken`); logout 204; `GET /users/me` 200 with `CurrentUserDto`. Problems have all six fields (reuse the helpers in core data's `ProblemFixtures.kt`). Paths below leave out the `/api/v1` prefix. Fail the test on a path it doesn't expect.
- **Names used below**: `AT1`/`RT1` are the first access and refresh token, `AT2`/`RT2` the ones the first refresh returns, `AT3`/`RT3` the next ones. `BT1`/`BR1` belong to user B (`bob@example.com`). "Signed in" means `SessionStarter.start(NewSession("AT1", "RT1", "ann@example.com"))` succeeded, unless a test says it restores. "The expired banner" is "Your session has expired. Log in again to continue."; "the connection banner" is "Couldn't reach Cardigan. Check your connection and try again.".
- **Token-checking backend**: unless a test says otherwise, the `/users/me` handler answers 200 when `Authorization` is `Bearer <the token named as valid>` and 401 `UNAUTHENTICATED` otherwise.
- **Time**: component tests of `DefaultSessionManager` run fully on virtual time: `scope` on a dispatcher of the test's scheduler, and the `MockEngine` with `MockEngineConfig.dispatcher` on the same scheduler (see `clientOnTestTime` in `ApiClientIntegrationTest`). Build it as `DefaultSessionManager(fakeStorage, SessionApi(HttpClientFactory.create(engine)), scope)`. Cancel the scope at the end. Tests through Koin use the app's real scope, so wait for background effects in real time as `HttpLoggingAppModulesTest` does (poll up to 5 s; for "nothing more is sent", wait until the request count stays the same).
- **No connection**: the exception that maps to `NO_INTERNET` differs per platform. Add an `expect fun` for it in the test code, with the exceptions `PlatformSafeCallAndroidTest` and `NSErrorMappingTest` already use.
- **Existing tests to change**: `HttpLoggingAppModulesTest` and `CoreDataModuleIntegrationTest` resolve an `HttpClient` and need the fake `SessionStorage` override; what they assert stays. In `AppModulesTest`, C38 replaces `debugBuildBindsTheTemporaryAuthFixture` and `releaseBuildHasNoAuthFixture`. `FixtureAuthRepositoryTest` goes away with the fixture. `SessionGateUiTest` and `AppViewModelTest` stay green unchanged, because the gate and `AppViewModel` don't change.

## Coverage

| Spec > Requirement > Scenario | Tests |
|---|---|
| `session-lifecycle` > Unreadable stored session at start > Key lost | A07, C03 |
| `session-lifecycle` > Unreadable stored session at start > Next start | A16, C05 |
| `session-lifecycle` > Unreadable stored session at start > Whole store damaged | C03 (gives `None`), A16 (`None` gives plain login) |
| `session-lifecycle` > Splash on a slow connection > Backend doesn't answer | A08, C24 |
| `session-lifecycle` > Splash on a slow connection > App reopened during the splash | A26, C41, C42 |
| `session-tokens` > The stored session is encrypted > After login | A01, C01 |
| `session-tokens` > The stored session is encrypted > After a refresh | A17, C14 |
| `session-tokens` > The stored session is encrypted > Reading the store file | not test-first (Workflow line): task 7.3 |
| `session-tokens` > The stored session is encrypted (requirement: key held by the platform's secure key storage) | not test-first (Workflow line): KSafe wiring |
| `session-tokens` > The stored session stays on this device > New device from a backup | not test-first (Workflow line) |
| `session-tokens` > A reinstalled app starts signed out > Reinstall on iOS | not test-first (Workflow line) |
| `session-tokens` > A reinstalled app starts signed out > Reinstall on Android | not test-first (Workflow line): task 7.1 |
| `session-tokens` > A login that can't be saved fails > Save fails on login | A05, C02, C18, C37 |
| `session-tokens` > A login that can't be saved fails > Save fails on register | A06 |
| `session-tokens` > A refreshed token that can't be saved ends the session > Save fails on refresh | A13 |
| `session-tokens` > A refreshed token that can't be saved ends the session > Save fails at app start | C13 |
| `session-tokens` > Tokens are refreshed only after a 401 or at app start > Expiry time has passed | A18 |
| `session-tokens` > Tokens are refreshed only after a 401 or at app start > Wrong password | C39, A04 (signed out) |
| `session-tokens` > Tokens are refreshed only after a 401 or at app start > First request after an offline start | A19 |
| `session-tokens` > Tokens are refreshed only after a 401 or at app start (requirement: any 401, nothing but a 401; public endpoints carry no token) | C29, C30, C39 |
| `session-tokens` > Waiting requests share one refresh and its result > Shared failure | A21, C07, C27, C47 |
| `session-tokens` > Waiting requests share one refresh and its result > Late 401 | A22, C09, C26 |
| `session-tokens` > Waiting requests share one refresh and its result > Old 401 during a newer refresh | A27, C43 |
| `session-tokens` > Waiting requests share one refresh and its result > Later request after a failure | A23 |
| `session-tokens` > A late second 401 keeps a renewed session > Retry's token was replaced | A28, C48, C50 |
| `session-tokens` > A late second 401 keeps a renewed session > Newer refresh still running | A29, C49 |
| `session-tokens` > A late second 401 keeps a renewed session (requirement: every other second 401 ends the session) | A12, C48 |
| `session-tokens` > Leaving a screen doesn't stop a refresh > Request cancelled during the refresh | A24 |
| `session-tokens` > An ended session leaves nothing behind > Logout during a refresh | A14, C12, C21, C22 |
| `session-tokens` > An ended session leaves nothing behind > Next user logs in | A25, C08, C22, C23 |
| `session-tokens` > An ended session leaves nothing behind > App left during the logout | C44 |
| `session-tokens` > An ended session leaves nothing behind > Screen left while the session ends | C44 |
| `session-tokens` > An ended session leaves nothing behind > Stored session can't be cleared | C05 |
| `session-tokens` > The server is told about a logout once > Logout request fails | A15, C45 |
| `session-tokens` > The server is told about a logout once > Device first | C19, C20 |
| `test-coverage` > Excluded code > Composable function is excluded | not test-first (Workflow line): wording only, no rule changes |
| `test-coverage` > Excluded code > Generated and wiring code is excluded | not test-first (Workflow line): wording only, no rule changes |
| `test-coverage` > Excluded code > androidMain actual is excluded | not test-first (Workflow line): wording only, no rule changes |
| `test-coverage` > Excluded code > Design tokens are excluded | not test-first (Workflow line): wording only, no rule changes |
| `test-coverage` > Excluded code > Navigation wiring is excluded | not test-first (Workflow line): wording only, no rule changes |
| `test-coverage` > Excluded code > Mutation-only exclusions stay measured | not test-first (Workflow line): wording only, no rule changes |
| shared `api-auth-tokens` > Protected requests use a bearer access token (client side) | A17, C25 |
| shared `api-auth-tokens` > Access tokens are opaque to clients | A18 |
| shared `api-auth-tokens` > Mobile uses the body transport > Mobile refresh, Mobile logout | A17, C19 |
| shared `api-auth-tokens` > Refresh rotates the refresh token (client side) | C15 |
| shared `api-auth-tokens` > Clients refresh once on an unauthenticated response > Two requests expire together | A20, C28 |
| shared `api-auth-tokens` > Clients end the session on a rejected refresh > Refresh fails | A10, A11 |
| shared `api-auth-tokens` > Clients end the session on a rejected refresh > Retry fails again | A12, C23, C31 |
| shared `api-auth-tokens` > Other refresh failures are temporary | A19, A23, C07 |
| decisions.md D4 / design §4: the app-start restore and a 401 share one refresh | C10 |
| decisions.md D6: the board list opens after a restore | A08, A09 |
| decisions.md D12: logout clears first, doesn't wait, one request | A15, C19 |
| decisions.md D15 / design §4: restore runs once per process, in the app scope, and later callers join it | A26, C11, C41, C42 |
| decisions.md D16 / design §4: a running refresh is joined before tokens are compared | A27, C43 |
| decisions.md D17 / design §4, §5: a second 401 ends the session only for the current token with no refresh running | A28, A29, C48, C49, C50 |
| design §4: `start` runs in `NonCancellable` | C17 |
| design §6: login and register requests and error mapping | A01, A02, A03, C32, C33, C34, C35, C36, C37 |
| design §5: the request's own 30-second limit covers the refresh | C46 |
| design §3, §7: bindings and the public client | C38, C39, C40 |

## Acceptance tests

### A01: A login opens the board list and stores the refresh token and the backend's email
- Source: specs/session-tokens > The stored session is encrypted > After login; design.md §6; main spec session-lifecycle > Signed-in email for other screens > Email after login
- Level: app UI
- Arrange: storage `None`. `/auth/login` answers 200 with `AT1`, `RT1` and the user email `ann@example.com`.
- Act: start the app, enter `Ann@Example.com` and `secret`, tap "Log in".
- Expect: the board list is the only screen. The session state is `SignedIn("ann@example.com")`. The storage holds exactly `StoredSession("RT1", "ann@example.com")`. `AT1` was never passed to `save`. Exactly one request was sent, to `/auth/login`.
- Must fail when: the typed email is stored instead of the returned one, the access token is stored in place of the refresh token, or a login triggers an extra refresh.

### A02: A register signs the user in
- Source: proposal.md > What Changes (Login and register); design.md §6; main spec session-lifecycle > Successful login or register lands on the board list > After register
- Level: app UI
- Arrange: storage `None`. `/auth/register` answers **201** with `AT1`, `RT1`, `ann@example.com`.
- Act: open Register, fill in `ann@example.com` and `Correct horse 7` twice, tap "Create account".
- Expect: the board list shows, the storage holds `StoredSession("RT1", "ann@example.com")`, and the only request went to `/auth/register`.
- Must fail when: register only creates the account and doesn't start the session, posts to `/auth/login`, or accepts only 200.

### A03: A used email shows its message on Register
- Source: proposal.md > What Changes; design.md §6 (`CONFLICT` with `email`/`ALREADY_USED`); main spec auth-screens > Email already registered > Used email
- Level: app UI
- Arrange: `/auth/register` answers 409 `CONFLICT` with field error `email`/`ALREADY_USED`.
- Act: submit a valid register form.
- Expect: the email field shows "An account with this email already exists.". The connection banner doesn't show. Nothing was saved.
- Must fail when: the error body isn't passed through to the mapping, so every 409 becomes the connection banner.

### A04: A wrong password shows the banner and causes no refresh
- Source: specs/session-tokens > Tokens are refreshed only after a 401 or at app start > Wrong password; main spec auth-screens > Wrong credentials keep the entered values
- Level: app UI
- Arrange: storage `None`. `/auth/login` answers 401 `INVALID_CREDENTIALS`.
- Act: log in.
- Expect: "Email or password is incorrect." shows, the user is still on login, and the engine received exactly one request, without an `Authorization` header.
- Must fail when: the login is sent again after the 401, a refresh is sent, or the code isn't mapped and the connection banner shows.

### A05: A login that can't be saved shows the connection banner and ends the server session
- Source: specs/session-tokens > A login that can't be saved fails > Save fails on login
- Level: app UI
- Arrange: storage `None`, `save` fails. `/auth/login` answers 200 with `AT1`, `RT1`. `/auth/logout` answers 204.
- Act: log in, then wait until the requests settle.
- Expect: the connection banner shows on the login screen, the state is `SignedOut`, and the storage is `None`. Exactly one request went to `/auth/logout`, with `refreshToken` `RT1`.
- Must fail when: the app signs in from memory although the save failed, the partly written session stays stored, or no logout request is sent.

### A06: A register that can't be saved shows the connection banner on Register
- Source: specs/session-tokens > A login that can't be saved fails > Save fails on register
- Level: app UI
- Arrange: as A05, with `/auth/register` answering 201.
- Act: submit a valid register form.
- Expect: the Register screen is still showing, with the connection banner, and the state is `SignedOut`.
- Must fail when: only login handles the failed save, or the failure changes the session state so that the gate replaces Register with Log in.

### A07: A stored session that can't be read opens login with the expired banner
- Source: specs/session-lifecycle > Unreadable stored session at start > Key lost
- Level: app UI
- Arrange: storage starts as `Unreadable`.
- Act: start the app.
- Expect: the login screen shows the expired banner, the storage was cleared, and the engine received no request at all.
- Must fail when: `Unreadable` is treated like `None` (no banner), or the app tries to refresh or log out without a token.

### A08: The splash stays until a slow restore times out, then the board list opens
- Source: specs/session-lifecycle > Splash on a slow connection > Backend doesn't answer; decisions.md D6
- Level: app UI (C24 checks the 30 seconds on virtual time)
- Arrange: storage `Found(StoredSession("RT1", "ann@example.com"))`. The `/auth/refresh` handler waits on a gate and then throws `SocketTimeoutException`.
- Act: start the app and wait until the refresh request has arrived. Check the screen. Open the gate.
- Expect: before the gate opens, no screen is in the back stack and neither "Log in to Cardigan" nor a text field shows. Afterwards the board list is the only screen, and the storage still holds `RT1` and the email.
- Must fail when: the app opens the board list or login before the restore ends, or a timeout counts as a rejection and shows login.

### A09: A successful restore opens the board list first
- Source: main spec session-lifecycle > Splash stays while the session restores > Restore succeeds; proposal.md > What Changes (Restore at app start)
- Level: app UI
- Arrange: storage `Found(RT1, ann@example.com)`. `/auth/refresh` waits on a gate, then answers 200 with `AT2`, `RT2`. Record every destination the nav controller reaches.
- Act: start the app, wait for the refresh request, open the gate.
- Expect: the board list is the first and only destination. The state is `SignedIn("ann@example.com")`.
- Must fail when: the restored session passes through a signed-out state, so login flashes up, or the email is lost because the refresh answer has none.

### A10: A session rejected at start opens login with the expired banner
- Source: shared `api-auth-tokens` > Clients end the session on a rejected refresh > Refresh fails; main spec session-lifecycle > Rejected session at start shows the expired banner > Idle for 31 days
- Level: app UI
- Arrange: storage `Found(RT1, ann@example.com)`. `/auth/refresh` answers 401 `INVALID_REFRESH_TOKEN`.
- Act: start the app.
- Expect: login is the first screen, with the expired banner. The storage is `None`.
- Must fail when: every restore failure keeps the session, or the stored session survives the rejection.

### A11: A refresh rejected while the app is open ends the session
- Source: shared `api-auth-tokens` > Clients end the session on a rejected refresh > Refresh fails; decisions.md D5; design.md §4 (table: no logout call)
- Level: app UI
- Arrange: signed in, board list showing. `/users/me` answers 401 `UNAUTHENTICATED`, `/auth/refresh` answers 401 `INVALID_REFRESH_TOKEN`.
- Act: send `GET /users/me` through the Koin `HttpClient`, then wait until the requests settle.
- Expect: login shows with the expired banner, and the storage is `None`. The engine received exactly `/users/me` and `/auth/refresh`: no retry and no logout. The refresh request has no `Authorization` header. The call itself returned an `UNAUTHORIZED` error.
- Must fail when: refresh runs through the signed-in client and waits for itself on its own 401, or the rejected session stays.

### A12: A second 401 after the retry ends the session without another refresh
- Source: shared `api-auth-tokens` > Clients end the session on a rejected refresh > Retry fails again; decisions.md D3, D7; design.md §4 (`onRetryRejected`: no logout call)
- Level: app UI
- Arrange: signed in, board list showing. `/users/me` always answers 401 `UNAUTHENTICATED`. `/auth/refresh` answers 200 with `AT2`, `RT2`.
- Act: send `GET /users/me`, then wait until the requests settle.
- Expect: login shows with the expired banner and the storage is `None`. Requests in order: `/users/me` with `AT1`, `/auth/refresh`, `/users/me` with `AT2`, and nothing else.
- Must fail when: the client refreshes in a loop, or returns the error and leaves the user signed in.

### A13: A refreshed token that can't be saved ends the session
- Source: specs/session-tokens > A refreshed token that can't be saved ends the session > Save fails on refresh
- Level: app UI
- Arrange: signed in, board list showing, then make `save` fail. `/users/me` answers 401 for `AT1`. `/auth/refresh` answers 200 with `AT2`, `RT2`. `/auth/logout` answers 204.
- Act: send `GET /users/me`, then wait until the requests settle.
- Expect: login shows with the expired banner and the storage is `None`. `/users/me` was requested once. No request carried `AT2`. Exactly one `/auth/logout` was sent, with `RT2`.
- Must fail when: the request is retried with the unsaved token, or the logout sends the used-up `RT1`.

### A14: A logout during a refresh wins
- Source: specs/session-tokens > An ended session leaves nothing behind > Logout during a refresh
- Level: app UI
- Arrange: signed in, board list showing. `/users/me` answers 401 for `AT1`. `/auth/refresh` waits on a gate, then answers 200 with `AT2`, `RT2`.
- Act: send `GET /users/me`, wait until the refresh request has arrived, log out through `appViewModel.onLogout()`, wait for login, open the gate, wait until the requests settle.
- Expect: login shows without the expired banner, before and after the gate opens. The storage is `None` at the end. `/users/me` was requested once.
- Must fail when: the late refresh saves `RT2` again, signs the user back in, or sets the expired reason.

### A15: A failed logout request is ignored and not repeated
- Source: specs/session-tokens > The server is told about a logout once > Logout request fails
- Level: app UI
- Arrange: signed in, board list showing. `/auth/logout` answers 500 `INTERNAL_ERROR`.
- Act: log out through `appViewModel.onLogout()`, then wait until the requests settle.
- Expect: login shows, with neither the expired nor the connection banner. The storage is `None`. Exactly one `/auth/logout` was sent, with `RT1`.
- Must fail when: the failed call is retried, or its error reaches the state or the screen.

### A16: The start after an unreadable session is a plain one
- Source: specs/session-lifecycle > Unreadable stored session at start > Next start
- Level: client integration (the plain login for `NoSession` is already covered by `SessionGateUiTest.noSessionStartsOnThePlainLogin`)
- Arrange: one fake storage, starting as `Unreadable`.
- Act: resolve `SessionManager` and call `restore()`. Close Koin, build a second Koin application with the same storage, and call `restore()` there.
- Expect: the first state is `SignedOut(Expired)`, the second `SignedOut(NoSession)`. No request was sent.
- Must fail when: the unreadable session isn't deleted, so every start shows the banner.

### A17: A refresh saves the new token before the request is retried with it
- Source: specs/session-tokens > The stored session is encrypted > After a refresh; shared `api-auth-tokens` > Mobile uses the body transport > Mobile refresh
- Level: client integration
- Arrange: signed in. `AT2` is the valid token. `/auth/refresh` answers 200 with `AT2`, `RT2`. The storage and the engine write to one event list.
- Act: `get<CurrentUserDto>("/users/me")`.
- Expect: the call succeeds. Events after the sign-in, in order: request `/users/me` with `Bearer AT1`; request `/auth/refresh` without `Authorization` and with a JSON body of exactly `{"refreshToken":"RT1","refreshTokenTransport":"BODY"}`; `save(StoredSession("RT2", "ann@example.com"))`; request `/users/me` with `Bearer AT2`.
- Must fail when: the save runs after or next to the retry, the email is dropped on the second save, or the refresh sends another transport.

### A18: A passed expiry time doesn't cause a refresh
- Source: specs/session-tokens > Tokens are refreshed only after a 401 or at app start > Expiry time has passed; shared `api-auth-tokens` > Access tokens are opaque to clients
- Level: client integration
- Arrange: storage `Found(RT1, ann@example.com)`. `/auth/refresh` answers 200 with the access token `not-a-jwt`, `accessTokenExpiresAt` `2020-01-01T00:00:00Z` and `RT2`. `not-a-jwt` is the valid token.
- Act: `restore()`, then two `GET /users/me` calls one after the other.
- Expect: both calls succeed. `/auth/refresh` was requested once, by the restore.
- Must fail when: the client compares the expiry with the device clock, or tries to read the token as a JWT.

### A19: The first 401 after an offline start refreshes and retries
- Source: specs/session-tokens > Tokens are refreshed only after a 401 or at app start > First request after an offline start; main spec session-lifecycle > Restore failure that isn't a rejection > Offline start, and Signed-in email for other screens > Email after a restart
- Level: client integration
- Arrange: storage `Found(RT1, ann@example.com)`. `/auth/refresh` first throws the no-connection exception, then answers 200 with `AT2`, `RT2`. `AT2` is the valid token.
- Act: `restore()`, check the state and the storage, then `GET /users/me`.
- Expect: after the restore the state is `SignedIn("ann@example.com")` and the storage still holds `RT1`. The first `/users/me` has no `Authorization` header. The second refresh sends `RT1`. The retry carries `AT2` and the call succeeds.
- Must fail when: a request without a token isn't refreshed because there is no old token, or the stored refresh token is forgotten after the failed restore.

### A20: Two requests that expire together share one refresh
- Source: shared `api-auth-tokens` > Clients refresh once on an unauthenticated response > Two requests expire together
- Level: client integration
- Arrange: signed in, `AT2` is the valid token. `/auth/refresh` waits on a gate, then answers 200 with `AT2`, `RT2`.
- Act: start two `GET /users/me` at the same time. Open the gate after both were answered with 401.
- Expect: both calls succeed. One `/auth/refresh` was sent, and two `/users/me` requests carried `AT2`.
- Must fail when: each request starts its own refresh (the second would reuse `RT1` and revoke the session).

### A21: Three waiting requests share one failed refresh
- Source: specs/session-tokens > Waiting requests share one refresh and its result > Shared failure; design.md §5 and Risks (goes through the real client)
- Level: client integration
- Arrange: signed in. `/users/me` answers 401. `/auth/refresh` waits on a gate, then throws the no-connection exception.
- Act: start three `GET /users/me` at the same time. After all three were answered with 401, wait 500 ms in real time so that they all reach the refresh, then open the gate.
- Expect: one `/auth/refresh` was sent. All three results are `NetworkError(NO_INTERNET)`. `/users/me` was requested three times. The state is still `SignedIn` and the storage still holds `RT1`.
- Must fail when: the refresh is called from Ktor's `refreshTokens`, so each waiting request starts its own after the failure (three refresh requests), or the requests fail with `UNAUTHORIZED` or `UNKNOWN`.

### A22: A late 401 uses the token of the finished refresh
- Source: specs/session-tokens > Waiting requests share one refresh and its result > Late 401
- Level: client integration
- Arrange: signed in, `AT2` is the valid token. Request X is `GET /labels`, whose first answer waits on a gate and is then 401. `/auth/refresh` answers 200 with `AT2`, `RT2`.
- Act: start X and wait until it has arrived. Run `GET /users/me` to its end, which refreshes. Open the gate.
- Expect: X carried `AT1` first, then `AT2`, and succeeds. `/auth/refresh` was requested once in total.
- Must fail when: every 401 starts a refresh when none is running, without comparing the rejected token with the current one.

### A23: A request after a failed refresh tries again
- Source: specs/session-tokens > Waiting requests share one refresh and its result > Later request after a failure; shared `api-auth-tokens` > Other refresh failures are temporary > Server error on refresh
- Level: client integration
- Arrange: signed in, `AT2` is the valid token. `/auth/refresh` answers 503 first, then 200 with `AT2`, `RT2`.
- Act: `GET /users/me` twice, one after the other.
- Expect: the first call fails with `SERVICE_UNAVAILABLE`, the second succeeds. Two refresh requests were sent, both with `RT1`.
- Must fail when: the failed refresh stays cached as the running one, so the second call gets the old failure.

### A24: A cancelled request doesn't stop its refresh
- Source: specs/session-tokens > Leaving a screen doesn't stop a refresh > Request cancelled during the refresh
- Level: client integration
- Arrange: signed in, `AT2` is the valid token. `/auth/refresh` waits on a gate, then answers 200 with `AT2`, `RT2`.
- Act: start `GET /users/me` in a job, wait until the refresh request has arrived, cancel and join the job, open the gate. Wait until the storage holds `RT2`. Send `GET /users/me` again.
- Expect: the storage holds `StoredSession("RT2", "ann@example.com")`. The next call carries `AT2` on its first try and succeeds. One refresh was sent in total.
- Must fail when: the refresh runs in the request's own context and is cancelled with it, which loses `RT2`.

### A25: A 401 of the previous user's request doesn't touch the next user
- Source: specs/session-tokens > An ended session leaves nothing behind > Next user logs in
- Level: client integration
- Arrange: signed in as Ann. `/users/me` waits on a gate, then answers 401 `UNAUTHENTICATED`.
- Act: start `GET /users/me`, wait until it has arrived, `logout()`, start a session for Bob with `BT1`, `BR1`, open the gate.
- Expect: the call fails with `UNAUTHORIZED`. `/users/me` was requested once and never with `BT1`. No refresh was sent. The state is `SignedIn("bob@example.com")` and the storage holds `BR1`.
- Must fail when: the client only compares tokens, sees a different current one and retries Ann's request with Bob's token.

### A26: An app reopened during the splash waits for the same restore
- Source: specs/session-lifecycle > Splash on a slow connection > App reopened during the splash; decisions.md D15
- Level: app UI
- Arrange: storage `Found(RT1, ann@example.com)`. `/auth/refresh` waits on a gate, then answers 200 with `AT2`, `RT2`.
- Act: get a first `AppViewModel` from Koin and wait until the refresh request has arrived. Cancel its `viewModelScope`, as leaving the app with back does. Get a second `AppViewModel` from the same Koin application and show `App` with it. Check the screen, open the gate, then wait until the requests settle.
- Expect: before the gate opens, no screen is in the back stack. Afterwards the board list is the only screen, the storage holds `RT2`, and one `/auth/refresh` was sent in total.
- Must fail when: the restore dies with its first caller and the second call does nothing, so the splash never ends, or the second call starts its own restore and sends `RT1` twice.

### A27: An old 401 during a newer refresh waits for that refresh
- Source: specs/session-tokens > Waiting requests share one refresh and its result > Old 401 during a newer refresh; decisions.md D16
- Level: client integration
- Arrange: signed in. `/auth/refresh` answers 200 with `AT2`, `RT2` the first time; the second time it waits on gate R and then answers 200 with `AT3`, `RT3`. Request X is `GET /labels`, whose first answer waits on gate X and is then 401.
- Act: start X and wait until it has arrived. With `AT2` as the valid token, run `GET /users/me` to its end. Make `AT3` the only valid token, start `GET /users/me` again and wait until the second refresh request has arrived. Open gate X, wait 500 ms in real time, check the requests, open gate R.
- Expect: X isn't sent again before gate R opens. In total X carried `AT1`, then `AT3`, and succeeds, as does the second `/users/me`. Two refresh requests were sent. The state is `SignedIn` and the storage holds `RT3`.
- Must fail when: the tokens are compared before the running refresh is joined. X is then retried with the rejected `AT2`, gets a second 401 and signs the user out.

### A28: A second 401 for a replaced token fails only that request
- Source: specs/session-tokens > A late second 401 keeps a renewed session > Retry's token was replaced; decisions.md D17
- Level: client integration
- Arrange: signed in. `/auth/refresh` answers 200 with `AT2`, `RT2`, then with `AT3`, `RT3`. Request X is `GET /labels`: its first answer is 401, its second waits on gate X and is then 401, any further one is 200. `AT3` is the valid token for `/users/me`.
- Act: start X and wait until its retry has arrived. Run `GET /users/me` to its end, which refreshes to `AT3`. Open gate X, wait for X, then wait until the requests settle. Send `GET /users/me` again.
- Expect: X fails with `UNAUTHORIZED` and the code `UNAUTHENTICATED`. `/labels` was requested exactly twice, with `AT1`, then `AT2`. The state is `SignedIn("ann@example.com")` and the storage holds `RT3`. The last `/users/me` carries `AT3` on its first try and succeeds. Two refresh requests and no logout request were sent in total.
- Must fail when: every second 401 ends the session, or X is sent a third time with `AT3`.

### A29: A second 401 during a newer refresh fails only that request
- Source: specs/session-tokens > A late second 401 keeps a renewed session > Newer refresh still running; decisions.md D17; design.md §5 (the hook returns false after `onRetryRejected`)
- Level: client integration
- Arrange: as A28, but the second `/auth/refresh` waits on gate R before it answers 200 with `AT3`, `RT3`.
- Act: start X and wait until its retry has arrived. Start `GET /users/me` and wait until the second refresh request has arrived. Open gate X and wait for X while gate R is still closed. Check the state. Open gate R, wait for `/users/me`, then wait until the requests settle.
- Expect: X fails with `UNAUTHORIZED` and the code `UNAUTHENTICATED`, and the state is still `SignedIn("ann@example.com")` before gate R opens. Afterwards `/users/me` succeeds with `AT3`, the state is unchanged and the storage holds `RT3`. `/labels` was requested exactly twice. Two refresh requests and no logout request were sent in total.
- Must fail when: only the tokens are compared. `AT2` is still the current token while the refresh runs, so the session would end and the new tokens would be thrown away.

## Component tests

### C01: `save` writes the encrypted session first, then the marker
- Source: design.md §2; decisions.md D8
- Level: unit (`:core:data` commonTest)
- Unit under test: `MarkedSessionStorage.save`
- Technique: ordering
- Arrange: empty fake `SecureStore`.
- Act: `save(StoredSession("RT1", "ann@example.com"))`.
- Expect: `Result.Success`. Writes in order: `writeEncrypted("session", v)`, then `writeFlag("session_exists", true)`. `v` parses to a JSON object with exactly `refreshToken` `RT1` and `email` `ann@example.com`.
- Must fail when: the marker is written first (a crash in between would show the expired banner to a user who never finished a login), or token and email are stored under separate keys.

### C02: `save` reports a failure of either write
- Source: design.md §2 ("If either write throws, it returns the error; the caller clears")
- Level: unit
- Unit under test: `MarkedSessionStorage.save`
- Technique: break vector: collaborator failure, parameterized
- Arrange: (a) `writeEncrypted` throws; (b) `writeFlag` throws.
- Act: `save(...)`.
- Expect: `Result.Error(SessionStorageError)` in both cases, and nothing is thrown. In (a) the marker isn't written.
- Must fail when: a failed marker write is ignored, or the exception reaches the caller.

### C03: `read` tells found, unreadable and none apart
- Source: design.md §2 (`read`); specs/session-lifecycle > Unreadable stored session at start
- Level: unit
- Unit under test: `MarkedSessionStorage.read`
- Technique: decision table, parameterized
- Arrange / Expect (session value, marker → result):

  | Session value | Marker | Result |
  |---|---|---|
  | valid JSON | true | `Found` |
  | valid JSON | false | `Found` |
  | valid JSON | `readFlag` throws | `Found` |
  | null | true | `Unreadable` |
  | null | false | `None` |
  | null | `readFlag` throws | `None` |
  | `readEncrypted` throws | true | `Unreadable` |
  | `readEncrypted` throws | false | `None` |
  | `readEncrypted` throws | `readFlag` throws | `None` |
  | `""` | false | `Unreadable` |
  | `{"refreshToken":"RT1"` (cut off) | false | `Unreadable` |
  | `{"refreshToken":"RT1"}` (no email) | true | `Unreadable` |
  | `null` (the JSON literal) | false | `Unreadable` |

- Act: `read()`.
- Must fail when: the marker alone decides, a missing marker hides a readable session, a value that doesn't decode counts as "nothing stored", or every exception gives `Unreadable`, so a damaged store shows the expired banner.

### C04: Token and email survive storing unchanged
- Source: design.md §2 (one JSON string); specs/session-tokens > The stored session is encrypted
- Level: unit
- Unit under test: `MarkedSessionStorage.save` and `read`
- Technique: break vector: unicode and JSON special characters
- Arrange: token `a"b\c/+=.é😀`, email `o'neil"x\@example.com`.
- Act: `save`, then `read` with a new `MarkedSessionStorage` on the same store.
- Expect: `Found` with the same two strings.
- Must fail when: the JSON is built by string concatenation without escaping.

### C05: `clear` removes session and marker, deletes the file if that fails, and never throws
- Source: design.md §1 (`SessionStorage` "Never throws"), §2 (`clear`); specs/session-tokens > An ended session leaves nothing behind > Stored session can't be cleared
- Level: unit
- Unit under test: `MarkedSessionStorage.clear`
- Technique: state transition; break vector: collaborator failure
- Arrange: (a) a saved session; (b) only the marker, with no session; (c) a saved session in a store whose `clear` throws; (d) a store whose `clear` and `deleteFile` both throw.
- Act: `clear()`, then `read()` on a new `MarkedSessionStorage` with the same store in (a), (b) and (c).
- Expect: (a) and (b) read `None`, and `deleteFile` isn't called. (c) calls `deleteFile` once and then reads `None`. (d) returns normally.
- Must fail when: only the session is removed and the marker stays, so the next start shows the expired banner, or a failed clear is swallowed, so the next start signs the logged-out user in.

### C06: Cancellation is never swallowed
- Source: design.md §2 ("`CancellationException` is always rethrown")
- Level: unit
- Unit under test: `MarkedSessionStorage.read`, `save`, `clear`
- Technique: break vector: cancellation, parameterized
- Arrange: the store function each call uses throws `CancellationException`.
- Act: `read()`, `save(...)`, `clear()`.
- Expect: each call throws `CancellationException`.
- Must fail when: a general `catch (e: Exception)` turns a cancelled read into `Unreadable`, which would delete the session.

### C07: Only a 401 `INVALID_REFRESH_TOKEN` ends the session; every other failure keeps it
- Source: decisions.md D5; design.md §3 (missing `refreshToken`), §4 (table); shared `api-auth-tokens` > Other refresh failures are temporary
- Level: integration (`:core:data`, `MockEngine`)
- Unit under test: `DefaultSessionManager.refresh`
- Technique: decision table, parameterized
- Arrange: signed in. `/auth/refresh` answers as in the table.

  | Answer | Outcome |
  |---|---|
  | 401 `UNAUTHENTICATED` | `Failed(UNAUTHORIZED)` |
  | 401 without a body | `Failed(UNAUTHORIZED)` |
  | 403 with code `INVALID_REFRESH_TOKEN` | `Failed(FORBIDDEN)` |
  | 400 `VALIDATION_FAILED` | `Failed(BAD_REQUEST)` |
  | 429 `RATE_LIMITED` | `Failed(TOO_MANY_REQUESTS)` |
  | 500 `INTERNAL_ERROR` | `Failed(SERVER_ERROR)` |
  | 200 with `AT2` but no `refreshToken` | `Failed(SERIALIZATION)` |
  | 200 with a cut-off body | `Failed(SERIALIZATION)` |

- Act: `refresh(sessionId, "AT1")`.
- Expect: the outcome in the table. The state stays `SignedIn`, `accessToken` is still `AT1`, the storage holds `RT1`, and no logout request was sent.
- Must fail when: any 401 of the refresh ends the session, the code is checked without the status, or a missing refresh token is accepted and `RT1` is kept next to `AT2`.

### C08: A refresh for no session or another session sends nothing
- Source: design.md §4 (`refresh`: no active session, or another id → `SessionEnded`)
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`
- Technique: equivalence classes, parameterized
- Arrange / Act: (a) signed out, `refresh(null, null)`; (b) signed in, `refresh(null, null)`, a request sent before the login; (c) signed in as Ann with id `x`, logged out, signed in as Bob, `refresh(x, "AT1")`.
- Expect: `SessionEnded` each time, and no `/auth/refresh` request. In (b) and (c) the running session is unchanged.
- Must fail when: a null id matches any session, or a signed-out 401 sends a refresh without a token.

### C09: With no refresh running, only a newer current token is answered without a call
- Source: design.md §4 (`refresh`, steps 3 and 4); specs/session-tokens > Waiting requests share one refresh and its result
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`
- Technique: equivalence classes, parameterized
- Arrange: a restore that fails with 503, so the session has no access token. The next refresh returns `AT2`, `RT2`. No refresh is running at either call.
- Act: (a) `refresh(sessionId, "AT0")`, then (b) `refresh(sessionId, null)`, for a request that was sent before there was a token.
- Expect: (a) sends one refresh and returns `Ready`, because there is no current token to retry with. (b) returns `Ready` with no further refresh request.
- Must fail when: a missing current token counts as "differs", so (a) returns `Ready` without a token, or a null rejected token always starts a refresh in (b). (A22 covers a replaced token that isn't null.)

### C10: A 401 during the restore joins the restore's refresh
- Source: decisions.md D4; design.md §4 (`restore`: the same refresh runs)
- Level: integration
- Unit under test: `DefaultSessionManager.restore`, `refresh`
- Technique: state transition: while loading
- Arrange: storage `Found(RT1, …)`. `/auth/refresh` answers after 1 s of virtual time with `AT2`, `RT2`.
- Act: launch `restore()`, wait until the refresh request has arrived, call `refresh(sessionId, null)`.
- Expect: `Ready`. One refresh request in total. The state is `Restoring` until the answer and `SignedIn` afterwards.
- Must fail when: the restore sends its refresh outside the shared one, so `RT1` is used twice and the backend revokes the session.

### C11: `restore` does nothing after it has finished
- Source: design.md §4 ("Calls after it has finished do nothing"); decisions.md D15
- Level: integration
- Unit under test: `DefaultSessionManager.restore`
- Technique: state transition: twice
- Arrange: storage `Found(RT1, …)`, the refresh succeeds.
- Act: `restore()`, `restore()` again; then `logout()` and `restore()` once more.
- Expect: the storage was read once and one refresh was sent. After the second call the state is still `SignedIn`, after the third still `SignedOut(LoggedOut)`.
- Must fail when: each call reads and refreshes again, or a restore after a logout replaces the reason with `NoSession`.

### C12: A logout during the restore isn't undone
- Source: design.md §4 (`restore`: `SignedIn` only "if the session is still active"); specs/session-tokens > An ended session leaves nothing behind
- Level: integration
- Unit under test: `DefaultSessionManager.restore`, `logout`
- Technique: state transition, parameterized over the late answer
- Arrange: storage `Found(RT1, …)`. `/auth/refresh` waits, then answers (a) 200 with `AT2`, `RT2`, (b) 503, (c) 401 `INVALID_REFRESH_TOKEN`.
- Act: launch `restore()`, wait until the refresh request has arrived, `logout()`, let the refresh answer.
- Expect: the state is `SignedOut(LoggedOut)` right after the logout and stays so. The storage is `None`. `restore()` returns.
- Must fail when: the restore sets `SignedIn` after a temporary failure without checking that its session is still the active one.

### C13: A failed save during the restore ends the session
- Source: decisions.md D7; design.md §4 (table); specs/session-tokens > A refreshed token that can't be saved ends the session
- Level: integration
- Unit under test: `DefaultSessionManager.restore`
- Technique: break vector: collaborator failure
- Arrange: storage `Found(RT1, …)` whose `save` fails. The refresh answers `AT2`, `RT2`. Record the states.
- Act: `restore()`, then let background work finish.
- Expect: the states are `Restoring`, then `SignedOut(Expired)`, never `SignedIn`. The storage is `None`. One logout request, with `RT2`.
- Must fail when: the restore treats the failed save like a temporary failure and signs in.

### C14: The new access token isn't available before the save is done
- Source: shared `api-auth-tokens` > Mobile uses the body transport; specs/session-tokens > The stored session is encrypted > After a refresh ("before any request was sent with the new access token")
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`, `accessToken`
- Technique: ordering: while saving
- Arrange: signed in. The refresh answers `AT2`, `RT2`. `save` waits on a gate.
- Act: launch `refresh(sessionId, "AT1")` and let it reach the save. Read `accessToken`. Open the gate and read it again.
- Expect: `AT1` and no outcome yet while saving; `AT2` and `Ready` afterwards.
- Must fail when: the token is published before it is saved. Another request could then send `AT2` early, which A17 wouldn't notice.

### C15: The second refresh uses the rotated refresh token
- Source: shared `api-auth-tokens` > Refresh rotates the refresh token; design.md §4 ("new tokens become current")
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`
- Technique: state transition: twice
- Arrange: signed in. `/auth/refresh` answers `AT2`/`RT2`, then `AT3`/`RT3`.
- Act: `refresh(id, "AT1")`, `refresh(id, "AT2")`, then `logout()`.
- Expect: the refresh bodies carry `RT1`, then `RT2`. The session id is the same throughout. The logout carries `RT3`.
- Must fail when: only the access token is updated in memory, so the second refresh replays `RT1`.

### C16: `start` saves first, then signs in, and gives each login a new id
- Source: design.md §1 (`SessionStarter`), §4 (`start`, `sessionId`)
- Level: integration
- Unit under test: `DefaultSessionManager.start`, `sessionId`, `accessToken`
- Technique: ordering; state transition
- Arrange: signed out, `save` waits on a gate.
- Act: launch `start` for Ann. Check. Open the gate. Check. `logout()`. `start` for Ann again.
- Expect: while saving, the state is signed out and `sessionId` and `accessToken` are null. Afterwards the result is `Success`, the state is `SignedIn("ann@example.com")`, `accessToken` is `AT1` and `sessionId` isn't null. After the logout both are null. The second login's id differs from the first, although the user is the same.
- Must fail when: `SignedIn` is set before the save, or the id is derived from the email.

### C17: Leaving the screen during the save still finishes the login
- Source: design.md §4 (`start` runs in `NonCancellable`)
- Level: integration
- Unit under test: `DefaultSessionManager.start`
- Technique: break vector: cancellation
- Arrange: signed out, `save` waits on a gate.
- Act: launch `start` in a job, let it reach the save, cancel the job, open the gate.
- Expect: the state is `SignedIn("ann@example.com")` and the storage holds `RT1`.
- Must fail when: the cancelled caller leaves a stored session while the state stays signed out.

### C18: A failed `start` leaves the state alone and doesn't wait for the server
- Source: design.md §1 (`SessionStarter`: "the state stays signed out"), §4 (logout call in `scope`)
- Level: integration
- Unit under test: `DefaultSessionManager.start`
- Technique: break vector: collaborator failure
- Arrange: state `SignedOut(Expired)` after an unreadable restore. `save` fails. `/auth/logout` never answers.
- Act: `start(NewSession("AT1", "RT1", "ann@example.com"))`.
- Expect: it returns `Result.Error(SessionStorageError)` without virtual time passing. The state is still `SignedOut(Expired)` and no other state was emitted. `sessionId` and `accessToken` are null.
- Must fail when: the login screen hangs on the logout call, or `start` goes through `logout()` and changes the reason to `LoggedOut`.

### C19: `logout` clears the device first and tells the server once, without waiting
- Source: specs/session-tokens > The server is told about a logout once; decisions.md D12; shared `api-auth-tokens` > Mobile uses the body transport > Mobile logout
- Level: integration
- Unit under test: `DefaultSessionManager.logout`
- Technique: ordering; state transition: twice
- Arrange: signed in. The `/auth/logout` handler records the storage and the state it sees, then never answers.
- Act: `logout()`, then `logout()` again, then let background work run.
- Expect: the first call returns without virtual time passing. When the request arrives, the storage is `None` and the state is `SignedOut(LoggedOut)`. Exactly one request, without `Authorization` and with a JSON body of exactly `{"refreshToken":"RT1","refreshTokenTransport":"BODY"}`.
- Must fail when: the server is called before the clear, `logout()` waits for the answer, or the second call sends a second request.

### C20: `logout` without a session does nothing
- Source: design.md §4 ("Without an active session it does nothing")
- Level: integration
- Unit under test: `DefaultSessionManager.logout`
- Technique: state transition: forbidden
- Arrange: state `SignedOut(Expired)` after an unreadable restore.
- Act: `logout()`.
- Expect: the state is still `SignedOut(Expired)`. No request was sent.
- Must fail when: the reason is overwritten, which would remove the banner, or a logout without a token is sent.

### C21: A logout while a refreshed token is being saved leaves nothing stored
- Source: design.md §4 ("a save can't land after the clear of a logout"); specs/session-tokens > An ended session leaves nothing behind
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`, `logout`
- Technique: break vector: ordering race
- Arrange: signed in. The refresh answers `AT2`, `RT2`. `save` waits on a gate and writes only after it opens.
- Act: launch `refresh(id, "AT1")` and let it reach the save. Launch `logout()`. Open the gate. Let everything finish.
- Expect: the storage is `None`, the state is `SignedOut(LoggedOut)`, `accessToken` is null, and exactly one logout request was sent.
- Must fail when: the save runs outside the lock and lands after the clear, so the next start restores a session the user logged out of.

### C22: A late refresh answer of the old session doesn't touch the new one
- Source: design.md §4 ("when the answer arrives and the session is no longer the active one, the result is dropped"); specs/session-tokens > An ended session leaves nothing behind
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`
- Technique: state transition, parameterized over the late answer
- Arrange: signed in as Ann. `/auth/refresh` waits, then answers (a) 200 with `AT2`, `RT2`, (b) 401 `INVALID_REFRESH_TOKEN`.
- Act: launch `refresh(annId, "AT1")`, wait until the request has arrived, `logout()`, `start` for Bob with `BT1`, `BR1`, let the refresh answer.
- Expect: Ann's caller gets `SessionEnded`. The state is `SignedIn("bob@example.com")`, `accessToken` is `BT1`, the storage holds `BR1`. The only logout request is the one for Ann's logout.
- Must fail when: the check is "is anyone signed in" instead of "is it the same session", so Ann's token replaces Bob's or Ann's rejection signs Bob out.

### C23: `onRetryRejected` ends only its own session
- Source: design.md §4 (`onRetryRejected`); specs/session-tokens > An ended session leaves nothing behind
- Level: integration
- Unit under test: `DefaultSessionManager.onRetryRejected`
- Technique: equivalence classes, parameterized
- Arrange: Ann signed in with id `x` and logged out, then Bob signed in.
- Act: `onRetryRejected(x, "BT1")`, `onRetryRejected(null, "BT1")`. The token is Bob's current one, so that only the session id can protect Bob.
- Expect: Bob stays `SignedIn`, the storage holds `BR1`, and `accessToken` is `BT1`.
- Must fail when: the session id isn't checked, so a rejected retry ends whichever session is active. (A12 covers the matching id.)

### C24: The restore gives up with the 30-second request timeout
- Source: specs/session-lifecycle > Splash on a slow connection > Backend doesn't answer; main spec api-client > Requests time out the same on both platforms
- Level: integration, on virtual time
- Unit under test: `DefaultSessionManager.restore`
- Technique: boundary
- Arrange: storage `Found(RT1, …)`. `/auth/refresh` never answers.
- Act: launch `restore()`, wait until the request has arrived, advance to 29 s, check, advance to 31 s, check.
- Expect: `Restoring` at 29 s. `SignedIn("ann@example.com")` at 31 s, with `RT1` still stored and one refresh request sent.
- Must fail when: the restore has its own shorter limit, or the refresh client has no timeout and the splash stays forever.

### C25: Every request carries the token that is current when it is sent
- Source: design.md §5 (`cacheTokens = false`, "logout has nothing to clear there"); shared `api-auth-tokens` > Protected requests use a bearer access token
- Level: integration
- Unit under test: `HttpClientFactory.create(engine, accessTokens = …)` with a fake `AccessTokens`
- Technique: state transition
- Arrange: the engine answers 200 and records `Authorization`.
- Act: one `GET` each with the fake's `accessToken` set to `AT1`, `BT1` and null.
- Expect: `Bearer AT1`, `Bearer BT1`, no `Authorization` header.
- Must fail when: Ktor caches the first token and sends Ann's token after Bob logged in.

### C26: The refresh gets the session and the token the request was sent with
- Source: design.md §5 (session id in the attributes, `rejectedToken` from the request's own header)
- Level: integration
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: break vector: ordering
- Arrange: the fake has session 7 and `AT1`. While the engine handles the request, it changes the fake to session 8 and `BT1`, then answers 401. The fake's `refresh` returns `SessionEnded`.
- Act: one `GET`.
- Expect: every recorded `refresh` call has the arguments `(7, "AT1")`.
- Must fail when: the hook reads the session id or the token at the time of the 401, or uses Ktor's `oldTokens`.

### C27: A failed refresh reaches the caller as its category only
- Source: design.md §5 (`SessionRefreshException`, "problem details are not passed on"); specs/session-tokens > Waiting requests share one refresh and its result
- Level: integration
- Unit under test: `HttpClientFactory.create` and the safe call helpers, with a fake `AccessTokens`
- Technique: equivalence classes, parameterized
- Arrange: the engine answers 401 `UNAUTHENTICATED`. `refresh` returns `Failed(x)` for `NO_INTERNET`, `REQUEST_TIMEOUT`, `SERVER_ERROR`, `TOO_MANY_REQUESTS`, `UNAUTHORIZED` and `SERIALIZATION`.
- Act: one `GET` and one `POST` per value.
- Expect: `Result.Error(NetworkError(x, problem = null, retryAfter = null))`. Each request was sent once.
- Must fail when: the exception isn't mapped and becomes `UNKNOWN` or escapes, or the problem of the 401 is attached.

### C28: The retry repeats the request with only the token changed
- Source: shared `api-auth-tokens` > Clients refresh once on an unauthenticated response ("retry the request with the new access token")
- Level: integration
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: equivalence class: a request with a body
- Arrange: the engine answers 401 for `AT1` and 201 for `AT2`. The fake's `refresh` sets `AT2` and returns `Ready`.
- Act: `post<CreateBoardRequest, BoardDto>("/boards", CreateBoardRequest(key = "CRD", name = "x"))`.
- Expect: success. Two requests with the same method, URL and JSON body. The second has exactly one `Authorization` value, `Bearer AT2`.
- Must fail when: the body is lost on the retry, or the new header is added next to the old one.

### C29: Any 401 triggers a refresh, also without a problem body
- Source: specs/session-tokens > Tokens are refreshed only after a 401 or at app start ("answered with 401"); design.md §5 (decides by status)
- Level: integration
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: equivalence class
- Arrange: the engine answers 401 with an empty body for `AT1` and 200 for `AT2`. `refresh` sets `AT2` and returns `Ready`.
- Act: one `GET`.
- Expect: success after one retry.
- Must fail when: the client refreshes only when it can read the code `UNAUTHENTICATED`.

### C30: Other error statuses don't trigger a refresh
- Source: specs/session-tokens > Tokens are refreshed only after a 401 or at app start
- Level: integration
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: equivalence classes, parameterized
- Arrange: the engine answers 400, 403, 404, 409, 429 or 500 with a problem.
- Act: one `GET` each.
- Expect: the usual category for the status. `refresh` and `onRetryRejected` were never called, and each request was sent once.
- Must fail when: the status check is missing or covers every 4xx.

### C31: Only a 401 on the retry reports a rejected retry
- Source: design.md §5 (hook table); decisions.md D3; shared `api-auth-tokens` > Clients end the session on a rejected refresh > Retry fails again
- Level: integration
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: decision table, parameterized
- Arrange: the fake has session 7. The first answer is 401, `refresh` returns `Ready` with `AT2`. The retry is answered with (a) 401 `UNAUTHENTICATED`, (b) 500 `INTERNAL_ERROR`.
- Act: one `GET`.
- Expect: two requests in both cases. (a) `onRetryRejected(7, "AT2")` was called once and the result is `UNAUTHORIZED` with the code `UNAUTHENTICATED`. (b) `onRetryRejected` wasn't called and the result is `SERVER_ERROR`.
- Must fail when: any failed retry ends the session, the session id is lost on the retried request (called with null), or the token of the first try is passed (`AT1`).

### C32: Login and register send the fields exactly as typed
- Source: design.md §6; shared `domain-user` > Email is stored lowercased and identifies one user ("send the email as entered"); shared `api-auth-tokens` > Client chooses the refresh token transport
- Level: integration (`:feature:auth:data` commonTest, `MockEngine`, fake `SessionStarter`)
- Unit under test: `KtorAuthRepository.login`, `register`
- Technique: break vector: whitespace, case and unicode, parameterized over both calls
- Arrange: email `  Ann@Example.com `, password ` Sécret "Pass" 1😀 `. Success answers (200, 201).
- Act: `login(email, password)`, `register(email, password)`.
- Expect: `POST /auth/login` and `POST /auth/register`. Each JSON body has exactly `email` and `password` with the same strings and `refreshTokenTransport` `BODY`.
- Must fail when: the repository trims or lowercases, or leaves out the transport.

### C33: A success starts the session with the returned values
- Source: design.md §6 ("with the tokens and `user.email` from the response")
- Level: integration
- Unit under test: `KtorAuthRepository.login`, `register`
- Technique: equivalence class, parameterized over both calls
- Arrange: the answer has `AT1`, `RT1` and `ann@example.com`; the typed email is `ANN@example.com`.
- Act: `login`, `register`.
- Expect: `Result.Success(Unit)` and one `start(NewSession("AT1", "RT1", "ann@example.com"))` per call.
- Must fail when: the two tokens are swapped, or the typed email is passed on.

### C34: Top-level failures map to the auth errors in the stated order
- Source: design.md §6 (failure table)
- Level: unit (`:feature:auth:data`)
- Unit under test: `NetworkError.toAuthError`
- Technique: decision table, parameterized
- Arrange / Expect:

  | `NetworkError` | `AuthError` |
  |---|---|
  | `TOO_MANY_REQUESTS`, `RATE_LIMITED`, 12 s | `RateLimited(12)` |
  | `TOO_MANY_REQUESTS`, no problem, 24 h | `RateLimited(86400)` |
  | `TOO_MANY_REQUESTS`, `RATE_LIMITED`, no delay | `RateLimited(null)` |
  | `TOO_MANY_REQUESTS`, code `INVALID_CREDENTIALS`, 5 s | `RateLimited(5)` (the category is checked first) |
  | `UNAUTHORIZED`, `INVALID_CREDENTIALS` | `InvalidCredentials` |
  | `UNAUTHORIZED`, no problem | `Unavailable` |
  | `UNAUTHORIZED`, `UNAUTHENTICATED` | `Unavailable` |
  | `CONFLICT`, `CONFLICT`, `email`/`ALREADY_USED` | `EmailAlreadyUsed` |
  | `CONFLICT`, `CONFLICT`, `name`/`TOO_LONG` then `email`/`ALREADY_USED` | `EmailAlreadyUsed` |
  | `CONFLICT`, `CONFLICT`, `name`/`ALREADY_USED` | `Unavailable` |
  | `CONFLICT`, `CONFLICT`, `email`/`TOO_LONG` | `Unavailable` |
  | `CONFLICT`, `CONFLICT`, no field errors | `Unavailable` |
  | `CONFLICT`, `UNKNOWN`, `email`/`ALREADY_USED` | `Unavailable` |
  | `BAD_REQUEST`, `MALFORMED_REQUEST` | `Unavailable` |
  | `NO_INTERNET`, `REQUEST_TIMEOUT`, `SERVER_ERROR`, `SERIALIZATION`, no problem | `Unavailable` |

- Act: `toAuthError()`.
- Must fail when: every 401 counts as wrong credentials, every 409 as a used email, or the delay is passed on in milliseconds.

### C35: Validation errors keep field, code and order
- Source: design.md §6 (`VALIDATION_FAILED` row)
- Level: unit
- Unit under test: `NetworkError.toAuthError`
- Technique: decision table, parameterized
- Arrange: `BAD_REQUEST` with `VALIDATION_FAILED` and the field errors below.
- Act: `toAuthError()`.
- Expect: `InvalidFields` with these entries, in the order sent:
  - codes on `email`: `REQUIRED` → `Required`, `TOO_SHORT` → `TooShort`, `TOO_LONG` → `TooLong`, `INVALID_CHARACTER` → `InvalidCharacter`, `INVALID_FORMAT` → `InvalidFormat`, `PASSWORD_TOO_WEAK` → `PasswordTooWeak`, `UNKNOWN` → `Other`. `INVALID_VALUE`, `ALREADY_USED` and `OUT_OF_RANGE` → `Other`, unless the feature's `FieldErrorCode` has a constant of the same name; then that one.
  - fields: `email` → `Email`, `password` → `Password`, `refreshTokenTransport` → `Other`, `user.email` → `Other`.
  - two errors, `password`/`TOO_SHORT` then `email`/`TOO_LONG` → both, in that order.
  - no field errors → `InvalidFields(emptyList())`.
- Must fail when: unknown fields or codes are dropped, so the screen shows no error at all, or only the first error is mapped.

### C36: A success without a refresh token is a failure
- Source: design.md §6 ("A success without a `refreshToken` … `Unavailable`")
- Level: integration
- Unit under test: `KtorAuthRepository.login`, `register`
- Technique: break vector: missing field, parameterized over both calls
- Arrange: a success answer with every field except `refreshToken`.
- Act: `login`, `register`.
- Expect: `Result.Error(AuthError.Unavailable)`. `start` wasn't called.
- Must fail when: a missing token is replaced with an empty string and the session starts with it.

### C37: A session that couldn't start is a failure
- Source: design.md §6 ("a failed `start` also give `Unavailable`")
- Level: integration
- Unit under test: `KtorAuthRepository.register`
- Technique: break vector: collaborator failure
- Arrange: a success answer. The fake `SessionStarter` returns `Result.Error(SessionStorageError)`.
- Act: `register`.
- Expect: `Result.Error(AuthError.Unavailable)`. The fake got one `start` call, and the repository sent only the register request.
- Must fail when: the result of `start` is ignored, or the repository sends its own logout next to the one `start` sends.

### C38: Debug and release builds bind the real session
- Source: design.md §7; decisions.md D14
- Level: unit (`:composeApp` commonTest, in `AppModulesTest`)
- Unit under test: `appModules(isDebug)`, with the fake `SessionStorage`
- Technique: equivalence classes, parameterized over `isDebug` true and false
- Arrange: `appModules(isDebug)` plus the fake `SessionStorage`, with no override for the session or the auth repository.
- Act: resolve `SessionManager`, `SessionStarter`, `AccessTokens` and `AuthRepository`.
- Expect: the first three are the same instance. `AuthRepository` is a `KtorAuthRepository`.
- Must fail when: each interface gets its own session manager, so a login never reaches the HTTP client, or release builds have no binding.

### C39: Auth requests stay out of the signed-in client
- Source: specs/session-tokens > Tokens are refreshed only after a 401 or at app start ("SHALL carry no access token and SHALL NOT cause a refresh"); design.md §3
- Level: integration (`:composeApp` commonTest, through `appModules`)
- Unit under test: `authDataModule` and `PublicHttpClient` from `coreDataModule`
- Technique: state transition: while signed in
- Arrange: fake `SessionStorage`, `MockEngine`. Signed in through the Koin `SessionStarter`. `/auth/login` answers 401 `INVALID_CREDENTIALS`.
- Act: `get<AuthRepository>().login("bob@example.com", "x")`.
- Expect: `Result.Error(AuthError.InvalidCredentials)`. The engine got exactly one request, without `Authorization`. The state is still `SignedIn("ann@example.com")`.
- Must fail when: `authDataModule` injects the unqualified `HttpClient`. A04 can't see that, because nobody is signed in there.

### C40: The public client has the same configuration as the signed-in one
- Source: design.md §3 ("Both share the engine and the configuration"); main spec api-client > HTTP traffic is logged only in debug builds, and Requests time out the same on both platforms
- Level: integration (`:core:data` commonTest, Koin)
- Unit under test: `coreDataModule(logHttp)`, `HttpClient` under `PublicHttpClient`
- Technique: equivalence classes, parameterized over `logHttp` true and false
- Arrange: the fake `SessionStorage` and a `MockEngine` that records the timeout capability (see `HttpTimeoutTest`).
- Act: resolve the public client and send one request.
- Expect: the request reaches the provided engine with the 15 s, 30 s and 30 s limits. The `Logging` plugin is installed only when `logHttp` is true.
- Must fail when: the second client is created without `logHttp`, or logs passwords and tokens in release builds because the flag is fixed.

### C41: A restore whose caller is cancelled still finishes
- Source: decisions.md D15; design.md §4 (`restore` runs in `scope`, "A cancelled caller only stops waiting")
- Level: integration
- Unit under test: `DefaultSessionManager.restore`
- Technique: break vector: cancellation
- Arrange: storage `Found(RT1, …)` whose `read` waits on a gate. The refresh answers `AT2`, `RT2`.
- Act: launch `restore()` in a job, let it reach the read, cancel and join the job, open the gate, let background work finish. Nobody calls `restore()` again.
- Expect: the job ends while the gate is still closed. Afterwards the state is `SignedIn("ann@example.com")`, the storage was read once and one refresh was sent.
- Must fail when: only the refresh runs in the app scope and the storage read runs in the caller, so a cancel before the refresh leaves the state at `Restoring`. (A26 cancels during the refresh.)

### C42: A second `restore` call waits for the running one
- Source: design.md §4 ("a call while it runs waits for the same restore"); decisions.md D15
- Level: integration
- Unit under test: `DefaultSessionManager.restore`
- Technique: state transition: while loading
- Arrange: storage `Found(RT1, …)`. `/auth/refresh` waits on a gate, then answers `AT2`, `RT2`.
- Act: launch `restore()`, wait until the refresh request has arrived, launch a second `restore()`, let pending work run, check, open the gate.
- Expect: neither call has returned before the gate opens, and both return afterwards. The storage was read once and one refresh was sent.
- Must fail when: the second call returns at once while the state is still `Restoring`. A26 only looks at the state, so it wouldn't notice.

### C43: An old 401 gets the failure of the refresh it joined
- Source: design.md §4 (`refresh`, step 2: "await it, whatever `rejectedToken` is"); decisions.md D16; specs/session-tokens > Waiting requests share one refresh and its result
- Level: integration
- Unit under test: `DefaultSessionManager.refresh`
- Technique: state transition: while loading; break vector: collaborator failure
- Arrange: signed in, then refreshed once to `AT2`, `RT2`. The second `/auth/refresh` waits on a gate and then answers 500 `INTERNAL_ERROR`.
- Act: launch `refresh(id, "AT2")`, wait until the second refresh request has arrived, launch `refresh(id, "AT1")`, let pending work run, check, open the gate.
- Expect: the second call has no outcome before the gate opens. Then both return `Failed(SERVER_ERROR)`. Two refresh requests were sent in total, and the state stays `SignedIn` with `RT2` stored.
- Must fail when: the tokens are compared after the wait, so the old request gets `Ready` with the rejected `AT2` although the refresh failed.

### C44: A cancelled caller doesn't stop the end of a session
- Source: specs/session-tokens > An ended session leaves nothing behind > App left during the logout, Screen left while the session ends; design.md §4 (`logout`, `onRetryRejected`)
- Level: integration
- Unit under test: `DefaultSessionManager.logout`, `onRetryRejected`
- Technique: break vector: cancellation, parameterized over both calls
- Arrange: signed in. The storage's `clear` waits on a gate, and the wait is cancellable.
- Act: launch (a) `logout()` or (b) `onRetryRejected(sessionId, "AT1")`, with `AT1` as the current token, in a job, let it reach the clear, cancel the job, open the gate, let background work finish.
- Expect: the storage is `None` and `sessionId` is null. The state is (a) `SignedOut(LoggedOut)` with one logout request sent, (b) `SignedOut(Expired)` with none.
- Must fail when: the clear runs in the caller's context and is cancelled with it, so the session stays stored or the state stays `SignedIn` without an active session.

### C45: A failed logout request is never sent again
- Source: specs/session-tokens > The server is told about a logout once > Logout request fails; decisions.md D12
- Level: integration
- Unit under test: `DefaultSessionManager.logout`, `restore`
- Technique: break vector: collaborator failure, parameterized
- Arrange: signed in. `/auth/logout` (a) answers 500 `INTERNAL_ERROR`, (b) throws the no-connection exception.
- Act: `logout()`, advance virtual time by 10 minutes, then call `restore()` on a new `DefaultSessionManager` with the same storage and engine and advance 10 minutes again.
- Expect: one `/auth/logout` request in total. The first manager's state is `SignedOut(LoggedOut)`, the second's `SignedOut(NoSession)`.
- Must fail when: the call is retried with a backoff, or the token is kept to be sent at the next start.

### C46: A request whose limit passes during the refresh fails with a timeout
- Source: design.md §5 ("When it passes during the wait, the request fails with `REQUEST_TIMEOUT`, at the latest when the wait ends, and isn't retried"); main spec api-client > Requests time out the same on both platforms
- Level: integration, on virtual time
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: boundary, parameterized over how the refresh ends
- Arrange: the engine answers 401 `UNAUTHENTICATED`. The fake's `refresh` takes 31 s and then (a) sets `AT2` and returns `Ready`, (b) returns `Failed(NO_INTERNET)`, (c) returns `SessionEnded`.
- Act: one `GET` per case.
- Expect: `Result.Error(NetworkError(REQUEST_TIMEOUT))` in every case. The engine saw exactly one request per case.
- Must fail when: the retry runs in the cancelled request and a `CancellationException` escapes, the request is retried after its limit, or the limit is checked only for `Ready`, so the caller gets `NO_INTERNET` in (b) or the original 401 in (c).

### C47: Requests waiting in the real client share one failed refresh
- Source: specs/session-tokens > Waiting requests share one refresh and its result > Shared failure; design.md §5 and Risks
- Level: integration, on virtual time
- Unit under test: `HttpClientFactory.create(engine, accessTokens = DefaultSessionManager(…))`
- Technique: ordering
- Arrange: signed in, with the scope and the engines of both clients on the test scheduler. `/users/me` answers 401 `UNAUTHENTICATED`. `/auth/refresh` waits on a gate, then throws the no-connection exception.
- Act: launch three `GET /users/me`, call `runCurrent()`, check that one refresh request has arrived, open the gate, let everything finish.
- Expect: one `/auth/refresh` in total. All three results are `NetworkError(NO_INTERNET)`. The state is `SignedIn` and `RT1` is still stored.
- Must fail when: the shared refresh is called from Ktor's `refreshTokens`, so each waiting request starts its own after the failure. (A21 checks the same through Koin, but depends on a real-time wait.)

### C48: With no refresh running, only the current token ends the session
- Source: design.md §4 (`onRetryRejected`); decisions.md D17, D3; specs/session-tokens > A late second 401 keeps a renewed session
- Level: integration
- Unit under test: `DefaultSessionManager.onRetryRejected`
- Technique: decision table, parameterized over the result of the newer refresh
- Arrange: signed in, then refreshed to `AT2`, `RT2`. The second `/auth/refresh` answers (a) 200 with `AT3`, `RT3`, (b) 503.
- Act: `refresh(id, "AT2")` to its end, then `onRetryRejected(id, "AT2")`, then let background work finish.
- Expect: (a) the state is `SignedIn("ann@example.com")`, `sessionId` is unchanged, `accessToken` is `AT3` and the storage holds `RT3`. (b) the state is `SignedOut(Expired)`, `sessionId` and `accessToken` are null and the storage is `None`. No logout request in either case.
- Must fail when: the rejected token isn't compared with the current one (a), or a refresh that has finished with a failure still counts as running or as a replacement, so the session never ends (b).

### C49: A rejected retry during a refresh leaves the session to that refresh
- Source: design.md §4 (`onRetryRejected`: "no running refresh", "Otherwise nothing changes"; table of refresh answers); decisions.md D17
- Level: integration
- Unit under test: `DefaultSessionManager.onRetryRejected`, `refresh`
- Technique: state transition: while loading, parameterized over the late answer
- Arrange: signed in, then refreshed to `AT2`, `RT2`. The second `/auth/refresh` waits on a gate, then answers (a) 200 with `AT3`, `RT3`, (b) 503.
- Act: launch `refresh(id, "AT2")`, wait until the second refresh request has arrived, call `onRetryRejected(id, "AT2")`, check, open the gate, let everything finish.
- Expect: `onRetryRejected` returns before the gate opens, with the state still `SignedIn("ann@example.com")`, `accessToken` `AT2` and `RT2` stored. Afterwards the refresh returns (a) `Ready`, with `AT3` current and `RT3` stored, (b) `Failed(SERVICE_UNAVAILABLE)`, with `AT2` current and `RT2` stored. The state is `SignedIn` in both cases. Two refresh requests and no logout request were sent in total.
- Must fail when: the rejected retry is only postponed and ends the session once the refresh has failed (b), or it cancels the running refresh, so `RT3` is lost (a).

### C50: A rejected retry is reported with the session and the token it was sent with
- Source: design.md §5 (hook table; "`rejectedToken` is read from the failed request's own `Authorization` header, for the retry too"); decisions.md D17
- Level: integration
- Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
- Technique: break vector: ordering
- Arrange: the fake has session 7 and `AT1`. The first answer is 401, and `refresh` sets `AT2` and returns `Ready`. While the engine handles the retry, it changes the fake to session 8 and `AT3`, then answers 401 `UNAUTHENTICATED`.
- Act: one `GET`.
- Expect: `onRetryRejected` was called once, with `(7, "AT2")`. The result is `UNAUTHORIZED`, and the engine saw two requests.
- Must fail when: the hook reads the session id or the token at the time of the second 401, or uses Ktor's `oldTokens`. The replaced token then looks like the current one, and the renewed session ends. (C31 can't see that, because nothing changes during its retry.)
