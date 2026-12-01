# Design

## Context

See proposal.md for the motivation and decisions.md for the settled choices (D1–D13). Relevant current state:

- Each analysis tool has its own convention plugin in `build-logic/convention/src/main/kotlin/`, registered in `build-logic/convention/build.gradle.kts` (`gradlePlugin.plugins`) and `gradle/libs.versions.toml` (`convention-*` ids), and applied in the root `build.gradle.kts`.
- `CoverageDiffTask` already runs an external CLI: it finds `uvx` with a private `findOnPath` helper, throws a `GradleException` with an install link when it's missing, and runs the tool through an injected `ExecOperations` with `isIgnoreExitValue = true`.
- The configuration cache is on, so the task can't touch `Project` at execution time.
- jscpd 5.4.3 behavior (tested): `--exit-code <n>` makes clones exit with `n`; `"threshold": 0` in the config overrides that with exit 1; a config passed with `-c` that is missing or broken exits 1.

## Goals / Non-Goals

**Goals:**
- A small, configuration-cache-safe task that runs jscpd exactly one way and maps its exit code to pass, warn or fail.

**Non-Goals:**
- Parsing jscpd's report. The task shows jscpd's own console output and only looks at the exit code.
- Validating `.jscpd.json` itself. jscpd does that when it gets `-c`.

## Decisions

### Plugin and task

`DuplicationRootConventionPlugin` (default package, like the other plugins) checks it is applied to the root project and registers `duplicationCheck` of type `DuplicationCheckTask` in group `verification`. Plugin id `com.plcoding.cardiganapp.convention.duplication.root`, catalog alias `convention-duplication-root`, applied in the root `build.gradle.kts`. Separate from `StaticAnalysisRootConventionPlugin` (D3, D7).

`DuplicationCheckTask` lives in `com.plcoding.cardiganapp.convention`, is abstract, gets `ExecOperations` injected, and has:
- `projectDir: DirectoryProperty` (`@Internal`), set to the root project directory.
- `failOnFindings: Property<Boolean>` (`@Input`).
- `doNotTrackState(...)` in the plugin, so it is never up to date and never cached (D13). Alternative: `outputs.upToDateWhen { false }`; `doNotTrackState` also says why in its reason string and keeps it out of the build cache.

### Reading the switch

The plugin reads `providers.gradleProperty("duplication.failOnFindings")`. Missing → `true`. `true`/`false` (ignoring case and surrounding whitespace) → that value. Anything else fails the build with a message naming the property and the allowed values, in the same spirit as `coverage.minLine` and `mutation.minScore`. `gradle.properties` gets `duplication.failOnFindings=true` (D6).

### Execution

1. Look up `jscpd` on the PATH. Missing → `GradleException` with the install message (D4).
2. Run `jscpd --version` with output captured and `isIgnoreExitValue = true`. Non-zero → same `GradleException`. An `ExecException` (the process can't start) is treated the same way.
3. Run `jscpd -c <root>/.jscpd.json --exit-code 42 <root>` with working directory `<root>`, output streamed to the build output, `isIgnoreExitValue = true` (D5).
4. Map the exit code:
   - `0` → success, nothing else printed.
   - `42` → print the guidance text (D10) via the task logger at warn level (shown at Gradle's default log level). Then `failOnFindings == true` → throw `GradleException("duplicationCheck found duplicated code. See the clones and guidance above.")`; `false` → succeed.
   - anything else → throw `GradleException` saying jscpd failed with that exit code and that its output is above, in both modes (D8).

The clone exit code is a named constant. 42 instead of 1 because 1 is jscpd's generic error code; 42 is not a code jscpd or the Rust runtime uses (a panic exits with 101).

The guidance text is one constant string in the task file, word for word as in the spec. It is printed after jscpd's report, so the agent reads the clones first.

### Shared PATH lookup

`findOnPath` moves from `CoverageDiffTask`'s companion to an `internal` top-level function in a new `ExecutableLookup.kt` in the convention package, and both tasks use it. Alternative: copy it into the new task, which is exactly the kind of duplication this change asks agents to remove.

### Config change

`.jscpd.json` loses `"threshold": 0` and is committed with this change; every other setting stays as staged (D9). `"reporters": ["console"]` stays, which is what the task streams.

## Risks / Trade-offs

- [The Gradle daemon started from Android Studio may have a different PATH than the terminal, e.g. without `~/.local/bin`] → The install-check message says jscpd must be on the PATH of the process running Gradle, so running from the terminal or restarting the IDE from a shell that has it is the fix. No extra lookup locations (D4 is PATH only).
- [A jscpd release changes exit codes or the `-c` / `--exit-code` options] → Any unexpected exit code fails the task with jscpd's own output visible, so a change shows up as a failure, not as a silent pass. No version pinning (out of scope).
- [Ignoring whole files in `.jscpd.json` for an intentional clone also hides future, unrelated clones in those files] → Accepted in D11.
- [The task fails on master right away because of the 2 existing clones] → It is on demand and not a gate (D7); fixing them is out of scope.

## Migration Plan

None. New on-demand task; nothing existing changes behavior. Rollback is reverting the commit.
