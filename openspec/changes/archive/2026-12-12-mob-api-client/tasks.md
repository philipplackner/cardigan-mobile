# Tasks

## 1. Acceptance tests

- [x] 1.1 [acceptance-red] Write A01-A27 from tests.md. A01-A17 and A20-A27 go into `:core:data` commonTest as `ApiClientIntegrationTest` (MockEngine through `HttpClientFactory.create` and the helpers, spec-shaped `Problem`, `CurrentUserDto`, `LabelDto` and request DTO fixtures); A18-A19 go into `:composeApp` commonTest as `HttpLoggingAppModulesTest` (through `appModules(isDebug)`, with their own `@Serializable` fixtures instead of generated DTOs).

## 2. Build setup and contract

- [x] 2.1 [plain] Add the OpenAPI Generator Gradle plugin and Kermit (latest stable, pinned) to `gradle/libs.versions.toml`, and the plugin to `build-logic` dependencies. Verify with `./gradlew help` succeeding.
- [x] 2.2 [plain] Add the root convention plugin `com.plcoding.cardiganapp.convention.openapi.root` with `syncOpenApiSpec` and `checkOpenApiSpec` as design §5 describes, and apply it in the root `build.gradle.kts`. Verify by running: `syncOpenApiSpec` copies the snapshot byte for byte; `checkOpenApiSpec` passes on the fresh copy, fails with the sync hint after editing the copy, passes with the skip message when `cardigan.backend.dir` is removed from a temporary copy of `local.properties`; `syncOpenApiSpec` without the property fails naming it, and with a wrong directory fails naming the expected path.
- [x] 2.3 [plain] Run `./gradlew syncOpenApiSpec` and commit `api/openapi.json` on its own (`build(api): add the openapi spec copy from the backend`). Verify that `git diff --no-index` against the backend snapshot is empty.
- [x] 2.4 [plain] Add the convention plugin `com.plcoding.cardiganapp.convention.openapi` with `prepareOpenApiSpec` (copy without `enum` keywords) and generation as design §4 describes, and apply it to `:core:data`. Verify with `./gradlew :core:data:compileKotlinIosSimulatorArm64 :core:data:compileAndroidMain` succeeding, the generated DTOs under `core/data/build/generated/openapi/` in package `com.plcoding.cardiganapp.core.data.generated.dto`, `LabelDto.color` typed `String`, and `./gradlew detekt ktlintCheck konsist duplicationCheck` not reporting generated files. Repeat the two compile tasks with `cardigan.backend.dir` removed from a temporary copy of `local.properties`; both succeed and `syncOpenApiSpec` doesn't run.
- [x] 2.5 [plain] Add the `openapi drift` step to the PRISM commit gate in `.prism/prism.yml` (design §5). Verify with `./prism` reporting the step for a commit that touches `core/data/` and not for one that touches only presentation code. With a temporarily edited `api/openapi.json` and a staged change under `feature/labels/data/`, the commit gate fails and its output contains `run ./gradlew syncOpenApiSpec`; restore the file afterwards. Without `cardigan.backend.dir`, the gate passes and shows the skip message.
- [x] 2.6 [plain] Add the permanent rule from D14 to `.claude/tdd/project.md`: foundation changes without UI use integration tests (MockEngine in the data module, Koin wiring for module-level switches) as their acceptance level. In the same section, state that for such foundation changes the acceptance tests may use the public types the change adds to the module under test (they are the module's public interface). Verify by reading the section that defines the acceptance level.

## 3. Error codes and network error (`:core:domain`)

- [x] 3.1 [scaffold] Add `ApiErrorCode`, `FieldErrorCode` (both with `fromWire` = `TODO()`), `ApiFieldError`, `ApiProblem` and `NetworkError : DataError` in `core.domain.util` as design §1 names them. Verify with `./gradlew :core:domain:compileKotlinIosSimulatorArm64 :core:domain:compileAndroidMain`.
- [x] 3.2 [red] Write C01-C04 and C24 from tests.md in `:core:domain` commonTest as `ApiErrorCodeTest` and `FieldErrorCodeTest`.
- [x] 3.3 [green] Implement both `fromWire` functions (exact for top-level codes, trimmed and case-insensitive for field codes, D15) and remove their `@Suppress("UnusedParameter")`. Verify with the tests of 3.2 passing.

## 4. Problem and Retry-After parsing (`:core:data`)

- [x] 4.1 [scaffold] Add `parseProblem(body: String): ApiProblem?` and `parseRetryAfter(value: String?): Duration?` (both `TODO()`) and the `MAX_RETRY_AFTER` constant in `core.data.networking`. Verify with `./gradlew :core:data:compileKotlinIosSimulatorArm64 :core:data:compileAndroidMain`.
- [x] 4.2 [red] Write C05-C10 from tests.md in `:core:data` commonTest as `ProblemParsingTest` and `RetryAfterParsingTest`.
- [x] 4.3 [green] Implement `parseProblem` (strict, D16: JSON type check for `status`/`min`/`max` on the `JsonObject`, then the generated `Problem` DTO, design §2) and `parseRetryAfter` (1 to 86 400 seconds, D17), and remove their `@Suppress("UnusedParameter")`. Verify with the tests of 4.2 passing.

## 5. HTTP client and safe call helpers (`:core:data`, `:composeApp`)

- [x] 5.1 [scaffold] Add the `requestTimeout: Duration? = null` parameter to the helpers (design §2); add `HttpResponse.toNetworkError()` (`TODO()`), `HttpClientFactory.CONNECT_TIMEOUT`/`REQUEST_TIMEOUT`, the `logHttp` parameter of `create`, and `KermitHttpLogger` (`log` = `TODO()`). Add Kermit to `:core:data` and to `:composeApp` commonTest. The existing tests must still compile and pass. Verify with `./gradlew :composeApp:compileKotlinIosSimulatorArm64 :composeApp:compileAndroidMain`.
- [x] 5.2 [red] Write C11-C23 from tests.md: C11-C17 and C20 in `:core:data` commonTest as `ErrorResponseMappingTest` and `HttpTimeoutTest`; migrate `SafeCallIntegrationTest`, `PlatformSafeCallAndroidTest` and `NSErrorMappingTest` to the new error type for C18-C19; C21-C23 as `HttpLoggingTest`; update `CoreDataModuleIntegrationTest` and `AppModulesTest` to the `coreDataModule(logHttp)` signature.
- [x] 5.3 [green] Change the helper signatures to `Result<T, NetworkError>` (design §2) and update the Android and iOS `platformSafeCall` actuals to the new type; turn `coreDataModule` into `fun coreDataModule(logHttp: Boolean): Module` with `appModules(isDebug)` passing `isDebug`. Implement `toNetworkError` and wire it into `responseToResult`, map exceptions to `NetworkError(type)` on both platforms (including Ktor's `ConnectTimeoutException` and `SocketTimeoutException` as `REQUEST_TIMEOUT`, design §2), add the per-call timeout to the helpers. Remove the `@Suppress("UnusedParameter")` of the four helpers and the `@Suppress("RedundantSuspendModifier")` of `toNetworkError`. Verify with the tests of 5.2 for C11-C19 passing on Android host and iOS simulator.
- [x] 5.4 [green] Configure `HttpClientFactory`: `HttpTimeout` (15 s / 30 s / 30 s), `Json { ignoreUnknownKeys = true; explicitNulls = false }`, and with `logHttp` the Ktor `Logging` plugin at `LogLevel.ALL` through `KermitHttpLogger` (tag `HTTP`, debug severity, no redaction), and remove the `@Suppress("UnusedParameter")` of `create`. Verify with the tests of 5.2 for C20-C23 passing.
- [x] 5.5 [acceptance-green] Make the acceptance tests of 1.1 pass. Verify with `./gradlew :core:data:testAndroidHostTest :core:data:iosSimulatorArm64Test :composeApp:testAndroidHostTest :composeApp:iosSimulatorArm64Test` passing.

## 6. Documentation

- [x] 6.1 [plain] Update `CLAUDE.md`: add `checkOpenApiSpec` to the Commands table next to `syncOpenApiSpec`, describe the error path (`NetworkError` with status category, `ApiProblem`, `retryAfter`) under API contract in place of "isn't built yet", and remove the open items on the backend snapshot and on how ProblemDetail codes reach feature error types. Add Kermit's use for HTTP logging to the Monitoring section. Verify by reading the changed sections.

## 7. Integration

- [x] 7.1 [plain] Run `openspec validate mob-api-client --strict` and the full check from `.claude/tdd/project.md` (`./gradlew :androidApp:assembleDebug testAndroidHostTest iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64` plus `./gradlew -p build-logic :convention:test`). Verify both pass.
- [x] 7.2 [plain] Run `./gradlew checkOpenApiSpec detekt ktlintCheck konsist duplicationCheck coverageDiff`. Verify all pass and the coverage report leaves out the `generated` package.
- [ ] 7.3 [plain] Check that release builds don't log HTTP traffic: install `./gradlew :androidApp:assembleRelease` (signed with the debug key for the check) and an iOS Release-configuration build on the simulator, trigger one API call (against the local backend or with no server running), and confirm that logcat and the Xcode console show no `HTTP`-tagged or Ktor log lines. Verify by recording the result in the task.
  Deferred by the user: no code path calls the HttpClient yet; run this check in the first change that calls a real endpoint.

## Workflow follow-up

- Cross-repo: propose in cardigan-shared-specs that `api-conventions` "Changes within a version are additive" lists adding an enum value (D5).
- Archive the change after review.
