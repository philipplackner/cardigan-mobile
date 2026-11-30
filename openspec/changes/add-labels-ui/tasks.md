# Tasks

## 1. Acceptance tests

- [x] 1.1 [acceptance-red] Write A01–A69 from tests.md: A01–A02 as `LabelsFlowUiTest` in `:composeApp` commonTest; A03–A43 and A62–A67 as `LabelsRootUiTest` in `:feature:labels:presentation` commonTest; A44–A61, A68 and A69 as `LabelPickerUiTest` in `:core:designsystem` commonTest. Shared fakes (`FakeLabelRepository`) go in the labels presentation module's test code and in `:composeApp`'s test fakes.

## 2. Setup

- [x] 2.1 [plain] Check in `core/domain/unicode/CaseFolding.txt` (Unicode 16.0.0, unchanged with its header) and register the hand-run task `generateCaseFoldingTable` in `core/domain/build.gradle.kts` that writes `core/domain/src/commonMain/kotlin/com/plcoding/cardiganapp/core/domain/text/CaseFoldingTable.kt` (C and F mappings, sorted source `IntArray` + parallel target array, `internal`). Run it and commit the output. Verify with `./gradlew :core:domain:generateCaseFoldingTable` producing the same file twice and `./gradlew :core:domain:compileKotlinIosSimulatorArm64` passing.
- [x] 2.2 [plain] Add `implementation(projects.core.domain)` to `core/designsystem/build.gradle.kts` (design.md §5). Verify with `./gradlew :core:designsystem:compileAndroidHostTestSources` passing.

## 3. Case folding (`:core:domain`)

- [x] 3.1 [scaffold] Add `fun caseFold(text: String): String = TODO()` in `core/domain/.../text/CaseFolding.kt`. Verify with `./gradlew :core:domain:compileAndroidHostTestSources` passing.
- [x] 3.2 [red] Write C01–C05 as `CaseFoldTest` and C06 as new cases in the existing `LabelOrderTest`, both in `:core:domain` commonTest.
- [x] 3.3 [green] Implement `caseFold` with binary search over the generated table, and switch `LabelOrder` to compare `caseFold(name)`; update its KDoc to drop the approximation note. Verify with the tests of 3.2 passing on Android host and iOS simulator, and the existing `:feature:boards` tests still passing.

## 4. Labels domain (`:feature:labels:domain`)

- [x] 4.1 [scaffold] Add `LabelRepository`, `LabelSaveError`, `LabelNameFieldError`, `LabelNameRules`, `LabelPlacement`, `findNameClash` and `LabelSaveError.mayHaveBeenStored()` with the signatures in design.md §2 and `TODO()` bodies. Verify with `./gradlew :feature:labels:domain:compileAndroidHostTestSources` passing.
- [x] 4.2 [red] Write C07 as `FindNameClashTest`, C08–C09 as `LabelPlacementTest` and C10 as `MayHaveBeenStoredTest` in `:feature:labels:domain` commonTest.
- [x] 4.3 [green] Implement `findNameClash` (via `caseFold`), `LabelPlacement` (via `LabelOrder`) and `mayHaveBeenStored` as design.md §2 describes. Verify with the tests of 4.2 passing.

## 5. Label picker and busy button (`:core:designsystem`)

- [x] 5.1 [scaffold] Add `LabelPickerOption`, `LabelPickerLoadState`, `LabelPickerContent` (empty composable body with the full parameter list), `filterLabelOptions` (`TODO()`) and `LabelPickerTestTags` in `components/labelpicker/`, plus the picker string resources (`label_picker_title`, `_manage`, `_search`, `_done`, `_footer`, `_load_failed` with a straight apostrophe, `_retry`, `_no_match`, `_empty_title`, `_empty_body`, `_go_to_labels`) with the copy from proposal.md. Verify with `./gradlew :core:designsystem:compileAndroidHostTestSources` passing.
- [x] 5.2 [red] Write C52 as `FilterLabelOptionsTest`, C50 and C53–C58 as `LabelPickerContentUiTest`, and C64 as `CardiganButtonUiTest`, all in `:core:designsystem` commonTest.
- [x] 5.3 [green] Implement `filterLabelOptions` (trim, `toNfc()`, `contains(ignoreCase = true)`) and `CardiganButton`'s indeterminate progress semantics while `isLoading`. Verify with C52 and C64 passing.
- [x] 5.4 [green] Implement `LabelPickerContent` without a container: phone layout (title, "Manage labels", search, rows, "Done") in the Phone window class, wide layout (search, rows, footer) otherwise; skeleton, error, empty, no-match and row states as design.md §5 lists; permanent "Find a label" accessible name; "Done" calls `onDismiss`. Add previews per state in light and dark next to the composable, shown in a `BottomSheet` or `Popover` there. Verify with C50 and C53–C58 passing, and every state checked against Figma frames 40:12415, 40:11522 and 40:13463 with `get_design_context`.

## 6. Labels data and DI (`:feature:labels:data`)

- [x] 6.1 [scaffold] Add `NotConnectedLabelRepository`, `RepositoryLabelSource` and `labelsDataModule` with `TODO()` bodies where they have logic. Verify with `./gradlew :feature:labels:data:compileAndroidHostTestSources` passing.
- [x] 6.2 [red] Write C11 as `NotConnectedLabelRepositoryTest` and C12 as `RepositoryLabelSourceTest` in `:feature:labels:data` commonTest.
- [x] 6.3 [green] Implement both classes, bind them in `labelsDataModule`, and remove `NotConnectedLabelSource`, its binding and its test cases from `:feature:boards:data` in the same commit. Verify with the tests of 6.2 passing and `:feature:boards:data` tests passing.

## 7. Labels page ViewModel (`:feature:labels:presentation`)

- [x] 7.1 [scaffold] Add `LabelsState`, `LabelUi`, `LabelDialog` (with `canSubmit` as `get() = TODO()`), `LabelsAction`, `LabelsViewModel` (state and `onAction` stubbed), the `toPalette()` / `toDomain()` color mappings and `labelsPresentationModule`, as design.md §4 names them. Add the page's string resources and `labels_count` plurals with the copy from proposal.md. Verify with `./gradlew :feature:labels:presentation:compileAndroidHostTestSources` passing.
- [x] 7.2 [red] Write C14–C41, C59–C63 and C65–C68 as `LabelsViewModelTest` in `:feature:labels:presentation` commonTest, with a `FakeLabelRepository` and a fake `ToastController`.
- [x] 7.3 [green] Implement loading, retry, refresh, the load generation counter for background reloads and writes, and the overlap rules (design.md §4, D20, D22). Verify with the load and refresh tests of 7.2 (C14–C22, C59–C61, C66) passing.
- [x] 7.4 [green] Implement the editor and delete dialogs: validation with live clash check, normalized payloads, server field errors, unchanged edit, placement, 404 handling, background reload after 409 and after a lost create, create from the load error state (`createdWhileUnloaded`), and the submit guards. Verify with all tests of 7.2 passing.

## 8. Labels page UI and navigation (`:feature:labels:presentation`, `:composeApp`)

- [x] 8.1 [scaffold] Add `LabelsRoot(onBack, viewModel)` and `LabelsScreen` (empty bodies with full parameter lists), `LabelsTestTags`, `LabelsRoute`, `labelsDestination(onBack)` and `navigateToLabels()` (`TODO()`). Verify with `./gradlew :feature:labels:presentation:compileAndroidHostTestSources` passing.
- [x] 8.2 [red] Write C42–C48 as `LabelsRootStatesUiTest` in `:feature:labels:presentation` commonTest, and C13 (`AppModulesTest`) and C49 (`LabelsNavigationUiTest`) in `:composeApp` commonTest.
- [x] 8.3 [green] Implement `LabelsScreen` and `LabelsRoot`: phone app bar and tablet/desktop header with count, rows, skeleton, empty and error states in `RefreshBox` with "Refreshing", the New/Edit and Delete dialogs with swatches and preview, accessibility labels and test tags. Add previews per state and window class next to the composables. Verify with C42–C48 passing, and every frame of Figma page 9:8 at phone, tablet and desktop checked with `get_design_context`.
- [x] 8.4 [green] Wire `labelsDestination` into `AppNavHost`, set `onLabelsClick = navController::navigateToLabels` in `App.kt`, give the sidebar Labels `NavItem` the Selected state on `LabelsRoute`, and add `labelsDataModule` and `labelsPresentationModule` to `initKoin`. Verify with C13 and C49 passing.
- [ ] 8.5 [acceptance-green] Make the acceptance tests of 1.1 pass. Verify with `./gradlew testAndroidHostTest iosSimulatorArm64Test` passing.

## 9. Adversarial pass

- [ ] 9.1 [adversary] Run mutation testing on `:core:domain`, `:feature:labels:domain` and `:feature:labels:presentation` and do the white-box adversarial pass, focusing on case folding, the load generation counter and the submit guards. Verify with the new tests passing and no surviving mutant left unexplained.

## 10. Integration

- [ ] 10.1 [plain] Run `openspec validate add-labels-ui --strict` and the full check from `.claude/tdd/project.md` (`./gradlew :androidApp:assembleDebug testAndroidHostTest iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64`). Verify both pass.
- [ ] 10.2 [plain] Run `./gradlew ktlintCheck staticAnalysis` and fix findings in the changed code. Verify both pass.

## Workflow follow-up

- `mob-labels-connect` replaces `NotConnectedLabelRepository` with the Ktor data source; until then the running app shows only the Labels page's load error state (D17).
- `mob-card-detail-ui` shows `LabelPickerContent` in its own `BottomSheet` / `Popover`, passes the full unfiltered label list with the query (no own search filter), uses the picker's strings and test tags, and wires "Manage labels" / "Go to Labels" to `navigateToLabels()`.
- Archive the change after review.
