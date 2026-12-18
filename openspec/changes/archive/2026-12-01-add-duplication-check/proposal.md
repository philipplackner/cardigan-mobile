# Proposal

## Why

Duplicated code means a later change has to be made in every copy, and someone has to remember all of them. jscpd is already installed and configured in `.jscpd.json`, but there is no project command that runs it the same way every time and tells an agent what to do with the findings.

## What Changes

- New on-demand Gradle task `./gradlew duplicationCheck` that wraps the jscpd CLI installed on the machine. jscpd is not added as a dependency.
- The task first checks that jscpd is on the PATH and `jscpd --version` succeeds. If not, it fails and says how to install jscpd.
- It always runs jscpd at the project root with the root `.jscpd.json`, with no extra arguments.
- On clones it prints jscpd's report, then guidance for an agent: decide per clone whether it is real duplication (remove it) or intentional (record it in the `.jscpd.json` ignore list, with a reason), and reuse existing utilities in the core modules.
- Clones fail the task by default. The Gradle property `duplication.failOnFindings` (default `true` in `gradle.properties`) switches them to warnings. jscpd errors always fail.
- `.jscpd.json` is committed, without its `"threshold": 0` entry, so clone findings get their own exit code.

## Capabilities

### New Capabilities
- `duplication-check`: the on-demand duplication check command, its install check, its fail/warn switch, and the guidance it prints on findings.

### Modified Capabilities

None.

## Shared specs

This change is mobile build tooling. It implements and depends on no requirement of the `cardigan-shared-specs` reference. The web client gets the same wrapper as an npm script in its own repo (web-duplication), with the same guidance wording.

## Impact

- `build-logic`: a new root convention plugin and task, registered in `build-logic/convention/build.gradle.kts` and `gradle/libs.versions.toml`, applied in the root `build.gradle.kts`.
- `gradle.properties`: new `duplication.failOnFindings=true`.
- `.jscpd.json`: committed, `threshold` removed.
- Needs jscpd installed locally to run the task. No effect on the gates, `staticAnalysis`, or app code.
