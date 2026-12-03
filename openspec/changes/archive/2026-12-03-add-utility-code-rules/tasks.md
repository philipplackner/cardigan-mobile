# Tasks

## 1. Fix existing runCatching and println use

- [x] 1.1 Replace the 7 `runCatching` calls with try/catch of the specific exceptions listed in design.md "Fixing existing code" (`CardDetailViewModel`, `JsonExportFileChecker` x2, `ExportFileName`, `ImportBoardViewModel`, `FilePicker.android.kt`, `BoardColumnParts`), keeping behavior unchanged. Verify `grep -rn runCatching --include='*.kt' core feature composeApp androidApp` finds nothing and the existing tests of those classes pass (`./gradlew testAndroidHostTest`).
- [x] 1.2 Remove the `println` from `feature/auth/domain/src/commonTest/.../EmailRuleTest.kt` and keep its assertion. Verify `./gradlew :feature:auth:domain:testAndroidHostTest` passes.
- [x] 1.3 Run the gates (`:androidApp:assembleDebug`, `testAndroidHostTest`, `iosSimulatorArm64Test`, `:composeApp:linkDebugFrameworkIosSimulatorArm64`) and verify all pass.

## 2. Built-in bans

- [x] 2.1 Add `coroutines>GlobalCoroutineUsage` (active), `style>ForbiddenImport` for `kotlinx.coroutines.GlobalScope` and `style>ForbiddenMethodCall` with the project's `methods` list and reasons to `config/detekt/detekt.yml`, as in design.md. First check the config key names against detekt 2.0.0-alpha.6's `default-detekt-config.yml`. Verify `./gradlew :tooling:test` still passes.
- [x] 2.2 Add acceptance tests in `tooling/src/test/kotlin/com/plcoding/cardiganapp/tooling/detekt/` that run detekt with the repo config over stub-backed temp source sets. They cover the scenarios of the spec requirements "Blocking and global coroutine calls are reported", "GlobalScope imports are reported", "runCatching is reported", "collectAsState is reported", "Console output is reported" and "Only the project's method bans apply". Verify with `./gradlew :tooling:test`.

## 3. NoKotlinResult

- [x] 3.1 Implement `NoKotlinResult` (`RequiresAnalysisApi`), register it in `CardiganRuleSetProvider`, and add `active: false` to `tooling/src/main/resources/config/config.yml` and `active: true` to `config/detekt/detekt.yml`. Verify it compiles with `./gradlew :tooling:compileKotlin`.
- [x] 3.2 Add `lintWithContext` tests with stub sources for every scenario of "kotlin.Result is reported" and "kotlin.Result message", and the "Not configured" case. Verify with `./gradlew :tooling:test`.

## 4. ObserveEventsWithObserveAsEvents

- [x] 4.1 Implement `ObserveEventsWithObserveAsEvents` (`RequiresAnalysisApi`) as design.md describes, register it, and add its default (`false`) and project (`true`) config. Verify with `./gradlew :tooling:compileKotlin`.
- [x] 4.2 Add `lintWithContext` tests with `ViewModel`, `Flow`/`StateFlow`/`SharedFlow` and `@Composable` stubs for every scenario of "One-time events are collected with ObserveAsEvents" and "ObserveAsEvents rule message". Verify with `./gradlew :tooling:test`.

## 5. NoStringResourceInUiState

- [x] 5.1 Implement `NoStringResourceInUiState` (PSI, import-based type check), register it, and add its default config and its project config with test source set `excludes`. Verify with `./gradlew :tooling:compileKotlin`.
- [x] 5.2 Add `lint` tests for every scenario of "Screen state and events hold no string resource IDs" and "String resource rule message", including an aliased import and a star import, plus an acceptance case showing a `commonTest` file is not reported. Verify with `./gradlew :tooling:test`.

## 6. HardcodedUiText

- [x] 6.1 Implement `HardcodedUiText` (PSI) with the text check, skips and three messages from design.md, register it, and add its default config and its project config (module `includes`, test source set `excludes`). Verify with `./gradlew :tooling:compileKotlin`.
- [x] 6.2 Add `lint` tests for every scenario of these requirements:
  - "Hardcoded UI text is reported in presentation code" (text check)
  - "Hardcoded text message depends on where it is"
  - "DynamicString with hardcoded text has its own message"
  - "Technical string contexts are allowed"
  - "Previews are skipped"
  - "Hardcoded text can be suppressed at the site"

  Add acceptance cases for the module and source set scope (a presentation `commonMain` path reported; `commonTest` and a `data` module path not reported). Verify with `./gradlew :tooling:test`.
- [x] 6.3 Run `./gradlew detekt` and resolve every `HardcodedUiText` finding in existing code as design.md describes:
  - technical literals become `const val`
  - `DebugSessionOverlay` and any other non-localizable text get `@Suppress("HardcodedUiText")` with a one-line why comment

  If real user-facing text without a resource shows up, stop and ask. Verify that `./gradlew detekt` reports no `HardcodedUiText` finding and that the gates pass.

## 7. Documentation

- [x] 7.1 Replace `runBlocking { getString(resource, *args) }` in `.claude/skills/kmp-ui-testing/SKILL.md` with a version that resolves the string inside the test's coroutine. Verify `grep -n runBlocking .claude/skills/kmp-ui-testing/SKILL.md` finds nothing.

## 8. Integration

- [ ] 8.1 Run `./gradlew detekt`, `./gradlew :tooling:test` and `./gradlew staticAnalysis`. Verify all pass with no findings.
- [x] 8.2 Positive control: add a temporary file `feature/labels/presentation/src/commonMain/kotlin/.../DetektProbe.kt` containing `Text("Probe")` in a composable, `LaunchedEffect(Unit) { viewModel.events.collect { } }` on a real ViewModel, `fun probe(): Result<Int> = Result.success(1)`, `runCatching { }` and `GlobalScope.launch { }`. Run `./gradlew :feature:labels:presentation:detekt` and verify that `HardcodedUiText`, `ObserveEventsWithObserveAsEvents`, `NoKotlinResult`, `ForbiddenMethodCall` and `GlobalCoroutineUsage` each report it. Repeat with the file under `src/commonTest` and verify `HardcodedUiText` does not report. Delete the file.
- [x] 8.3 Run the gates (`:androidApp:assembleDebug`, `testAndroidHostTest`, `iosSimulatorArm64Test`, `:composeApp:linkDebugFrameworkIosSimulatorArm64`) and `openspec validate add-utility-code-rules --strict`. Verify all pass.

## Workflow follow-up

- Archive the change after review, syncing the delta into `openspec/specs/static-analysis/spec.md`.
