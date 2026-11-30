# Tasks

## 1. Acceptance tests

- [x] 1.1 [acceptance-red] Write A01–A64 from tests.md except A15b, A29b, A36b and A46 as `CardDetailRootUiTest` (Robot pattern) in `:feature:cards:presentation` commonTest, with the fakes tests.md names (`FakeCardRepository`, `FakeLabelSource`, `FakeToastController`, `FakeClock`) under `commonTest/.../fakes/`. Write A15b, A29b, A36b and A46 as `CardDetailBackUiTest` in `:feature:cards:presentation` androidDeviceTest, as in `BoardsGraphBackUiTest`.

## 2. Setup

- [x] 2.1 [plain] Check that `mob-labels-ui` has landed the stateless label picker, its strings and its skeleton-row tag in `:core:designsystem`, and the `LabelSource` binding. If it has not, stop and report to the user; do not build a picker here. Verify by naming the picker composable, the strings and the tag in the scaffold notes of 8.1.
- [x] 2.2 [plain] Add `libs.kotlinx.coroutines.core` and `libs.kotlinx.datetime` to `:feature:cards:presentation` commonMain, `libs.compose.uiTest` to its commonTest, and an androidDeviceTest source set set up as in `:feature:boards:presentation`. Add `:feature:cards:presentation` and `:feature:cards:data` to `:composeApp` if they are missing. Everything is already in the version catalog. Verify with `./gradlew :feature:cards:presentation:compileAndroidHostTestSources :feature:cards:presentation:compileTestKotlinIosSimulatorArm64`.

## 3. Multi-line text rule (`:core:domain`)

- [x] 3.1 [scaffold] Add `MultiLineTextError` (`InvalidCharacter`, `TooLong(max)`) in full and `validateMultiLineText(normalized, max)` with a `TODO()` body to `core/domain/.../text/TextRules.kt`. Verify with `./gradlew :core:domain:compileAndroidHostTestSources :core:domain:compileTestKotlinIosSimulatorArm64`.
- [x] 3.2 [red] Write C01–C04 from tests.md as `MultiLineTextRuleTest` in `:core:domain` commonTest.
- [x] 3.3 [green] Implement `validateMultiLineText`: invalid character first, then length in code points, per `text-length`. Verify with the tests of 3.2 passing.

## 4. Cards domain (`:feature:cards:domain`)

- [x] 4.1 [scaffold] Add `CardDetail` (with a `displayId` getter stub), `CardUpdate`, `CardRepository`, `CardLoadError`, `CardSaveError` (with `InvalidFields(title, description, hasUnknownRule)`), `CardDeleteError` and `CardRules` in full, plus `validateCardTitle` and `validateCardDescription` with `TODO()` bodies, as design.md shows. Verify with `./gradlew :feature:cards:domain:compileAndroidHostTestSources :feature:cards:domain:compileTestKotlinIosSimulatorArm64`.
- [x] 4.2 [red] Write C05–C08 from tests.md as `CardRulesTest` and `CardDetailTest` in `:feature:cards:domain` commonTest.
- [x] 4.3 [green] Implement `displayId`, `validateCardTitle` (normalize, then `validateName` with 200) and `validateCardDescription` (normalize multi-line, then `validateMultiLineText` with 10,000). Verify with the tests of 4.2 passing.

## 5. Stand-in repository (`:feature:cards:data`)

- [x] 5.1 [scaffold] Add `NotConnectedCardRepository` with `TODO()` bodies and `cardsDataModule` binding it with the comment `// TODO(mob-cards-connect): bind the Ktor card repository.` Verify with `./gradlew :feature:cards:data:compileAndroidHostTestSources :feature:cards:data:compileTestKotlinIosSimulatorArm64`.
- [x] 5.2 [red] Write C09 from tests.md as `NotConnectedCardRepositoryTest` in `:feature:cards:data` commonTest.
- [x] 5.3 [green] Return `Failed(DataError.Network.UNKNOWN)` from every call. Verify with the tests of 5.2 passing.

## 6. Timestamp formatting (`:feature:cards:presentation`)

- [x] 6.1 [scaffold] Add `formatCardTime(instant, now, timeZone): UiText` in `util/` with a `TODO()` body, plus the string resources it and the ViewModel use: "today", "yesterday", the months Jan–Dec, "Created {date}", "Updated {date}". Verify with `./gradlew :feature:cards:presentation:compileAndroidHostTestSources :feature:cards:presentation:compileTestKotlinIosSimulatorArm64`.
- [x] 6.2 [red] Write C10–C11 from tests.md as `FormatCardTimeTest` in `:feature:cards:presentation` commonTest.
- [x] 6.3 [green] Implement `formatCardTime`: device time zone, 24-hour clock, "today"/"yesterday" only for exact day matches, the full date for every other day including future days. Verify with the tests of 6.2 passing.

## 7. Card detail ViewModel (`:feature:cards:presentation`)

- [x] 7.1 [scaffold] Add `CardDetailState`, `CardContent`, `CardDialog`, `LabelUi`, `LabelPickerState`, `PickerStatus`, `LabelOptionUi`, `CardDetailAction`, `CardDetailEvent` and `CardDetailRoute(cardId)` in full. Add `CardDetailViewModel(cardRepository, labelSource, toastController, clock, timeZone, savedStateHandle)` with `state`/`events` and an `onAction` that is a `TODO()`. Add every string resource from proposal.md "Copy" and the accessibility labels. Verify with the compile command of 6.1.
- [x] 7.2 [red] Write C12–C18, C21–C24, C26–C28, C30–C32, C34–C44 and C51–C54 from tests.md as `CardDetailViewModelTest`, split into files by topic if that helps (load, form and save, leave and delete, picker, restore), in `:feature:cards:presentation` commonTest.
- [x] 7.3 [green] Implement load, retry, NotFound handling and the before-load rules (C12–C15, C52) as design.md "Rules" describes. Verify with those tests of 7.2 passing.
- [x] 7.4 [green] Implement the form: `isChanged`, validation visibility, server field errors and their clearing, Save with its result table, and the saving guard (C16–C18, C21–C24, C51). Verify with those tests of 7.2 passing.
- [x] 7.5 [green] Implement the close and leave flow, including leave requests while saving, deleting, with the picker or a dialog open, the picker-first close, Manage labels, and delete with its dialog and results (C26–C28, C30–C32, C53). Verify with those tests of 7.2 passing.
- [x] 7.6 [green] Implement the picker data: load on every open, the cache, failure without and with a cache, dropping missing labels, toggles, trimmed search (C34–C41). Verify with those tests of 7.2 passing.
- [x] 7.7 [green] Implement the draft in `SavedStateHandle` (`draftCardId`, `draftTitle`, `draftDescription`, `draftLabels` as JSON) and restore it over the reloaded card only when `draftCardId` matches (C42–C44, C54). Verify with all tests of 7.2 passing.

## 8. Card detail UI (`:feature:cards:presentation`)

- [x] 8.1 [scaffold] Add `CardDetailRoot(viewModel, onClose, onCardDeleted, onCardMissing, onOpenLabels, leaveHandle, modifier)`, `CardDetailScreen(state, onAction)`, `CardDetailLeaveHandle` (`requestLeave`, `outsideClick` as `TODO()`) and `rememberCardDetailLeaveHandle()` with empty composable bodies. Add the test tags `card_detail_skeleton`, `card_detail_picker_sheet` and `card_detail_picker_popover` as constants. Note the picker composable (`LabelPickerContent`, content only, no container), its strings and its skeleton-row tag from `mob-labels-ui` (task 2.1). Verify with the compile command of 6.1.
- [x] 8.2 [red] Write C45–C49 from tests.md as `CardDetailScreenUiTest` and `CardDetailRootComponentUiTest` in `:feature:cards:presentation` commonTest.
- [x] 8.3 [green] Implement the shared body (title `TextArea` that ignores Enter, the label field with sorted chips, the description with "Plain text", the timestamps), the loading skeleton and the load error. Add the phone layout and the `Panel` layout at 420/452 dp, both chosen from `LocalWindowClass`. Before load, hide Save, Delete and Edit labels. While saving, show the saving visuals and disable controls. Add the discard and delete dialogs and show `LabelPickerContent` from `mob-labels-ui` in the Screen's own container, chosen from `LocalWindowClass`: a `BottomSheet` on Phone tagged `card_detail_picker_sheet`, a `Popover` anchored on "Edit labels" on Tablet and Desktop tagged `card_detail_picker_popover`. Pass the full, unfiltered cached list with the raw query (the picker filters). Add a `@Preview` per state in commonMain. Verify with the tests of 8.2 that cover the Screen passing.
- [x] 8.4 [green] Implement `CardDetailRoot`: events go to callbacks, and only `onCardDeleted`/`onCardMissing`/`onOpenLabels` run for those events, never `onClose`. `modifier` goes on the outer container. Wire the leave handle's continuation lifecycle (dropped when a leave request comes while a save or delete runs) and `outsideClick()`, and add a `BackHandler` that sends `CloseClick`. Add `cardsPresentationModule` with `viewModelOf(::CardDetailViewModel)`. Verify with all tests of 8.2 passing.
- [x] 8.5 [acceptance-green] Make the acceptance tests of 1.1 in commonTest pass. Verify with `./gradlew :feature:cards:presentation:testAndroidHostTest :feature:cards:presentation:iosSimulatorArm64Test`. Run the androidDeviceTest set (A15b, A29b, A36b, A46) with `./gradlew :feature:cards:presentation:connectedAndroidDeviceTest` when an emulator is running. It is not a gate; say whether it ran.

## 9. App wiring (`:composeApp`)

- [x] 9.1 [red] Write C50 from tests.md by extending `AppModulesTest` in `:composeApp` commonTest.
- [x] 9.2 [green] Move the `Clock` and `TimeZone` bindings from `boardsPresentationModule` to `appModule`, and add `cardsDataModule` and `cardsPresentationModule` to `appModules()`. Leave `AppNavHost`'s `onCardClick` TODO for `mob-cards-connect`. Verify with the test of 9.1 passing and the existing boards tests still passing (`./gradlew :feature:boards:presentation:testAndroidHostTest`).

## 10. Integration

- [ ] 10.1 [plain] Run `openspec validate mob-card-detail-ui --strict` and the full check `./gradlew :androidApp:assembleDebug testAndroidHostTest iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64`. Verify both pass.
- [ ] 10.2 [plain] Check the project rules: no Material icon stand-ins, all user text and content descriptions from string resources, touch targets of at least 48 dp, no comments that explain what the code does. Verify by reading the diff; optionally run `./gradlew staticAnalysis ktlintCheck` (not gates).

## Workflow follow-up

- `mob-cards-connect` binds the Ktor repository, hosts the detail in the board view (route on phone, overlay on wider windows), passes the outside tap through `outsideClick()`, and refreshes the board after a delete or a 404.
- Archive the change after review, then verify the archived spec.
