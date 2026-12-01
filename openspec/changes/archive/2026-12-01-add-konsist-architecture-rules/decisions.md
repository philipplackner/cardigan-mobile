# Decisions: add-konsist-architecture-rules

Confirmed with the user on 2026-12-01. The orchestrator session (`cardiganapp-ab`) asked the questions and relayed the answers, so they could be merged with the backend's `be-architectural-rules` and the web client's `web-architectural-rules` proposals. Decisions marked "all repos" or "backend too" were made once for several repos.

**Workflow**: Plain (careful-planning). Decided once for all three repos ("Plain everywhere"). The new checks are themselves tests; they are verified by running `./gradlew konsist` on the real codebase and by trying a deliberate violation by hand.

## Summary

Add Konsist architecture checks to `:tooling`, run by `./gradlew konsist`: typed results on repository and data source interfaces, a stricter domain import rule, a presentation import rule, immutable screen states, screens without ViewModels, source set integrity and test package placement. DTO rules wait for DTO generation, and the ViewModel State/Action rule is dropped. Existing code that a rule flags is fixed in this change; with the chosen rule shapes nothing breaks today.

## Decisions

### D1 — Workflow
- **Question**: Test-first or plain workflow?
- **Decision**: Plain. All repos.
- **Alternatives**: test-first with fixture-based tests for every rule.
- **Why**: same as the existing Konsist check, which was a `[plain]` task in add-detekt-konsist.
- **Depends on**: —

### D2 — DTO rules
- **Question**: What happens to "classes in a DTO package are serializable data classes" and "every DTO is named *Dto and lives in a DTO package"?
- **Decision**: No DTO rules in this change. The change that sets up OpenAPI DTO generation decides them, once real generated names exist.
- **Alternatives**: forbid hand-written DTOs now; write both rules now, checking zero files.
- **Depends on**: —

### D3 — Typed results: scope
- **Question**: Which interfaces does "every repository function returns a typed result" cover?
- **Decision**: Interfaces named `*Repository` or `*DataSource` in domain packages. Every function returns `Result`, the `EmptyResult` type alias, or a Kotlin `Flow` of either (user's own words: "the result could be wrapped in a Kotlin Flow"). `Flow` subtypes (`StateFlow`, `SharedFlow`) count as `Flow`. Implementations are covered through their interface.
- **Alternatives**: `*Repository` only; also public functions of implementation classes in data.
- **Depends on**: —

### D4 — Typed results: properties
- **Question**: Are properties of those interfaces checked too?
- **Decision**: Functions only. `BoardRepository.boards` stays as it is.
- **Alternatives**: properties too, refactoring `BoardRepository.boards`.
- **Depends on**: D3

### D5 — Domain rule
- **Question**: Does this change touch the existing domain import check?
- **Decision**: It stays and additionally forbids `kotlinx.serialization` imports in domain code.
- **Alternatives**: keep it unchanged.
- **Depends on**: —

### D6 — Presentation rule
- **Question**: What may presentation code not import?
- **Decision**: Files in presentation packages of the feature presentation modules, `:core:presentation` and `:core:designsystem` import nothing from `io.ktor` and nothing from `*.data` packages. No database library entries, because the app has no database.
- **Alternatives**: also forbid `androidx.room`, `app.cash.sqldelight`, `androidx.datastore`.
- **Depends on**: —

### D7 — ViewModel State/Action rule
- **Question**: Which ViewModels need a sibling State and Action?
- **Decision**: The rule is dropped (user's own answer). The web proposal dropped it too.
- **Alternatives**: only ViewModels with `onAction`; every ViewModel with the three outliers fixed; every ViewModel with an allowlist.
- **Depends on**: —

### D8 — Screen states
- **Question**: Which state declarations must be immutable data classes, and what counts as immutable?
- **Decision**: Every `<Name>State` that has a `<Name>ViewModel` in the same package is a data class with no `var` property and no property typed `MutableList`, `MutableMap`, `MutableSet`, `MutableStateFlow` or `Array`.
- **Alternatives**: every `*State` in feature presentation; require persistent collections (new dependency).
- **Depends on**: —

### D9 — Screens take no ViewModel
- **Question**: How strict is "screen composables take no ViewModel"?
- **Decision**: No `@Composable` function named `*Screen` has a parameter whose type name ends in `ViewModel`, and none calls `koinViewModel()` or `viewModel()`.
- **Alternatives**: parameters only.
- **Depends on**: —

### D10 — Konsist scope integrity
- **Question**: What does "every supported source set exists" check?
- **Decision**: The Konsist project scope contains files from each source set in use: `commonMain`, `androidMain`, `iosMain`, `commonTest`, `androidHostTest`, `iosTest`, `androidDeviceTest`. In addition, every rule fails when it matches zero files (confirmed in the summary as going beyond the first-round pick). The backend gets the same scope guard.
- **Alternatives**: no unsupported source set folders; no empty-scope guard.
- **Depends on**: —

### D11 — commonMain and commonTest in every module
- **Question**: Must modules have certain source sets?
- **Decision**: Every KMP module (`:composeApp`, the core modules, the feature modules) has a `commonMain` and a `commonTest` folder, so no Gradle test run fails on a missing source set (user's words, given in the backend session and applied here). `:androidApp` and `:tooling` are out.
- **Alternatives**: also `:tooling`; all modules incl. a placeholder test in `:androidApp`.
- **Depends on**: D10

### D12 — When a source set exists
- **Question**: When does a source set count as existing?
- **Decision**: The folder exists on disk. A module without tests keeps `commonTest` with a `.gitkeep` file. Backend too.
- **Alternatives**: the folder holds at least one `.kt` file.
- **Depends on**: D11

### D13 — Test package
- **Question**: What form does "a test sits in the same package as the code it exercises" take?
- **Decision**: Name-based. A test class `FooTest` or `FooUiTest` whose subject class `Foo` exists in the production code of the same module sits in `Foo`'s package; if `Foo` exists in several packages, one match is enough. Test classes whose name matches no production class are not checked. The backend chose "package must exist in main" instead.
- **Alternatives**: every test file's package exists in production code (with a `fakes` exception); both.
- **Depends on**: —

### D14 — Existing violations
- **Question**: What happens when a new rule flags existing code?
- **Decision**: Fix the code in this change, in its own commit, so `./gradlew konsist` passes at the end. All repos.
- **Alternatives**: ask per case; leave it failing.
- **Depends on**: D3–D13

### D15 — Where it runs and is specified
- **Question**: (confirmed with the summary) How do the checks run and where are they specified?
- **Decision**: Only through `./gradlew konsist` and `./gradlew staticAnalysis`. No new gate, no new dependency. The requirements go into the existing `static-analysis` spec.
- **Depends on**: —

## Facts

- `:tooling` holds the only Konsist check, `DomainLayerKonsistTest`, run by the `konsistTest` task (wired to `./gradlew konsist`); it asserts its file list is not empty — source: `tooling/build.gradle.kts`, `tooling/src/test/kotlin/com/plcoding/cardiganapp/tooling/konsist/DomainLayerKonsistTest.kt`
- No DTO classes exist; OpenAPI generation and `api/openapi.json` are not set up — source: grep for `class \w+Dto`, `ls api`
- Every function of `BoardRepository`, `BoardDetailRepository`, `CardCreateRepository`, `CardRepository`, `LabelRepository`, `AuthRepository`, `BoardTransferRepository` and `RemoteBoardDataSource` returns `Result` or `EmptyResult` — source: domain module sources
- Domain code imports only `kotlinx.coroutines`, `kotlinx.datetime` and `kotlinx.cinterop` from kotlinx — source: grep of domain imports
- No presentation file imports `io.ktor` or a `*.data` package; presentation modules depend only on domain modules — source: grep, `feature/*/presentation/build.gradle.kts`
- All 10 screen states paired with a ViewModel are data classes with only `val` properties and read-only collection types — source: `*State.kt` in feature presentation modules
- No `*Screen` composable takes a ViewModel parameter — source: grep
- All 20 KMP modules have `commonMain` and `commonTest`; source sets in use are the 7 listed in D10 — source: `ls */src`
- 118 of 136 test files sit in a package that also exists in their module's production code; the rest are `fakes` helpers and three `:composeApp` flow tests, none of which the name-based rule checks — source: package comparison script

## Out of scope

- DTO rules (deferred, D2)
- The ViewModel sibling State/Action rule (dropped, D7)
- Making Konsist a gate; coverage or mutation runs for `:tooling`
- Database or storage library rules

## Deferred

- DTO naming and DTO package rules — settle before: the change that sets up OpenAPI DTO generation
