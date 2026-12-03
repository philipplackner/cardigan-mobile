# Artifact review (light): add-utility-code-rules

**Verdict:** Ready
**Reviewed:** 2026-12-03, schema `careful-planning`, repo kind `code`

| Pass | Blocker | Major | Minor |
|---|---|---|---|
| Testability | 0 | 1 | 3 |
| Security | 0 | 0 | 0 |
| Hidden assumptions | 0 | 0 | 1 |
| Design contract | 0 | 3 | 1 |

## Findings

### D1: The real-codebase run can't show that the rules work
**Severity:** major · **Status:** applied
**Location:** design.md > Risks / Trade-offs; tasks.md > 6.3, 8.1
**Current text:** "The acceptance run over the real codebase (`./gradlew detekt` passing after the fixes, with `ObserveAsEvents(viewModel.events)` in all Roots) checks the real types." / 6.3 "Verify that `./gradlew detekt` reports no `HardcodedUiText` finding"
**Failure scenario:** The `HardcodedUiText` `includes` globs (`'**/feature/*/presentation/src/**'`) don't match the path detekt 2.0.0-alpha.6 filters on (absolute vs relative to a base path), or `ObserveEventsWithObserveAsEvents` fails to resolve the real `androidx.lifecycle.ViewModel` supertype. Either rule then never fires, `./gradlew detekt` passes, and 6.3 and 8.1 are ticked as done. A passing run with zero findings proves nothing, and the stub-based tests can't catch either problem.
**Fix:** Add to tasks.md as 8.1a: "Positive control: add a temporary file `feature/labels/presentation/src/commonMain/kotlin/.../DetektProbe.kt` containing `Text("Probe")` in a composable, `LaunchedEffect(Unit) { viewModel.events.collect { } }` on a real ViewModel, `fun probe(): Result<Int> = Result.success(1)`, `runCatching { }` and `GlobalScope.launch { }`. Run `./gradlew :feature:labels:presentation:detekt` and verify that `HardcodedUiText`, `ObserveEventsWithObserveAsEvents`, `NoKotlinResult`, `ForbiddenMethodCall` and `GlobalCoroutineUsage` each report it. Repeat with the file under `src/commonTest` and verify `HardcodedUiText` does not report. Delete the file." In design.md, replace the Risks sentence with: "The acceptance run over the real codebase only shows the absence of findings. A temporary probe file in a real presentation module (task 8.1a) shows the real types and the `includes` paths are matched."

### D2: GlobalCoroutineUsage only covers `GlobalScope.launch` / `async`, with a fixed message
**Severity:** major · **Status:** applied with edits
**Location:** specs/static-analysis/spec.md > Blocking and global coroutine calls are reported; design.md > Built-in rules
**Current text:** "detekt SHALL report every call of `kotlinx.coroutines.runBlocking` and every use of `GlobalScope`"
**Failure scenario:** detekt 2.0.0-alpha.6's `GlobalCoroutineUsage` only visits `GlobalScope.launch` and `GlobalScope.async` by text (checked in the jar). Its message is fixed: "This use of GlobalScope should be replaced by `CoroutineScope` or `coroutineScope`." `someFlow.shareIn(GlobalScope, …)`, `with(GlobalScope) { launch { } }` or `GlobalScope.produce { }` aren't reported, so a test written from "every use" fails. D5's project message ("forbidden, use a lifecycle-bound scope") can't be set.
**Fix (pick one, both touch D4/D5, so the user decides):**
- (a) Narrow the spec to what the built-in rule does: "detekt SHALL report every call of `kotlinx.coroutines.runBlocking`, and every `GlobalScope.launch` and `GlobalScope.async` call, with detekt's own `GlobalCoroutineUsage` message." Record in decisions.md that the D5 message for `GlobalScope` isn't configurable.
- (b) Also enable `style>ForbiddenImport` with `imports: [{ value: 'kotlinx.coroutines.GlobalScope', reason: 'GlobalScope is forbidden. Use a lifecycle-bound scope.' }]`, and change the spec to "every import of `kotlinx.coroutines.GlobalScope` and every `GlobalScope.launch`/`async` call". A star import of `kotlinx.coroutines.*` still escapes the import check.

### D3: Spec checks only nested sealed subtypes, while D9 covers all sealed subtypes
**Severity:** major · **Status:** applied
**Location:** specs/static-analysis/spec.md > Screen state and events hold no string resource IDs; design.md > Nested-subtype check
**Current text:** "a property of a class named `<Name>State` or `<Name>Event`, or of a subtype nested in one"
**Failure scenario:** D9 says "including their sealed subtypes". A top-level `data class ShowError(val message: StringResource) : BoardEvent` in `BoardEvent.kt` (valid Kotlin for a sealed interface in the same package) isn't nested, so it isn't reported. Agents write this form often.
**Fix:** Spec: "…or of a class whose supertype list names such a `<Name>State` or `<Name>Event` class by simple name, nested or top-level." Add a scenario: "**WHEN** `BoardEvent.kt` declares top-level `data class ShowError(val message: StringResource) : BoardEvent` **THEN** the property is reported." design.md > Nested-subtype check: "A class counts when its supertype list names a class whose name ends in `State` or `Event`, for example `data class ShowError(...) : BoardEvent`, whether nested or not."

### T1: Escape sequences would count as letters
**Severity:** major · **Status:** applied
**Location:** design.md > `HardcodedUiText` in detail > 1. Text check
**Current text:** "The rule concatenates the literal parts (`KtLiteralStringTemplateEntry` and escape entries), ignoring `$x` and `${…}` entries. It reports only when the result contains a character with `Char.isLetter()` (D16)."
**Failure scenario:** The PSI text of the escape entry `\n` is the two characters `\` and `n`. An implementation that concatenates `.text` reports `"\n"` and `"\t"`, which the spec scenario "Values and separators" says must pass. `" "` would also be reported.
**Fix:** "The rule concatenates the literal parts: the text of each `KtLiteralStringTemplateEntry` and the **unescaped** value of each `KtEscapeStringTemplateEntry` (`unescapedValue`, so `\n` counts as a newline, not the letter `n`), ignoring `$x` and `${…}` entries. It reports only when the result contains a character with `Char.isLetter()` (D10)." Wrong implementation caught: one that uses `entry.text` for escape entries fails the `"\n"` scenario.

### T2: The return-type scenario's precondition is not exact
**Severity:** minor · **Status:** applied
**Location:** specs/static-analysis/spec.md > kotlin.Result is reported > Scenario: Return type
**Current text:** "a file without an import of the project's `Result` declares `fun parse(): Result<Int>`"
**Failure scenario:** A file in `com.plcoding.cardiganapp.core.domain.util` resolves `Result` to the project's type without any import, so a test placed there expects a finding that can't happen.
**Fix:** "**WHEN** a file outside `com.plcoding.cardiganapp.core.domain.util` that doesn't import the project's `Result` declares `fun parse(): Result<Int>`". Wrong implementation caught: one that decides by the import list alone instead of the resolved type.

### T3: No message scenario for a nested Event subtype
**Severity:** minor · **Status:** applied
**Location:** specs/static-analysis/spec.md > String resource rule message
**Current text:** "Each `NoStringResourceInUiState` finding SHALL have the message `'<Class>.<property>' exposes a string resource ID. Use UiText instead.`"
**Failure scenario:** For `BoardEvent.ShowError.message`, one implementer writes `'ShowError.message'`, another `'BoardEvent.ShowError.message'`. The design says simple name, the spec doesn't.
**Fix:** Add: "`<Class>` is the simple name of the class that declares the property." and the scenario "**WHEN** the rule reports `message` of `BoardEvent.ShowError` **THEN** the message is `'ShowError.message' exposes a string resource ID. Use UiText instead.`" Wrong implementation caught: one that uses the qualified name.

### T4: Type-resolved bans are described as covering every source set
**Severity:** minor · **Status:** applied with edits
**Location:** specs/static-analysis/spec.md > Blocking and global coroutine calls are reported, runCatching is reported, collectAsState is reported, Console output is reported, kotlin.Result is reported, One-time events are collected with ObserveAsEvents
**Current text:** "in production and test code of every analyzed module" / "in production and test code"
**Failure scenario:** A tester puts `runCatching { }` in `iosMain` and expects a finding. `ForbiddenMethodCall` and the two type-resolved custom rules are skipped there (D4).
**Fix:** Append to each of these requirements: "Source sets analyzed without type resolution (`iosMain`, `iosTest`) are not checked, see \"Type resolution where the platform allows it\"." Wrong implementation caught: none at runtime; it stops a wrong test from being written.

### A1: Only direct `viewModel.property` receivers are checked
**Severity:** minor · **Status:** applied with edits
**Location:** specs/static-analysis/spec.md > One-time events are collected with ObserveAsEvents
**Current text:** "it SHALL report a `collect`, `collectLatest`, `collectAsState` or `collectAsStateWithLifecycle` call on a `ViewModel` subclass property"
**Failure scenario:** The design only matches a receiver shaped `x.p`. `val events = viewModel.events; LaunchedEffect(Unit) { events.collect { } }` or `with(viewModel) { events.collect { } }` isn't reported. A tester reading the spec would expect a finding.
**Fix:** Add: "Only calls whose receiver is written as a property access on a `ViewModel` expression (`viewModel.events`) are checked. Collection through a local variable or a scope function receiver is not reported."

### D4: Wrong decision reference in the design
**Severity:** minor · **Status:** applied
**Location:** design.md > `HardcodedUiText` in detail > 1. Text check
**Current text:** "It reports only when the result contains a character with `Char.isLetter()` (D16)."
**Failure scenario:** D16 is the debug overlay. The text check is D10, so a reader following the reference lands on the wrong decision.
**Fix:** Replace "(D16)" with "(D10)". Covered by the T1 rewrite if that is applied.

## Trust boundaries

This change adds build-time static analysis only. It adds no runtime code path, network call, storage or user input.
- detekt config and rule jar on the build classpath: an attacker with repo write access could deactivate rules, but static analysis isn't a gate (D18), so this protects nothing today. No finding.
- `@Suppress("HardcodedUiText")`, also at file level: it can silence whole files without the why comment D15 asks for. This affects code quality, not security. No finding.

## Coverage

Read: decisions.md, proposal.md, specs/static-analysis/spec.md (all 17 requirements and their scenarios), design.md, tasks.md, `openspec/specs/static-analysis/spec.md`, `openspec/config.yaml`, `CLAUDE.md`, `config/detekt/detekt.yml`, `tooling/src/main/resources/config/config.yml`, `tooling/build.gradle.kts`, `DetektConventionPlugin.kt`, the detekt 2.0.0-alpha.6 default config entries for `ForbiddenMethodCall` and `GlobalCoroutineUsage`, and the `GlobalCoroutineUsage` bytecode. Checked by grep: existing Event classes, `StringResource` use, banned calls in `:tooling`, build-logic and `:androidApp`.
Not read: the `NoMockingLibraries` rule and test sources, the app files named in the "Fixing existing code" table, the `kmp-ui-testing` skill, and the detekt `ForbiddenMethodCall` and `PathFilters` implementations. The shared specs were not needed (no shared requirement is involved). No other active change.

## Applied changes

All nine findings were applied on 2026-12-03. D2 went with option (b), chosen by the user.

- `specs/static-analysis/spec.md`:
  - The GlobalScope part of "Blocking and global coroutine calls are reported" is narrowed to `GlobalScope.launch`/`async`. A new requirement, "GlobalScope imports are reported", has two scenarios (D2).
  - "Screen state and events hold no string resource IDs" now covers top-level subtypes, with a new scenario (D3).
  - The kotlin.Result return-type precondition is exact (T2).
  - The nested-subtype message is defined and has a scenario (T3).
  - The type-resolved requirements state the `iosMain`/`iosTest` exception (T4).
  - The ObserveAsEvents requirement limits the receiver to `x.property`, with a scenario for a local variable or scope function (A1).
  - Edits beyond the proposed text: D2 became a separate requirement, and the A1 and T4 wording for the ObserveAsEvents requirement was shortened, both to keep requirements under openspec's 500-character limit.
- `design.md`:
  - `ForbiddenImport` added to the YAML with the alpha.6 key `forbiddenImports` (checked in `default-detekt-config.yml`), plus a GlobalScope bullet (D2).
  - The text check uses `unescapedValue` and cites D10 (T1, D4).
  - The subtype check and the rule table now cover top-level subtypes (D3).
  - The Risks entry points to the probe task (D1).
- `proposal.md`: the built-in rule list includes `ForbiddenImport` (D2).
- `tasks.md`: new task 8.2 (positive control) and the old 8.2 renumbered to 8.3 (D1). Task 2.1 adds `ForbiddenImport` and 2.2 covers the new requirement (D2). No checkbox was changed.
- Contradiction with decisions.md: D4 names only `GlobalCoroutineUsage` and `ForbiddenMethodCall` as the built-in rules. This change now also uses `ForbiddenImport`, which the user accepted. decisions.md was not edited; update D4 if you want it to match.
- `openspec validate add-utility-code-rules --strict` passes.
- Verdict: Ready. No blocker was open and no finding was rejected.
