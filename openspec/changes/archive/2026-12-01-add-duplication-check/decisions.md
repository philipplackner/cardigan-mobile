# Decisions: add-duplication-check

Confirmed with Philipp Lackner on 2026-12-01 (through the orchestrator session cardiganapp-6d, together with web-duplication).

**Workflow**: Plain (careful-planning) — build tooling; the behavior is running an external CLI and is checked by running the task by hand.

## Summary

Adds an on-demand Gradle task `duplicationCheck` that wraps the jscpd CLI installed on the machine. It checks that jscpd is usable, runs it at the project root with the root `.jscpd.json`, and on clones prints jscpd's report followed by guidance for an agent on how to triage each clone. Clones fail the task by default; a Gradle property downgrades them to warnings. jscpd errors always fail.

## Decisions

### D1 — Workflow
- **Question**: Test-first or plain workflow?
- **Decision**: Plain (`careful-planning` schema).
- **Alternatives**: Test-first for the pure parts (message text, mode decision, jscpd lookup).
- **Why**: Tooling around an external CLI; nothing worth a blind test plan. Decided once for mobile and web.
- **Depends on**: —

### D2 — Task name
- **Question**: What is the Gradle task called?
- **Decision**: `duplicationCheck`.
- **Alternatives**: `jscpd`, `cpd`.
- **Why**: Names what it checks, not the tool; matches the `ktlintCheck` style. (Web names its npm script `duplication`.)
- **Depends on**: —

### D3 — Plugin home
- **Question**: Where in build-logic does the task live?
- **Decision**: A new root convention plugin `DuplicationRootConventionPlugin` with a `DuplicationCheckTask` class, registered in build-logic and the version catalog and applied in the root `build.gradle.kts`.
- **Alternatives**: Register it inside `StaticAnalysisRootConventionPlugin`.
- **Why**: Same shape as coverage and mutation; keeps static analysis untouched.
- **Depends on**: D7

### D4 — Install check
- **Question**: What counts as "jscpd is installed and usable"?
- **Decision**: jscpd is found on the PATH and `jscpd --version` exits 0. Any version. Otherwise the task fails with a message that it needs jscpd and how to install it: `curl -fsSL https://jscpd.dev/install.sh | bash`.
- **Alternatives**: Also require a minimum version; PATH lookup only.
- **Why**: Decided once for mobile and web. Install hint is the user's own text; the installed jscpd is a native binary, not the npm package.
- **Depends on**: —

### D5 — Fixed invocation
- **Question**: How is jscpd invoked?
- **Decision**: Always at the project root with the root config passed explicitly: `jscpd -c <root>/.jscpd.json --exit-code <clone code> <root>`. No pass-through of extra arguments.
- **Alternatives**: Let jscpd discover the config itself; allow extra args.
- **Why**: Always root + root config (requirement). Passing `-c` explicitly makes a broken or missing config fail instead of being silently ignored. `--exit-code` gives clones their own exit code.
- **Depends on**: D8

### D6 — Warning/error switch
- **Question**: How is the switch set?
- **Decision**: Gradle property `duplication.failOnFindings`, set to `true` in `gradle.properties`, overridable per run with `-Pduplication.failOnFindings=false`. `true`: clones fail the task. `false`: clones are printed with the guidance and the task succeeds.
- **Alternatives**: A constant in build-logic.
- **Why**: Matches how the other tools take options (`-Pcoverage.minLine`, `-Pmutation.minScore`).
- **Depends on**: —

### D7 — When it runs
- **Question**: Where does the task run?
- **Decision**: On demand only. Not part of `staticAnalysis`, not a commit gate.
- **Alternatives**: Also in `staticAnalysis`; a commit gate.
- **Why**: Same as every other analysis tool here. Decided once for mobile and web.
- **Depends on**: —

### D8 — jscpd errors
- **Question**: In warning mode, does a jscpd failure that isn't about clones still fail the task?
- **Decision**: Yes. Only clone findings are downgraded; any other non-zero exit (broken or missing config, crash) fails the task in both modes.
- **Alternatives**: Warning mode never fails.
- **Depends on**: D6

### D9 — Threshold in the config
- **Question**: How are clones kept apart from errors, given `"threshold": 0` in `.jscpd.json`?
- **Decision**: Remove `"threshold": 0` from `.jscpd.json`; the task passes `--exit-code`. All other config settings stay unchanged. The change commits `.jscpd.json` (currently staged) with this edit.
- **Alternatives**: Keep the config and always override with `-t 100` on the CLI.
- **Why**: The config stays the single source of truth with no hidden override. Any clone is still a finding via `--exit-code`. Decided once for mobile and web.
- **Depends on**: D8

### D10 — Guidance message
- **Question**: What does the task print when there are clones?
- **Decision**: jscpd's own console output, then this text (shared with web, only the last sentence is repo-specific):

  > jscpd found duplicated code. Check each clone above and decide:
  > 1. Real duplication: a code smell or architectural problem. A future change to this code would have to be made in every copy, and someone would have to remember all of them. Remove it: extract the shared code and use it from every place.
  > 2. Intentional duplication: the copies only look alike and are expected to change independently. Only treat a clone as intentional once you and the user agree on it, or you are certain and say so in your summary. Then add the files of every copy to the "ignore" list in .jscpd.json so jscpd skips them from now on, and state why the duplication is intentional in your summary and in the commit message.
  > Before writing a new helper, look for existing utilities and shared files in the project that already cover this code, and use them instead. Shared code lives in :core:domain, :core:data, :core:presentation and :core:designsystem. Code that a second feature needs moves to core instead of being copied.

- **Alternatives**: Name only the core modules without the move rule.
- **Why**: Wording agreed across both repos; the hint reflects CLAUDE.md's rule that features never depend on each other.
- **Depends on**: D11

### D11 — Recording intentional clones
- **Question**: How is an intentional clone recorded so jscpd ignores it later?
- **Decision**: Add the files of every copy to the `"ignore"` list in `.jscpd.json`. No inline `jscpd:ignore` markers, no baseline file.
- **Alternatives**: Inline markers with a reason; a committed baseline.
- **Why**: Decided once for mobile and web.
- **Depends on**: —

### D12 — Spec and docs
- **Question**: Where are the requirements specified, and is the task documented in CLAUDE.md?
- **Decision**: New spec capability `duplication-check`. No CLAUDE.md changes.
- **Alternatives**: Add to `static-analysis`; document in CLAUDE.md's Tech Stack and Commands tables.
- **Why**: Each tool has its own capability. No docs was decided once for mobile and web.
- **Depends on**: —

### D13 — Up-to-date behavior
- **Question**: Can the task be up to date or cached?
- **Decision**: No. It runs jscpd on every invocation.
- **Alternatives**: —
- **Why**: Confirmed as part of the final summary.
- **Depends on**: —

## Facts

- jscpd 5.4.3 is installed at `~/.local/bin/jscpd` — source: `which jscpd`, `jscpd --version`
- With clones and `--exit-code 3`, jscpd exits 3; without it, it exits 1 like on errors — source: test run in the scratchpad
- `"threshold": 0` in the config wins over `--exit-code`: with clones the exit is 1. Without a threshold (or `-t 100`), the exit is 3 — source: test run in the scratchpad
- A broken `.jscpd.json` found by auto-discovery is silently ignored (exit 0, defaults used). Passed with `-c`, a broken or missing config exits 1 — source: test run in the scratchpad
- Running jscpd at the root today finds 2 clones: `ContentInsets.kt` in boards and labels presentation, and composeApp `AppFakes.kt` vs boards data `NotConnectedBoardDetail.kt` — source: `jscpd` at the repo root
- `CoverageDiffTask` already finds an external tool (`uvx`) on the PATH, fails with an install link, and runs it via `ExecOperations` — source: `build-logic/convention/src/main/kotlin/com/plcoding/cardiganapp/convention/CoverageDiffTask.kt`
- The configuration cache is on — source: `gradle.properties`
- Analysis tasks use the `verification` group — source: `StaticAnalysis.kt` (`STATIC_ANALYSIS_GROUP`)

## Out of scope

- Fixing the 2 clones jscpd finds today
- Tests for the task
- A minimum or pinned jscpd version
- CLAUDE.md documentation
- Inclusion in `staticAnalysis` or the commit gates
- Pass-through of extra jscpd arguments

## Deferred

None.
