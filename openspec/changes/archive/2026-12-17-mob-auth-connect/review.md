# Artifact review: mob-auth-connect

**Verdict:** Ready
**Reviewed:** 2026-12-16, schema `careful-planning-tdd`, repo kind `code`

No blocker was found and every reviewer completed. All 15 findings were applied. The new wording itself has not been reviewed.

| Reviewer | Blocker | Major | Minor |
|---|---|---|---|
| Testability | 0 | 1 | 5 |
| Security | 0 | 2 | 1 |
| Hidden assumptions | 0 | 2 | 1 |
| Design contract | 0 | 1 | 5 |

The table counts findings per reviewer before merging, with D2 at its lowered severity. After merging duplicates there are 15 findings: 3 major and 12 minor.

The session that merged the findings is the one that wrote the artifacts. The user chose to continue in it. The reviewers had no access to its history.

Several fixes propose new tests with the same IDs (C44: S1, D1, A1, T5; C45: A3, T6). They need consecutive IDs when applied, and tasks 4.2, 5.2 and 5.3 have to name the final ones.

## Findings

### S1 / D1 / A1: Logout and a rejected retry can be cancelled halfway, leaving the session stored
**Status:** applied with edits

**Applied:** One test (C44) covers all three reports. Both spec scenarios were added.

**Orchestrator note:** Found independently by three reviewers. The fixes are compatible. Combined: `logout` and `onRetryRejected` run in `NonCancellable` including the wait for the lock, one new component test covers both calls, and the spec gets the scenarios "App left during the logout" (S1) and "Screen left while the session ends" (A1).

**As reported in S1**

- Severity: major - a logged-out session can come back at the next start. The window is short, but nothing in the plan closes it.
- Location: design.md > Decisions > 4. `DefaultSessionManager` owns the session (`logout`, `onRetryRejected`)
- Current text: "**`logout`**: drops the active session, clears the storage, sets `SignedOut(LoggedOut)`, then sends the logout call in `scope`. Without an active session it does nothing."
- Problem: only `start` is specified as `NonCancellable`. `logout` runs in `viewModelScope`, and `onRetryRejected` runs in the request's coroutine. Waiting for the `Mutex` and the storage clear are both cancellation points, and design §2 makes `clear` rethrow cancellation.
- Failure scenario: an Android user taps Log out and presses back at once. The activity finishes and `viewModelScope` is cancelled while `logout` waits for the lock (a refreshed token is being saved) or for the clear. The session file stays and no logout request is sent. The next person to open the app is signed in as that user. With `onRetryRejected`, leaving the screen at that moment drops the active session while the state stays `SignedIn`. Every request then fails, and Log out does nothing because there is no active session.
- Proposed fix:
  - design.md §4, replace the `logout` bullet: "**`logout`**: drops the active session, clears the storage, sets `SignedOut(LoggedOut)`, then sends the logout call in `scope`. Without an active session it does nothing. All of it, including the wait for the lock, runs in `NonCancellable`: the caller is a ViewModel scope, and a cancelled logout must not leave a stored session."
  - design.md §4, append to the `onRetryRejected` bullet: "It also runs in `NonCancellable`, because Ktor calls it in the request's coroutine, which ends with the screen."
  - specs/session-tokens/spec.md, add under "An ended session leaves nothing behind":
    "#### Scenario: App left during the logout
    - **WHEN** the user logs out and leaves the app before the stored session is deleted
    - **THEN** the stored session is still deleted, one logout request is sent, and the next start shows the login screen without a banner"
  - tests.md, add:
    "### C44: A cancelled caller doesn't stop a session from ending
    - Source: specs/session-tokens > An ended session leaves nothing behind > App left during the logout; design.md §4
    - Level: integration
    - Unit under test: `DefaultSessionManager.logout`, `onRetryRejected`
    - Technique: break vector: cancellation, parameterized over both calls
    - Arrange: signed in. The fake's `clear` waits on a gate, and the wait is cancellable.
    - Act: launch the call in a job, let it reach the clear, cancel the job, open the gate, let background work finish.
    - Expect: the storage is `None` and `sessionId` is null. The state is `SignedOut(LoggedOut)` with one logout request, or `SignedOut(Expired)` with none.
    - Must fail when: the clear runs in the caller's context and is cancelled with it."
  - tests.md: in the "Fake `SessionStorage`" note, replace "optional gates that suspend `read` and `save`" with "optional gates that suspend `read`, `save` and `clear`". Add C44 to the coverage table.
  - tasks.md 4.2: replace "C41-C43" with "C41-C44".
- Upstream: no

**As reported in D1: A cancelled logout or rejected retry can leave the app signed in with no session**

- Severity: major - the app gets stuck with no way out until the process is killed, and the refresh token can stay on the device. The timing window is short.
- Location: design.md > 4. `DefaultSessionManager` owns the session (`logout`, `onRetryRejected`)
- Current text: "**`logout`**: drops the active session, clears the storage, sets `SignedOut(LoggedOut)`, then sends the logout call in `scope`. Without an active session it does nothing."
- Problem:
  - The design protects `start` (`NonCancellable`), `refresh` and `restore` (both in `scope`) from a cancelled caller. It says nothing for `logout` and `onRetryRejected`.
  - The existing `AppViewModel.onLogout()` calls `logout()` in `viewModelScope`. `onRetryRejected` runs in the coroutine of the request, so it ends with the screen.
  - Both suspend on the `Mutex` and on `SessionStorage.clear()`, which rethrows `CancellationException` (design §2). KSafe's `clearAll()` suspends until the wipe is committed.
  - This also breaks the `SessionManager.logout()` KDoc: "Never fails."
- Failure scenario:
  1. On Android 8 to 11 the user taps Log out and presses back at once. The activity finishes and `viewModelScope` is cancelled while `clear()` is suspended.
  2. The active session is already dropped in memory, but the state is still `SignedIn`.
  3. The user reopens the app in the same process and sees the board list. Every request gets `SessionEnded`, and Log out does nothing because there is no active session.
  4. If the cancel came before KSafe queued the wipe, the next cold start signs the logged-out user back in.

  The same happens when the user leaves a screen while its second 401 is ending the session.
- Proposed fix:
  - In design.md §4, replace the `logout` bullet with: "**`logout`**: drops the active session, clears the storage, sets `SignedOut(LoggedOut)`, then sends the logout call in `scope`. Without an active session it does nothing. Everything up to the state change, including the wait for the lock, runs in `NonCancellable`, because `AppViewModel` calls it in `viewModelScope`, which ends when the user leaves the app."
  - Replace the `onRetryRejected` bullet with: "**`onRetryRejected`**: same id as the active session → clear, `SignedOut(Expired)`. It also runs in `NonCancellable`, because it is called in the coroutine of the request. No logout call: D7 asks for one only after a failed save."
  - Add to tests.md: "### C44: Ending a session finishes when its caller is cancelled
    - Source: design.md §4 (`logout`, `onRetryRejected`)
    - Level: integration
    - Unit under test: `DefaultSessionManager.logout`, `onRetryRejected`
    - Technique: break vector: cancellation, parameterized over both calls
    - Arrange: signed in, `clear` waits on a gate.
    - Act: launch the call in a job, let it reach the clear, cancel the job, open the gate, let background work finish.
    - Expect: the storage is `None` and `sessionId` is null. The state is `SignedOut(LoggedOut)` for `logout` and `SignedOut(Expired)` for `onRetryRejected`. One logout request was sent for `logout`, none for `onRetryRejected`.
    - Must fail when: the cancelled caller leaves the state at `SignedIn` without an active session."
  - In tests.md, extend the fake `SessionStorage` note to "optional gates that suspend `read`, `save` and `clear`".
  - In tasks.md 4.2, change "C41-C43" to "C41-C44".
- Upstream: no

**As reported in A1: Ending a session is assumed never to be cancelled halfway**

- Severity: major - if it happens, the app stays stuck on the signed-in screens with no working session. The time window is short.
- Location: design.md > §4 `DefaultSessionManager` (`logout`, `onRetryRejected`). Tests affected: tests.md C19 and C23.
- Assumption: the coroutine that calls `logout()` or `onRetryRejected()` lives until the storage is cleared and the state is set.
- Current text: "**`logout`**: drops the active session, clears the storage, sets `SignedOut(LoggedOut)`, then sends the logout call in `scope`." and "**`onRetryRejected`**: same id as the active session → clear, `SignedOut(Expired)`."
- Problem:
  - The design protects `start` (`NonCancellable`), the refresh and `restore` (both in `scope`) from a cancelled caller. It says nothing for these two.
  - Both run in short-lived scopes. `AppViewModel.onLogout` uses `viewModelScope`. `onRetryRejected` runs inside the feature request, which is cancelled when the user leaves the screen.
  - Both steps suspend on the `Mutex` and on storage. §2 says `clear` always rethrows `CancellationException`, so a cancellation lands between "drop the session" and "set the state".
- Failure scenario: a request's retry gets a second 401, and the user leaves that screen while the storage is being cleared.
  - The active session is already dropped, but the state stays `SignedIn` and the refresh token may still be stored.
  - Every later request then gets `SessionEnded` and fails with 401.
  - "Log out" does nothing, because "Without an active session it does nothing".
  - The user is stuck until the app process restarts.
  - The same happens when the ViewModel is cleared right after tapping Log out. In that case the server logout call may also never be sent.
- Proposed fix:
  - In design.md §4, add after the `onRetryRejected` bullet:
    > - **Ending a session can't be cancelled halfway.** In `logout`, `onRetryRejected` and the refresh, everything from dropping the active session to setting the signed-out state, including starting the logout call in `scope`, runs in `NonCancellable`. A caller that is cancelled, such as a request whose screen closed, doesn't stop it.
  - In specs/session-tokens/spec.md, under "An ended session leaves nothing behind", add:
    > Once the app has started to end a session, it SHALL finish clearing it and show the login screen, even when the screen or request that caused it is gone.
    >
    > #### Scenario: Screen left while the session ends
    > - **WHEN** a retried request gets a second 401 and the user leaves its screen before the stored session is cleared
    > - **THEN** the stored session is removed and the login screen shows with the session expired banner
  - In tests.md, add:
    > ### C44: A cancelled caller doesn't stop the end of a session
    > - Source: design.md §4 ("Ending a session can't be cancelled halfway"); specs/session-tokens > An ended session leaves nothing behind > Screen left while the session ends
    > - Level: integration
    > - Unit under test: `DefaultSessionManager.logout`, `onRetryRejected`
    > - Technique: break vector: cancellation, parameterized
    > - Arrange: signed in, and the storage's `clear` waits on a gate.
    > - Act: launch (a) `logout()` or (b) `onRetryRejected(sessionId)` in a job, let it reach the clear, cancel the job, open the gate, let background work finish.
    > - Expect: the storage is `None`, `sessionId` is null, and the state is (a) `SignedOut(LoggedOut)` with one logout request sent, (b) `SignedOut(Expired)` with none.
    > - Must fail when: the cancellation stops the clear, so the state stays `SignedIn` without an active session.
  - Also in tests.md: add a gate for `clear` to the fake `SessionStorage` note, and a Coverage row for the new scenario.
  - In tasks.md 4.2, change "C41-C43" to "C41-C44".
- Upstream: no

### S2 / A2: A failed delete on logout is swallowed, so the session comes back at the next start
**Status:** applied with edits

**Applied:** The KSafe source was checked. Deleting the file while the store is open has one side effect on Android: a login in the same process may be unreadable at the next start, because the wrapped data key is in the same file. Recorded in design.md > Risks as accepted. `deleteFile` deletes every file in the session folder, so KSafe's copies of a damaged store go too. A spec scenario was added.

**Orchestrator note:** Found independently by two reviewers, with the same recommended fix. A2 also names the alternative of accepting the risk. Not checked: whether the file can be deleted safely while KSafe has its store open.

**As reported in S2**

- Severity: major - it breaks the promise that logout removes the tokens, and neither the user nor a test would notice. It needs a storage failure.
- Location: design.md > Decisions > 2. Session storage in `:core:data`
- Current text: "`clear` swallows exceptions. `CancellationException` is always rethrown."
- Problem: `SessionStorage.clear()` returns nothing and hides failures, so the session manager reports a clean logout while the encrypted session is still on disk. C05(c) asserts only that it "returns normally", and the fake `SessionStorage` never fails a clear. Shared `api-auth-tokens` "Logout ends only the current session" requires discarding the tokens whatever the response.
- Failure scenario: the phone is full, so writing the emptied store fails. The user logs out offline and sees the login screen. The server was never told either. At the next start the stored session is `Found`, restores, and opens the board list as the user who logged out. The same happens after a login whose marker write failed: the app said the login failed, and the next start signs the user in.
- Proposed fix: fall back to deleting the file, which needs no free space.
  - design.md §2, add to `SecureStore`: "`/** Deletes the store's file. Used when [clear] fails, for example on a full disk. */ suspend fun deleteFile()`"
  - design.md §2, replace the quoted bullet: "`clear` calls `SecureStore.clear()`. If that throws, it calls `SecureStore.deleteFile()`, so a full disk can't keep a session the user logged out of. Only a failure of both is swallowed. `CancellationException` is always rethrown."
  - specs/session-tokens/spec.md, add to the "An ended session leaves nothing behind" requirement text: "When the stored session can't be cleared, the app SHALL delete the store's file instead."
  - tests.md C05, replace "(c) a store whose `clear` throws" with "(c) a saved session in a store whose `clear` throws; (d) a store whose `clear` and `deleteFile` both throw". Replace "(c) returns normally." with "(c) calls `deleteFile` once, and a new `MarkedSessionStorage` on the same store reads `None`. (d) returns normally." In Act, replace "`read()` in (a) and (b)" with "`read()` in (a), (b) and (c)".
  - tasks.md 3.4, add: "Implement `deleteFile` on both platforms with the path given to KSafe."
  - Alternative: let `clear` return an error and show the user that the logout failed. That needs a design, so I don't recommend it. Confirm against the KSafe source that deleting the file under an open store is safe, and that a later login writes it again.
- Upstream: no

**As reported in A2: Clearing the stored session is assumed to always work**

- Severity: major - after a failed clear, a user who logged out can be signed in again at the next start. It needs a storage failure, so it is rare.
- Location: design.md > §1 `SessionStorage`, §2 (`clear`); specs/session-tokens > "An ended session leaves nothing behind"; tests.md C05 (c).
- Assumption: `SecureStore.clear()` never fails in practice, so swallowing its exception has no effect.
- Current text: "`clear` swallows exceptions. `CancellationException` is always rethrown."
- Problem:
  - KSafe's `clearAll` KDoc says "The data wipe throws on failure". DataStore has to write a new file to clear, so a full disk can make the clear fail.
  - The design drops that failure silently, and C05 (c) only checks that `clear()` returns normally. No artifact says what the app does with the token that is still stored.
  - A failed save is a decided case (D7). A failed clear is not, although the same full disk can cause both.
- Failure scenario: the device is out of storage and offline, and the user logs out.
  - The login screen shows, but the session file is unchanged and the logout request fails. D12 says it isn't sent again.
  - At the next start the app reads `Found`. With a connection, the refresh succeeds and the user is signed in again. Offline, the board list opens with the old email.
  - This contradicts "An ended session leaves nothing behind" and `session-lifecycle` "Logout offline" ("the app no longer has the session").
  - After an unreadable session, a failed clear also shows the expired banner on every start, which contradicts "Next start".
- Proposed fix (recommended): delete the file when the wipe fails, because deleting needs no free space.
  - In design.md §2, replace "`clear` swallows exceptions. `CancellationException` is always rethrown." with:
    > `clear` must remove the session even when the store can't be written, for example on a full disk. When `SecureStore.clear()` throws, `MarkedSessionStorage` calls `SecureStore.deleteFile()`, which deletes the store file itself. If that fails too, the failure is ignored and the session may still be there at the next start; this is accepted. `CancellationException` is always rethrown.
  - In design.md §2, add to the `SecureStore` interface:
    > `/** Deletes the store file. Used only when [clear] failed. */`
    > `suspend fun deleteFile()`
  - In design.md §2, add to the `KSafeSecureStore` bullet:
    > It also gets the path of the store file from the platform module, for `deleteFile`. `restore` reads the store only once per process, so a value KSafe still holds in memory isn't read again.
  - In tests.md C05, replace case (c) with:
    > (c) a saved session in a store whose `clear` throws; (d) a store whose `clear` and `deleteFile` both throw.

    and replace its last Expect sentence with:
    > (c) calls `deleteFile` once and then reads `None`. (d) returns normally.
  - Alternative for the user to choose: accept the risk without a fallback. Then add to design.md > Risks:
    > [A failed clear, for example on a full disk, leaves the session stored] → The next start restores it. If the logout request reached the server, the refresh is rejected and the expired banner shows. If it didn't, the user is signed in again.

    That alternative also needs an exception in the `session-tokens` requirement.
- Upstream: no

### T1: The damaged-store promise has no scenario, and C03 asserts the opposite
**Status:** applied

- Severity: major - C03 as written locks in an expired banner where the spec and D8 require plain login.
- Location: specs/session-lifecycle/spec.md > "Unreadable stored session at start"; design.md > §2 (`read`); tests.md > C03 and the Coverage table
- Current text:
  - spec: "When the whole store is damaged, so that the app can't tell whether a session was stored, the login screen SHALL open without a banner."
  - design: "Otherwise, the marker, a value that doesn't decode, or any thrown exception gives `Unreadable`."
  - C03: "| null | `readFlag` throws | `Unreadable` |" and "| `readEncrypted` throws | false | `Unreadable` |"
- Problem:
  - The sentence has no scenario.
  - The Coverage table claims C03 and A16 cover it. They only show that `null` plus no marker gives `None`. That assumes a damaged file reads as empty, which no artifact establishes.
  - If the store throws on a damaged file, the app can't tell whether a session existed. The design and C03 then say `Unreadable`, so the banner shows. The case where both reads throw isn't in the table.
- Failure scenario: the store file is corrupt and every read throws. The app opens login with the expired banner, against the spec and D8. All planned tests pass, and correct code would fail C03.
- Proposed fix:
  1. specs/session-lifecycle/spec.md, add under the requirement:
     ```
     #### Scenario: Whole store damaged
     - **WHEN** the app starts and neither the stored session nor the record that one exists can be read
     - **THEN** the login screen shows without a banner, and no refresh request is sent
     ```
  2. design.md §2, replace the `read` bullet:
     ```
     - `read`: a session that decodes is `Found`, with or without the marker. A value that is there but doesn't decode is `Unreadable`. When the value is missing or reading it throws, the marker decides: true gives `Unreadable`; false, or a marker that can't be read, gives `None`.
     ```
  3. tests.md C03, replace the two rows quoted above and add a third:
     ```
     | null | `readFlag` throws | `None` |
     | `readEncrypted` throws | false | `None` |
     | `readEncrypted` throws | `readFlag` throws | `None` |
     ```
  - A temporary Keystore failure still gives `Unreadable`, because the marker is readable and true.
  - Alternative: keep "any exception gives `Unreadable`" and drop the damaged-store sentence. That would also change D8.
- Upstream: no
- Test sketch:
  - Level: unit (`MarkedSessionStorage` with the fake `SecureStore`)
  - Arrange and act: make `readEncrypted` and `readFlag` both throw, then call `read()`.
  - Passes when: the result is `None`.
  - Fails when: a catch-all maps any exception to `Unreadable`; the test sees `Unreadable`.

### T2: "Encrypted" has no scenario that could show an unencrypted store
**Status:** applied

**Orchestrator note:** Overlaps with S3: both extend task 8.3, and both can apply.

- Severity: minor - task 8.3 checks most of it by hand, but the spec doesn't state the observable result and the access token isn't checked.
- Location: specs/session-tokens/spec.md > "The stored session is encrypted"; tasks.md > 8.3
- Current text: "**THEN** the refresh token and the email the backend returned are stored, and the access token is not"
- Problem: both scenarios describe what is stored and when. A plain-text store meets both. Task 8.3 looks for the refresh token and the email only.
- Failure scenario: the session is written with KSafe's plain mode, which the marker already uses. Every automated test passes because it uses fakes, and no scenario of the spec is violated.
- Proposed fix:
  1. specs/session-tokens/spec.md, add under the requirement:
     ```
     #### Scenario: Reading the store file
     - **WHEN** a signed-in user's session has been refreshed at least once and the app's store file is read directly
     - **THEN** it contains none of the access token, the refresh token and the email in plain text
     ```
  2. tasks.md 8.3, replace "contains neither the refresh token nor the email in plain text" with:
     ```
     contains none of the access token, the refresh token and the email in plain text, checked after a login and one restart (take the values from the debug HTTP log)
     ```
- Upstream: no
- Test sketch:
  - Level: manual check in group 8. D13 rules out device tests and tests of KSafe.
  - Arrange and act: log in, restart once, pull the store file, and search it for the three values from the HTTP log.
  - Passes when: none of the three is found.
  - Fails when: `writeEncrypted` uses `KSafeWriteMode.Plain`; the search finds the refresh token and the email.

### T3: "Wrong password" can't fail while nobody is signed in
**Status:** applied

- Severity: minor - C39 already tests the real risk, but the spec scenario doesn't require it.
- Location: specs/session-tokens/spec.md > "Tokens are refreshed only after a 401 or at app start" > "Wrong password"
- Current text: "**WHEN** a login is answered with 401 `INVALID_CREDENTIALS` / **THEN** no refresh is sent"
- Problem: in the normal signed-out state there is no refresh token. No refresh is sent even if login goes through the signed-in client. tests.md says so under C39: "A04 can't see that, because nobody is signed in there." The requirement's "SHALL carry no access token" has no scenario either.
- Failure scenario: `authDataModule` injects the unqualified `HttpClient`. A test written from this scenario stays green.
- Proposed fix: in specs/session-tokens/spec.md, replace the scenario with:
  ```
  #### Scenario: Wrong password
  - **WHEN** the app holds a session and a login request is answered with 401 `INVALID_CREDENTIALS`
  - **THEN** the login request carried no access token, no refresh is sent, and the held session is unchanged
  ```
  In the Coverage table of tests.md, list C39 before A04 for this scenario.
- Upstream: no
- Test sketch:
  - Level: integration (C39, through `appModules`)
  - Arrange and act: start a session for Ann, then call `AuthRepository.login` with the engine answering 401 `INVALID_CREDENTIALS`.
  - Passes when: exactly one request was sent, without `Authorization`, and Ann is still signed in.
  - Fails when: the repository uses the signed-in client; the engine sees `Bearer AT1` and a request to `/auth/refresh`.

### T4: The backup scenario is never run, and Android reinstall has no scenario
**Status:** applied

**Applied:** The manual step is in task 8.1.

**Orchestrator note:** The scenario fits D13. The extra manual step goes beyond D13's list of manual checks, so accepting it is the user's call.

- Severity: minor - task 8.3 checks the file location, which catches the likely mistake, but nobody observes the promised result.
- Location: specs/session-tokens/spec.md > "The stored session stays on this device" and "A reinstalled app starts signed out"; tasks.md > 8.1
- Current text: "it SHALL start without a session on both platforms." The only scenario is "Reinstall on iOS".
- Problem:
  - The reinstall requirement covers both platforms, but only iOS has a scenario and a manual step (8.2).
  - "New device from a backup" isn't run in any test or task.
  - `androidApp/src/main/AndroidManifest.xml` has `android:allowBackup="true"`, so Android can restore app data on reinstall. This is a real path, not a formality.
- Failure scenario: a later change moves part of the session, such as the marker, out of the no-backup folder. After a reinstall Android restores the marker without its key, and a new install opens with the expired banner. No scenario describes this as wrong.
- Proposed fix:
  1. specs/session-tokens/spec.md, add under "A reinstalled app starts signed out":
     ```
     #### Scenario: Reinstall on Android
     - **WHEN** a signed-in user's Android app was backed up, is deleted and is installed again, and the system restores the backup
     - **THEN** the login screen shows without a banner
     ```
  2. tasks.md 8.1, append:
     ```
     Then log in, run `adb shell bmgr backupnow com.plcoding.cardiganapp`, uninstall, install again and open: plain login without a banner.
     ```
  - This adds one manual step to the list in D13, so the user should confirm it. Alternative: add only the scenario and name 8.3's location check as its proof.
- Upstream: no
- Test sketch:
  - Level: manual on the Android emulator. Device tests are ruled out by D13.
  - Arrange and act: log in, force a backup, uninstall, reinstall and open the app.
  - Passes when: plain login shows.
  - Fails when: the store sits in the default `filesDir`; the restored file brings back the marker and the expired banner shows.

### T5: "Logout once" has no bound, and the planned tests miss a delayed retry
**Status:** applied

**Applied:** The new test is C45.

- Severity: minor - a retry needs an extra mistake, but the tests claim to rule it out and don't.
- Location: specs/session-tokens/spec.md > "The server is told about a logout once" > "Logout request fails"; tests.md > A15, C19
- Current text: "the user stays on the login screen without a message, and no second logout request is sent"
- Problem:
  - "No second request" has no time frame.
  - A15 waits in real time until the request count stops changing, so a retry after a few seconds is missed.
  - C19 runs on virtual time, but its server never answers, so no failure is ever handled.
  - The requirement also promises the order (device first) and which token is sent. No scenario states either, although C19 tests them.
- Failure scenario: the logout call gets a retry with a 5-second backoff. A15 and C19 both pass, and the app sends the request again.
- Proposed fix:
  1. specs/session-tokens/spec.md, replace the scenario with:
     ```
     #### Scenario: Device first
     - **WHEN** the user logs out
     - **THEN** one logout request with the session's refresh token is sent, and the stored session is already gone when it is sent

     #### Scenario: Logout request fails
     - **WHEN** the logout request is answered with a 5xx or can't reach the backend
     - **THEN** the user stays on the login screen without a message, and no second logout request is sent in the next 10 minutes or at the next app start
     ```
  2. tests.md, add after C43:
     ```
     ### C44: A failed logout request is never sent again
     - Source: specs/session-tokens > The server is told about a logout once > Logout request fails; decisions.md D12
     - Level: integration, on virtual time
     - Unit under test: `DefaultSessionManager.logout`, `restore`
     - Technique: break vector: collaborator failure, parameterized
     - Arrange: signed in. `/auth/logout` (a) answers 500, (b) throws the no-connection exception.
     - Act: `logout()`, advance 10 minutes, then call `restore()` on a new `DefaultSessionManager` with the same storage and engine and advance 10 minutes again.
     - Expect: one `/auth/logout` request in total. The first manager's state is `SignedOut(LoggedOut)`, the second's `SignedOut(NoSession)`.
     - Must fail when: the call is retried with a backoff, or the token is kept to be sent at the next start.
     ```
  3. tests.md Coverage table: add C44 to the "Logout request fails" row and map C19 to "Device first". tasks.md 4.2: change "C41-C43" to "C41-C44".
- Upstream: no
- Test sketch:
  - Level: integration (`MockEngine` on the test scheduler)
  - Arrange and act: answer the logout with 500, then advance virtual time by 10 minutes.
  - Passes when: one logout request was recorded.
  - Fails when: the client retries after 5 seconds; two or more requests are recorded.

### T6: The only real-client test of a shared failure depends on a 500 ms wait
**Status:** applied

**Applied:** The new test is C47.

- Severity: minor - correct code can fail it on a slow run, and design.md relies on it to catch Ktor changes.
- Location: tests.md > A21
- Current text: "After all three were answered with 401, wait 500 ms in real time so that they all reach the refresh, then open the gate."
- Problem: nothing guarantees that all three requests have joined the refresh after 500 ms. One that arrives after the failure correctly starts a new refresh ("Later request after a failure"), and A21 then reports two refreshes. C07, C27 and C43 don't combine the real `Auth` plugin with the real session manager, so there is no deterministic backup.
- Failure scenario: a loaded iOS simulator run delays one coroutine past the wait. A21 fails on correct code. Someone loosens the assertion or the wait, and the check for Ktor's hook order is gone.
- Proposed fix: keep A21 as the wiring check and add to tests.md:
  ```
  ### C45: Requests waiting in the real client share one failed refresh
  - Source: specs/session-tokens > Waiting requests share one refresh and its result > Shared failure; design.md §5 and Risks
  - Level: integration, on virtual time
  - Unit under test: `HttpClientFactory.create(engine, accessTokens = DefaultSessionManager(...))`
  - Technique: ordering
  - Arrange: signed in, with the scope and both clients' engines on the test scheduler. `/users/me` answers 401. `/auth/refresh` waits on a gate, then throws the no-connection exception.
  - Act: launch three `GET /users/me`, call `runCurrent()`, check that one refresh request has arrived, open the gate, let everything finish.
  - Expect: one `/auth/refresh` in total. All three results are `NetworkError(NO_INTERNET)`. The state is `SignedIn` and `RT1` is still stored.
  - Must fail when: the shared refresh is called from Ktor's `refreshTokens`, so each waiting request starts its own after the failure.
  ```
  In tasks.md 5.2, add C45 to the tests written as `BearerAuthTest`, and in 5.3 to the tests that must pass. Add C45 to the "Shared failure" row of the Coverage table.
- Upstream: no
- Test sketch:
  - Level: integration
  - Arrange and act: as in C45.
  - Passes when: one refresh request and three `NO_INTERNET` results are recorded.
  - Fails when: the refresh runs behind Ktor's lock; three refresh requests are recorded.

### S3: Nothing checks that the encryption key is in the platform's secure key storage
**Status:** applied with edits

**Applied:** The KSafe source was read: Android Keystore key wrapping a data key, and Keychain on iOS, with a key file only as a fallback in Simulator builds. Task 8.3 names this as the expected result and stops on anything else.

**Orchestrator note:** Overlaps with T2: both extend task 8.3, and both can apply. The KSafe 3.3.2 source has a `protectionInfo` property, described as the key custody "including any fallback", so a fallback exists and the check has a real target.

- Severity: minor - KSafe is expected to do this by default, but a stated security requirement has no test and no manual check.
- Location: tasks.md > 8. Manual check against the local backend > 8.3
- Current text: "Android: the store file is under `no_backup/session` and contains neither the refresh token nor the email in plain text."
- Problem: session-tokens requires "a key held by the platform's secure key storage". tests.md leaves it out as KSafe wiring, and 8.3 looks only for plain text in one file. A software key stored next to the file, or a second copy in a folder that is backed up, would pass.
- Failure scenario: KSafe's default mode or the chosen `baseDir` leaves key material or a data copy in the normal app files. With `allowBackup="true"`, a backup then holds what is needed to decrypt the refresh token, while every test and manual check is green.
- Proposed fix: tasks.md, append to 8.3: "Also compare the list of files in the app's data folder before and after the login: outside the session folder, no new file holds KSafe data or a key, and no file in the app's data contains the refresh token or the email in plain text. Read the sources of KSafe 3.3.2 for the default write mode and record in this task where the key is created on each platform. It must be the Android Keystore and the iOS Keychain (or Secure Enclave), with no fallback to a key in a file. If there is a fallback, stop and ask the user." This checks our configuration by hand and adds no tests of KSafe, so it fits D13.
- Upstream: no

### A3: The 30-second request limit is assumed to leave room for the refresh and the retry
**Status:** applied

**Applied:** The new test is C46.

**Orchestrator note:** Partly confirmed in the Ktor 3.6.1 source: the timeout cancels the request's execution context, and the retry reuses that context. The resulting exception type was not tried out.

- Severity: minor - it only shows on slow connections, and the next request works. But the artifacts allow two different behaviors.
- Location: design.md > §5 Wiring into Ktor's bearer plugin; specs/session-tokens > "Waiting requests share one refresh and its result"
- Assumption: a request that waits for a refresh still has time left for its retry.
- Current text: "Ready                                       → true, the plugin retries"
- Problem:
  - `api-client` sets "30 seconds for the whole request". No artifact says whether the wait for a refresh, which has its own 30 seconds, counts toward that.
  - In Ktor 3.6.1 it does. `HttpTimeout` is installed first in `HttpClientFactory`, so it wraps `Auth` and starts one timer for the first try, the refresh and the retry together.
  - The timer cancels the request's execution context, and the retry reuses that same context (`takeFromWithExecutionContext`). The wait for our own refresh isn't part of that context, so the timer doesn't stop the wait.
  - After the limit, the refresh can still return `Ready`, and the retry then starts in a cancelled context.
  - I didn't run this, so I can't say whether the caller gets `REQUEST_TIMEOUT` or a `CancellationException`. `platformSafeCall` rethrows the latter, so the screen would get no error at all.
- Failure scenario: on a slow connection, a request gets its 401 after 5 seconds and the refresh succeeds after 27. The session is healthy and the token is saved, but the request is already over its limit and fails without a retry. With a cancellation instead of an error, the screen keeps loading.
- Proposed fix:
  - In design.md §5, add to the list below the hook table:
    > - The request's own 30-second limit covers the first try, the wait for the refresh and the retry together, as `api-client` "Requests time out the same on both platforms" says. When the limit passes during the wait, the request fails with `REQUEST_TIMEOUT` and isn't retried. The refresh keeps running, and the session is kept unless the refresh itself is rejected. The failure must reach the caller as `REQUEST_TIMEOUT`, never as a `CancellationException`.
  - In tests.md, add:
    > ### C45: A request whose limit passes during the refresh fails with a timeout
    > - Source: design.md §5; main spec api-client > Requests time out the same on both platforms
    > - Level: integration, on virtual time
    > - Unit under test: `HttpClientFactory.create` with a fake `AccessTokens`
    > - Technique: boundary
    > - Arrange: the engine answers 401. The fake's `refresh` returns `Ready` after 31 s.
    > - Act: one `GET`.
    > - Expect: `Result.Error` with `REQUEST_TIMEOUT`. The engine saw one request.
    > - Must fail when: the retry runs in the cancelled request and a `CancellationException` escapes.
  - In tasks.md 5.2, add C45 to the `BearerAuthTest` list, and in 5.3 add it to the verification.
  - Alternative: give the retry a fresh 30 seconds. That needs a change to the `api-client` requirement.
- Upstream: no

### D2: The 401 logic would be left out of mutation testing if it is written inside `HttpClientFactory.create`
**Status:** applied

**Orchestrator note:** Severity lowered from major. The exclusion exists, but it matches only methods named `create$lambda*` in the class `HttpClientFactory` itself. `reAuthorizeOnResponse` takes a suspend lambda, which Kotlin compiles into its own class with an `invokeSuspend` method, and `mutation-testing` keeps those in. So the decision table would probably still be mutated when written inline. This was read from the filter and from existing compiled classes, not tried out. The check in 9.1 is still useful.

- Severity: minor (reviewer: major, lowered by the orchestrator, see note) - task 9.1 would report nothing for the riskiest code of the change, and nobody would notice.
- Location: design.md > 5. Wiring into Ktor's bearer plugin; tasks.md > 5.3 and 9.1
- Current text: "`HttpClientFactory.create` with `accessTokens` installs two plugins:"
- Problem:
  - `MutationExclusions.namedMembers` contains `*.HttpClientFactory#create$lambda*`. The main spec `mutation-testing` > "Runtime-bound members are not mutated" requires it, because those lambdas held only plugin configuration.
  - This change puts a decision table there: 401 or not, retry or not, three outcomes, reading the header. Written inline, as §5 suggests, all of it is excluded by name.
  - `MutationExclusions.kt` is a protected file, and the exclusion is right for the other lambdas. So the code should live somewhere else.
- Failure scenario: the implementer writes `reAuthorizeOnResponse { … }` inline. The adversary runs `mutationReport` for `:core:data`, sees no survived mutants in the hook and reports it as well tested, although no mutant was ever created there.
- Proposed fix:
  - In design.md §5, after the two-item plugin list, add: "Both plugins and the hook are in their own file, `SessionAuth.kt` (`core.data.networking`), as `internal fun HttpClientConfig<*>.installSessionAuth(accessTokens: AccessTokens)`. `create` only calls it. The lambdas of `HttpClientFactory.create` are left out of mutation testing by name (`mutation-testing` "Runtime-bound members are not mutated"), and this logic has to stay in."
  - In tasks.md 5.3, replace "Install the session tag plugin and `Auth` with `bearer` as design §5 describes" with "Install the session tag plugin and `Auth` with `bearer` through `installSessionAuth` in its own file, as design §5 describes".
  - In tasks.md 9.1, add: "Check that the report has mutants in `SessionAuth.kt`."
- Upstream: no

### D3: The design doesn't say why `SessionStorage` and `AccessTokens` are public, and makes a false claim about `SessionStarter`
**Status:** applied

- Severity: minor - no bug today, but later connect changes may rely on a limit that doesn't exist.
- Location: design.md > 1. Contracts in `:core:domain`
- Current text: "`SessionStarter` is separate, so only `:feature:auth:data` can start a session."
- Problem:
  - Every feature module sees `:core:domain` and Koin binds `SessionStarter` for all of them, so nothing enforces "only".
  - `SessionStorage` is also visible to every feature and hands out the refresh token, although only `:core:data` uses it in production.
  - `AccessTokens` and `RefreshOutcome` are public in `:core:data`. The design gives no reason for either.
- Failure scenario: the author of `mob-boards-connect` sees `AccessTokens` or `SessionStorage` in Koin, injects it and calls `refresh` or `read` directly. That goes around the client that is meant to be the only way ("Data sources in later changes inject the normal `HttpClient` and do nothing else for auth").
- Proposed fix: in design.md §1, replace the quoted sentence with: "`SessionStarter` is separate from `SessionManager`, so the classes that only watch or end the session don't get a function to start one. By convention only `:feature:auth:data` injects it; nothing enforces that. `SessionStorage` is in `:core:domain` because CLAUDE.md asks for it there, and it is public so that tests in `:composeApp` can replace it. `AccessTokens` and `RefreshOutcome` (§4) are public for the same reason, and because the public `HttpClientFactory.create` takes `AccessTokens`. Features must not inject `SessionStorage` or `AccessTokens`; they use `HttpClient`." Say the same in one sentence in the KDoc of both interfaces.
- Upstream: no

### D4: tasks.md names a change that doesn't exist
**Status:** applied

- Severity: minor - wrong reference, with the real overlap not stated.
- Location: tasks.md > Workflow follow-up
- Current text: "`mobile-card-drag-drop` uses the same checkout: once this change is applied, its manual checks need a running local backend to log in."
- Problem: the active change is `mob-card-dnd-search-filter`. `mobile-card-drag-drop` isn't in the active or archived changes. Both changes also edit `appModules` in `InitKoin.kt` and `AppModulesTest.kt`. This change removes the `if (isDebug)` module list, and the other one adds debug-only board data there. Only the other change's design mentions this.
- Failure scenario: someone planning the order searches for `mobile-card-drag-drop`, finds nothing, and applies both changes in parallel. They then conflict in `appModules` and `AppModulesTest`.
- Proposed fix: replace the bullet in tasks.md with: "`mob-card-dnd-search-filter` uses the same checkout and also edits `appModules` (`InitKoin.kt`) and `AppModulesTest`. Apply the two changes one after the other. Once this change is applied, its manual checks need a running local backend to log in."
- Upstream: no

### D5: References to the fixture stay behind after the removal
**Status:** applied with edits

**Applied:** The spec wording goes through a new delta, specs/test-coverage/spec.md, and not a direct edit.

**Orchestrator note:** The second part asks an implementation task to edit a main spec directly. The delta the reviewer names as the alternative is the usual way.

- Severity: minor - misleading text, no wrong behavior.
- Location: tasks.md > 6.4; design.md > 7
- Current text: "Delete the `fixture` package, `DebugSessionOverlay`, `DebugFixtureOverlay` and `AppBuildInfo` (design §7)."
- Problem: two references survive, and the grep in 6.4 finds neither:
  - The KDoc of `initKoin` says "[isDebug] binds the temporary auth fixture (D3, removed in add-auth-ui task 9.1) and turns on HTTP logging."
  - The main spec `test-coverage` > "Excluded code" > "Generated and wiring code is excluded" says "(today `DebugSessionOverlay`)". The change has no delta for it.
- Failure scenario: all checks pass, but `initKoin` still says debug builds use a fake login, and the main spec names a deleted class as the current example.
- Proposed fix:
  - In tasks.md 6.4, after the quoted sentence, add: "Update the KDoc of `initKoin`: `isDebug` only turns on HTTP logging."
  - In tasks.md 7.1, add: "In `openspec/specs/test-coverage/spec.md`, scenario "Generated and wiring code is excluded", remove "(today `DebugSessionOverlay`)". This is a wording fix without a behavior change, so it has no delta." If you want every spec edit to go through a delta, add a MODIFIED "Excluded code" requirement for `test-coverage` instead.
- Upstream: no

### D6: The specs don't settle what a failed save during the restore does
**Status:** applied

**Orchestrator note:** Title corrected: the reviewer's title named proposal.md, but the cited text and the fix are in specs/session-tokens/spec.md.

- Severity: minor - the behavior is specified and tested, but a reader of `session-lifecycle` alone gets the opposite result.
- Location: specs/session-tokens/spec.md > A refreshed token that can't be saved ends the session
- Current text: "When the new refresh token of a refresh can't be saved, the app SHALL end the session as `session-lifecycle` "Session ending on its own" describes"
- Problem: the referenced requirement covers only a session that ends "while the app is open". For app start, main spec `session-lifecycle` > "Restore failure that isn't a rejection" says that a restore failing "for another reason" SHALL keep the stored session and open the board list. Design §4 and C13 do the opposite for a failed save: expired banner, storage cleared. D7 supports the design, but no spec text settles the overlap.
- Failure scenario: someone implementing or testing from the specs treats a failed save at start as "another reason" and opens the board list with the used-up `RT1` still stored. The next refresh then reuses a rotated token and revokes the session.
- Proposed fix: in specs/session-tokens/spec.md, add to the end of that requirement's text: "This also applies to the refresh at app start: the login screen SHALL open with the session expired banner, and `session-lifecycle` "Restore failure that isn't a rejection" does not apply." Add the scenario: "#### Scenario: Save fails at app start / - **WHEN** the refresh at app start succeeds and saving the new refresh token fails / - **THEN** the login screen is the first screen shown, with the session expired banner, and nothing is stored". In the tests.md Coverage table, map the new scenario to C13.
- Upstream: no

## Security analysis

### Trust boundaries

#### Boundary: Device storage (session file, its key, the plain marker)
- Attacker position: someone with the unlocked or rooted device, or the next person to use it after a logout.
- Attack path: (a) read the session file; (b) open the app after the owner logged out, in a case where the local delete didn't happen.
- What they gain: (a) a refresh token good for up to 30 days; (b) the previous user's signed-in app.
- What stops it: (a) session-tokens "The stored session is encrypted". The key location is never checked, see S3. (b) Only partly stopped, see S1 and S2. The plain marker reveals only that a session exists.

#### Boundary: Backups and device transfer
- Attacker position: access to a cloud or computer backup.
- Attack path: restore the session file on another device.
- What they gain: a second holder of the refresh token.
- What stops it: "The stored session stays on this device", plus design §2 (`noBackupFilesDir`; iOS folder flag set before the store is created). The manifest has `allowBackup="true"`, so the folder choice is the only protection. Task 8.3 checks the folder. S3 adds a check for copies elsewhere.

#### Boundary: App to backend, public auth endpoints
- Attacker position: on the network, or a user typing credentials.
- Attack path: read or change login and refresh traffic, or use a login 401 to disturb a running session.
- What they gain: credentials, or a forced sign-out.
- What stops it: Android release builds block plain HTTP. iOS allows it only for local networking. The separate public client (design §3) keeps `INVALID_CREDENTIALS` away from refresh, covered by C39. POST bodies aren't redirected by Ktor's default redirect handling. No finding.

#### Boundary: App to backend, protected requests
- Attacker position: a server response (401, redirect) that influences the client.
- Attack path: cause a refresh loop, refresh token reuse, or a bearer token sent to another host.
- What they gain: a revoked session or a leaked access token.
- What stops it: one retry only (A12), one shared refresh (A20, A21), and `constructRoute` always prefixes the base URL. Ktor 3.6.1 removes `Authorization` on a cross-authority redirect. Abusing the retry after a redirect would need the trusted backend to redirect to the attacker. No finding.

#### Boundary: User A to user B on one device
- Attacker position: user B, logging in after A.
- Attack path: A's late refresh, 401 or request gets mixed with B's session.
- What they gain: A's data, or A's request run on B's account.
- What stops it: session ids (A25, C8, C22, C23) and the existing `SessionScopedStore` clearing. This holds only if A's logout completes, see S1 and S2.

#### Boundary: Logs
- Attacker position: someone reading the device log.
- Attack path: read tokens from HTTP logs.
- What they gain: tokens and passwords.
- What stops it: api-client "HTTP traffic is logged only in debug builds", C40 for the second client, and task 8.4. Debug logging is a settled decision. No finding.

#### Boundary: Third-party storage library
- Attacker position: a flaw or weak default in KSafe.
- Attack path: the key is kept somewhere weaker than expected.
- What they gain: a decryptable token.
- What stops it: a pinned version and the `SecureStore` wrapper. Using KSafe is settled (D2). What it actually does with the key is not checked, see S3.

### Test versus production

#### Invariant: Logout leaves no session on the device (D12, "An ended session leaves nothing behind")
- What a test would do: call `logout()` from a test scope that is never cancelled, with a fake whose `clear` always sets `None`.
- What differs in production: `AppViewModel.onLogout` launches in `viewModelScope`, which Android cancels when the activity finishes. The real `clear` is a disk write that can fail.
- How it fails: the logout is cancelled partway, or the delete fails and the error is swallowed. The session is still stored and the next start restores it.
- What would close the gap: S1 and S2.

#### Invariant: A rejected retry ends the session
- What a test would do: A12 lets the request finish. C23 calls `onRetryRejected` directly, without cancelling.
- What differs in production: Ktor calls the hook in the request's own coroutine, which ends with the screen.
- How it fails: it is cancelled between dropping the active session and setting the state.
- What would close the gap: S1.

#### Invariant: A login or refresh that can't be saved keeps nothing
- What a test would do: A05, A06, A13 and C13 make `save` fail while `clear` works.
- What differs in production: a full disk makes both fail.
- How it fails: after a failed marker write, the session value is already on disk and the clear fails too.
- What would close the gap: S2.

#### Invariant: Encrypted with a key in the platform's secure key storage
- What a test would do: nothing. It is left out of test-first by decision.
- What differs in production: only the plain-text search in task 8.3 looks at it.
- How it fails: a key stored next to the ciphertext would pass that search.
- What would close the gap: S3.

#### Invariant: A new refresh token is saved before the new access token is used
- What a test would do: A17 and C14 check the order with a gated save.
- What differs in production: real disk and real threads.
- How it fails: no realistic gap. The token is published under the same lock after the suspending `put`, which throws on failure.

#### Invariant: One refresh per refresh token
- What a test would do: A20, A21, A26, A27 and C10 count refresh requests.
- What differs in production: the backend revokes on reuse; the mock doesn't.
- How it fails: no realistic gap, because a second request already fails the count.

#### Invariant: A's request never runs in B's session
- What a test would do: A25 and C22 switch users before the 401 or the refresh answer.
- What differs in production: the session could also change between `Ready` and the retry. Ktor then loads whatever token is current, without knowing the request's session.
- How it fails: that window is milliseconds, and a logout plus B's login needs typing and a network call. With a logout alone, the retry goes out with the old token and its 401 is ignored. No realistic gap, so no finding.

#### Invariant: The server is told about a logout
- What a test would do: C19 and A15 count the logout request.
- What differs in production: a refresh may be rotating the token at the same moment.
- How it fails: no gap. The backend's `AuthService.logout` also revokes for a rotated token. An offline logout is an accepted limit.

## Assumptions safe to leave implicit

| Assumption | Where it is implied | Why it is safe |
|---|---|---|
| The key can be used while the device is locked, for example when a refresh finishes just after the screen locks | design §2, "KSafe's default mode" | KSafe's default is `requireUnlockedDevice = false`. On iOS that is `AfterFirstUnlockThisDeviceOnly`, so only a device not yet unlocked since boot is affected, and this app does no background work. |
| The iOS backup exclusion is set successfully and also applies to device-to-device transfer | design §2; specs "The stored session stays on this device" | KSafe's Keychain key is `ThisDeviceOnly`, so a copied file can't be decrypted on another device. The worst case is the expired banner instead of plain login. Task 8.3 checks the flag. |
| The engine sends each refresh exactly once | specs, "one refresh request was sent" | Ktor's OkHttp engine sets `retryOnConnectionFailure(true)`, so OkHttp may resend after a broken connection. If the server had already handled the first send, the answer was lost anyway, and the next refresh would be rejected as well. Design Risks and D11 accept that result. |
| Every 401 from a protected endpoint means `UNAUTHENTICATED` | design §5 decides by status; C29 | The shared `api-auth-tokens` spec defines 401 on protected endpoints only as `UNAUTHENTICATED`, and D3 is worded as "a 401". |
| `start` is never called while a session is active | design §4 `start` | Only login and register call it, and `SessionGate` removes both screens once the user is signed in. |
| Session and marker are written in two steps, and the app can die between them | design §2 `save` | A readable session without a marker is still `Found` (C03). |
| The 30-second splash limit doesn't run while iOS suspends the app | specs "Splash on a slow connection" | The user doesn't see the splash while the app is suspended. After resuming, the restore ends with an answer or a failure, and both are specified. |
| The app runs in one process and has one `KSafe` instance for its file | design §2, §4 (one `Mutex`) | The manifest declares no second process, and Koin provides the instance. |
| The device clock can be wrong | restore and refresh | D3 doesn't use `accessTokenExpiresAt`, and no session decision depends on wall-clock time. |

## New abstractions

| Abstraction | Verdict |
|---|---|
| `SessionStorage` (interface, `:core:domain`) | Keep and document, see D3. One production implementation, but CLAUDE.md asks for it and tests need to replace it. |
| `StoredSession`, `StoredSessionState` | Fine as is. `Unreadable` is needed for D8. |
| `SessionStorageError` | Fine as is. `DataError` has only `Network`, so there is no existing equivalent. |
| `NewSession` | Fine as is. It carries the access token, which `StoredSession` must never hold. |
| `SessionStarter` (interface) | Keep and document, see D3. The split from `SessionManager` is justified, the stated reason isn't accurate. |
| `SecureStore` (interface, internal) | Fine as is. §2 and the risks section explain it: testable without KSafe, and the library can be replaced. |
| `MarkedSessionStorage`, `KSafeSecureStore` | Fine as is. |
| `AccessTokens`, `RefreshOutcome` (public, `:core:data`) | Keep and document, see D3. They decouple the client from the manager and allow the `BearerAuthTest` fake. |
| `DefaultSessionManager` (three interfaces, one class) | Fine as is. The rejected alternative is explained and convincing. |
| `SessionApi`, `RefreshedTokens` (internal) | Fine as is. Concrete class, no needless interface. |
| `PublicHttpClient` qualifier and second client | Fine as is. The alternative, `AuthCircuitBreaker` per call, is explained. |
| Session tag client plugin | Fine as is. Needed for "Next user logs in"; its placement is covered in D2. |
| `SessionRefreshException` (internal) | Fine as is. Both platform `platformSafeCall` versions fall through to `toCommonNetworkError()`, so one mapping is enough. |
| `KtorAuthRepository`, `toAuthError`, `authDataModule` | Fine as is. They match the existing `AuthRepository` and the per-feature Koin modules. |
| App-wide `CoroutineScope` | Fine as is. `boardsDataModule` has the same pattern, created inside the definition. Follow that and don't register an unqualified `CoroutineScope` in Koin. |

## Coverage
- Artifacts reviewed: proposal.md, specs/session-lifecycle/spec.md, specs/session-tokens/spec.md, design.md, tasks.md, tests.md, decisions.md
- Missing artifacts: none
- Testability: all 12 requirements and 22 scenarios checked, 6 requirements and 4 scenarios flagged
- Security: 7 trust boundaries and 8 invariants examined
- Hidden assumptions: rollout and migration not applicable; nothing to report for locale and text
- Design contract: code mode; contracts, abstractions and module boundaries checked against the code, Ktor 3.6.1 and KSafe 3.3.2
- Not checked by any reviewer: a build or run of KSafe in this project, and shared `api-errors` and `domain-user`
- Reviewers that did not complete: none
- Findings dropped because their evidence did not exist: 0
- Findings dropped because they challenged decisions.md: 0

## Applied changes
- Files changed: proposal.md, design.md, tasks.md, tests.md, specs/session-lifecycle/spec.md, specs/session-tokens/spec.md
- File added: specs/test-coverage/spec.md (wording only, for D5)
- tests.md is a non-standard artifact. It was edited because the accepted fixes name the changes to it: C03, C05, the fakes, the Coverage table and the new tests C44 to C47.
- Stale non-standard artifacts the user chose not to update: none
- Contradictions with decisions.md: none. The Android backup and reinstall check in task 8.1 adds to the manual checks listed in D13, which was not edited.
- Accepted risks: no blocker was rejected
