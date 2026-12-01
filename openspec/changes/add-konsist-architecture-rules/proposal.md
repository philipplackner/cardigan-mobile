# Proposal

## Why

The project's architecture rules (typed results from data sources, clean domain and presentation layers, MVI screen contracts, test placement) live only in AGENTS.md and the `kmp-*` skills. Today one Konsist check guards the domain layer; everything else relies on review. Turning the rules into Konsist checks lets `./gradlew konsist` find violations before they spread, in line with the backend and web clients that get the same rule categories in parallel.

## What Changes

- New Konsist checks in `:tooling`, run by `./gradlew konsist` and `./gradlew staticAnalysis`:
  - **Typed results**: every function of a `*Repository` or `*DataSource` interface in a domain package returns `Result`, `EmptyResult` or a `Flow` of either.
  - **Presentation imports**: presentation code imports nothing from `io.ktor` or `*.data` packages.
  - **Screen states**: every `<Name>State` paired with a `<Name>ViewModel` is an immutable data class.
  - **Screens**: `*Screen` composables take no ViewModel and don't obtain one.
  - **Scope integrity**: the Konsist scope covers every source set in use, every check fails when it matches zero files, and every KMP module has `commonMain` and `commonTest` folders.
  - **Test package**: a test named after a production class sits in that class's package.
- The existing domain check additionally forbids `kotlinx.serialization` imports.
- Existing code that a new check flags is fixed in this change. With the chosen rule shapes nothing is expected to break.
- Not in this change: DTO rules (deferred to the change that sets up OpenAPI DTO generation) and a ViewModel State/Action sibling rule (dropped).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `static-analysis`: the domain Konsist requirement also forbids `kotlinx.serialization`; new requirements for the architecture checks listed above.

## Impact

- Code: new Konsist test classes in `tooling/src/test/kotlin/com/plcoding/cardiganapp/tooling/konsist/`, a change to `DomainLayerKonsistTest`. Possibly `.gitkeep` files or small refactors if a check flags existing code.
- Build: the `konsistTest` task in `tooling/build.gradle.kts` passes the repository root as a system property for the folder check. The `konsist` task already picks up every class in the `konsist` package. No new dependency, no new gate.
- Other repos: the backend (`be-architectural-rules`) and web (`web-architectural-rules`) proposals cover the same rule categories; they share the workflow, the existing-violation policy and the source-set folder rule, but no code or contract.
- Shared specs: this change implements and depends on no `cardigan-shared-specs` requirement.
