# Decisions: add-utility-code-rules

Confirmed with Philipp Lackner on 2026-12-03 (asked through the orchestrator session cardiganapp-04).

**Workflow**: Plain (careful-planning) — chosen once for the backend, web and mobile utility-rule changes; the rules still get unit tests in `:tooling`, as `NoMockingLibraries` has.

## Summary

detekt gets rules that make code use the project's own utilities instead of stdlib and library shortcuts. Built-in detekt rules, switched on in `config/detekt/detekt.yml`, ban `GlobalScope`, `runBlocking`, `runCatching`, `collectAsState`, `println` and `print`. Four new custom rules in the `cardigan` rule set ban `kotlin.Result`, require `ObserveAsEvents` for a ViewModel's event flows, keep string resource IDs out of screen state and events, and flag hardcoded UI text in presentation code. All existing code that breaks a rule is fixed or suppressed in this change.

## Decisions

### D1 — Workflow
- **Question**: Use the test-first workflow for this change?
- **Decision**: Plain (`careful-planning`). Each rule is still tested with its own unit tests in `:tooling`.
- **Alternatives**: Test-first (`careful-planning-tdd`).
- **Why**: Decided once for all three repos' utility-rule changes.
- **Depends on**: —

### D2 — Existing violations
- **Question**: How to handle existing code that breaks the new rules, given detekt fails on any finding and has no baseline?
- **Decision**: Fix everything in this change. No baseline.
- **Alternatives**: Suppress each existing site; add a baseline (would contradict the static-analysis spec).
- **Why**: Keeps the "no baseline" requirement.
- **Depends on**: —

### D3 — Source sets per rule
- **Question**: Which rules also apply to test source sets?
- **Decision**: Coroutine and Result rules (`GlobalScope`, `runBlocking`, `runCatching`, `kotlin.Result`), `println`/`print`, and the Compose rules (`collectAsState`, `ObserveAsEvents`) apply to production and test code. The UiText rules (string resource IDs in state/events, hardcoded UI text) apply to production code only.
- **Alternatives**: Also apply the UiText rules to tests.
- **Why**: Tests legitimately build `UiText.DynamicString("first")` for fakes and assertions.
- **Depends on**: —

### D4 — How the call bans are built
- **Question**: Built-in detekt rules or custom name-based rules for `GlobalScope`, `runBlocking`, `runCatching`, `collectAsState`, `println`, `print`?
- **Decision**: Built-in rules configured in `config/detekt/detekt.yml`: `GlobalCoroutineUsage` and `ForbiddenMethodCall`, with project messages. The project's `ForbiddenMethodCall` list replaces detekt's default list (the BigDecimal and `measureTimeMillis` entries are not carried over). `iosMain`/`iosTest` are not checked by the type-resolved rules; this gap is accepted.
- **Alternatives**: Custom name-based rules for every source set; built-in rules plus a name-based fallback for iOS.
- **Why**: Least code, exact matches. The replaced default list was shown to the user explicitly and accepted.
- **Depends on**: —

### D5 — Messages of the call bans
- **Question**: What should each ban tell the developer?
- **Decision**: `runCatching`: it swallows `CancellationException`; use try/catch with the specific exception. `runBlocking`: forbidden (tests use `runTest`). `GlobalScope`: forbidden, use a lifecycle-bound scope. `collectAsState`: use `collectAsStateWithLifecycle`. `println`/`print`: use a real logger (Kermit).
- **Alternatives**: A new catch helper in `:core:domain` that rethrows `CancellationException` (rejected, see D6).
- **Why**: Follows the user's original rule list.
- **Depends on**: D4, D6

### D6 — Replacement for runCatching
- **Question**: What replaces `runCatching`, and what does the message point to?
- **Decision**: Plain try/catch of the specific exception. No new utility.
- **Alternatives**: A new core helper that rethrows `CancellationException` and returns the project's `Result`.
- **Why**: All 7 existing sites are non-suspend parsing or a focus request.
- **Depends on**: —

### D7 — kotlin.Result rule
- **Question**: What exactly does the `kotlin.Result` rule flag?
- **Decision**: New custom rule `NoKotlinResult` (type-resolved): every type reference or call that resolves to `kotlin.Result` (for example `Result<T>`, `Result.success(…)`), in production and test code. The message points to `com.plcoding.cardiganapp.core.domain.util.Result`. The existing Konsist typed-result check stays.
- **Alternatives**: Explicit `import kotlin.Result` only (would catch almost nothing, since `kotlin.Result` is a default import).
- **Why**: The import-only form misses real use.
- **Depends on**: D3

### D8 — ObserveAsEvents rule
- **Question**: When does the events rule report a composable?
- **Decision**: New custom rule `ObserveEventsWithObserveAsEvents` (type-resolved): inside a `@Composable` function, collecting a property of a `ViewModel` subclass whose type is a `Flow` or `SharedFlow` but not a `StateFlow` is reported. Covered: `collect`, `collectLatest`, `collectAsState`, `collectAsStateWithLifecycle`, including inside `LaunchedEffect`. Passing the flow to `ObserveAsEvents(…)` is the allowed way. Production and test code.
- **Alternatives**: Name-based: any collection of `<x>.events`.
- **Why**: Independent of naming.
- **Depends on**: D3

### D9 — String resource IDs in state and events
- **Question**: Where does the rule look for `StringResource` / `PluralStringResource` that a ViewModel exposes?
- **Decision**: New custom rule `NoStringResourceInUiState`: direct properties of classes named `<Name>State` or `<Name>Event`, including their sealed subtypes. A property counts when it is typed `StringResource` or `PluralStringResource`, nullable or not, or uses one as a generic type argument (e.g. `List<StringResource>`). Production code only. Types referenced from those properties are not followed, so `AuthFieldMessage` in `RegisterState` stays.
- **Alternatives**: Also follow referenced project types; also check the ViewModel's public API.
- **Why**: The user wants direct State/Event properties checked. The hardcoded-text rule (D10) covers the rest of the purpose.
- **Depends on**: D3

### D10 — Hardcoded UI text rule
- **Question**: How does the new rule find hardcoded strings in presentation code?
- **Decision**: New custom rule `HardcodedUiText`. It flags every string literal whose literal parts contain at least one letter in any script. That includes templates with fixed words (`"$count cards"`). `"$name"`, `""`, `":"`, `"\n"` and `"-$x"` pass. Production source sets only. The message depends on where the literal is:
  - inside a `@Composable` function: use `stringResource(Res.string.…)`
  - anywhere else (ViewModels, mappers, UI models): use `UiText.Resource`
- **Alternatives**: Only known text sinks (composable calls, State/Event/*Ui constructors, `DynamicString`).
- **Why**: Catches text wherever it hides. The user wants hardcoded text in presentation code to go through string resources, except rare non-localized strings, which are suppressed.
- **Depends on**: D3

### D11 — Modules of the hardcoded-text rule
- **Question**: Which modules does `HardcodedUiText` check?
- **Decision**: All five `:feature:*:presentation` modules, `:core:presentation`, `:core:designsystem` and `:composeApp`.
- **Alternatives**: A subset.
- **Why**: Design system components must never bake in text.
- **Depends on**: D10

### D12 — Allowed technical contexts
- **Question**: Which technical string contexts does `HardcodedUiText` always allow without `@Suppress`?
- **Decision**: All four:
  - `const val` initializers and annotation arguments
  - `key`, `contentType` and `testTag` arguments
  - `error`, `require` and `check` messages
  - the `label` argument of Compose animation APIs (`androidx.compose.animation`)
- **Alternatives**: Fewer contexts.
- **Why**: These are developer-facing or technical, not copy.
- **Depends on**: D10

### D13 — DynamicString literals
- **Question**: How do the `DynamicString` literal check and the hardcoded-text rule relate, and which arguments count as hardcoded?
- **Decision**: One rule, `HardcodedUiText`. A plain literal, or a template with letters in its literal parts, passed to `UiText.DynamicString(…)` gets its own message: "Use UiText.Resource (or stringResource() in a composable). If the text can't be localized, pass it as a plain String and suppress." Variables and templates without letters in their literal parts pass.
- **Alternatives**: Two separate rules; only plain literals count (templates pass).
- **Why**: The original "use a plain String" fix would itself be a hardcoded-text finding.
- **Depends on**: D10

### D14 — Previews
- **Question**: Do the UiText rules skip previews?
- **Decision**: `HardcodedUiText` skips `*Preview.kt` and `*Previews.kt` files, and every function annotated `@Preview` (with everything inside it) wherever it lives.
- **Alternatives**: Check previews; only skip preview files.
- **Why**: Preview parameters are typed `UiText` or `String`, so sample text needs a literal there. About 90 sample strings sit in `@Preview` functions inside normal files.
- **Depends on**: D10

### D15 — Suppressing a non-localizable string
- **Question**: How is a rare non-localizable string marked as allowed?
- **Decision**: `@Suppress("HardcodedUiText")` on the smallest declaration or expression, with one short comment line saying why the text isn't localized.
- **Alternatives**: Plain `@Suppress` without a comment.
- **Why**: Decided once for mobile and backend.
- **Depends on**: D10

### D16 — Debug session overlay
- **Question**: How is the text in `DebugSessionOverlay` ("Expire session", "Log out") handled?
- **Decision**: Suppress it at the site, as D15 describes.
- **Alternatives**: Add two string resources.
- **Why**: It's debug-only, not in Figma, and the change that binds real auth deletes it.
- **Depends on**: D15

### D17 — Skill example
- **Question**: Update the `kmp-ui-testing` skill, which shows `runBlocking { getString(resource, *args) }` in a test helper?
- **Decision**: Update the skill in this change so the example no longer uses `runBlocking`.
- **Alternatives**: Leave it for a follow-up.
- **Why**: Agents copy skill examples.
- **Depends on**: D3, D4

### D18 — On demand, no gate change
- **Question**: (Settled by the existing spec.) Do the new rules change when static analysis runs?
- **Decision**: No. detekt stays on demand and is not a gate. The static-analysis spec gets a delta for the new rules.
- **Alternatives**: —
- **Why**: Existing requirement "Static analysis stays on demand".
- **Depends on**: —

### D19 — Preview-only sample helpers
- **Question**: How are the ~120 sample strings in ~40 private sample composables in `:core:designsystem` handled, which only `@Preview` functions call but which aren't annotated `@Preview`? (Found while implementing task 6.3.)
- **Decision**: `HardcodedUiText` also skips private functions and properties of a file that only `@Preview` functions use, directly or through other such helpers.
- **Alternatives**: `@Suppress` on each helper; move the samples into `*Previews.kt` files; mark the helpers another way.
- **Why**: Same reason as D14. No annotations or file moves in app code.
- **Depends on**: D14

### D20 — detekt's built-in rules in the tooling tests
- **Question**: The acceptance tests for the built-in bans need detekt's built-in rule classes at test runtime, which `:tooling` doesn't have. Add them? (Found while implementing task 2.2.)
- **Decision**: Add `dev.detekt:detekt-rules` (the pinned detekt version) as `testRuntimeOnly` in `:tooling`, through the version catalog.
- **Alternatives**: Only `detekt-rules-style` and `detekt-rules-coroutines`; no dependency and no acceptance tests for the built-in bans.
- **Why**: Test-only, same version as the rest of detekt; the tests then run real detekt with the repo config.
- **Depends on**: D4

## Facts

- detekt is `2.0.0-alpha.6`. `ForbiddenMethodCall` (style), `ForbiddenImport` (style) and `GlobalCoroutineUsage` (coroutines) exist and are inactive by default. The default `ForbiddenMethodCall` list contains `kotlin.io.print`, `kotlin.io.println`, two `BigDecimal` constructors and `measureTimeMillis`. — source: `detekt-core-2.0.0-alpha.6.jar` `default-detekt-config.yml`
- `iosMain`/`iosTest` are analyzed without type resolution; `commonMain`, `androidMain`, Android host tests and JVM code with it (16 Kotlin files in iOS source sets). — source: `openspec/specs/static-analysis/spec.md`, file count
- The `cardigan` rule set currently holds only `NoMockingLibraries`; it is inactive by default in `tooling/src/main/resources/config/config.yml` and activated in `config/detekt/detekt.yml`. build-logic runs without the `cardigan` rule set but with `config/detekt/detekt.yml`. — source: `tooling/`, `config/detekt/detekt.yml`
- Existing `runCatching` sites (7): `CardDetailViewModel.kt:503`, `JsonExportFileChecker.kt:18` and `:27`, `ExportFileName.kt:20`, `ImportBoardViewModel.kt:210`, `FilePicker.android.kt:56`, `BoardColumnParts.kt:299`. — source: grep
- Existing `println`: `feature/auth/domain/src/commonTest/.../EmailRuleTest.kt:175`. No `print`, `GlobalScope`, `runBlocking`, `collectAsState` or `kotlin.Result` use in the app modules. — source: grep
- `UiText.DynamicString("…")` literals: `BoardListScreenPreviews.kt` (skipped as preview file), and tests (out of scope for UiText rules). — source: grep
- Non-const, non-annotation literals with letters in presentation production code outside previews: navigator name comparisons in `composeApp/.../shell/AppShell.kt` (`"dialog"`, `"navigation"`), `DebugSessionOverlay.kt` text, `"wt"` in `SaveExportActivity.kt`, `"${context.packageName}.fileprovider"` in `FileSharer.android.kt`, `"$prompt "` (no letters in literal part) in `AuthLayout.kt`, animation labels in `Spinner.kt`/`Skeleton.kt`, `error(...)` messages in `AppTheme.kt`, lazy list `key = "…"` arguments, plus `@Preview` functions in normal files. — source: grep over presentation modules
- All 7 Roots already use `ObserveAsEvents(viewModel.events)`; ViewModels expose events as `Flow` from `Channel.receiveAsFlow()` and state as `StateFlow`. — source: grep
- `RegisterState.emailServerError: AuthFieldMessage?` wraps a `StringResource` through the `AuthFieldMessage` enum; no State/Event has a direct `StringResource` property. — source: `feature/auth/presentation/.../RegisterState.kt`, `AuthFieldMessage.kt`
- `.claude/skills/kmp-ui-testing/SKILL.md:198` uses `runBlocking { getString(resource, *args) }`. — source: grep
- Kermit is not a dependency yet. — source: grep for `kermit`
- The shared specs (`cardigan-shared-specs`) cover product behavior only; none covers lint or static analysis. — source: `openspec list --specs --store cardigan-shared-specs`

## Out of scope

- Adding Kermit (it is only named in the `println`/`print` message).
- A catch helper utility in the core modules.
- Type-resolved rule coverage for `iosMain`/`iosTest`.
- Carrying over detekt's default `ForbiddenMethodCall` entries (BigDecimal, `measureTimeMillis`).
- Following project types referenced from State/Event properties (`AuthFieldMessage` stays).
- Applying the UiText rules to test code.
- Making static analysis a gate.

## Deferred

- None.
