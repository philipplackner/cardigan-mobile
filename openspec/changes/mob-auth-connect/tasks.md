# Tasks

## 1. Acceptance tests

- [x] 1.1 [acceptance-red] Write A01-A27 from tests.md. The tests marked "app UI" go into `:composeApp` commonTest as `AuthSessionFlowsUiTest`. The tests marked "client integration" go into `:core:data` commonTest as `SessionClientIntegrationTest`. Both use the fake `SessionStorage` tests.md describes.

## 2. KSafe setup

- [x] 2.1 [plain] Add `eu.anifantakis:ksafe:3.3.2` to `gradle/libs.versions.toml` and to `:core:data` commonMain, and `koin-android` to `:core:data` androidMain. Verify that everything compiles and links with KSafe in place: `./gradlew :androidApp:assembleDebug :core:data:testAndroidHostTest :core:data:iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64 :composeApp:linkDebugFrameworkIosArm64`, plus an `xcodebuild` build of `iosApp` for the simulator. If it doesn't link, stop and ask the user; don't switch libraries or versions on your own.

## 3. Session storage (`:core:domain`, `:core:data`)

- [x] 3.1 [scaffold] Add the contracts of design §1 to `core.domain.session`, and `SecureStore` and `MarkedSessionStorage` (design §2, `TODO()` bodies) to `core.data.session`. Verify with `./gradlew :core:data:compileKotlinIosSimulatorArm64 :core:data:compileAndroidMain`.
- [x] 3.2 [red] Write C01-C06 from tests.md in `:core:data` commonTest as `MarkedSessionStorageTest`, with the fake `SecureStore`.
- [x] 3.3 [green] Implement `MarkedSessionStorage` as design §2 describes. Verify with the tests of 3.2 passing.
- [x] 3.4 [plain] Add `KSafeSecureStore`, and the `KSafe` instance in both `coreDataPlatformModule` actuals: the no-backup folder on Android, and on iOS the own folder with the backup exclusion set on the folder (design §2). Implement `deleteFile` with the folder given to KSafe. Bind `SecureStore` and `SessionStorage` in `coreDataModule`. Verify that both platforms compile and the existing tests pass; the behavior is checked by hand in group 8.

## 4. Session manager (`:core:data`)

- [x] 4.1 [scaffold] Add `AccessTokens`, `RefreshOutcome`, `RefreshedTokens`, `SessionApi` and `DefaultSessionManager` in `core.data.session` (design §3, §4) with `TODO()` bodies. Don't bind them in Koin yet. Verify with the compile command of 3.1.
- [x] 4.2 [red] Write C07-C24 and C41-C45 from tests.md in `:core:data` commonTest as `DefaultSessionManagerTest`.
- [x] 4.3 [green] Implement `SessionApi` (design §3) and `DefaultSessionManager` (design §4): all state changes and storage writes under one `Mutex`, network calls outside it, the refresh and the restore in the app scope, and a running refresh joined before tokens are compared (D15, D16). Update the KDoc of `SessionManager.restore()` for D15. Verify with the tests of 4.2 passing.

## 5. Signed-in HTTP client (`:core:data`)

- [x] 5.1 [scaffold] Add the `accessTokens: AccessTokens? = null` parameter to `HttpClientFactory.create` (unused for now) and the `PublicHttpClient` qualifier in `core.data.di`. Verify with the compile command of 3.1 and the existing tests passing.
- [x] 5.2 [red] Write C25-C31, C40, C46 and C47 from tests.md in `:core:data` commonTest: C25-C31 and C46 as `BearerAuthTest` with a fake `AccessTokens`, C47 in the same class with the real `DefaultSessionManager`, C40 in `CoreDataModuleIntegrationTest`. Add the fake `SessionStorage` override to `CoreDataModuleIntegrationTest`.
- [x] 5.3 [green] Install the session tag plugin and `Auth` with `bearer` through `installSessionAuth` in `SessionAuth.kt`, as design §5 describes, with the shared refresh in `reAuthorizeOnResponse`. Add `SessionRefreshException` and map it in `toCommonNetworkError()`. Verify with C25-C31, C46 and C47 of 5.2 passing.
- [x] 5.4 [green] In `coreDataModule`, bind the app-wide scope, `DefaultSessionManager` as one single for `SessionManager`, `SessionStarter` and `AccessTokens`, the public client, and the signed-in client (design §3, §7). Verify with C40 of 5.2 passing.

## 6. Login, register and app wiring (`:feature:auth:data`, `:composeApp`)

- [x] 6.1 [scaffold] Add `KtorAuthRepository`, `NetworkError.toAuthError()` (`TODO()` bodies) and an empty `authDataModule` in `:feature:auth:data` (design §6). Verify with `./gradlew :feature:auth:data:compileKotlinIosSimulatorArm64 :feature:auth:data:compileAndroidMain`.
- [x] 6.2 [red] Write C32-C37 from tests.md in `:feature:auth:data` commonTest as `KtorAuthRepositoryTest` and `AuthErrorMappingTest`. Write C38 in `AppModulesTest` and C39 as `AuthClientAppModulesTest`, both in `:composeApp` commonTest. Add the fake `SessionStorage` override to `HttpLoggingAppModulesTest`. Delete `FixtureAuthRepositoryTest`.
- [x] 6.3 [green] Implement `KtorAuthRepository` and `toAuthError` (design §6), and bind the repository in `authDataModule` with the public client. Verify with C32-C37 of 6.2 passing.
- [x] 6.4 [green] Include `authDataModule` in `appModules` for every build. Delete the `fixture` package, `DebugSessionOverlay`, `DebugFixtureOverlay` and `AppBuildInfo` (design §7). Update the KDoc of `initKoin`: `isDebug` only turns on HTTP logging. Verify with C38 and C39 of 6.2 passing and `grep -rnE "FixtureAuth|InMemorySessionManager|DebugSessionOverlay|DebugFixtureOverlay|fixtureAuthModule" feature composeApp core` finding nothing.
- [x] 6.5 [acceptance-green] Make the acceptance tests of 1.1 pass. Verify with `./gradlew :core:data:testAndroidHostTest :core:data:iosSimulatorArm64Test :composeApp:testAndroidHostTest :composeApp:iosSimulatorArm64Test` passing.

## 7. Documentation

- [x] 7.1 [plain] Update `CLAUDE.md` (`AGENTS.md` and `CLAUDE.md` are one file through a symlink):
  - Tech stack: KSafe as the storage for the refresh token and the email.
  - Authentication: KSafe instead of "platform APIs, ask before adding a library"; no Ktor token cache to clear on logout; the two HTTP clients and which one a data source injects. Remove the bullets "Backend dependency" and "Temporary auth fixture".
  - Open Items: remove the body-based refresh token.
  - Current state: login, register, refresh and logout are real; debug builds need a running local backend.

  Verify by reading the changed sections.

## 8. Manual check against the local backend

Needs the local backend running with the base URLs from `local.properties`. Record the result in each task.

- [x] 8.1 [plain] Android emulator: register, log out, log in, close and restart the app (stays signed in with the same email), log out, restart (plain login). Then log in, stop the backend and restart: the splash ends and the board list opens with its load error. Then start the backend, log in, run `adb shell bmgr backupnow com.plcoding.cardiganapp` and check that it reports success, uninstall, install again and open: plain login without a banner.
  - Result: Done 2026-12-16 on an API 36 emulator with the debug build and the running local backend. All steps passed. The backend wasn't stopped, because it was already running for something else: the emulator refused connections to `10.0.2.2:8080` instead (`ConnectException` in the log), and the board list opened with its load error and the session kept. `bmgr backupnow` first failed with "Transport error" on the Google transport (no account on the emulator). It reported success on the local transport. The archive held only `files/profileInstalled`, the restore ran on the reinstall, and plain login showed without a banner.
- [x] 8.2 [plain] iOS simulator: the same steps as 8.1 up to the load error. Then start the backend, log in, delete the app, install it again: plain login without a banner.
  - Result: Done 2026-12-16 on an iPhone 17 simulator (iOS 26.5) with the debug build. All steps passed. For the stopped backend, a copy of the built app had its port changed to one without a server, installed over the signed-in app.
- [x] 8.3 [plain] Check where the session is stored. Android: the store file is under `no_backup/session` and contains none of the access token, the refresh token and the email in plain text, checked after a login and one restart (take the values from the debug HTTP log). iOS: the same for `Library/Application Support/session`, and the folder has the backup exclusion flag. On both, compare the files in the app's data folder before and after the login: outside the session folder, no new file holds KSafe data or a key, and no file contains one of the three values in plain text. Expected from the KSafe 3.3.2 source: on Android the Keystore holds the key that wraps the data key, and the wrapped data key is in the store file; on iOS the key is in the Keychain. Only Simulator builds can fall back to a key file, in a `*.simfallback` folder under `Application Support`, when the Keychain entitlement is missing; record it if that happens. Anything else that differs: stop and ask the user.
  - Result: Done 2026-12-16, after a register and one restart. Android: `no_backup/session/eu_anifantakis_ksafe_datastore_session.preferences_pb` has none of the values in plain text. It holds the wrapped data key, and the Keystore has the two `eu.anifantakis.ksafe.session` master keys. The only other new file is `files/profileInstalled` (AndroidX). iOS: the same for `Library/Application Support/session`, the folder's backup exclusion flag is set, and there is no `*.simfallback` folder. The other new files are `HTTPStorages` and Metal caches from the system. No file holds KSafe data outside the session folder or any of the three values.
- [x] 8.4 [plain] Check that release builds log no HTTP traffic (postponed from `mob-api-client` task 7.3): run `:androidApp:assembleRelease`, signed with the debug key, and an iOS Release build on the simulator, and try to log in on each. Plain HTTP is blocked on Android in release builds, so the login may fail there; the attempt is enough. Verify that logcat and the Xcode console show no `HTTP`-tagged or Ktor log lines.
  - Result: Done 2026-12-16. Android: the login failed with the connection banner, as expected with plain HTTP, and logcat has no `HTTP`-tagged or Ktor lines. It has one "SLF4J: no providers" warning, which carries no traffic. iOS: the Release build logged in, and the log has no `HTTP`-tagged or Ktor lines. Apple's own network debug log names the connection. `:androidApp:assembleRelease` fails without help since `mob-api-client`: `:core:data:prepareAndroidMainArtProfile` uses the output of `generateOpenApiDtos` without declaring it. The check used a Gradle init script outside the repo that adds the dependency; the build itself is not fixed.

## 9. Adversarial pass

- [x] 9.1 [adversary] Run mutation testing for `:core:data` and `:feature:auth:data` and look for inputs that break the session code, with the focus on refresh, restore, login and logout running at the same time. Check that the report has mutants in `SessionAuth.kt`. Verify that the passing tests are committed, every bug found is fixed, and the remaining survived mutations are listed with a reason.
- [x] 9.2 [scaffold] Record D17 in the artifacts and add the `rejectedToken` parameter to `AccessTokens.onRetryRejected`, without using it yet. Verify with the compile command of 3.1.
- [x] 9.3 [red] Write A28, A29 and C48-C50 from tests.md in `:core:data` commonTest, and adapt the tests and fakes that use `onRetryRejected` to the new parameter. Update the C23, C31, C44 and C46 entries' tests where tests.md changed.
- [x] 9.4 [green] Implement D17 in `DefaultSessionManager` and `SessionAuth.kt` (design §4, §5). Verify with all tests of `:core:data` passing.

## 10. Integration

- [ ] 10.1 [plain] Run `openspec validate mob-auth-connect --strict` and the full check from `.claude/tdd/project.md`, plus an `xcodebuild` build of `iosApp`. Verify all pass.
- [ ] 10.2 [plain] Run `./gradlew checkOpenApiSpec detekt ktlintCheck konsist duplicationCheck coverageDiff`. Verify all pass. `KSafeSecureStore` may show up as not covered (D13).

## Workflow follow-up

- `mob-boards-connect` does the first real check of the 401 path (D13).
- `mob-card-dnd-search-filter` uses the same checkout and also edits `appModules` (`InitKoin.kt`) and `AppModulesTest`. Apply the two changes one after the other. Once this change is applied, its manual checks need a running local backend to log in.
- Archive the change after review.
