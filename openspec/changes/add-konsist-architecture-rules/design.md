# Design

## Context

See proposal.md for the motivation and decisions.md for every rule shape.

- `:tooling` is a JVM module. Konsist checks live in `tooling/src/test/kotlin/com/plcoding/cardiganapp/tooling/konsist/` and run only through the `konsistTest` task, which includes `com/plcoding/cardiganapp/tooling/konsist/**`. The root `konsist` and `staticAnalysis` tasks (`StaticAnalysisRootConventionPlugin`) call it. Any new class in that package is picked up without build changes.
- Konsist 1.0.0-beta.1 runs on its own runtime classpath (`konsistTestRuntimeClasspath`) because it bundles a different Kotlin compiler than detekt. That stays as it is.
- Konsist parses source text. It has no type resolution, so type checks work on the type text written in the source.
- The only existing check, `DomainLayerKonsistTest`, filters `Konsist.scopeFromProject()` by module path and package and asserts its file list isn't empty.

## Goals / Non-Goals

**Goals:**
- One Konsist test class per rule area, sharing one scope and one set of path helpers.
- Failure messages that name the file, declaration and offending import, type or folder.

**Non-Goals:**
- Tests for the checks themselves (plain workflow, D1).
- Any change to the gates, the `konsist` task wiring or the dependencies.

## Decisions

### Layout

New files in `tooling/src/test/kotlin/com/plcoding/cardiganapp/tooling/konsist/`:

| File | Requirement |
|---|---|
| `KonsistScopes.kt` | shared `projectScope` (built once, lazily), source-set and module helpers, `requireMatches` empty-selection guard |
| `DomainLayerKonsistTest.kt` (changed) | domain imports, now with `kotlinx.serialization`; uses `requireMatches` |
| `TypedResultKonsistTest.kt` | repository and data source functions return typed results |
| `PresentationLayerKonsistTest.kt` | presentation imports |
| `ScreenContractKonsistTest.kt` | immutable screen states; screens take and obtain no ViewModel |
| `ScopeIntegrityKonsistTest.kt` | scope covers every source set; `commonMain`/`commonTest` folders |
| `TestPackageKonsistTest.kt` | test package placement |

Alternative considered: one class per requirement (9 classes). Grouping by area keeps related helpers together and still gives one test method per requirement, so a failure names the rule.

### Source sets and modules from file paths

A file's module is its project path before `/src/`, its source set the path segment after it. Main source sets end in `Main` or are `main`; test source sets end in `Test` or are `test`. This matches the existing check, which also filters by `projectPath`.

### Empty-selection guard

`requireMatches(ruleName, items)` fails with `<ruleName> matched nothing` when `items` is empty and returns them otherwise. Every check passes its selection through it before asserting. The existing `isNotEmpty()` assertion in the domain check is replaced by it.

### Typed results by resolved type name

Select interfaces named `*Repository` or `*DataSource` that are in a domain module (`core/domain`, `feature/*/domain`) or in a `*.domain` package, then their functions (not properties). Konsist has no type resolution, so the check resolves each written type name itself, in Kotlin's lookup order: a package-qualified name as written; an explicit import or import alias; a declaration with that name in the file's own package; a star import whose package holds that name (project declarations, or the known `kotlinx.coroutines.flow` types). Anything else would come from a default import such as `kotlin.Result`, or is unknown, and is rejected.

A function is accepted when its return type resolves to `com.plcoding.cardiganapp.core.domain.util.Result` or `EmptyResult`, or to `kotlinx.coroutines.flow.Flow`, `StateFlow` or `SharedFlow` whose single type argument resolves to one of those two. A function without a declared return type (implicit `Unit`) fails. `EmptyResult` is accepted by name rather than by expanding its alias.

### Presentation imports

Select every file whose module path is `feature/*/presentation`, `core/presentation` or `core/designsystem`, in any source set and whatever its package line says, so a missing or wrong package line can't hide a file. The domain check selects files the same way from `core/domain` and `feature/*/domain`. Fail on an import whose name is `io.ktor` or starts with `io.ktor.`, or that has a `data` package segment. Same matching style as the domain check.

### Screen states

Select classes named `<Name>State` in `*.presentation` packages for which the scope has a class `<Name>ViewModel` in the same package. Each must be a data class. Check both body properties and primary constructor property parameters: none may be `var`, and none may have a type whose outer name is `MutableList`, `MutableMap`, `MutableSet`, `MutableStateFlow` or `Array`.

### Screens

Select functions annotated `@Composable` whose name ends in `Screen`. Fail on a parameter whose type text ends in `ViewModel`, or on body text matching `\b(koinViewModel|viewModel)\s*[<(]`. The regex needs `<` or `(` so that a variable named `viewModel` doesn't match.

### Source sets in scope

Collect the source set of every file in the project scope. Fail for each of the seven source sets from D10 that is missing, naming it.

### commonMain and commonTest folders

Konsist sees only Kotlin files, so it can't see a folder that holds only `.gitkeep`. This check uses `java.io.File` on the repository root. The `konsistTest` task passes the root as the system property `cardigan.project.dir`, like `cardigan.detekt.config` for the rule tests. The KMP modules are `composeApp` plus every directory under `core/` and `feature/*/` that has a `build.gradle.kts`, so new modules are covered automatically. `androidApp` and `tooling` are not under those paths. The module list goes through `requireMatches` too.

Alternative considered: reading the includes from `settings.gradle.kts`. That means parsing Gradle Kotlin DSL text, which is more fragile than the folder layout the project rules already fix.

### Test package by name

Per module, collect the production declarations (classes, interfaces, objects, top level and nested) from its main source sets, keyed by simple name with their packages. For each test class in that module's test source sets whose name ends in `UiTest` or `Test`, strip the suffix (`UiTest` first). If the remaining name has production declarations, at least one of them must be in the test's package. The failure names the test and the expected packages. This also applies to `:tooling` and build-logic, because they are in the project scope.

## Risks / Trade-offs

- [The check resolves type names itself instead of with compiler type resolution] → It covers qualified names, imports, aliases, the same package and star imports. It doesn't follow type aliases of `Result` declared elsewhere, or a `Flow` star-imported from a package other than `kotlinx.coroutines.flow`; those show up as named failures.
- [Konsist is beta and its API may change] → The version stays pinned in the version catalog; the checks use only basic declaration and import APIs.
- [The seven-source-set guard fails when a source set disappears from the whole repo (e.g. the last `androidDeviceTest` file is removed)] → Intended: the list is then updated on purpose.
- [The folder check depends on the system property] → It fails with a clear message when the property is missing instead of passing.
- [Checks of `*Screen` bodies by regex can match comments] → No such comment exists; a false positive shows up as a named failure and can be reworded.
- [The TDD path guard in `.claude/tdd/tdd.conf` protects `*/src/test/*`] → This change uses the plain schema and is applied with the normal apply workflow, so whoever implements it writes the checks directly.

## Migration Plan

No migration. If a check flags existing code during implementation, that code is fixed in its own commit (D14). Rollback is reverting the commits; nothing else depends on the checks.
