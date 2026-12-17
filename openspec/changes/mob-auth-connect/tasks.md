# Tasks

## 1. Acceptance tests [S3]

- [x] 1.1 [acceptance-red] Write A01-A29 from tests.md. The tests marked "app UI" go into `:composeApp` commonTest as `AuthSessionFlowsUiTest`. The tests marked "client integration" go into `:core:data` commonTest as `SessionClientIntegrationTest`. Both use the fake `SessionStorage` tests.md describes; reuse the fakes S2 added.

## 2. Storage setup [S1]

- [x] 2.1 [plain] Run `./gradlew syncOpenApiSpec` and commit `api/openapi.json` on its own. The commit gate blocks changes to `:core:data` while the copy is out of date. Verify that `./gradlew checkOpenApiSpec` passes and that the diff changes nothing under `/auth` or in the auth DTOs. If it does, stop and tell the user.
- [x] 2.2 [plain] Add `eu.anifantakis:ksafe:3.3.2` to `gradle/libs.versions.toml` and to `:core:data` commonMain, and `koin-android` to `:core:data` androidMain. Verify that everything links: `./gradlew :androidApp:assembleDebug :core:data:testAndroidHostTest :core:data:iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64 :composeApp:linkDebugFrameworkIosArm64`, plus an `xcodebuild` build of `iosApp` for the simulator. If it doesn't link, stop and ask the user; don't switch libraries or versions on your own.

## 3. Session storage [S1]

- [x] 3.1 [scaffold] Add `StoredSession`, `StoredSessionState`, `SessionStorageError` and `SessionStorage` (design §1) to `core.domain.session`, and `SecureStore` and `MarkedSessionStorage` (design §2, `TODO()` bodies) to `core.data.session`. Leave `NewSession` and `SessionStarter` to 4.1. Verify with `./gradlew :core:data:compileKotlinIosSimulatorArm64 :core:data:compileAndroidMain`.
- [x] 3.2 [red] Write C01-C06 from tests.md in `:core:data` commonTest as `MarkedSessionStorageTest`, with the fake `SecureStore`.
- [x] 3.3 [green] Implement `MarkedSessionStorage` as design §2 describes. Verify with the tests of 3.2 passing.
- [x] 3.4 [plain] Add `KSafeSecureStore`, and the `KSafe` instance in both `coreDataPlatformModule` actuals: the no-backup folder on Android, and on iOS the own folder with the backup exclusion set on the folder (design §2). Implement `deleteFile` with the folder given to KSafe. Bind `SecureStore` and `SessionStorage` in `coreDataModule`. Verify that both platforms compile and the existing tests pass; the behavior is checked by hand in 7.1 to 7.3.
- [x] 3.5 [plain] Update `CLAUDE.md` (tech stack, Authentication, Local data): KSafe stores the refresh token and the email, instead of "platform APIs, ask before adding a library". Verify by reading the changed sections.

## 4. Session manager [S2]

- [x] 4.1 [scaffold] Add `NewSession` and `SessionStarter` (design §1) to `core.domain.session`, and `AccessTokens`, `RefreshOutcome`, `RefreshedTokens`, `SessionApi` and `DefaultSessionManager` (design §3, §4, `TODO()` bodies) to `core.data.session`. Don't bind them in Koin yet. Verify with the compile command of 3.1.
- [x] 4.2 [red] Write C07-C24, C41-C45, C48 and C49 from tests.md in `:core:data` commonTest as `DefaultSessionManagerTest`.
- [x] 4.3 [green] Implement `SessionApi` (design §3) and `DefaultSessionManager` (design §4): all state changes and storage writes under one `Mutex`, network calls outside it, the refresh and the restore in the app scope, and a running refresh joined before tokens are compared (D15, D16, D17). Update the KDoc of `SessionManager.restore()` for D15. Verify with the tests of 4.2 passing.

## 5. Signed-in HTTP client [S2]

- [x] 5.1 [scaffold] Add the `accessTokens: AccessTokens? = null` parameter to `HttpClientFactory.create` (unused for now) and the `PublicHttpClient` qualifier in `core.data.di`. Verify with the compile command of 3.1 and the existing tests passing.
- [x] 5.2 [red] Write C25-C31, C40, C46, C47 and C50 from tests.md in `:core:data` commonTest: C40 in `CoreDataModuleIntegrationTest`, the others as `BearerAuthTest` (C47 with the real `DefaultSessionManager`, the rest with a fake `AccessTokens`). Add a fake `SessionStorage` override to `CoreDataModuleIntegrationTest` and to `HttpLoggingAppModulesTest` in `:composeApp`, because the signed-in client needs the storage from this slice on. Leave `AppModulesTest` alone.
- [x] 5.3 [green] Install the session tag plugin and `Auth` with `bearer` through `installSessionAuth` in `SessionAuth.kt`, as design §5 describes, with the shared refresh in `reAuthorizeOnResponse`. Add `SessionRefreshException` and map it in `toCommonNetworkError()`. Verify with all tests of 5.2 except C40 passing.
- [x] 5.4 [green] In `coreDataModule`, bind the app-wide scope, `SessionApi`, `DefaultSessionManager` as one single for `SessionStarter` and `AccessTokens`, the public client and the signed-in client (design §3, §7). Don't bind it as `SessionManager` yet. Verify with C40 of 5.2 passing and `AppModulesTest` passing unchanged.
- [x] 5.5 [plain] Update `CLAUDE.md`: the two HTTP clients and which one a data source injects, and no Ktor token cache to clear on logout. Remove the bullet "Backend dependency" and the open item about the body-based refresh token. Verify by reading the changed sections.

## 6. Login, register and app wiring [S3]

- [x] 6.1 [scaffold] Add `KtorAuthRepository`, `NetworkError.toAuthError()` (`TODO()` bodies) and an empty `authDataModule` in `:feature:auth:data` (design §6). Verify with `./gradlew :feature:auth:data:compileKotlinIosSimulatorArm64 :feature:auth:data:compileAndroidMain`.
- [x] 6.2 [red] Write C32-C37 from tests.md in `:feature:auth:data` commonTest as `KtorAuthRepositoryTest` and `AuthErrorMappingTest`. Write C38 in `AppModulesTest`, where it replaces the two fixture tests, and C39 as `AuthClientAppModulesTest`, both in `:composeApp` commonTest. Delete `FixtureAuthRepositoryTest`.
- [x] 6.3 [green] Implement `KtorAuthRepository` and `toAuthError` (design §6), and bind the repository in `authDataModule` with the public client. Verify with C32-C37 of 6.2 passing.
- [x] 6.4 [green] Bind `DefaultSessionManager` as `SessionManager` too, and include `authDataModule` in `appModules` for every build. Delete the `fixture` package, `DebugSessionOverlay`, `DebugFixtureOverlay` and `AppBuildInfo` (design §7). Update the KDoc of `initKoin`: `isDebug` only turns on HTTP logging. Verify with C38 and C39 of 6.2 passing and `grep -rnE "FixtureAuth|InMemorySessionManager|DebugSessionOverlay|DebugFixtureOverlay|fixtureAuthModule" feature composeApp core` finding nothing.
- [x] 6.5 [acceptance-green] Make the acceptance tests of 1.1 pass. Verify with `./gradlew :core:data:testAndroidHostTest :core:data:iosSimulatorArm64Test :composeApp:testAndroidHostTest :composeApp:iosSimulatorArm64Test` passing.
- [x] 6.6 [plain] Add `ACCESS_LOCAL_NETWORK` to `androidApp/src/debug/AndroidManifest.xml`, so debug builds reach the local backend on Android 17. Verify that the merged debug manifest has it and the release manifest doesn't.
- [x] 6.7 [plain] Update `CLAUDE.md`: in the current state, login, register, refresh and logout are real and debug builds need a running local backend. Remove the bullet "Temporary auth fixture". Verify by reading the changed sections.

## 7. Manual check [S3]

Needs the local backend running with the base URLs from `local.properties`. Record the result in each task. A bug in the storage belongs to S1, one in the session manager or the HTTP client to S2.

- [x] 7.1 [plain] Android emulator: register, log out, log in, close and restart the app (stays signed in with the same email), log out, restart (plain login). Then log in, make the backend unreachable and restart: the splash ends and the board list opens with its load error. Then make the backend reachable, log in, run `adb shell bmgr backupnow com.plcoding.cardiganapp` and check that it reports success, uninstall, install again and open: plain login without a banner.
  - Result: Passed on 2026-12-17 (emulator, API 37, debug build). Backend unreachable = Wi-Fi and mobile data off; the refresh failed with `ConnectException`. The Google backup transport answered `Transport error`, so the backup ran with the emulator's local transport: success, and Android ran a restore on reinstall, which brought no session back. After a fresh install, Android 17 doesn't grant `ACCESS_LOCAL_NETWORK` by itself: register ended in the connection error until it was granted with `adb shell pm grant com.plcoding.cardiganapp android.permission.ACCESS_LOCAL_NETWORK`. The user then decided that debug builds ask for it at app start (`LocalNetworkPermissionProvider` in `androidApp/src/debug`). Checked with fresh installs: after allowing it, register works without `adb`; after declining it, the app shows the connection error and doesn't crash.
- [x] 7.2 [plain] iOS simulator: the same steps as 7.1 up to the load error. Then make the backend reachable, log in, delete the app, install it again: plain login without a banner.
  - Result: Passed on 2026-12-17 (iPhone 17 Pro simulator, iOS 26.5, debug build). Backend unreachable = a temporary build with `BASE_URL_IOS` on a port nobody listens on, installed over the signed-in app.
- [x] 7.3 [plain] Check where the session is stored, after a login and one restart. Android: the store file is under `no_backup/session`. iOS: it is under `Library/Application Support/session`, and the folder has the backup exclusion flag. On both, no file in the app's data folder contains the access token, the refresh token or the email in plain text (take the values from the debug HTTP log), and no file outside the session folder holds KSafe data or a key. On the iOS simulator, record it if a `*.simfallback` folder appears. If anything else differs, stop and ask the user.
  - Result: Passed on 2026-12-17 on both. Android: the store file is the only one under `no_backup/session`. iOS: the same under `Library/Application Support/session`, backup exclusion flag set, no `*.simfallback` folder. No token or email in plain text in any file of the data folders, and no KSafe file outside the session folder.
- [x] 7.4 [plain] Check that release builds log no HTTP traffic (postponed from `mob-api-client` task 7.3): run `:androidApp:assembleRelease`, signed with the debug key, and an iOS Release build on the simulator, and try to log in on each. Plain HTTP is blocked on Android in release builds, so the attempt is enough there. Verify that logcat and the Xcode console show no `HTTP`-tagged or Ktor log lines. On branch 26, `assembleRelease` failed because `:core:data:prepareAndroidMainArtProfile` doesn't declare its dependency on `generateOpenApiDtos`. If that happens here, tell the user instead of changing the build in this change.
  - Result: Passed with a workaround, 2026-12-17. Android: `:androidApp:assembleRelease` fails because `:core:data:prepareAndroidMainArtProfile` doesn't declare its dependency on `generateOpenApiDtos`. The APK was built with `./gradlew :androidApp:assembleRelease -x :core:data:prepareAndroidMainArtProfile` and signed with the debug key. A login attempt logged no HTTP traffic, only a one-time SLF4J warning that no logger was found. iOS Release on the simulator: login worked, and the app logged no HTTP traffic. The user accepted this on 2026-12-17. `:androidApp:assembleRelease` still fails and needs its own fix outside this change.

## 8. Adversarial pass [S3]

- [x] 8.1 [adversary] Run mutation testing for `:core:data` and `:feature:auth:data` and look for inputs that break the session code, with the focus on refresh, restore, login and logout running at the same time. Check that the report has mutants in `SessionAuth.kt`. Verify that the passing tests are committed, every bug found is fixed in a commit with the `Slice:` trailer of the slice it belongs to, and the remaining survived mutations are listed with a reason.
  - Result: Done on 2026-12-17. No bugs found; the added tests pass and are committed. The report has mutants in `SessionAuth.kt`. Survived mutants:
    - `DefaultSessionManager.kt`: "return null" at 59, 89, 131, 134, 139, 228 (the functions return `Unit`); the suspension check at 116 (last call, same value either way); `+` to `-` at 163 (ids stay unique); waiting for the first lock of the restore (the splash prevents a login or logout before it).
    - `SessionAuth.kt`: "return null" at 41, 42, 59, 60 (`Unit` lambdas).
    - `MarkedSessionStorage.kt`: "return null" at 57, 67 (`Unit` functions).
    - `KSafeSecureStore.kt` and `SessionFolder.kt`: not covered, by D13.
    - `KtorAuthRepository.kt`: suspension checks at 25, 36 (last call); the impossible `when` branch at 45, 47.
    - `AuthErrorMapping.kt`: 71 (the compiler's shortcut for `any` on an empty list); 21 (a second null check on a value that can't be null there).
    - `HttpClientExt.kt`, `ProblemParsing.kt`, `RetryAfter.kt`: code from `mob-api-client`, not part of this change.

## 9. Integration [S3]

- [x] 9.1 [plain] Run `openspec validate mob-auth-connect --strict` and the full check from `.claude/tdd/project.md`, plus an `xcodebuild` build of `iosApp`. Verify all pass.
- [x] 9.2 [plain] Run `./gradlew checkOpenApiSpec detekt ktlintCheck konsist duplicationCheck coverageDiff`. Verify all pass. `KSafeSecureStore` may show up as not covered (D13).

## Workflow follow-up

- Push PR-prep before opening the pull requests.
- `mob-boards-connect` does the first real check of the 401 path (D13).
- The shared spec `api-auth-tokens` still has to allow the exception in D17.
- Archive the change after the pull requests are reviewed.
