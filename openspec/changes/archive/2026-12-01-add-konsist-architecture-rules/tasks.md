# Tasks

Every check is verified the same way: `./gradlew konsist` passes on the codebase, then a temporary violation (named in the task) makes it fail with a message that names the file or declaration, then the violation is removed. If a check flags existing code, fix that code in its own commit before committing the check (D14). Commit after each group once the gates pass (AGENTS.md: Git Workflow).

## 1. Shared helpers and scope integrity

- [x] 1.1 Add `KonsistScopes.kt` with the lazily built project scope, the module and source-set helpers from file paths, and `requireMatches`. Verify with `./gradlew :tooling:compileTestKotlin`.
- [x] 1.2 Pass the repository root as system property `cardigan.project.dir` to the `konsistTest` task in `tooling/build.gradle.kts`. Verify `./gradlew konsist` still runs only the Konsist checks and `./gradlew :tooling:test` still leaves them out.
- [x] 1.3 Add `ScopeIntegrityKonsistTest` with the source-sets-in-scope check and the `commonMain`/`commonTest` folder check (KMP modules found under `composeApp`, `core/*`, `feature/*/*`; fails clearly when the property is missing). Verify by temporarily adding a source set with no files (e.g. `jvmTest`) to the expected list, and by temporarily renaming `feature/labels/domain/src/commonTest`; both fail and name the source set or folder.

## 2. Domain rule

- [x] 2.1 Extend `DomainLayerKonsistTest` to forbid `kotlinx.serialization` imports and switch its empty check to `requireMatches`. Verify with a temporary `import kotlinx.serialization.Serializable` in a `:core:domain` file.

## 3. Typed results

- [x] 3.1 Add `TypedResultKonsistTest` for functions of domain `*Repository`/`*DataSource` interfaces, accepting `Result`, `EmptyResult` and `Flow`/`StateFlow`/`SharedFlow` of either, properties left out. Verify with temporary functions in a domain repository returning `List<Label>`, no return type and `Flow<List<Board>>`, each failing, and one returning `Flow<Result<List<Label>, DataError>>` passing.

## 4. Presentation imports

- [x] 4.1 Add `PresentationLayerKonsistTest` for feature presentation modules, `:core:presentation` and `:core:designsystem`. Verify with a temporary `import io.ktor.client.HttpClient` in `:feature:labels:presentation` and a temporary import of a `*.data` package.

## 5. Screen contract

- [x] 5.1 Add the screen state check to `ScreenContractKonsistTest` (data class, no `var`, no `MutableList`/`MutableMap`/`MutableSet`/`MutableStateFlow`/`Array` in body or constructor properties, only for `<Name>State` next to `<Name>ViewModel`). Verify with a temporary `var` in `LabelsState` and a temporary `MutableList` property in `BoardListState`; confirm `BoardLoadState` is not selected.
- [x] 5.2 Add the screen check to `ScreenContractKonsistTest` (no `*ViewModel` parameter, no `koinViewModel`/`viewModel` call in `@Composable *Screen` functions). Verify with a temporary `LabelsViewModel` parameter on `LabelsScreen` and a temporary `koinViewModel()` call in `BoardListScreen`.

## 6. Test package

- [x] 6.1 Add `TestPackageKonsistTest` with the name-based match per module (`UiTest` stripped before `Test`, one matching package enough, unmatched names skipped). Verify by temporarily moving `LabelsViewModelTest` into the `fakes` subpackage; the failure names the test and the expected package.

## 7. Integration

- [x] 7.1 Run `./gradlew staticAnalysis` and `./gradlew :tooling:test`; the Konsist part passes. Note any detekt or ktlint findings in the new files and fix them (`./gradlew :tooling:detekt`, `./gradlew :tooling:ktlintCheck`).
- [x] 7.2 Run the gates (`./gradlew :androidApp:assembleDebug testAndroidHostTest iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64`) if any production code was changed under D14, and confirm no Konsist check runs in them.
- [x] 7.3 Run `openspec validate add-konsist-architecture-rules --strict` and confirm it passes.

## Workflow follow-up

- Archive the change after review and sync the `static-analysis` delta into the main spec.
- When OpenAPI DTO generation is set up, settle the deferred DTO rules (decisions.md, Deferred).
