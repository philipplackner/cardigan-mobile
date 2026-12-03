# Proposal

## Why

The core modules hold the project's own utilities: `Result`, `UiText`, `ObserveAsEvents`, string resources and `collectAsStateWithLifecycle`. Nothing stops code from using the stdlib or library shortcut instead, such as `kotlin.Result`, `runCatching`, `collectAsState`, `println` or hardcoded text. Agents in particular reach for those shortcuts. detekt rules make `./gradlew detekt` report them. The backend and web clients get comparable rules in parallel.

## What Changes

- Built-in detekt rules switched on in `config/detekt/detekt.yml`, for production and test code:
  - `GlobalCoroutineUsage` (`GlobalScope.launch` / `async`) and `ForbiddenImport` of `kotlinx.coroutines.GlobalScope`, with a message pointing to a lifecycle-bound scope.
  - `ForbiddenMethodCall` with a project list: `runBlocking`, `runCatching` (both overloads), `collectAsState` (both overloads), `println` and `print`, each with a message that names the project's alternative. This list replaces detekt's default list for the rule.
- New custom rules in the `cardigan` rule set (`:tooling`):
  - `NoKotlinResult`: any use of `kotlin.Result`, in production and test code.
  - `ObserveEventsWithObserveAsEvents`: a composable collects a ViewModel's non-`StateFlow` flow without `ObserveAsEvents`. Production and test code.
  - `NoStringResourceInUiState`: a `<Name>State` or `<Name>Event` property typed `StringResource` or `PluralStringResource`. Production code only.
  - `HardcodedUiText`: string literals with letters in presentation production code. Some technical contexts are always allowed, and previews are skipped. The message says `stringResource()` inside a composable and `UiText.Resource` elsewhere. `UiText.DynamicString("…")` gets its own message. A rare non-localizable string is suppressed at the site with a one-line why comment.
- Existing code that breaks a rule is fixed in this change:
  - the 7 `runCatching` sites become try/catch of the specific exception
  - the `println` in `EmailRuleTest` is removed
  - stray technical literals become `const val` or are suppressed
  - `DebugSessionOverlay` text is suppressed
- The `kmp-ui-testing` skill no longer shows `runBlocking` in its test helper.
- Static analysis stays on demand. No gate changes.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `static-analysis`: new requirements for the utility-code rules listed above. The existing requirements stay unchanged.

## Impact

- **Code:** four rule classes in `tooling/src/main/kotlin/com/plcoding/cardiganapp/tooling/detekt/`, registered in `CardiganRuleSetProvider`, with tests in `tooling/src/test/...`. Rule entries in `tooling/src/main/resources/config/config.yml` (inactive by default) and `config/detekt/detekt.yml` (active, with includes and excludes).
- **App code:** small fixes in `feature/cards`, `feature/transfer`, `feature/boards`, `feature/auth` (test) and `composeApp`.
- **Build:** no new production dependency. `:tooling` tests get `dev.detekt:detekt-rules` at test runtime (decisions D20). The custom rules use detekt's analysis API, already on the `compileOnly` classpath through `detekt-api`. build-logic picks up the `ForbiddenMethodCall` and `GlobalCoroutineUsage` settings, because it shares `config/detekt/detekt.yml`.
- **Docs:** `.claude/skills/kmp-ui-testing/SKILL.md`.
- **Other repos:** `be-utility` (backend detekt) and `web-utility` (web ESLint) propose comparable rules. They share these decisions with this change:
  - the existing-violation policy (fix all)
  - suppression at the site with a why comment
  - the hardcoded-text rule for production code
  
  No code or contract is shared.
- **Shared specs:** this change implements and depends on no `cardigan-shared-specs` requirement.
