# Tasks

## 1. Config and shared helper

- [x] 1.1 Remove `"threshold": 0` from the root `.jscpd.json`, leaving every other setting unchanged; verify with `git diff .jscpd.json` that only that line changed and `jscpd -c .jscpd.json --exit-code 42 .` exits 42 on the current tree (2 known clones)
- [x] 1.2 Move `findOnPath` from `CoverageDiffTask` to an `internal` function in a new `build-logic/convention/src/main/kotlin/com/plcoding/cardiganapp/convention/ExecutableLookup.kt` and use it from `CoverageDiffTask`; verify `./gradlew coverageDiff -Pcoverage.modules=:core:domain` still runs (or still fails only with its own uv message when uv is missing)

## 2. Task and plugin

- [x] 2.1 Add `DuplicationCheckTask` in the convention package as described in design.md (install check, fixed jscpd invocation with `-c` and `--exit-code 42`, exit-code mapping, guidance text word for word from the spec, `failOnFindings` input); verify build-logic compiles with `./gradlew -p build-logic :convention:compileKotlin`
- [x] 2.2 Add `DuplicationRootConventionPlugin` (root-only check, reads and validates `duplication.failOnFindings` with default `true`, registers `duplicationCheck` in group `verification` with `doNotTrackState`), register it in `build-logic/convention/build.gradle.kts` and as `convention-duplication-root` in `gradle/libs.versions.toml`, apply it in the root `build.gradle.kts`; verify `./gradlew tasks --group verification` lists `duplicationCheck`
- [x] 2.3 Add `duplication.failOnFindings=true` to `gradle.properties`; verify `./gradlew duplicationCheck` on the current tree prints jscpd's 2 clones followed by the guidance text and fails

## 3. Manual verification of the spec scenarios

- [x] 3.1 Warning mode: `./gradlew duplicationCheck -Pduplication.failOnFindings=false` prints the clones and the guidance text and succeeds; running it twice in a row runs jscpd both times (no UP-TO-DATE / FROM-CACHE)
- [x] 3.2 No clones: temporarily add the 4 files of the 2 current clones to `"ignore"` in `.jscpd.json`, verify the task succeeds without guidance text, then revert the edit
- [x] 3.3 Errors fail in both modes: temporarily break `.jscpd.json` (invalid JSON), then temporarily rename it; verify both runs fail with `-Pduplication.failOnFindings=false`, then restore the file
- [x] 3.4 Install check: run with a PATH that has no jscpd (e.g. `env PATH=/usr/bin:/bin ./gradlew --no-daemon duplicationCheck`) and verify it fails with the install message `curl -fsSL https://jscpd.dev/install.sh | bash`
- [x] 3.5 Invalid switch value: `./gradlew duplicationCheck -Pduplication.failOnFindings=maybe` fails with a message naming the property and its allowed values
- [x] 3.6 Stays on demand: `./gradlew staticAnalysis --dry-run` and `./gradlew testAndroidHostTest --dry-run` don't list `duplicationCheck`

## 4. Gates and commit

- [x] 4.1 Run the gates (`:androidApp:assembleDebug`, `testAndroidHostTest`, `iosSimulatorArm64Test`, `:composeApp:linkDebugFrameworkIosSimulatorArm64`) and `./gradlew ktlintCheck detekt` for build-logic; all pass
- [x] 4.2 Commit `.jscpd.json`, build-logic, catalog, root build and `gradle.properties` as one commit, e.g. `build: add duplicationCheck task wrapping jscpd`; verify `git status` is clean for those files

## Workflow follow-up

- Archive the change after review, which creates `openspec/specs/duplication-check/spec.md`.
- Handling the 2 existing clones is a separate change.
