# Design

## Context

See proposal.md for the motivation and decisions.md (D1–D18) for every settled choice. The requirements are in `specs/static-analysis/spec.md`. Relevant current state:

- **detekt** `2.0.0-alpha.6`, with `buildUponDefaultConfig = true` and `config/detekt/detekt.yml` holding overrides only.
- **Where type resolution runs:**
  - Type-resolved tasks cover the Android compilations of KMP modules (`commonMain`, `androidMain`, `commonTest`, `androidHostTest`, `androidDeviceTest`) and the JVM code (`:tooling`, build-logic).
  - The plain `detekt` task of a KMP module analyzes the iOS source sets without type resolution. Rules that implement `RequiresAnalysisApi` are skipped there.
- **`:tooling`:**
  - It holds the `cardigan` rule set (`CardiganRuleSetProvider`, currently only `NoMockingLibraries`).
  - Its default config in `src/main/resources/config/config.yml` keeps every rule `active: false`.
  - `detekt-api` is `compileOnly` and brings `detekt-kotlin-analysis-api` (Kotlin Analysis API, `KaSession`) transitively, so type-resolved rules need no new dependency.
  - The tests use `detekt-test` (`lint`, `lintWithContext`) and `detekt-core`.
  - The acceptance tests run real detekt through `DetektProvider` with the repo config. Its path comes from the system property `cardigan.detekt.config`.
- **build-logic** uses `config/detekt/detekt.yml` without `:tooling`. `config.excludes: ['cardigan']` keeps the custom rule set's settings from failing config validation there. Built-in rule settings in the file apply to build-logic too.

## Goals / Non-Goals

**Goals:**
- Every rule in the spec reports exactly what the spec lists, with the exact messages.
- After the change, `./gradlew detekt` passes on the whole codebase.

**Non-Goals:**
- Type-resolved checks on `iosMain`/`iosTest` (accepted gap, decisions D4).
- Following types referenced from State/Event properties (D9).
- Any new utility, dependency or gate.

## Decisions

### Built-in rules in `config/detekt/detekt.yml`

```yaml
coroutines:
  GlobalCoroutineUsage:
    active: true

style:
  ForbiddenImport:
    active: true
    forbiddenImports:
      - value: 'kotlinx.coroutines.GlobalScope'
        reason: 'GlobalScope is forbidden. Use a lifecycle-bound scope.'
  ForbiddenMethodCall:
    active: true
    methods:
      - value: 'kotlinx.coroutines.runBlocking'
        reason: 'runBlocking blocks the thread. Use suspend functions, or runTest in tests.'
      - value: 'kotlin.runCatching'
        reason: 'runCatching catches CancellationException and breaks coroutine cancellation. Use try/catch with the specific exception.'
      - value: 'androidx.compose.runtime.collectAsState'
        reason: 'Use collectAsStateWithLifecycle instead of collectAsState.'
      - value: 'kotlin.io.println'
        reason: 'Use a real logger (Kermit) instead of console output.'
      - value: 'kotlin.io.print'
        reason: 'Use a real logger (Kermit) instead of console output.'
```

- **GlobalScope.** `GlobalCoroutineUsage` only reports `GlobalScope.launch` and `GlobalScope.async`, with detekt's fixed message. `ForbiddenImport` of `kotlinx.coroutines.GlobalScope` catches every other use and carries the D5 message. A star import of `kotlinx.coroutines.*` escapes the import check; accepted. `ForbiddenImport` has no default entries, so nothing else is banned.
- **Values without a parameter list.** A `value` without a parameter list matches every overload. That covers both `runCatching` overloads (with and without a receiver) and both `collectAsState` overloads (`Flow`, `StateFlow`).
- **The list replaces detekt's default.** Setting `methods` replaces the default list, so the BigDecimal and `measureTimeMillis` entries drop out (D4, spec "Only the project's method bans apply").
- **No `includes` or `excludes`.** The bans apply to every analyzed file: production, tests and build-logic (D3).
- **Exact rule config keys.** The keys come from detekt 2.0.0-alpha.6's default config (`methods` and `forbiddenImports` entries with `value` and `reason`). If the alpha takes a different shape, the implementer reads `default-detekt-config.yml` from `detekt-core` and follows it.
- **Rejected alternative.** `ForbiddenImport` for `kotlin.Result` would catch almost nothing, because `kotlin.Result` is a default import (D7).

### Custom rules in `:tooling`

All four rules live in `com.plcoding.cardiganapp.tooling.detekt` and are registered in `CardiganRuleSetProvider` next to `NoMockingLibraries`. Each one gets `active: false` in `tooling/src/main/resources/config/config.yml`. They have no options besides detekt's standard `active`, `includes` and `excludes`. Standard `@Suppress("<RuleId>")` applies. Each rule's KDoc says what it reports.

| Rule (class = id) | Type resolution | Rule's job | Scope from `detekt.yml` |
|---|---|---|---|
| `NoKotlinResult` | yes (`RequiresAnalysisApi`) | type references to `kotlin.Result`; calls whose resolved symbol is a member, companion member or extension with `kotlin.Result` as dispatch/extension receiver (`getOrNull`, `onSuccess`, `fold`, `Result.success`, …) | all files |
| `ObserveEventsWithObserveAsEvents` | yes | inside a `@Composable` function (or a lambda nested in one), calls named `collect`, `collectLatest`, `collectAsState`, `collectAsStateWithLifecycle` whose receiver is a property access `x.p`, where `x`'s type is a subtype of `androidx.lifecycle.ViewModel` and `p`'s type is a subtype of `kotlinx.coroutines.flow.Flow` but not of `kotlinx.coroutines.flow.StateFlow` | all files |
| `NoStringResourceInUiState` | no (PSI) | properties (constructor `val`/`var` and body properties) of classes whose name ends in `State` or `Event`, and of classes whose supertype list names such a class, nested or top-level | production only |
| `HardcodedUiText` | no (PSI) | string templates (see below) | presentation production code |

**Messages.** The exact message strings are in the spec. `ObserveEventsWithObserveAsEvents` uses the collected property's name. `NoStringResourceInUiState` uses the simple name of the declaring class and the property name.

**Type checks in `NoStringResourceInUiState` without type resolution.** A type reference counts when its simple name, or any type argument's simple name, recursively, is `StringResource` or `PluralStringResource` and that name resolves to `org.jetbrains.compose.resources`:
- an explicit import of that FQ name
- a star import of `org.jetbrains.compose.resources.*`
- a fully qualified reference

An import alias is followed. Running without type resolution keeps the rule working in `iosMain` too.

**Subtype check.** A class counts when its supertype list names a class whose name ends in `State` or `Event`, for example `data class ShowError(...) : BoardEvent`, whether nested or not.

### `HardcodedUiText` in detail

The rule visits each `KtStringTemplateExpression`.

1. **Text check.** The rule concatenates the literal parts: the text of each `KtLiteralStringTemplateEntry` and the **unescaped** value of each `KtEscapeStringTemplateEntry` (`unescapedValue`, so `\n` counts as a newline, not the letter `n`), ignoring `$x` and `${…}` entries. It reports only when the result contains a character with `Char.isLetter()` (D10).
2. **Skips.** The rule reports nothing when any of these holds:
   - **Preview file:** the file name ends in `Preview.kt` or `Previews.kt`.
   - **Preview function:** an enclosing named function is annotated `@Preview`. The rule matches by simple name or by `androidx.compose.ui.tooling.preview.Preview` / `org.jetbrains.compose.ui.tooling.preview.Preview`.
   - **Preview-only helper (D19):** an enclosing private function or property whose every reference in the file, matched by name, sits in a `@Preview` function or in another preview-only helper. Computed once per file as a fixpoint. A helper with no references is not preview-only.
   - **`const val`:** the template is the initializer of a `const val`.
   - **Annotation argument:** the template is inside a `KtAnnotationEntry`.
   - **`key`, `contentType` or `testTag`:** the template is a value argument named `key`, `contentType` or `testTag`, or a positional argument of a call named `testTag`.
   - **Developer message:** the template is the message argument of a call named `error`, `require` or `check`, as a direct argument or as the last expression of the lazy-message lambda.
   - **Animation label:** the template is a value argument named `label` of a call whose callee name is imported from a package under `androidx.compose.animation`.
3. **Message.** One of three, chosen in this order:
   - **DynamicString message:** the template is the direct argument of a call to `DynamicString` or `UiText.DynamicString`, and `DynamicString` resolves through the imports to `com.plcoding.cardiganapp.core.presentation.util.UiText` (same import logic as above).
   - **Composable message:** the nearest enclosing named function is annotated `@Composable`.
   - **Default message:** `UiText.Resource`.
4. **Findings.** One finding per template. The entity is the template expression.

The rule is PSI-only. Every skip is decided from syntax and imports, so it also runs on `iosMain`.

Trade-offs:
- A `testTag` call imported from elsewhere is skipped too.
- The composable message uses the nearest named function. A literal in an `onClick` lambda inside a composable therefore gets the composable message. That's acceptable: the fix still goes through a resource.

### Scope config in `config/detekt/detekt.yml`

```yaml
cardigan:
  NoMockingLibraries: … (unchanged)
  NoKotlinResult:
    active: true
  ObserveEventsWithObserveAsEvents:
    active: true
  NoStringResourceInUiState:
    active: true
    excludes: [<test source set globs>]
  HardcodedUiText:
    active: true
    includes:
      - '**/feature/*/presentation/src/**'
      - '**/core/presentation/src/**'
      - '**/core/designsystem/src/**'
      - '**/composeApp/src/**'
    excludes: [<test source set globs>]
```

- **Test source set globs.** These are the same seven globs as `NoMockingLibraries`' `includes`: `commonTest`, `androidHostTest`, `androidDeviceTest`, `iosTest`, `iosArm64Test`, `iosSimulatorArm64Test` and `src/test`.
- **Includes plus excludes.** detekt applies both, so `HardcodedUiText` covers exactly presentation production code. Its preview skips live in the rule, not in the config. That way the spec scenario "component next to a preview in the same file" holds.

### Fixing existing code (D2)

- **`runCatching` → try/catch of the specific exception.**

  | Site | Exception caught |
  |---|---|
  | `ExportFileName` | `IllegalArgumentException` from `Instant.parse` |
  | `JsonExportFileChecker` (JSON) | `SerializationException` |
  | `JsonExportFileChecker` (decode) | `CharacterCodingException` from `decodeToString(throwOnInvalidSequence = true)` |
  | `CardDetailViewModel` and `ImportBoardViewModel` (saved-state JSON) | `SerializationException` and `IllegalArgumentException` |
  | `BoardColumnParts` (`requestFocus`) | `IllegalStateException` |
  | `FilePicker.android.kt` | what the wrapped Android call documents |

  The implementer checks each call's documented exceptions. Behavior stays the same: the same inputs give null or fall back as before. Existing tests cover these paths and must stay green.
- **`println`** in `EmailRuleTest.kt:175` is removed. The timing assertion stays.
- **`HardcodedUiText` findings in existing code.**
  - Technical literals become `const val`: `AppShell`'s `navigatorName` comparisons (`"dialog"`, `"navigation"`), the `"wt"` mode in `SaveExportActivity`, and the file provider authority suffix in `FileSharer.android.kt`.
  - A technical literal that can't be a `const val` (for example a template) gets `@Suppress("HardcodedUiText")` with a why comment.
  - `DebugSessionOverlay` gets `@Suppress("HardcodedUiText")` on the composable, with a one-line comment saying it's a debug-only fixture (D16).
  - The implementer runs `./gradlew detekt` and handles every remaining finding the same way. Real user-facing text without a resource is not expected. If one shows up, stop and ask, since copy comes from Figma.

### Tests

Each rule gets tests in `tooling/src/test/kotlin/com/plcoding/cardiganapp/tooling/detekt/`, in the style of `NoMockingLibrariesTest` and `NoMockingLibrariesAcceptanceTest`. They cover every spec scenario.

- **PSI rules** (`HardcodedUiText`, `NoStringResourceInUiState`): `lint` on code strings, with the file name and path set where the rule depends on them (preview file names).
- **Type-resolved rules** (`NoKotlinResult`, `ObserveEventsWithObserveAsEvents`): `lintWithContext` with a `KotlinEnvironmentContainer`. Library types are minimal stub sources passed as extra dependency code, for example:
  - `package androidx.lifecycle; abstract class ViewModel`
  - `package kotlinx.coroutines.flow; interface Flow<out T>`, `StateFlow`, `SharedFlow`, `collect`
  - `package androidx.compose.runtime; annotation class Composable`

  So no Android or Compose artifacts are added to `:tooling`.
- **Built-in rule config:** acceptance tests run real detekt through `DetektProvider` with the repo config. They use `AnalysisMode` full, with stub sources in the temp project, laid out like source sets. They check:
  - `runBlocking`, `runCatching`, `collectAsState`, `println`, `print` and `GlobalScope` are reported in `commonMain` and `commonTest` paths
  - `measureTimeMillis` is not reported
  - the custom rules' `includes` and `excludes` work: `HardcodedUiText` reports in a `feature/x/presentation/src/commonMain` path, but not in `commonTest` or `feature/x/data`
  - suppression works

  If full analysis can't run in-process with stub sources, the config-level checks fall back to instantiating the built-in rules with the parsed repo config and `lintWithContext`.

  The built-in rule classes come from `dev.detekt:detekt-rules`, a `testRuntimeOnly` dependency of `:tooling` (D20). It is the only new dependency.

### Skill update (D17)

In `.claude/skills/kmp-ui-testing/SKILL.md`, the helper around line 198 resolves strings inside the test's coroutine (`runTest` / a suspend helper calling `getString`) instead of `runBlocking`.

## Risks / Trade-offs

- [detekt 2.0 is an alpha. `ForbiddenMethodCall` config keys or the Analysis API surface may differ from this design.] → The implementer checks the shipped default config and the `detekt-api` classes first, and follows them while keeping the spec's behavior.
- [Type-resolved rules skip `iosMain`/`iosTest`.] → Accepted (D4). The PSI rules (`HardcodedUiText`, `NoStringResourceInUiState`, `NoMockingLibraries`) still run there.
- [`HardcodedUiText` reports technical literals the allowlist doesn't know.] → They become `const val` or get a suppression with a reason. The rule's message names the suppression.
- [`NoKotlinResult` and the `runCatching` ban both fire on `runCatching { }.getOrNull()`.] → Intended and in the spec. One fix removes both.
- [Stub-based tests drift from the real libraries, or the `includes` globs don't match the paths detekt filters on.] → Stubs copy only the FQ names and the type relationships the rules read. The acceptance run over the real codebase only shows the absence of findings. A temporary probe file in a real presentation module (task 8.2) shows the real types and the `includes` paths are matched.
- [The new built-in bans also apply to build-logic.] → No current violation (build-logic uses `logger.lifecycle`). Intended by the spec.

## Migration Plan

No data or API migration. Rollback means removing the rule entries from `config/detekt/detekt.yml`. The fixes in app code are behavior-neutral and can stay.
