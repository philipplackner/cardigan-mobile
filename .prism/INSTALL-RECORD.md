# PRISM install record

Written by `install.py record` on 2026-12-07, from what the installer did and saw. PRISM 1.1.0+3029e4d0dc3c.
It is the answer to "why is it set up like this?" six months from now: every value below was detected, answered by a person, or measured. Nothing here was guessed.

## What was detected

Project type: **gradle-kotlin**

- `base_branch`: {"chosen": "master", "current": "23-prism-setup", "local_candidates": ["master"], "origin_head": null, "other_local": ["01-initial-project-setup", "02-system-prompt-and-skills", "03-openspec-init", "04-openspec-store-link", "05-openspec-config-setup", "06-openspec-careful-planning-schema", "07-mobile-scaffolding", "08-openspec-parallel-changes", "09-design-system", "10-import-export-chunk", "11-auth-boardlist-boardview-ui", "12-kover-setup", "13-pitest-setup", "14-test-suite-improvements", "15-unbiased-testing", "16-static-analysis-setup", "17-labels-card-ui", "18-duplication-rules", "19-architectural-rules", "20-utility-code-rules", "21-documentation-rules", "22-function-complexity-rules", "23-prism-setup", "add-auth-ui", "add-board-list-ui", "add-board-view-ui", "add-detekt-konsist", "add-labels-ui", "mob-card-detail-ui"], "seen_in": "refs/heads/master"}
- `every_module`: []
- `gradle`: {"catalog": "gradle/libs.versions.toml", "catalog_min_sdk": {"seen_in": "gradle/libs.versions.toml", "value": 26}, "convention_dirs": ["build-logic"], "convention_plugins": {}, "detekt_baselines": [], "detekt_configs": ["config/detekt/detekt.yml"], "editorconfigs": [".editorconfig"], "included_without_build_file": [":feature:$feature:domain", ":feature:$feature:data", ":feature:$feature:presentation"], "ktlint_baselines": [], "ktlint_cli": false, "marker": "build.gradle.kts", "modules": [{"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "androidApp/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "jvm", "kmp_targets": null, "konsist": null, "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":androidApp", "path": "androidApp", "source_sets": ["debug", "main"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": false}, {"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "tooling/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "jvm", "kmp_targets": null, "konsist": "tooling/build.gradle.kts", "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":tooling", "path": "tooling", "source_sets": ["main", "test"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": true}, {"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "composeApp/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "kmp", "kmp_targets": {"android": null, "android_host_tests": false, "ios": [], "jvm": []}, "konsist": null, "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":composeApp", "path": "composeApp", "source_sets": ["commonMain", "commonTest", "iosMain"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": false}, {"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "core/domain/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "kmp", "kmp_targets": {"android": null, "android_host_tests": false, "ios": [], "jvm": []}, "konsist": null, "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":core:domain", "path": "core/domain", "source_sets": ["androidMain", "commonMain", "commonTest", "iosMain"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": false}, {"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "core/data/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "kmp", "kmp_targets": {"android": null, "android_host_tests": false, "ios": [], "jvm": []}, "konsist": null, "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":core:data", "path": "core/data", "source_sets": ["androidHostTest", "androidMain", "commonMain", "commonTest", "iosMain", "iosTest"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": false}, {"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "core/presentation/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "kmp", "kmp_targets": {"android": null, "android_host_tests": false, "ios": [], "jvm": []}, "konsist": null, "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":core:presentation", "path": "core/presentation", "source_sets": ["commonMain", "commonTest"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": false}, {"agp_device_test_coverage": null, "agp_unit_test_coverage": null, "build_file": "core/designsystem/build.gradle.kts", "detekt": null, "detekt_baseline_setting": null, "detekt_build_upon_default_config": null, "detekt_source_src": null, "device_tests": false, "has_sources": true, "jacoco": null, "jacoco_xml": null, "kind": "kmp", "kmp_targets": {"android": null, "android_host_tests": false, "ios": [], "jvm": []}, "konsist": null, "kotlin": true, "kover": null, "ktlint": null, "min_sdk": null, "name": ":core:designsystem", "path": "core/designsystem", "source_sets": ["androidMain", "commonMain", "commonTest", "iosMain"], "spotless_ktlint": null, "spring_boot": null, "testcontainers": null, "unit_tests": false}], "not_included": ["feature/auth/data", "feature/auth/domain", "feature/auth/presentation", "feature/boards/data", "feature/boards/domain", "feature/boards/presentation", "feature/cards/data", "feature/cards/domain", "feature/cards/presentation", "feature/labels/data", "feature/labels/domain", "feature/labels/presentation", "feature/transfer/data", "feature/transfer/domain", "feature/transfer/presentation"], "root_build_file": "build.gradle.kts", "settings": "settings.gradle.kts", "wrapper": true}
- `harness`: {"by": "launcher", "chosen": "claude-code"}
- `notes`: [":feature:$feature:domain is in settings.gradle.kts but has no build file, so it is not a module.", ":feature:$feature:data is in settings.gradle.kts but has no build file, so it is not a module.", ":feature:$feature:presentation is in settings.gradle.kts but has no build file, so it is not a module.", "feature/auth/data holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/auth/domain holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/auth/presentation holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/boards/data holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/boards/domain holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/boards/presentation holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/cards/data holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/cards/domain holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/cards/presentation holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/labels/data holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/labels/domain holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/labels/presentation holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/transfer/data holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/transfer/domain holds build.gradle.kts but settings does not include it; it is in modules.ignore.", "feature/transfer/presentation holds build.gradle.kts but settings does not include it; it is in modules.ignore.", ":composeApp is Kotlin Multiplatform, but no target was recognised in its build file or convention plugins, so the build step runs its `assemble`, which also links any native binaries.", ":core:domain is Kotlin Multiplatform, but no target was recognised in its build file or convention plugins, so the build step runs its `assemble`, which also links any native binaries.", ":core:data is Kotlin Multiplatform, but no target was recognised in its build file or convention plugins, so the build step runs its `assemble`, which also links any native binaries.", ":core:presentation is Kotlin Multiplatform, but no target was recognised in its build file or convention plugins, so the build step runs its `assemble`, which also links any native binaries.", ":core:designsystem is Kotlin Multiplatform, but no target was recognised in its build file or convention plugins, so the build step runs its `assemble`, which also links any native binaries.", "Konsist is set up (tooling/build.gradle.kts); its tests run in the build and unit tests step, so they need no step of their own."]

## Every question, and who answered it

No question was open: detection answered everything.

## What landed

PRISM's, under `.prism/` and `./prism`, `./prism.cmd`: 44 placed.
Yours, changed only by appending lines that were absent: `.gitignore`, `.gitattributes`.

## The harness

Harness: **claude-code**

- MERGED `.claude/settings.json`
- PLACED `.prism/adapters/README.md`
- PLACED `.claude/agents/bug-reviewer.md`
- PLACED `.claude/agents/convention-reviewer.md`
- PLACED `.claude/agents/issue-validator.md`
- PLACED `.claude/agents/mutation-worker.md`
- PLACED `.claude/agents/security-reviewer.md`
- PLACED `.claude/agents/skip-checker.md`
- PLACED `.claude/agents/verify-audit.md`
- PLACED `.claude/skills/prism-burndown/SKILL.md`
- harness: claude-code `.prism/prism.yml`

## The on-ramp: what blocks from today

Manual install: no steps yet, so nothing was run and nothing blocks. Every gate is in place.

## Caveats

None: every proven step met every contract (`.prism/CONTRACTS.md`) it could be measured on.

## The doctor

Its last line: `PASS — 11 checks, 3 warnings.`

## What nothing checks

- No steps yet: no gate checks anything. Add steps in `.prism/prism.yml`.
- Coverage: prism.yml has no `coverage` section, so no floor is checked at push.

Every key of `.prism/prism.yml` is described in `.prism/CONFIG.md`.
