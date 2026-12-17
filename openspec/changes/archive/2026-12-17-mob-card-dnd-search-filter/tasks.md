# Tasks

## 1. Acceptance tests

- [x] 1.1 [acceptance-red] Write A01-A109 from tests.md, with the helpers, fakes and fixtures it names. The "Feature UI" tests go into `:feature:boards:presentation` commonTest, package `detail`, as `CardDragUiTest` (Dragging), `CardMoveSavingUiTest` (Saving moves), `CardMoveAccessibilityUiTest` (Accessibility moves), `BoardViewFilterUiTest` (Board view) and `BoardFilterUiTest` (Filter). A65 goes into androidDeviceTest of the same module. The "App UI" tests go into `:composeApp` commonTest as `CardMoveAppUiTest` and `BoardFilterAppUiTest`.

## 2. Domain rules and move repository (`:core:domain`, `:feature:boards:domain`, `:feature:boards:data`)

- [x] 2.1 [scaffold] Add `Card.description` with its default, `CardMoveRepository`, `MovedCards`, `CardMoveError`, `CardPlacement`, `CardMove` and the placement functions of design §1 and §2 with `TODO()` bodies. Add `NotConnectedCardMoveRepository` (`TODO()`) and bind it in `boardsDataModule`. Verify with `./gradlew :feature:boards:data:compileAndroidMain :feature:boards:data:compileKotlinIosSimulatorArm64`.
- [x] 2.2 [red] Write C01-C11 from tests.md: C01-C10 in `:feature:boards:domain` commonTest as `CardPlacementTest` and `BoardContentMovesTest`; C11 in `:feature:boards:data` commonTest as `NotConnectedCardMoveRepositoryTest` and in the existing `AppModulesTest` in `:composeApp`.
- [x] 2.3 [green] Implement the placement functions and the placeholder repository. Update the KDoc of `CardCreateRepository`, which still announces the move. Verify with the tests of 2.2 passing.

## 3. Move queue (`:feature:boards:presentation`, `:composeApp`)

- [x] 3.1 [scaffold] Add `CardMoveQueue`, `BoardAttachment`, `ReloadOutcome` and `CardMoveEvent` (design §3) with `TODO()` bodies, `cardMoveFailed` and `cardMoveStale` in `BoardViewMessages` with their strings, and the queue as last constructor parameter of `BoardViewModel` and `DeleteBoardViewModel`, not used yet and with a temporary `null` default, so the existing tests still compile. Bind the queue in `boardsPresentationModule` as a `single`. `AppToastController` implements `SessionScopedStore` with a `clear()` that does nothing yet. Existing test code stays as it is until 3.2. Verify with `./gradlew :composeApp:compileAndroidMain :composeApp:compileKotlinIosSimulatorArm64`.
- [x] 3.2 [red] Write C12-C22, C49, C56-C58, C61, C62 and C69-C71 from tests.md: the queue tests in `:feature:boards:presentation` commonTest, package `detail`, as `CardMoveQueueTest` (C12-C18, C58), `CardMoveQueueReloadTest` (C19, C20, C56, C57) and `CardMoveQueueEndTest` (C21, C22, C61, C62); in `:composeApp` commonTest C49 in `AppModulesTest`, C69 in `AppToastControllerTest`, C70 in the new `AppToastHostUiTest` and C71 in `AppViewModelTest`. Update the existing tests that build a `BoardViewModel` or `DeleteBoardViewModel` or start Koin with the boards module.
- [x] 3.3 [green] Implement sending in order, positions, events and the messages for `Failed` and repeated moves of one card (design §3: Scope, Order, Sending, Events, Failure). Verify with C12-C18 and C58 of 3.2 passing.
- [x] 3.4 [green] Implement reloads, missing boards, delete and sign-out (design §3: Reload, Board gone, Delete, Sign-out), and wrap the delete in `DeleteBoardViewModel` (design §9), with the queue passed in `boardsPresentationModule`. Bind the queue and `AppToastController` as `SessionScopedStore`. Remove the `null` defaults of both ViewModels' queue parameters. Clear toasts in `AppToastController` and `AppToastHost`, and clear the stores when `AppViewModel` starts signed out (design §3: Toasts at sign-out, Sign-out without an activity). Verify with all tests of 3.2 passing.

## 4. Filter state and matching (`:feature:boards:presentation`)

- [x] 4.1 [scaffold] Add `BoardFilter`, `CardMatcher`, `BoardState.filter`, `matchCount` and `visibleCards`, `Loaded.visibleCardIds` and the filter actions and `LayoutChange` of design §4 and §5. Logic is `TODO()`, but the ViewModel ignores the new actions, so existing tests keep passing. Verify with `./gradlew :feature:boards:presentation:testAndroidHostTest`.
- [x] 4.2 [red] Write C23, C24, C27, C31-C36 and C59 from tests.md in `:feature:boards:presentation` commonTest, package `detail`, as `CardMatcherTest` (C31-C34) and `BoardViewModelFilterTest` (the others).
- [x] 4.3 [green] Implement matching with the cached folded text, the filter actions, pruning of deleted labels, and saving and restoring the filter. Verify with the tests of 4.2 passing.

## 5. Moves in the board ViewModel (`:feature:boards:presentation`)

- [x] 5.1 [scaffold] Add the actions `MoveCard`, `MoveCardUp`, `MoveCardDown`, `MoveCardToColumn` and `OnScreenChange` and the event `BoardEvent.CardMoved` (design §4), ignored by the ViewModel and `BoardRoot`. Verify with `./gradlew :feature:boards:presentation:testAndroidHostTest`.
- [x] 5.2 [red] Write C25, C26, C28-C30, C53-C55 and C63-C65 from tests.md in `:feature:boards:presentation` commonTest, package `detail`, as `BoardViewModelMoveTest`.
- [x] 5.3 [green] Keep the confirmed board apart from the shown one, replace `writeLock` with `inOrder`, attach to the queue, and implement the move actions, the reload after failed moves and the missing board (design §4). Verify with the tests of 5.2 and all existing `BoardViewModel` tests passing.

## 6. Filter UI (`:core:designsystem`, `:feature:boards:presentation`)

- [x] 6.1 [scaffold] Add `LabelFilterContent` (empty body) and its strings in `:core:designsystem`, and the filter strings and test tags of design §8 in `:feature:boards:presentation`. Verify with `./gradlew :feature:boards:presentation:compileAndroidMain :feature:boards:presentation:compileKotlinIosSimulatorArm64`.
- [x] 6.2 [red] Write C46-C48, C50-C52 and C72 from tests.md: C47 and C48 in `:core:designsystem` commonTest, package `components.labelpicker`, as `LabelFilterContentUiTest`; C46, C50 and C52 in `:feature:boards:presentation` commonTest, package `detail`, as `BoardFilterPartsUiTest`; C51 in its androidDeviceTest; C72 in `BoardListUiTest`, `BoardFilterPartsUiTest` and, in `:feature:labels:presentation`, `LabelsRootStatesUiTest`. The board list and Labels parts of C72 already pass before the change.
- [x] 6.3 [green] Build `LabelFilterContent` from the Figma frames "Label filter sheet · Phone 390" and "Label filter open · Desktop 1440", with previews. Verify with C47 and C48 passing, and compare spacing and tokens with `get_design_context`.
- [x] 6.4 [green] Build the header controls, the phone tools row, the filter bar and the filtered columns from the "Search & filter" frames in all three sizes, change `PageHeader` as in design §7, and add the live region for the match count and previews. Verify with all tests of 6.2 except C51 passing, C51 passing on an Android emulator, and the Figma comparison as in 6.3. Confirm the 240 dp field width against Figma; if it differs, stop and report it. Check that the board list and Labels headers look as before on tablet and desktop (actions at the right edge).

## 7. Drag & drop UI (`:core:designsystem`, `:feature:boards:presentation`)

- [x] 7.1 [scaffold] Add `BoardBounds`, `ColumnBounds`, `CardBounds`, `DropTarget`, `dropTargetAt` and `autoScrollSpeed` with `TODO()` bodies, `BoardDragState`, `AutoScrollHint` with `ScrollHintDirection` (empty body), and the drag and announcement test tags and the accessibility strings (design §6, §8). Verify with `./gradlew :feature:boards:presentation:compileAndroidMain :feature:boards:presentation:compileKotlinIosSimulatorArm64`.
- [x] 7.2 [red] Write C37-C45, C60 and C66-C68 from tests.md in `:feature:boards:presentation` commonTest, package `detail`, as `DropTargetTest` (C37-C39) and `CardDragPartsUiTest` (C40-C45, C60, C66-C68).
- [x] 7.3 [green] Implement `dropTargetAt` and `autoScrollSpeed`. Verify with C37-C39 passing.
- [x] 7.4 [green] Implement the gesture on the strip, the overlay, the gap, the drop line, auto-scroll, the phone hint, the vibration and the ways a drag ends (design §6), following the two "Dragging a card" frames. Verify with C40-C44, C60, C66 and C67 passing, and the Figma comparison as in 6.3.
- [x] 7.5 [green] Add the accessibility move actions, the announcement node and `OnScreenChange` from `BoardRoot`. Verify with all tests of 7.2 passing.
- [x] 7.6 [acceptance-green] Make the acceptance tests of 1.1 pass. Verify with `./gradlew :feature:boards:presentation:testAndroidHostTest :feature:boards:presentation:iosSimulatorArm64Test :composeApp:testAndroidHostTest :composeApp:iosSimulatorArm64Test` passing, and A65 passing on an Android emulator.

## 8. Manual check with temporary board data

- [x] 8.1 [plain] Add the temporary in-memory board data for debug builds (design §10) in its own commit, `chore(boards): add temporary board data for manual checks`. Verify that a debug build opens the Figma board with its 12 cards. If `mob-auth-connect` was applied before, this needs a running local backend to log in.
- [x] 8.2 [plain] Check by hand on an Android phone and tablet and an iPhone and iPad (emulators and simulators are fine, vibration needs a real device): long press, mouse drag, swipe without a drag, both auto-scroll directions, the phone hint, a failing move, dragging while filtered, rotation during a drag, and the move actions with TalkBack and VoiceOver. Verify by recording the result of each point in this task, and leave points that need a device the agent can't reach to the user.
  Checked on 2026-12-17 with emulators and simulators: Pixel 9 Pro XL (Android 16), Pixel Tablet (Android 15), iPhone 17 and iPad Pro 11-inch M5 (iOS 26.5). Touches and mouse were injected by tools, not by hand.

  | Point | Android phone | Android tablet | iPhone | iPad |
  |---|---|---|---|---|
  | Long press lifts, card lands at the line | ok | ok | ok | ok |
  | Mouse drag without waiting | not checked | ok | not checked | ok |
  | Swipe scrolls, no drag | ok | not checked | ok | ok (beside the cards) |
  | Auto-scroll left and right | ok | ok | ok | ok |
  | Auto-scroll up and down in a column | ok | not checked | ok | ok |
  | Edge hint | ok, both sides | none, as specified | ok, both sides | none, as specified |
  | Failing move goes back with its toast | ok | ok | ok | ok |
  | Dragging while filtered | ok | ok | ok | ok |
  | Rotation during a drag ends it without a move | ok | ok | ok | ok |
  | App in the background during a drag ends it without a move | ok | not checked | ok | ok |
  | Move actions with the screen reader | ok, announcement read | ok, announcement not checked | open | open |
  | Vibration on lifting | open | open | open | open |
  | Look in light and dark compared with Figma | ok | ok, see below | ok | ok |

  A real tap outside the label popover closes it on the Android tablet.

  Fixed while checking: the bottom sheet's shadow and border were drawn at the top of the screen, and the drop line of a partly scrolled column was drawn over the sidebar.

  Left to the user: vibration (needs real devices), VoiceOver (not available in the simulator), and how the drag feels under a finger. Seen but not changed: on Android the popover's soft shadow is cut off at the edge of its window.
- [x] 8.3 [plain] Remove the temporary board data in its own commit, `chore(boards): remove temporary board data`. Verify that `grep -rni fixture feature/boards/data/src` finds nothing and `./gradlew :composeApp:testAndroidHostTest` passes.

## 9. Documentation

- [x] 9.1 [plain] Update `AGENTS.md`: replace the "Drag & drop: not set up yet" point and the matching open item with the decision for own code on Compose foundation, and describe `CardMoveQueue` in one or two sentences (app-wide, all writes of an open board go through `inOrder`). Verify with `grep -n "Drag & drop" AGENTS.md` and by reading the changed sections.

## 10. Adversarial pass

- [x] 10.1 [adversary] Run mutation testing on `:feature:boards:domain` and `:feature:boards:presentation`, and a white-box pass over the finished change. Focus on the queue (failures, delete, sign-out, leaving the board) and placement while filtered.

## 11. Integration

- [x] 11.1 [plain] Run `openspec validate mob-card-dnd-search-filter --strict` and the full check from `.claude/tdd/project.md` (`./gradlew :androidApp:assembleDebug testAndroidHostTest iosSimulatorArm64Test :composeApp:linkDebugFrameworkIosSimulatorArm64`). Verify both pass.
- [x] 11.2 [plain] Run `./gradlew detekt ktlintCheck konsist duplicationCheck coverageDiff`. Verify all pass.

## Workflow follow-up

- Archive the change after review.
- `mob-cards-connect` binds the real `CardMoveRepository` and has to tell a missing board from a missing card or column, because the API answers all three with `NOT_FOUND`. It also repeats the test for "A move finds the session ended" with `MockEngine`, the real session manager and a rejected refresh.
- `mob-cards-connect` maps the description of every card in the move response and the create response. `Card.description` has a default, so a missing mapping compiles but breaks the search after a move. Cover it with a mapper test.
- `mob-boards-connect` maps the card description from the board response.
