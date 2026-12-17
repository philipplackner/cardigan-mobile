# Test plan: mob-card-dnd-search-filter

<!-- Written by the tdd-test-designer agent from the change's planning
     artifacts only. Every test states where its expected result comes from.
     A test that asserts something no artifact states is a bug in this plan. -->

Workflow line (decisions.md): test-first. Pure visuals (colors, the look of the lifted card, the dashed gap and the hint) are plain tasks and have no test here. The temporary board data (design 10) is removed before archive and has no test either. Gesture feel and the real vibration are checked by hand (design > Risks).

Where `decisions.md` is narrower than a spec or the design, the spec and the design win (numbered "Move to" actions, at most 29 of them, filter restore on Android only).

Two accepted limits have no test: a screen reader may stay silent when two move announcements in a row have the same text, and the first search letter may freeze the UI briefly on a board near the import limit. That iOS restores no filter after the system ended the app has no test either: a common test can't end the process.

Spec names are short for `specs/<name>/spec.md` in this change. "design N" is section N of `design.md`. "shared" is the `cardigan-shared-specs` store.

### Levels

- **Feature UI**: `BoardRoot` + real `BoardViewModel` + real `CardMoveQueue`, fakes for the repositories, `LabelSource` and toasts. `runComposeUiTest` in `:feature:boards:presentation` `commonTest`, package `detail`, `*UiTest`. This is the acceptance level from project.md.
- **App UI**: the real `App` with `appModules()` and fakes at the boundaries, in `:composeApp` `commonTest`, built like `SessionGateUiTest` and `LabelsAppTestHost` (window size through `LocalWindowInfo`, held in a state so a test can change it). Used where a flow leaves the board screen.
- **Unit**: `commonTest` of the named module, no Compose.
- **Component UI**: one composable or screen through `runComposeUiTest`.
- **Device UI**: `androidDeviceTest`, Android only, not a gate. Only for the system back press, as in `BoardsGraphBackUiTest`.

The acceptance tests build `CardMoveQueue` and a fake `CardMoveRepository` only as wiring. They act and assert through the UI, the fake's recorded calls and the toast controller.

### Helpers to add or extend (test code)

- `FakeCardMoveRepository(boards: FakeBoardDetailRepository)` in `fakes/`: records `boardId`, `cardId`, `columnId`, `position`; also adds `"moveCard"` to `boards.calls`, so the order against other writes can be read. Has `results` and `gates` queues like `FakeCardCreateRepository`. Without a scripted result it moves the card on `boards.server` and answers all cards of the source and target column; it answers `Stale` for an unknown card or column and for a position outside 0..n (shared `api-conventions` "Move target is the final position", "Move responses contain all affected items"). A scripted failure leaves the server unchanged unless the test asks for a lost response. An optional `beforeAnswer` block runs inside the call, right before the result is returned.
- `card(...)` gets a `description` parameter. `FakeBoardDetailRepository.loadResults` and `FakeLabelSource.results` script failing reloads. `BoardViewModelTestBase.viewModel()` passes a queue built on an `UnconfinedTestDispatcher` scope and the same fakes.
- A `BoardRobot` for the feature UI: `lift(displayId)` (press, advance the clock past the long-press timeout), `dragTo(...)`, `drop()`, `pick(displayId, actionLabel)` (runs the entry of `SemanticsActions.CustomActions` with that label), `cardsOf(column)` (display IDs inside `BoardTestTags.columnCards(name)`, top to bottom), `search(text)`, `selectLabel(name)`. Drags are sent to `BoardTestTags.STRIP`. Distances to an edge are given in dp and converted with the density the test provides. The robot also has `dragToEdge(edge, distance)` for that.
- `:composeApp` fakes: `FakeBoardDetailRepository` with a stable board that the test passes in, a `FakeCardMoveRepository` as above, `FakeLabelSource` with labels, and a gate, scripted result and second list response for `FakeRemoteBoardDataSource.deleteBoard`/`getBoards`, plus a scripted failure for a single `getBoards` call.
- The app test host can end and reopen the app in the same process: it removes `App` from the composition, clears the `ViewModelStore` that holds the `AppViewModel` and the ViewModels of the back stack, and later shows `App` again with a new `AppViewModel` from the same Koin. `FakeSessionManager.restoreTo` becomes a `var`, so the second `restore()` can leave the state as it is (`null`). The host can also provide a `LocalLifecycleOwner` the test controls.
- A test that needs the app's own toasts on screen doesn't override the `ToastController` binding.
- Toasts are read from the recording toast controller as resolved English text, unless a test says the text is on screen.

### Fixtures

- **M** (moves): key `CRD`. "To do": `CRD-101` Alpha, `CRD-102` Beta. "In progress": `CRD-115` Token cache, `CRD-116` Sync. "Review": `CRD-104`, `CRD-105`. "Done": `CRD-110`.
- **F** (filter, 12 cards): user labels `api`, `bug`, `docs`, `web`.
  - "To do": 101 "Single-flight token refresh" [api], 102 "Board list paging" [web], 103 "Login form", 106 "Fix crash on start" [bug]
  - "In progress": 109 "Token cache" [web], 112 "Store token safely" [api, bug], 115 "Column menu" [api]
  - "Review": 118 "Import dialog" [web], description "Reconnect the websocket after sleep.", 120 "Dark theme"
  - "Done": 121 "Set up project", 122 "Add icons" [web], 123 "Write readme" [api]
  - Matches: `token` = 101, 109, 112. `token` + `api` = 101, 112. `api` = 4 cards. `docs` = none.
- Window sizes as in `BoardScreenUiTest`: phone 390x844, tablet 834x1112, desktop 1440x900. Desktop unless a test names another.

### Existing tests this change touches

- Every `BoardViewModel(...)` and `DeleteBoardViewModel(...)` call gets the queue as last argument (`BoardViewModelTestBase`, `BoardRootUiTest`, `DeleteBoardViewModelTest`).
- `BoardsGraphTestHost`, `AppShellUiTest`, `AppModulesTest` and the app test hosts start Koin with the boards module. They need a `CardMoveRepository` binding where `boardsDataModule` isn't loaded.
- `AppModulesTest.authAndSessionDefinitionsResolveWithTheSessionFromATestModule` expects exactly one `SessionScopedStore`. C49 replaces that line. There are three now.
- `AppViewModelTest.noClearWhileSignedInOrBetweenSignedOutStates` starts signed out and expects no clear. That contradicts design 3 > Sign-out without an activity. C71 replaces it, and the line "or for NoSession after NoSession" in the file's comment goes. Its helper `create` reads `viewModel` before it is assigned when a store is cleared inside the constructor, so `published` returns `Restoring` until then. This also affects `startStatesPassThrough`.
- `FakeSessionManager.restoreTo` becomes a `var` (see Helpers). `AppToastControllerTest`, `BoardListUiTest` and `LabelsRootStatesUiTest` only get new tests (C69, C72).

## Coverage

| Spec > Requirement > Scenario | Tests |
|---|---|
| `card-moves` > Lifting a card > Long press | A01 |
| `card-moves` > Lifting a card > Swipe | A02 |
| `card-moves` > Lifting a card > Mouse | A03 |
| `card-moves` > Lifting a card (vibration, short tap and click, drag threshold) | A03, C40, C41 |
| `card-moves` > Feedback while dragging > Over another column | A04 |
| `card-moves` > Feedback while dragging > Over an empty column | A05 |
| `card-moves` > Drop target > Within a column | A06, C02 |
| `card-moves` > Drop target > Between columns | A07, C01 |
| `card-moves` > Drop target > Below a short column | A08, C37 |
| `card-moves` > Drop target > Outside every column | A87, C38, C60 |
| `card-moves` > Drop target (vertical center) | C37 |
| `card-moves` > Dropping while filtered > After a visible card | A09, C04 |
| `card-moves` > Dropping while filtered > Above the first visible card | A09, C04 |
| `card-moves` > Dropping while filtered > No visible card | A09, C04 |
| `card-moves` > Drop without a change > Same place | A10, C03 |
| `card-moves` > Drop without a change > Same place while filtered | A11, C03 |
| `card-moves` > Auto-scroll > Reach an off-screen column | A12, C39 |
| `card-moves` > Auto-scroll > Old column out of view | A13 |
| `card-moves` > Auto-scroll > Above a scrolled column | A102 |
| `card-moves` > Auto-scroll (columns, every window class) | C42 |
| `card-moves` > Auto-scroll (beyond the edge) | A102, C39, C42, C60 |
| `card-moves` > Auto-scroll (less than 56 dp) | C39, C66 |
| design 6 > right-to-left layout | C67 |
| `card-moves` > Auto-scroll hint on phones > More columns on the right | A14 |
| `card-moves` > Auto-scroll hint on phones > End of the board | A14 |
| `card-moves` > Auto-scroll hint on phones > Tablet | A15 |
| `card-moves` > Auto-scroll hint on phones (left edge) | C43 |
| `card-moves` > Interrupted drag > App goes to the background | A16 |
| `card-moves` > Interrupted drag > Window size changes | A103 |
| `card-moves` > Interrupted drag > Card deleted elsewhere | A17 |
| `card-moves` > Interrupted drag (cancelled by the system) | C44 |
| `card-moves` > Drag and other board controls > Open quick add | A18 |
| `card-moves` > Drag and other board controls > Dragging down at the top | A19 |
| `card-moves` > Moves show at once > Slow connection | A20 |
| `card-moves` > Moves show at once > Board opened again | A21 |
| `card-moves` > Moves show at once (also after a reload) | C25 |
| `card-moves` > Moves are saved in drop order > Two quick moves | A22, C12 |
| `card-moves` > Moves are saved in drop order > Earlier move failed | A23, C07 |
| `card-moves` > Moves are saved in drop order > Move, then delete the column | A24, C30 |
| `card-moves` > Confirmed moves follow the server > Server has more cards | A25, C09 |
| `card-moves` > Failed move is undone > Server error | A26, C17 |
| `card-moves` > Failed move is undone > Later move stays | A27 |
| `card-moves` > Failed move is undone > Column renamed meanwhile | A88, C58 |
| `card-moves` > Failed move is undone (never sent again on its own) | C26 |
| `card-moves` > Move rejected because the board changed > Out of range | A28, C17 |
| `card-moves` > Move rejected because the board changed > Target column deleted | A29 |
| `card-moves` > Move rejected because the board changed > Reload fails too | A89, C26, C56 |
| `card-moves` > Reload after a failed move > Lost response | A30 |
| `card-moves` > Reload after a failed move > More moves waiting | A31, C26, C57 |
| `card-moves` > Reload after a failed move > Reload finds no board | A90, C56 |
| `card-moves` > Reload after a failed move > Board deleted elsewhere after leaving | A91, C56 |
| `card-moves` > Reload after a failed move (one reload, failed reload is silent, list instead of board) | C26, C56, C57 |
| `card-moves` > Same card moved again > Only the first fails | A32, C18 |
| `card-moves` > Same card moved again > Both fail | A33, C18 |
| `card-moves` > Same card moved again (after a successful move, rejected last) | C18 |
| `card-moves` > Leaving the board keeps saving > Failure after leaving | A34 |
| `card-moves` > Leaving the board keeps saving > Success after leaving | A35, C12 |
| `card-moves` > Board gone after leaving > On the Labels page | A36, C19 |
| `card-moves` > Board gone after leaving > Board list reload fails | A101, C20, C56 |
| `card-moves` > Board gone after leaving > Covered board after a network error | A96, C55, C56 |
| `card-moves` > Board gone after leaving > Back to the covered board | A92, C55 |
| `card-moves` > Moves of a deleted board > Delete with a waiting move | A37, C21 |
| `card-moves` > Moves of a deleted board > Running move fails during the delete | A38, C21 |
| `card-moves` > Moves of a deleted board > Running reload during the delete | A100, C61, C63 |
| `card-moves` > Moves of a deleted board > Reload finds no board and the delete fails | A100, C61, C63 |
| `card-moves` > Moves of a deleted board > Delete fails | A39, C21 |
| `card-moves` > Waiting moves at sign-out > Logout | A40, C22 |
| `card-moves` > Waiting moves at sign-out > Next user | A41, C22 |
| `card-moves` > Waiting moves at sign-out > Toast still showing | A97, C69, C70 |
| `card-moves` > Waiting moves at sign-out > Session ends while the app is closed | A98, C71 |
| `card-moves` > Waiting moves at sign-out > A move finds the session ended | A99, C22 |
| `card-moves` > Accessibility move actions > Middle card | A42 |
| `card-moves` > Accessibility move actions > Only card | A42 |
| `card-moves` > Accessibility move actions > Move to a column | A43 |
| `card-moves` > Accessibility move actions (first, last, filtered) | C28, C45 |
| `card-moves` > Move actions on special boards > Columns with the same name | A104, C68 |
| `card-moves` > Move actions on special boards > Many columns | A105, C68 |
| `card-moves` > Move announcement > Announcement | A44 |
| `card-moves` > Move announcement > Announcement while filtered | A93, C29 |
| `board-view` > Board content area > Board with columns and cards | A45 |
| `board-view` > Board content area > Single card | A45 |
| `board-view` > Board content area > Filtered board | A46 |
| `board-view` > Empty board and empty column > All columns deleted | A47 |
| `board-view` > Empty board and empty column > New board | A47 |
| `board-view` > Empty board and empty column > No columns while filtered | A48 |
| `board-view` > Missing board > Board deleted on another device | A49 |
| `board-view` > Missing board > Card move on a missing board | A50, C19 |
| `board-filter` > Filter controls in the header > Loading | A51 |
| `board-filter` > Filter controls in the header > No labels | A52 |
| `board-filter` > Filter controls in the header > No columns | A52 |
| `board-filter` > Filtering happens on the device > No request | A53 |
| `board-filter` > Text search > Title | A54 |
| `board-filter` > Text search > Description | A54 |
| `board-filter` > Text search > Display ID | A54 |
| `board-filter` > Text search > Surrounding spaces | A54 |
| `board-filter` > Text search > Decomposed accent | A54 |
| `board-filter` > Text search > Case folding beyond lowercase | A54, C31 |
| `board-filter` > Text search > Spaces only | A55, C33 |
| `board-filter` > Text search (case folding, literal text, one field at a time) | C31 |
| `board-filter` > Label filter > Any selected label | A56 |
| `board-filter` > Label filter > Text and label | A57, C34 |
| `board-filter` > Label list > Unused label | A58 |
| `board-filter` > Label list > Applied at once | A59 |
| `board-filter` > Label list > Clear | A60 |
| `board-filter` > Label list per window class > Live count | A61 |
| `board-filter` > Label list per window class > One and none | A61 |
| `board-filter` > Label list per window class > No filter set | A61, C33 |
| `board-filter` > Label list per window class > Swipe the sheet away | A62 |
| `board-filter` > Label list per window class > Find a label | A63 |
| `board-filter` > Label list per window class > No label found | A63 |
| `board-filter` > Label list per window class > List opened again | A94 |
| `board-filter` > Label list per window class (what each layout holds) | C47, C48 |
| `board-filter` > Search field on phones > Close with the icon | A64, C35 |
| `board-filter` > Search field on phones > Android back | A65 |
| `board-filter` > Search field on phones (inline field gets back first) | C51 |
| `board-filter` > Search field on phones > X | A66, C36 |
| `board-filter` > Search field on phones > Window shrinks to phone size | A67, C59 |
| `board-filter` > Search field on phones > Text cleared before the window shrinks | A95, C59 |
| `board-filter` > Search field on wide windows > Tablet portrait | A68 |
| `board-filter` > Search field on wide windows > Narrowest tablet window | A106 |
| `board-filter` > Search field on wide windows > Long board name | A69 |
| `board-filter` > Search field on wide windows (137 to 240 dp, X) | A68, C46 |
| `board-filter` > Active filter summary > Wide window | A70 |
| `board-filter` > Active filter summary > One match | A70 |
| `board-filter` > Active filter summary > Remove a chip on a phone | A71 |
| `board-filter` > Active filter summary (sorted, scrolls sideways) | C50 |
| `board-filter` > Clear filters > Clear on a phone | A72 |
| `board-filter` > Filtered columns > Counts | A73 |
| `board-filter` > Filtered columns > Empty column | A74 |
| `board-filter` > Filtered columns > Delete a filtered column | A75 |
| `board-filter` > No results > Search on a wide window | A76 |
| `board-filter` > No results > Only labels on a wide window | A77 |
| `board-filter` > No results > Phone | A78 |
| `board-filter` > Adding while filtered > Open quick add | A79 |
| `board-filter` > Adding while filtered > New card doesn't match | A80 |
| `board-filter` > Adding while filtered > Field closed | A81 |
| `board-filter` > Adding while filtered > Open add column field | A107 |
| `board-filter` > Filter follows the loaded board > Label deleted elsewhere | A82, C23 |
| `board-filter` > Filter follows the loaded board (new cards) | C24, C32 |
| `board-filter` > Lifetime of a filter > Back from a screen on top | A108 |
| `board-filter` > Lifetime of a filter > App restored by the system (Android) | A83, C27 |
| `board-filter` > Lifetime of a filter > Board opened again | A84 |
| `board-filter` > Filter accessibility > Search icon | A85 |
| `board-filter` > Filter accessibility > First letter | A109 |
| `board-filter` > Filter accessibility > Results change | A86 |
| `board-filter` > Filter accessibility (other names, touch targets) | C52 |
| design 2 > placement rules (bounds, unknown IDs, invariants) | C05, C06, C08, C10 |
| design 1 > placeholder repository | C11 |
| design 3 > `CardMoveQueue` (boards apart, no-op, missing column, event order, `inOrder`) | C13, C14, C15, C16 |
| design 3 > Board gone, failed list reload | C20 |
| design 3 > queue is a single, queue and toast controller are `SessionScopedStore`s | C49 |
| design 3 > Delete (`awaitDelete`, cancelled delete) | C61, C62, C63 |
| design 3 > Events (the ViewModel takes an event without suspending) | C65 |
| design 4 > `BoardViewModel` (no flicker, unknown column, off-screen board gone, second open copy) | C53, C54, C55, C64 |
| design 7 > `PageHeader` on other screens | C72 |

## Acceptance tests

### Dragging

### A01: A long press lifts the card, which follows the finger and doesn't open
- Source: `card-moves` > Lifting a card > Long press
- Level: Feature UI (phone)
- Arrange: fixture M.
- Act: press `CRD-101`, pass the long-press timeout, move by (40, 60) px, check, move back into the gap, release.
- Expect: `DRAGGED_CARD` doesn't exist before the timeout and exists after it. Its bounds shift by the same (40, 60) px (1 px tolerance). After the release it is gone and `onCardClick` was never called.
- Must fail when: the lifted card is drawn at its old place (bounds don't shift), or the tile's click also fires on release.

### A02: A swipe scrolls and lifts nothing
- Source: `card-moves` > Lifting a card > Swipe
- Level: Feature UI (phone)
- Arrange: "To do" with 20 cards, three more columns.
- Act: swipe up over a tile at once; then swipe left over a tile.
- Expect: after the first swipe a later card of "To do" has moved up, after the second the "To do" column's left edge has moved left. `DRAGGED_CARD` never exists, no move is sent, `onCardClick` isn't called.
- Must fail when: the strip's gesture consumes the pointer on press, so neither direction scrolls.

### A03: A mouse lifts the card without waiting
- Source: `card-moves` > Lifting a card > Mouse, and the requirement text; design 6 > Gesture (touch slop)
- Level: Feature UI
- Arrange: fixture M, clock not advancing on its own.
- Act: two cases, both with less than the long-press timeout on the clock. Press `CRD-101` with the mouse and move by (a) `viewConfiguration.touchSlop` + 2 px, (b) `touchSlop` - 2 px, then release in place.
- Expect: (a) `DRAGGED_CARD` exists before the release and `onCardClick` is never called. (b) `DRAGGED_CARD` never exists, `onCardClick` gets `CRD-101` once, no move is sent.
- Must fail when: every pointer type goes through the long press, or the mouse uses Compose's much smaller mouse slop, so a shaky click lifts the card.

### A04: The line marks the landing place and nothing else moves
- Source: `card-moves` > Feedback while dragging > Over another column; design 6 "drawn between tiles without moving them", design 8 (`CARD_GAP`)
- Level: Feature UI
- Arrange: fixture M.
- Act: lift `CRD-115` and hold it between `CRD-104` and `CRD-105`.
- Expect: exactly one `DROP_INDICATOR`, inside "Review", vertically between the two tiles. One `CARD_GAP` inside "In progress", with neither the title "Token cache" nor `card("CRD-115")` in it. `CRD-116`, `CRD-104` and `CRD-105` keep the bounds they had before the drag.
- Must fail when: the old place still shows the full card, the dragged card leaves the old column's layout so `CRD-116` jumps up, or the line shows in the old column.

### A05: Over an empty column the line shows above the box
- Source: `card-moves` > Feedback while dragging > Over an empty column, and the requirement text for filtered columns
- Level: Feature UI
- Arrange: two cases. (a) fixture M with an empty "Done". (b) fixture F, search `token`, target "Review".
- Act: lift a visible card and hold it over the target column.
- Expect: the line's bottom is at or above the top of "No cards yet" (a) or "No matching cards" (b), and the text is still there.
- Must fail when: the line is only drawn between tiles, or it replaces the box.

### A06: Drop within a column
- Source: `card-moves` > Drop target > Within a column
- Level: Feature UI
- Arrange: a column with A, B, C.
- Act: drag A below C and drop.
- Expect: the column shows B, C, A. One move is sent, for A, this column, position 2.
- Must fail when: the position counts the dragged card itself (3 is sent, and the server rejects it).

### A07: Drop between two cards of another column
- Source: `card-moves` > Drop target > Between columns
- Level: Feature UI
- Arrange: "To do" A, B; "Done" C, D.
- Act: drag A between C and D and drop.
- Expect: "To do" shows B, "Done" shows C, A, D. One move with position 1.
- Must fail when: cards always land at the end of another column.

### A08: Drop in the free space below a short column
- Source: `card-moves` > Drop target > Below a short column
- Level: Feature UI
- Arrange: fixture M.
- Act: drag `CRD-101` horizontally over "Done" and vertically below that column's own bottom edge, and drop.
- Expect: "Done" shows `CRD-110`, `CRD-101`. Position 1 is sent.
- Must fail when: only the area covered by the column or its tiles counts as a target, so nothing moves.

### A87: A drop outside every column puts the card back
- Source: `card-moves` > Drop target > Outside every column; D28 (d) in decisions.md
- Level: Feature UI, three cases
- Arrange: fixture M on a desktop, so there is free space to the right of `ADD_COLUMN`.
- Act: lift `CRD-101`, hold it over "Done", then drop it on `ADD_COLUMN`; in the free space right of it; on the board's name in the header.
- Expect: the line shows over "Done" and is gone at each drop point. "To do" shows 101, 102, no move is sent, no toast, `DRAGGED_CARD` is gone and no add column field opens.
- Must fail when: the nearest or the last target is used.

### A09: Drops while filtered land next to the visible neighbor
- Source: `card-moves` > Dropping while filtered > After a visible card / Above the first visible card / No visible card
- Level: Feature UI, three cases
- Arrange: X and the cards named visible have "zeta" in the title, the others don't. Search `zeta`. Target columns: A, B, C, D with A, D visible; A, B, C with B visible; A, B with none visible.
- Act: drop X between A and D; above B; into the column without visible cards. Then tap "Clear filters".
- Expect: A, X, B, C, D with position 1 sent; A, X, B, C with position 1; A, B, X with position 2.
- Must fail when: the visible slot number is sent as the position (case 2 would give X, A, B, C), or an empty-looking column takes the card at the top.

### A10: Dropping a card in its gap sends nothing
- Source: `card-moves` > Drop without a change > Same place
- Level: Feature UI
- Arrange: a column with A, B, C.
- Act: lift B, move it over "Done", bring it back to its gap and drop.
- Expect: A, B, C. No move is sent, no toast, no reload.
- Must fail when: every drop is sent.

### A11: The same visible place sends nothing when hidden cards lie between
- Source: `card-moves` > Drop without a change > Same place while filtered
- Level: Feature UI
- Arrange: A, B, C with a search that shows only A and C.
- Act: lift C, drop it below A. Then clear the filter.
- Expect: A, B, C. No move is sent.
- Must fail when: the check compares real positions, so C lands directly after A.

### A12: Holding a card at the right edge scrolls to an off-screen column
- Source: `card-moves` > Auto-scroll > Reach an off-screen column
- Level: Feature UI (phone)
- Arrange: fixture M, "Done" is off screen.
- Act: lift `CRD-101`, hold it 10 dp from the right edge and run the clock until "Review" is in view. Move the pointer to the middle and run the clock for 500 ms. Hold it at the edge again until the board stops, drop over "Done".
- Expect: the strip scrolls while the pointer is at the edge and stands still while it is in the middle. "Done" ends with `CRD-101` and one move is sent.
- Must fail when: scrolling needs new pointer events (the board stays put during the hold), or it goes on after the edge is left.

### A13: The drag survives its old column leaving the screen
- Source: `card-moves` > Auto-scroll > Old column out of view
- Level: Feature UI (phone)
- Arrange: 8 columns, the card in the first.
- Act: lift it, hold it at the right edge until the first column's node no longer exists, move by 30 px, drop over the last column.
- Expect: `DRAGGED_CARD` still exists and shifts by 30 px. The card is in the last column and one move is sent.
- Must fail when: the gesture sits on the tile and is cancelled once the lazy strip drops the column.

### A102: Holding a card above the board scrolls the column up
- Source: `card-moves` > Auto-scroll > Above a scrolled column; design 6 > Auto-scroll
- Level: Feature UI (phone and desktop)
- Arrange: "To do" with 30 cards, scrolled down by half its length, "Review" also with 30 cards and scrolled down.
- Act: lift a visible card of "To do", move it straight to 30 dp above the strip's top edge, x in the middle of "To do". Run the clock until "To do" stops. Release there.
- Expect: the first card of "To do" comes into view and the column stands still from then on. "Review" keeps its scroll offset. No `DROP_INDICATOR` while the pointer is above the board. After the release the card is in its old place and no move is sent.
- Must fail when: the column to scroll comes from the drop target, which is null above the board, or the release takes the top slot.

### A14: The hint shows only while the board can scroll that way
- Source: `card-moves` > Auto-scroll hint on phones > More columns on the right, End of the board
- Level: Feature UI (phone)
- Arrange: fixture M.
- Act: lift `CRD-101`; hold it at the right edge for one frame; keep holding until the board stops.
- Expect: no hint before the edge is reached; then `SCROLL_HINT_RIGHT` exists and `SCROLL_HINT_LEFT` doesn't; at the end of the board neither exists.
- Must fail when: the hint depends on the pointer only.

### A15: Tablets scroll without a hint
- Source: `card-moves` > Auto-scroll hint on phones > Tablet
- Level: Feature UI (tablet)
- Arrange: 6 columns, wider than the window.
- Act: hold a lifted card at the right edge.
- Expect: the strip scrolls. Neither hint exists.
- Must fail when: auto-scroll or the hint isn't tied to the window class as specified.

### A16: Going to the background ends the drag without a move
- Source: `card-moves` > Interrupted drag > App goes to the background
- Level: Feature UI, with a `LocalLifecycleOwner` the test controls
- Arrange: fixture M, `CRD-101` lifted and held over "Done".
- Act: move the lifecycle to CREATED and back to RESUMED, then release the pointer.
- Expect: `DRAGGED_CARD` and `DROP_INDICATOR` are gone, "To do" shows 101, 102, no move is sent.
- Must fail when: the stop is treated as a drop, or the late release still drops.

### A103: A change of the window size ends the drag
- Source: `card-moves` > Interrupted drag > Window size changes; design 6 (`LocalWindowInfo`)
- Level: Feature UI, the window size is a state in the test
- Arrange: fixture M, `CRD-101` lifted and held over another column.
- Act: two cases: (a) phone 390x844 to 844x390, (b) desktop 1440x900 to 1300x900. Then release the pointer.
- Expect: `DRAGGED_CARD` and `DROP_INDICATOR` are gone before the release. "To do" shows 101, 102, no move is sent, no toast. A new long press lifts the card again.
- Must fail when: only a change of the window class ends the drag (the class stays the same in both cases), or the late release still drops.

### A17: A reload that removes the dragged card ends the drag
- Source: `card-moves` > Interrupted drag > Card deleted elsewhere
- Level: Feature UI
- Arrange: a refresh is started and held back. `CRD-101` is gone on the server. Lift `CRD-101` and hold it over "Done".
- Act: let the refresh finish, then release the pointer.
- Expect: `DRAGGED_CARD` is gone after the refresh. No move is sent, no toast.
- Must fail when: the drag keeps its own copy of the card and sends a move on release.

### A18: An open quick add field survives a drag
- Source: `card-moves` > Drag and other board controls > Open quick add
- Level: Feature UI
- Arrange: the quick add field in "Review" holds "Write docs".
- Act: drag `CRD-101` to "Done".
- Expect: "Done" holds `CRD-101`, `INLINE_FIELD` still holds "Write docs", no discard dialog.
- Must fail when: the drag counts as a tap outside or as another field opening.

### A19: Dragging down at the top of a column starts no refresh
- Source: `card-moves` > Drag and other board controls > Dragging down at the top
- Level: Feature UI (phone)
- Arrange: fixture M, column scrolled to the top.
- Act: lift `CRD-101`, drag it 600 px down, then release it in its gap.
- Expect: `repository.calls` holds only the first "load".
- Must fail when: the pull to refresh still sees the pointer events during the drag.

### Saving moves

### A20: Moves show at once while the server is slow
- Source: `card-moves` > Moves show at once > Slow connection
- Level: Feature UI
- Arrange: fixture M, the first move is held back.
- Act: drop `CRD-101` at the end of "Done"; then drop `CRD-102` at the end of "Review".
- Expect: before any answer: "To do" is empty with count 0, "Done" shows 110, 101 with count 2, "Review" shows 104, 105, 102 with count 3. No skeleton and no spinner.
- Must fail when: the board waits for the server, or a second drag is blocked.

### A21: A waiting move is still there when the board is opened again
- Source: `card-moves` > Moves show at once > Board opened again
- Level: App UI (tablet)
- Arrange: fixture M, the move is held back.
- Act: move `CRD-101` to "Done" with its accessibility action, tap "All boards", open the board again, let the move finish.
- Expect: while the move is held back, the opened board shows `SKELETON`, no column, and no second "load" was sent. Afterwards "Done" shows `CRD-101` and "To do" doesn't. Exactly one move was sent.
- Must fail when: the board loads beside the running move, or waiting moves end with the board's ViewModel, so `CRD-101` is back in "To do".

### A22: The second move waits for the answer to the first
- Source: `card-moves` > Moves are saved in drop order > Two quick moves
- Level: Feature UI
- Arrange: the first move is held back.
- Act: drop A in "Done", then B in "Review". Then let the first finish.
- Expect: one recorded move (A) while it is held back, then A, B.
- Must fail when: both moves are sent at once.

### A23: A failed earlier move doesn't push a later one to a wrong place
- Source: `card-moves` > Moves are saved in drop order > Earlier move failed
- Level: Feature UI
- Arrange: "To do" A, B; "Done" C. The first move is held back and will fail with a server error.
- Act: drop A after C, drop B after A, let the first move fail.
- Expect: B is sent with position 1. "Done" shows C, B and "To do" shows A.
- Must fail when: the position from the drop (2) is sent, which the server rejects.

### A24: Deleting a column waits for a move into it
- Source: `card-moves` > Moves are saved in drop order > Move, then delete the column
- Level: Feature UI
- Arrange: the move is held back.
- Act: drop `CRD-101` in "Done", open the menu of "Done", "Delete column", confirm. Then let the move finish.
- Expect: `repository.calls` has "moveCard" and no "deleteColumn" while the move is held back, and "deleteColumn" after "moveCard" at the end.
- Must fail when: moves and column writes use separate locks.

### A25: The server's answer brings cards from another device
- Source: `card-moves` > Confirmed moves follow the server > Server has more cards, and "No success toast"
- Level: Feature UI
- Arrange: after the load, `CRD-200` is added to "Done" on the server.
- Act: drop `CRD-101` at the end of "Done".
- Expect: "Done" shows `CRD-200` and `CRD-101` in the server's order. Still one "load". No toast.
- Must fail when: the answer is ignored after a success.

### A26: A server error puts the card back and says so
- Source: `card-moves` > Failed move is undone > Server error
- Level: Feature UI
- Arrange: the move will answer `Failed`.
- Act: drop `CRD-115` between the cards of "Review".
- Expect: "In progress" shows 115, 116 and "Review" 104, 105. One toast: "Couldn’t move CRD-115. It’s back in In progress."
- Must fail when: the toast names the target column, or the card returns to the end of its old column.

### A27: Only the failed move is undone
- Source: `card-moves` > Failed move is undone > Later move stays
- Level: Feature UI
- Arrange: the first move fails, the second works. The reload after the failure is held back.
- Act: drop A in "Done" and B in "Review".
- Expect: before the reload answers, A is back first in "To do" and B is in "Review". One toast, naming A.
- Must fail when: undo restores a copy of the board from before the first move, which also takes B back.

### A28: A move rejected as out of range
- Source: `card-moves` > Move rejected because the board changed > Out of range
- Level: Feature UI
- Arrange: the move answers `Stale`. The reload is held back.
- Act: drop `CRD-115` in "Review"; then let the reload finish.
- Expect: while the reload runs, `CRD-115` is already back in its old place and no toast shows. Afterwards: one toast "Couldn't move CRD-115. The board changed on another device, so it was reloaded.", two "load" in total, and the board as the server has it.
- Must fail when: the toast claims the reload before it is done, or the card only jumps back with the reload.

### A29: The target column is gone
- Source: `card-moves` > Move rejected because the board changed > Target column deleted
- Level: Feature UI
- Arrange: after the load, "Review" is removed on the server.
- Act: drop `CRD-115` in "Review".
- Expect: after the reload "Review" doesn't exist, `CRD-115` is in "In progress", and the toast from A28 shows once.
- Must fail when: the reload keeps columns the server no longer has.

### A88: The toast names the column as it is called now
- Source: `card-moves` > Failed move is undone > Column renamed meanwhile; D26 in decisions.md
- Level: Feature UI
- Arrange: the board shows "Doing" with `CRD-115`. On the server it is already called "In progress". A pull to refresh is running and held back. The move will answer `Failed`.
- Act: drop `CRD-115` in "Review", then let the refresh finish, which brings the new name before the move is sent.
- Expect: one toast: "Couldn’t move CRD-115. It’s back in In progress."
- Must fail when: the name from the drop ("Doing") is used.

### A89: A rejected move whose reload fails too
- Source: `card-moves` > Move rejected because the board changed > Reload fails too; D29
- Level: Feature UI
- Arrange: the move answers `Stale`, the second load fails.
- Act: drop `CRD-115` in "Review".
- Expect: `CRD-115` is back in its old place in "In progress". Exactly one toast: "Couldn't refresh the board. Check your connection and try again."
- Must fail when: the text that says the board was reloaded shows, or both do.

### A30: A lost response corrects itself
- Source: `card-moves` > Reload after a failed move > Lost response
- Level: Feature UI
- Arrange: the server applies the move, the repository answers `Failed`.
- Act: drop `CRD-115` in "Review".
- Expect: the failure toast, a second "load", then `CRD-115` in "Review". One move was sent.
- Must fail when: nothing is reloaded, so the card stays in the wrong column.

### A31: The reload waits for the other moves
- Source: `card-moves` > Reload after a failed move > More moves waiting
- Level: Feature UI
- Arrange: three moves are held back one by one.
- Act: drop three cards. Fail the first, then let the second and the third finish.
- Expect: one "load" in total until the third is answered, then a second one after the last "moveCard".
- Must fail when: the reload is queued as soon as the first move fails, and then runs before the third answer is known.

### A90: The reload after a failure finds no board
- Source: `card-moves` > Reload after a failed move > Reload finds no board; D29
- Level: App UI (tablet)
- Arrange: the move answers `Failed`, the second load answers `BoardNotFound`, the next board list is without the board.
- Act: move `CRD-115` from "In progress" to "Review".
- Expect: exactly two toasts in this order: "Couldn’t move CRD-115. It’s back in In progress.", "This board no longer exists." The board list shows without the board.
- Must fail when: a background reload treats a missing board like any failed reload and stays on the dead board.

### A91: A board deleted elsewhere, found out after leaving
- Source: `card-moves` > Reload after a failed move > Board deleted elsewhere after leaving; D29
- Level: App UI (tablet)
- Arrange: the move is held back and will answer `Failed`. The next board list is without the board.
- Act: move `CRD-115` to "Review", tap "All boards", then fail the move.
- Expect: exactly one toast, "Couldn’t move CRD-115. It’s back in In progress." The board disappears from the list and the sidebar. The board itself is not loaded again.
- Must fail when: nothing is reloaded after leaving, or a second toast explains the missing board.

### A32: A later move of the same card hides the first failure
- Source: `card-moves` > Same card moved again > Only the first fails
- Level: Feature UI
- Arrange: first move fails, second works.
- Act: drop `CRD-101` in "Review", then in "Done", before the first is answered.
- Expect: `CRD-101` is in "Done", never in "To do" after the failure, and no toast.
- Must fail when: every failure shows a toast or moves the card back.

### A33: Both moves of the same card fail
- Source: `card-moves` > Same card moved again > Both fail
- Level: Feature UI
- Arrange: both moves answer `Failed`.
- Act: as in A32.
- Expect: `CRD-101` is first in "To do". One toast: "Couldn’t move CRD-101. It’s back in To do."
- Must fail when: the toast names "Review", the column the second drop started from.

### A34: A failure after leaving shows on the board list
- Source: `card-moves` > Leaving the board keeps saving > Failure after leaving
- Level: App UI (tablet), with the app's own toast controller
- Arrange: fixture M, the move is held back.
- Act: move `CRD-115` from "In progress" to "Review", tap "All boards", then fail the move.
- Expect: the board list is the current screen and the text "Couldn’t move CRD-115. It’s back in In progress." is on screen.
- Must fail when: the board screen shows the toast, so it is lost with that screen.

### A35: Moves are still sent after leaving
- Source: `card-moves` > Leaving the board keeps saving > Success after leaving
- Level: App UI (tablet)
- Arrange: the first move is held back.
- Act: move two cards, tap "All boards", let the moves finish.
- Expect: both moves are recorded in order. No toast.
- Must fail when: leaving cancels the second move.

### A36: The board is gone while the user is on the Labels page
- Source: `card-moves` > Board gone after leaving > On the Labels page
- Level: App UI (tablet, the sidebar is visible)
- Arrange: two moves of `CRD-101` and `CRD-102`; the first is held back and will answer `BoardNotFound`. The next board list from the server has no such board.
- Act: move both cards, tap "Labels", let the first move answer. Then tap "All boards".
- Expect: the Labels page stays. Exactly one toast: "Couldn't move CRD-101. The board changed on another device, so it was reloaded." One move was sent. The board is neither in the sidebar nor in the list.
- Must fail when: the app jumps to the board list, "This board no longer exists." shows, or the list isn't reloaded.

### A101: The board is gone and the board list can't reload
- Source: `card-moves` > Board gone after leaving > Board list reload fails
- Level: App UI (tablet)
- Arrange: a move is held back and will answer `BoardNotFound`. The next `getBoards` call fails with no network, the one after it answers a list without the board.
- Act: move `CRD-101` to "Done", tap "All boards", let the move answer; then pull the board list to refresh.
- Expect: exactly one toast: "Couldn't refresh the board. Check your connection and try again." The board is still in the list and the sidebar. After the pull to refresh it is in neither, and there is no further toast.
- Must fail when: the board is removed from the list without a reload, the text claims a reload, or the board list's own failure toast shows too.

### A96: A covered board turns out to be gone after a network error
- Source: `card-moves` > Board gone after leaving > Covered board after a network error; decisions.md > Settled without a question
- Level: App UI (tablet)
- Arrange: a move is held back and will answer `Failed`. The next load of the board answers `BoardNotFound`, the next board list is without the board.
- Act: move `CRD-115` from "In progress" to "Review", open the Labels page on top of the board through the nav controller (the board stays in the back stack), let the move answer.
- Expect: the Labels page stays. Exactly one toast: "Couldn’t move CRD-115. It’s back in In progress." The board is gone from the sidebar.
- Must fail when: the reload leaves the board view at once and takes the user off the Labels page, or a second toast shows.

### A92: Going back to a covered board that is gone
- Source: `card-moves` > Board gone after leaving > Back to the covered board; D25
- Level: App UI (tablet), two cases
- Arrange: a move is held back. Case (a): it will answer `BoardNotFound`. Case (b): it will answer `Failed` and the next load of the board `BoardNotFound`. In both, the next board list is without the board.
- Act: move `CRD-101` to "Done", open the Labels page on top of the board as in A96, let the move answer, then go back.
- Expect: on the Labels page one toast: (a) "Couldn't move CRD-101. The board changed on another device, so it was reloaded.", (b) "Couldn’t move CRD-101. It’s back in To do." After going back: the board list shows without the board, and a second toast "This board no longer exists."
- Must fail when: the covered board forgets what it learned and shows its old cards again.

### A37: Deleting the board drops its waiting moves
- Source: `card-moves` > Moves of a deleted board > Delete with a waiting move
- Level: App UI (tablet)
- Arrange: two moves, the first is held back.
- Act: "Board actions" > "Delete board" > confirm; the server accepts it. Then let the first move finish.
- Expect: the board list shows, one move was sent, no toast.
- Must fail when: the delete waits in line behind the moves (the second one is then sent), or the queue goes on after the delete.

### A38: A running move fails during a successful delete
- Source: `card-moves` > Moves of a deleted board > Running move fails during the delete
- Level: App UI (tablet)
- Arrange: one move and the delete are both held back.
- Act: move a card, confirm the delete, answer the move with `BoardNotFound`, then let the delete succeed.
- Expect: the board list shows. No toast at any time.
- Must fail when: the move's result is handled at once, so a toast shows before the delete is answered.

### A100: A running reload finds no board during the delete
- Source: `card-moves` > Moves of a deleted board > Running reload during the delete, Reload finds no board and the delete fails; design 3 > Delete
- Level: App UI (tablet), two cases
- Arrange: the move answers `Failed`. The reload that follows and the delete are both held back. The load will answer `BoardNotFound`.
- Act: move `CRD-115` to "Review", confirm "Delete board", let the load answer, then let the delete (a) succeed, (b) fail with a network error.
- Expect: before the delete is answered, the only toast is the move's failure text and the board list doesn't show yet. (a) The board list shows and no further toast came. (b) The board list shows, and the delete's failure text and then "This board no longer exists." came once each, in this order.
- Must fail when: the missing board is reported as soon as the load answers, it is forgotten after a failed delete, or the delete's failure text comes last.

### A39: Both failures are reported and moves go on when the delete fails
- Source: `card-moves` > Moves of a deleted board > Delete fails; D28 (a), (b)
- Level: App UI (tablet)
- Arrange: two moves (`CRD-115` to "Review", `CRD-101` to "Done") and the delete; the first move and the delete are held back.
- Act: move both cards, confirm the delete, answer the first move with `Failed`, then fail the delete with a network error.
- Expect: before the delete is answered: one move was sent and no toast. Afterwards: the toast controller got the move's failure text and the existing delete failure text, once each and in this order; the second move is sent; `CRD-115` is in "In progress" and `CRD-101` in "Done". (That a later toast replaces an earlier one is `ToastHostStateTest`.)
- Must fail when: the delete's toast comes first and is replaced by the move's, results held back during the delete are thrown away, or the line stays blocked after the failed delete.

### A40: Logout drops waiting moves
- Source: `card-moves` > Waiting moves at sign-out > Logout
- Level: App UI (tablet)
- Arrange: two moves, the first is held back.
- Act: log out, then fail the first move.
- Expect: the login screen shows, one move was sent, no toast.
- Must fail when: the queue isn't cleared at sign-out.

### A41: The next user's moves don't wait for the old one
- Source: `card-moves` > Waiting moves at sign-out > Next user
- Level: App UI (tablet)
- Arrange: Ann's move is held back.
- Act: Ann logs out, Bob logs in and opens the board (same fixture), moves `CRD-102` to "Done". Then Ann's move fails.
- Expect: Bob's move is recorded while Ann's is still held back. After Ann's failure: no toast, `CRD-102` stays in "Done", no extra load.
- Must fail when: the old lock is kept (Bob's load or move hangs), or the late result is applied.

### A97: A toast doesn't survive the sign-out
- Source: `card-moves` > Waiting moves at sign-out > Toast still showing, and the requirement text ("whatever it is about")
- Level: App UI (tablet), with the app's own toast controller
- Arrange: an error toast is on screen: (a) "Couldn’t move CRD-115. It’s back in In progress.", (b) "Couldn't refresh the board. Check your connection and try again." after a failed pull to refresh.
- Act: (a) log out, (b) end the session on its own. Then log in again and let a move fail.
- Expect: the login screen shows without any toast, in (b) with the session expired banner. After the new login no old toast comes back, and the new failure's toast shows.
- Must fail when: error toasts stay until they are closed, only move toasts are removed, or the toast host no longer shows anything after a clear.

### A98: The session ends while the app is closed
- Source: `card-moves` > Waiting moves at sign-out > Session ends while the app is closed; design 3 > Sign-out without an activity
- Level: App UI (tablet), with the app's own toast controller. The app is closed and reopened in the same Koin (see Helpers).
- Arrange: Ann moves three cards; the first two moves are held back one after the other.
- Act: close the app. Answer the first move with `Failed`, so its toast waits and the second move is sent. End the session. Open the app again, log in as Bob with his board list held back. Answer the second move with `Failed`. Then let Bob's list load (without Ann's board).
- Expect: the third move is never sent. No toast shows at any time after reopening. Ann's board is neither on the board list nor in the sidebar, also not while Bob's list loads.
- Must fail when: the stores are only cleared on a change from signed in to signed out, which the new `AppViewModel` never sees.

### A99: A move finds the session ended
- Source: `card-moves` > Waiting moves at sign-out > A move finds the session ended
- Level: App UI (tablet), with the app's own toast controller
- Arrange: two moves; the first is held back. Its `beforeAnswer` ends the session on its own (`session.expire()`), then it answers `Failed`.
- Act: move two cards, release the first.
- Expect: one move was sent. The login screen shows "Your session has expired. Log in again to continue." and no toast, also after the clock ran on. The board isn't loaded again.
- Must fail when: the queue handles the answer before the sign-out reaches it and sends the second move. (`mob-cards-connect` repeats this with the real session manager.)

### Accessibility moves

### A42: Which move actions a card offers
- Source: `card-moves` > Accessibility move actions > Middle card, Only card
- Level: Feature UI
- Arrange: "To do" with three cards, "Done" with one.
- Act: read the custom action labels of the second card in "To do" and of the card in "Done".
- Expect: exactly "Move up", "Move down", "Move to “Done”" for the first, exactly "Move to “To do”" for the second. No node shows any of these texts.
- Must fail when: the card's own column is offered, or up/down show where they can't work.

### A43: "Move to" puts the card at the end and saves it
- Source: `card-moves` > Accessibility move actions > Move to a column
- Level: Feature UI
- Arrange: "Done" holds 3 cards.
- Act: run "Move to “Done”" on `CRD-101`.
- Expect: `CRD-101` is the fourth card of "Done". One move with position 3.
- Must fail when: the action puts the card on top or only changes the screen.

### A104: Columns with the same name have their own actions
- Source: `card-moves` > Move actions on special boards > Columns with the same name
- Level: Feature UI
- Arrange: columns "To do" (two cards), "Review" (one card), "Review" (two cards).
- Act: read the actions of the first card in "To do", then run "Move to “Review”, column 3".
- Expect: exactly "Move down", "Move to “Review”, column 2", "Move to “Review”, column 3". The card is the third card of the third column, the second column is unchanged, and one move with that column's ID is sent.
- Must fail when: both actions have the same label (Android then runs the first one), or the number counts from 0 or only among the "Review" columns.

### A105: A board with many columns
- Source: `card-moves` > Move actions on special boards > Many columns
- Level: Feature UI, on Android host and iOS
- Arrange: 40 columns "Column 1" to "Column 40", three cards in the first.
- Act: read the actions of the second card; run "Move to “Column 30”".
- Expect: exactly 31 actions: "Move up", "Move down" and "Move to “Column 2”" to "Move to “Column 30”", in this order. The card ends in column 30.
- Must fail when: all columns are offered. Compose on Android throws at 32 actions.

### A44: The move is announced
- Source: `card-moves` > Move announcement > Announcement; design 8 (`MOVE_ANNOUNCEMENT`)
- Level: Feature UI
- Arrange: "Done" held 3 cards.
- Act: run "Move to “Done”".
- Expect: `MOVE_ANNOUNCEMENT` has the text "Moved to “Done”, position 4 of 4" and is a polite live region.
- Must fail when: the event is sent but nothing reads it out.

### A93: While filtered, the announcement counts visible cards
- Source: `card-moves` > Move announcement > Announcement while filtered; D28 (e), (f)
- Level: Feature UI
- Arrange: "Done" holds D1, D2, D3; a search shows only D1 there and X in "To do".
- Act: run "Move to “Done”" on X. Then "Clear filters".
- Expect: `MOVE_ANNOUNCEMENT` reads "Moved to “Done”, position 2 of 2". Position 3 was sent, and without the filter "Done" shows D1, D2, D3, X.
- Must fail when: the full column is counted (4 of 4), or the card lands after D1.

### Board view

### A45: An unfiltered board looks as before
- Source: `board-view` > Board content area > Board with columns and cards, Single card
- Level: Feature UI, two boards
- Arrange: fixture F; a board with one card.
- Act: open each.
- Expect: F: the board name, `CRD`, "12 cards", the 4 columns left to right and their cards top to bottom in position order, counts "4", "3", "2", "3" and an "Add card to “{name}”" button per column. The other board: "1 card".
- Must fail when: the new counts show "4/4" without a filter. (Regression test.)

### A46: The header keeps counting all cards while filtered
- Source: `board-view` > Board content area > Filtered board
- Level: Feature UI
- Arrange: fixture F.
- Act: search `token` and select `api`, so 2 cards match.
- Expect: the header still shows "12 cards".
- Must fail when: the header counts the filtered cards.

### A47: Empty states without a filter
- Source: `board-view` > Empty board and empty column > All columns deleted, New board
- Level: Feature UI
- Arrange: a board with "To do" and "Done", no cards.
- Act: open it; then delete both columns through their menus.
- Expect: "No cards yet" twice. At the end "This board has no columns" with "Add column".
- Must fail when: "No matching cards" replaces the text on an unfiltered board. (Regression test.)

### A48: No columns while filtered
- Source: `board-view` > Empty board and empty column > No columns while filtered
- Level: Feature UI
- Arrange: a board with one column, search `token`.
- Act: delete the column through its menu.
- Expect: "This board has no columns" and an "Add column" button that opens the field when tapped.
- Must fail when: the rule that hides "Add column" also hides it in the empty state.

### A49: A board deleted on another device
- Source: `board-view` > Missing board > Board deleted on another device
- Level: App UI (tablet)
- Arrange: the board list shows the board; its load answers `BoardNotFound`; the next list is without it.
- Act: open the board.
- Expect: the board list shows, with one toast "This board no longer exists.", and the board is in neither the list nor the sidebar.
- Must fail when: the changed "Missing board" handling drops this case. (Regression test.)

### A50: A card move finds the board gone while it is on screen
- Source: `board-view` > Missing board > Card move on a missing board
- Level: App UI (tablet)
- Arrange: two moves; the first is held back and will answer `BoardNotFound`. The next list is without the board.
- Act: move two cards, let the first answer.
- Expect: the board list shows without the board. Exactly one toast: "This board no longer exists." One move was sent.
- Must fail when: the queue's message shows as well, or the second move is still sent.

### Filter

### A51: No filter controls before the board is there
- Source: `board-filter` > Filter controls in the header > Loading, and "when the load failed"
- Level: Feature UI (phone and desktop)
- Arrange: the load is held back.
- Act: look while it loads; let it fail; tap "Try again" and let it work.
- Expect: `SEARCH`, `SEARCH_TOGGLE` and `LABEL_FILTER` don't exist while loading and in the error state. After the load the search (toggle on phones, field on desktop) and the label filter exist.
- Must fail when: the controls depend on the header hint instead of the loaded board.

### A52: Controls depend on labels, not on columns
- Source: `board-filter` > Filter controls in the header > No labels, No columns
- Level: Feature UI, two cases
- Arrange: (a) a board with cards, no user labels. (b) a board without columns, label `api`.
- Act: open it.
- Expect: (a) search, no label filter. (b) both.
- Must fail when: the label filter looks at the labels on the cards, or the empty board state drops the controls.

### A53: Filtering sends nothing
- Source: `board-filter` > Filtering happens on the device > No request
- Level: Feature UI
- Arrange: fixture F loaded. Note all call counts.
- Act: type `token`, select `api`, unselect it, clear the filters.
- Expect: the matches change each time and no fake (board, cards, moves, labels) got another call.
- Must fail when: opening the label list loads the labels again.

### A54: What a search text matches
- Source: `board-filter` > Text search > Title, Description, Display ID, Surrounding spaces, Decomposed accent, Case folding beyond lowercase
- Level: Feature UI, one table
- Arrange: a board `CRD` with one column: `CRD-1` "Single-flight token refresh", `CRD-2` "Refresh token transport", `CRD-3` "Sync" with the description "Uses a websocket.", `CRD-4` "Café" (U+00E9), `CRD-5` "Straße", `CRD-11`, `CRD-112`, `CRD-118`, `CRD-101` with plain titles.
- Act: type each text.
- Expect: `TOKEN ref` = 1. `websocket` = 3. `crd-11` = 11, 112, 118. `  token ` = 1, 2. `cafe` + U+0301 = 4. `STRASSE` = 5.
- Must fail when: words are matched one by one (`TOKEN ref` also finds 2), the description or the ID isn't searched, the text isn't trimmed or normalized, or only lowercase letters are compared.

### A55: Spaces only is no search
- Source: `board-filter` > Text search > Spaces only
- Level: Feature UI
- Arrange: fixture F.
- Act: type three spaces.
- Expect: all 12 cards, plain counts, no `FILTER_BAR`, "Add card" buttons visible.
- Must fail when: the filter counts as active because the field isn't empty.

### A56: Labels combine with "or"
- Source: `board-filter` > Label filter > Any selected label
- Level: Feature UI
- Arrange: fixture F.
- Act: select `api` and `bug`.
- Expect: exactly 101, 106, 112, 115, 123.
- Must fail when: a card needs all selected labels (only 112 shows).

### A57: Text and labels combine with "and"
- Source: `board-filter` > Label filter > Text and label
- Level: Feature UI
- Arrange: fixture F.
- Act: search `token`, select `api`.
- Expect: exactly 101 and 112. "Token cache" (109) doesn't show.
- Must fail when: either match is enough.

### A58: The list has all labels of the user, in label order
- Source: `board-filter` > Label list > Unused label; order from shared `api-conventions` > Label list order
- Level: Feature UI
- Arrange: labels from the source in the order `frontend`, `Bug`, `docs`, `api`; no card carries `docs`.
- Act: open the label filter.
- Expect: the title "Filter by label" and rows top to bottom `api`, `Bug`, `docs`, `frontend`.
- Must fail when: the list is built from the cards' labels, or uppercase names sort first.

### A59: A checked label filters behind the open list
- Source: `board-filter` > Label list > Applied at once
- Level: Feature UI (desktop and phone)
- Arrange: fixture F, list open.
- Act: check `api`.
- Expect: the list is still open and `CRD-102` is gone from the board.
- Must fail when: the filter is applied on closing.

### A60: "Clear" in the list
- Source: `board-filter` > Label list > Clear
- Level: Feature UI
- Arrange: fixture F, search `token`, `api` and `web` checked, list open.
- Act: tap "Clear" in the list.
- Expect: no row is checked, the list is open, the search field still holds `token` and 101, 109, 112 show.
- Must fail when: "Clear" does the same as "Clear filters" or closes the list.

### A61: The sheet button counts live
- Source: `board-filter` > Label list per window class > Live count, One and none, No filter set
- Level: Feature UI (phone)
- Arrange: fixture F, no filter.
- Act: open the sheet and close it; search `token`, open it again; check `api`; uncheck it and check `bug`; uncheck it and check `docs`. Then tap the button.
- Expect: "Show 12 cards", then after the search "Show 3 cards", then "Show 2 cards", "Show 1 card", "Show 0 cards", enabled each time. The tap closes the sheet and `docs` stays selected.
- Must fail when: no filter counts as 0 matches, the button ignores the text, or it is disabled at 0.

### A62: Swiping the sheet away keeps the filter
- Source: `board-filter` > Label list per window class > Swipe the sheet away
- Level: Feature UI (phone)
- Arrange: fixture F, sheet open.
- Act: check `api`, swipe the sheet down.
- Expect: the sheet is gone, exactly 101, 112, 115, 123 match ("4 of 12 cards match").
- Must fail when: a dismiss undoes the changes.

### A63: Find a label
- Source: `board-filter` > Label list per window class > Find a label, No label found
- Level: Feature UI (tablet)
- Arrange: labels `api`, `backend`, `bug`; `api` checked; list open.
- Act: type `END` into "Find a label"; then ` zzz `; then clear it.
- Expect: only the row `backend`; then "No labels match “zzz”."; then all rows with `api` still checked. The board stays filtered by `api` the whole time.
- Must fail when: the label search changes the selection or the board's search text.

### A94: "Find a label" is empty when the list opens again
- Source: `board-filter` > Label list per window class > List opened again; D27 (c)
- Level: Feature UI (tablet)
- Arrange: labels `api`, `backend`, `bug`; `api` checked; "Find a label" holds `END`.
- Act: close the list by a tap outside, open it again.
- Expect: the field is empty, all three rows show, `api` is still checked.
- Must fail when: the label search is kept with the filter, or the reset also clears the selection.

### A64: The search icon closes the field and clears the text
- Source: `board-filter` > Search field on phones (opens with focus) > Close with the icon
- Level: Feature UI (phone)
- Arrange: fixture F, `api` selected.
- Act: tap `SEARCH_TOGGLE`, type `token`, tap `SEARCH_TOGGLE`, tap it once more.
- Expect: the field is open and focused after the first tap. After the second it is gone and 101, 112, 115, 123 show. After the third it is open and empty.
- Must fail when: closing only hides the field, so a hidden text still filters.

### A65: Android back closes the search field first
- Source: `board-filter` > Search field on phones > Android back
- Level: Device UI (phone)
- Arrange: the search field is open with `token`.
- Act: press back.
- Expect: the field is gone, all cards show, `onBack` wasn't called and the board still shows.
- Must fail when: back leaves the board.

### A66: X clears the text and keeps the field
- Source: `board-filter` > Search field on phones > X
- Level: Feature UI (phone)
- Arrange: the field holds `token`.
- Act: tap "Clear search".
- Expect: `SEARCH` exists and is empty, all cards show, "Clear search" is gone.
- Must fail when: X closes the field.

### A67: A search text stays visible when the window shrinks
- Source: `board-filter` > Search field on phones > Window shrinks to phone size
- Level: Feature UI, the window class is a state in the test
- Arrange: tablet, search `token`.
- Act: switch to phone.
- Expect: `SEARCH` shows with `token`. One tap on `SEARCH_TOGGLE` closes it and clears the text.
- Must fail when: the phone field only follows the icon's own flag, so the text filters unseen or the first tap "opens" it.

### A95: A text cleared on a wide window leaves no open field
- Source: `board-filter` > Search field on phones > Text cleared before the window shrinks; D27 (d)
- Level: Feature UI, the window class is a state in the test
- Arrange: tablet. Two cases: started on the tablet; started on a phone with the search field opened there, then grown to tablet.
- Act: type `token`, tap "Clear search", switch to phone.
- Expect: `SEARCH` doesn't exist. One tap on `SEARCH_TOGGLE` opens it.
- Must fail when: clearing marks the field as open on every layout, or the flag from the earlier phone layout survives.

### A68: The tablet header fits next to the sidebar
- Source: `board-filter` > Search field on wide windows > Tablet portrait
- Level: App UI (834 dp, with the sidebar)
- Arrange: fixture F.
- Act: open the board.
- Expect: the bounds of `SEARCH`, `LABEL_FILTER` and "Board actions" lie inside the window and don't intersect each other or the board name. `SEARCH` is between 137 and 240 dp wide.
- Must fail when: the title takes the free space and pushes the controls out.

### A69: A long board name gives way
- Source: `board-filter` > Search field on wide windows > Long board name ("in the same window" follows the 600 dp scenario; the requirement text gives the same result at 834 dp)
- Level: App UI with the sidebar, two windows: 600 dp and 834 dp wide
- Arrange: the board's name has 100 characters.
- Act: open the board.
- Expect: `SEARCH` is 137 dp wide (0.5 dp tolerance). The name in the header is cut off with an ellipsis (text layout result). The checks of A68 hold.
- Must fail when: the field shrinks below 137 dp or the name wraps.

### A106: The narrowest tablet window
- Source: `board-filter` > Search field on wide windows > Narrowest tablet window; `openspec/specs/design-system` (phone under 600 dp)
- Level: App UI, 1000 dp high, two widths
- Arrange: fixture F, the board name "Cardigan v1".
- Act: open the board at 600 dp; at 599 dp.
- Expect: 600 dp: the sidebar shows, `SEARCH` is at least 137 dp wide, and the bounds of `SEARCH`, `LABEL_FILTER` and "Board actions" lie inside the window and don't intersect each other, the sidebar or the board name. 599 dp: no sidebar and no `SEARCH`, but `SEARCH_TOGGLE`, `LABEL_FILTER` and "Board actions" inside the window without an overlap.
- Must fail when: the header needs more room than the window has next to the sidebar and pushes the menu out.

### A70: The filter bar on wide windows
- Source: `board-filter` > Active filter summary > Wide window, One match
- Level: Feature UI
- Arrange: fixture F.
- Act: type ` token `, select `api`; then clear and search `websocket`.
- Expect: `FILTER_BAR` shows "2 of 12 cards match", "“token”", `api` and "Clear filters", and `LABEL_FILTER` shows 1. Then "1 of 12 cards match".
- Must fail when: the raw text is quoted (“ token ”), or one match reads "1 of 12 card matches".

### A71: Remove a label chip on a phone
- Source: `board-filter` > Active filter summary > Remove a chip on a phone
- Level: Feature UI (phone)
- Arrange: fixture F, `api` and `web` selected.
- Act: tap "Remove “api” from the filter".
- Expect: "4 of 12 cards match", the `web` chip is still there above the bar, the `api` chip is gone.
- Must fail when: removing a chip clears every label.

### A72: "Clear filters" on a phone
- Source: `board-filter` > Clear filters > Clear on a phone
- Level: Feature UI (phone)
- Arrange: fixture F, the field holds `token`, `api` selected.
- Act: tap "Clear filters".
- Expect: the board is unfiltered, no chip, no bar, `SEARCH` exists and is empty.
- Must fail when: clearing also closes the field, or leaves the labels.

### A73: Column counts while filtered
- Source: `board-filter` > Filtered columns > Counts
- Level: Feature UI
- Arrange: fixture F.
- Act: search `token` and select `api`.
- Expect: "To do" shows "1/4" and only 101. "Review" shows "0/2" and "No matching cards". All four columns show.
- Must fail when: columns without a match are hidden, or the total counts only matches.

### A74: An empty column while filtered
- Source: `board-filter` > Filtered columns > Empty column
- Level: Feature UI
- Arrange: fixture F plus an empty column "Later".
- Act: search `token`.
- Expect: "Later" shows "0/0" and "No matching cards", not "No cards yet".
- Must fail when: the empty-column text is checked before the filter.

### A75: The delete dialog counts all cards
- Source: `board-filter` > Filtered columns > Delete a filtered column
- Level: Feature UI
- Arrange: as A73.
- Act: menu of "To do" > "Delete column".
- Expect: "Its 4 cards will be deleted too. This can’t be undone." and "Delete column and 4 cards".
- Must fail when: the dialog uses the visible cards (1).

### A76: No match for a search on a wide window
- Source: `board-filter` > No results > Search on a wide window
- Level: Feature UI (tablet)
- Arrange: fixture F. Two cases: without a label and with `api` selected.
- Act: search `kubernetes`.
- Expect: the bar shows "No cards match your search", "“kubernetes”" and "Clear filters". "No matching cards" shows in every column.
- Must fail when: the bar shows "0 of 12 cards match", or a selected label switches to the labels-only text.

### A77: No match with only labels on a wide window
- Source: `board-filter` > No results > Only labels on a wide window
- Level: Feature UI (tablet)
- Arrange: fixture F.
- Act: select `docs`.
- Expect: the bar shows "No cards match" and not "No cards match your search".
- Must fail when: wide windows always use the search text.

### A78: No match on a phone
- Source: `board-filter` > No results > Phone
- Level: Feature UI (phone)
- Arrange: fixture F.
- Act: search `kubernetes`.
- Expect: "No cards match" and "Clear filters". No "No cards match your search".
- Must fail when: the phone uses the wide text.

### A79: An open quick add field stays while filtering
- Source: `board-filter` > Adding while filtered > Open quick add, Filtered columns; D27 (b)
- Level: Feature UI
- Arrange: fixture F, the field in "Review" holds "Write docs".
- Act: search `token` ("Review" and "Done" have no match).
- Expect: the field still holds "Write docs". "Review" shows "0/2" and no "No matching cards"; "Done" shows "No matching cards". No "Add card to “…”" button in any column and no `ADD_COLUMN`.
- Must fail when: starting a filter closes the field or leaves the buttons, or the box shows above the open field.

### A80: A new card that doesn't match is saved but hidden
- Source: `board-filter` > Adding while filtered > New card doesn't match
- Level: Feature UI
- Arrange: as A79.
- Act: submit the field.
- Expect: one create with "Write docs", "Review" changes from "0/2" to "0/3", no tile "Write docs".
- Must fail when: new cards skip the filter until the next load.

### A81: The buttons stay hidden after the field closes
- Source: `board-filter` > Adding while filtered > Field closed
- Level: Feature UI
- Arrange: as A79.
- Act: tap "Cancel" in the field; then "Clear filters".
- Expect: no "Add card to “…”" button after the cancel, and "Review" now shows "No matching cards". After clearing: one button per column and `ADD_COLUMN`.
- Must fail when: closing the field always brings its button back.

### A107: An open "Add column" field stays while filtering
- Source: `board-filter` > Adding while filtered > Open add column field
- Level: Feature UI
- Arrange: fixture F, the "Add column" field holds "Blocked".
- Act: search `token`; submit the field; then "Clear filters".
- Expect: `INLINE_FIELD` still holds "Blocked" after the search. After the submit, one "addColumn:Blocked" was sent and the column "Blocked" shows with "0/0". No `ADD_COLUMN` shows until the filter is cleared, then it shows again.
- Must fail when: hiding the button also removes the open field, or submitting brings the button back.

### A82: A deleted label drops out of the selection
- Source: `board-filter` > Filter follows the loaded board > Label deleted elsewhere
- Level: Feature UI
- Arrange: fixture F, only `api` selected. The label source now returns the labels without `api`, and the server's cards no longer carry it.
- Act: pull to refresh.
- Expect: all 12 cards show, no filter bar.
- Must fail when: the old ID stays selected and the board looks empty.

### A108: The filter survives a screen on top of the board
- Source: `board-filter` > Lifetime of a filter > Back from a screen on top
- Level: App UI (phone)
- Arrange: fixture F, `token` and `api` set through the UI.
- Act: open the Labels page on top of the board through the nav controller, then go back.
- Expect: `SEARCH` shows with `token`, the `api` chip shows, "2 of 12 cards match", and exactly 101 and 112 show.
- Must fail when: the filter lives in the composition, or the `LayoutChange` on return closes the field.

### A83: The filter survives the app being ended by the system
- Source: `board-filter` > Lifetime of a filter > App restored by the system (Android)
- Level: Feature UI
- Arrange: fixture F, `token` and `api` set through the UI. The next load is held back.
- Act: replace the ViewModel with a new one built from the same `SavedStateHandle`, then let the load finish.
- Expect: the search field holds `token`, exactly 101 and 112 show, the bar shows "2 of 12 cards match".
- Must fail when: the labels are dropped because none are known before the load.

### A84: Opening the board again starts without a filter
- Source: `board-filter` > Lifetime of a filter > Board opened again
- Level: App UI (tablet)
- Arrange: fixture F, search `token`, `api` selected.
- Act: "All boards", open the board again.
- Expect: the field is empty, no filter bar, all cards show.
- Must fail when: the filter is kept per board outside the back stack entry.

### A85: The search icon's name
- Source: `board-filter` > Filter accessibility > Search icon
- Level: Feature UI (phone)
- Arrange: fixture F.
- Act: read the node `SEARCH_TOGGLE`.
- Expect: its content description is "Search cards" and it has a click action.
- Must fail when: the icon has no name.

### A86: A change of the match count is announced
- Source: `board-filter` > Filter accessibility > Results change; design 8 (`MATCH_ANNOUNCEMENT`)
- Level: Feature UI (phone and desktop)
- Arrange: fixture F, text `in` (matches 101, 102, 103).
- Act: type one more letter, so the text is `ing` (matches 101, 102).
- Expect: without Enter, the text of `MATCH_ANNOUNCEMENT` changes from "3 of 12 cards match" to "2 of 12 cards match", and so does the text in `FILTER_BAR`. `MATCH_ANNOUNCEMENT` is a polite live region both times. Nothing inside `FILTER_BAR` is a live region, so the change isn't read twice.
- Must fail when: results only update on submit, the invisible node keeps the first text, or the bar is announced as well.

### A109: The first letter is announced
- Source: `board-filter` > Filter accessibility > First letter; design 8 ("always exists on a loaded board. It is empty without a filter")
- Level: Feature UI (phone and desktop)
- Arrange: fixture F, no filter.
- Act: look at `MATCH_ANNOUNCEMENT`; type `p` (matches 102, 118, 121); change the text to `pqz`; "Clear filters".
- Expect: the node exists before the first letter, is a polite live region and has an empty text. Then it reads "3 of 12 cards match", then what the bar shows ("No cards match" on the phone, "No cards match your search" on the desktop), then it is empty again and still exists.
- Must fail when: the live region is only added together with the bar. A screen reader doesn't read a region that appears with its text.

## Component tests

### Placement rules (`:feature:boards:domain`, package `feature.boards.domain.detail`)

### C01: `placementFor` in another column without a filter
- Source: design 2 > Rules
- Level: Unit
- Unit under test: `BoardContent.placementFor`
- Technique: boundary (first, middle, last slot, empty column)
- Arrange: target A, B, C; X in another column; an empty column E.
- Act: slots 0, 1, 3 in the target, slot 0 in E.
- Expect: `(after=null, before=A, index=0)`; `(A, B, 1)`; `(C, null, 3)`; E: `(null, null, 0)`.
- Must fail when: `beforeCardId` is missing for a slot with a card above, so a fallback after a failed move has nothing to hold on to.

### C02: `placementFor` in the card's own column
- Source: design 2 > Rules (slot and index count without the dragged card)
- Level: Unit
- Unit under test: `BoardContent.placementFor`
- Technique: boundary
- Arrange: A, B, C.
- Act: A to slot 1 and 2; C to slot 0.
- Expect: `(B, C, 1)`; `(C, null, 2)`; `(null, A, 0)`.
- Must fail when: the index isn't corrected for the removed card when moving down.

### C03: `placementFor` is null when nothing changes
- Source: design 2 > Rules; `card-moves` > Drop without a change
- Level: Unit
- Unit under test: `BoardContent.placementFor`
- Technique: equivalence class
- Arrange: A, B, C unfiltered; A, B, C with A, C visible; A, X, B with only X visible; an only card.
- Act: every card into its own visible slot. C into slot 1 in the filtered column, X into slot 0.
- Expect: null each time. In the filtered column, C into slot 0 is not null (`before=A`, index 0).
- Must fail when: hidden cards count as neighbors, or a card that is the only visible one goes to the end of its column.

### C04: `placementFor` while filtered
- Source: design 2 > Rules; `card-moves` > Dropping while filtered
- Level: Unit
- Unit under test: `BoardContent.placementFor` with `visibleCardIds`
- Technique: decision table
- Arrange: X in another column. Targets: A, B, C, D with A, D visible; A, B, C with B visible; A, B with none visible.
- Act: slot 1; slot 0 and slot 1; slot 0.
- Expect: `(A, B, 1)`; `(null, B, 1)` and `(B, C, 2)`; `(B, null, 2)`.
- Must fail when: `beforeCardId` is the next visible card (D), or an empty set is treated like null (no filter).

### C05: Slots outside the range are pulled in
- Source: design 2 > Rules ("coerced into the valid range")
- Level: Unit
- Unit under test: `BoardContent.placementFor`
- Technique: boundary, numeric overflow
- Arrange: target A, B with X elsewhere; and A, B, C with C dragged in its own column.
- Act: slots -1, `Int.MIN_VALUE`, 3, `Int.MAX_VALUE`.
- Expect: the results of slot 0 and of the last slot. For C in its own column, `Int.MAX_VALUE` gives null.
- Must fail when: the own-slot check runs before the slot is pulled in, so a no-op is sent.

### C06: Unknown IDs and the end of a column
- Source: design 2 > KDoc of `placementFor` and `placementAtEnd`
- Level: Unit
- Unit under test: `placementFor`, `placementAtEnd`
- Technique: equivalence class
- Arrange: "To do" A, B, C; "Done" D; an empty column E.
- Act: an unknown card, an unknown column; `placementAtEnd` for A to "Done", A to E, A to "To do", C to "To do".
- Expect: null for both unknowns, in both functions. Then `(D, null, 1)`, `(null, null, 0)`, `(C, null, 2)`, null.
- Must fail when: an unknown ID throws, or the last card is moved onto itself.

### C07: `positionIn` falls back in order
- Source: design 2 > Rules (`positionIn`)
- Level: Unit
- Unit under test: `CardPlacement.positionIn`
- Technique: decision table
- Arrange: placement after A, before B, index 5.
- Act: lists [A, B]; [A, Z, B]; [Z, B]; [Z, Y]; []; and index 1 with [Z, Y, W].
- Expect: 1; 1; 1; 2; 0; 1.
- Must fail when: the stored index wins over the neighbors, or it isn't limited to the list's size.

### C08: `withMoves` applies moves in order and skips the impossible ones
- Source: design 2 > KDoc of `withMoves`
- Level: Unit
- Unit under test: `BoardContent.withMoves`
- Technique: state transition
- Arrange: "To do" A, B; "Done" C. Moves: A after C; unknown card; B to an unknown column; B after A; A to the top of "To do".
- Act: apply the first four, then all five, then an empty list.
- Expect: "Done" C, A, B with "To do" empty; then "To do" A and "Done" C, B; then the same board. Every card exists exactly once each time.
- Must fail when: a card is removed before its target column is checked (B disappears), or a second move of a card leaves a copy.

### C09: `withMovedCards` takes the server's answer
- Source: design 2 > KDoc of `withMovedCards`
- Level: Unit
- Unit under test: `BoardContent.withMovedCards`
- Technique: equivalence class
- Arrange: "To do" A, B; "Review" D; "Done" C.
- Act: an answer with "To do" [B] and "Done" [C, A, N, D] (N is new, D came from "Review" on another device); then an answer with "Done" [].
- Expect: "To do" B, "Review" empty, "Done" C, A, N, D. The second answer empties "Done" and leaves the others alone.
- Must fail when: only the moved card is taken over, or D shows in two columns.

### C10: No drop loses, doubles or reorders other cards
- Source: design 2; shared `domain-ordering` > Cards have dense positions in their column
- Level: Unit
- Unit under test: `placementFor`, `positionIn`, `withMoves` together
- Technique: exhaustive check over a small board
- Arrange: two columns with 4 and 2 cards and every set of visible cards that contains the dragged one.
- Act: every card, every column, every valid slot. Apply the result with `withMoves`.
- Expect: for a non-null placement: all cards exist once, the others keep their relative order, the card is in the target column, and among the visible cards it is at exactly that slot. `positionIn` of the other cards equals `index`.
- Must fail when: any mix of hidden and visible cards puts the card one place off.

### C11: The placeholder repository fails every move
- Source: design 1 (`NotConnectedCardMoveRepository` answers `Failed`, bound in `boardsDataModule`)
- Level: Unit in `:feature:boards:data`, and the binding in `:composeApp` `AppModulesTest.boardSourcesFailUntilTheConnectChanges`
- Unit under test: `NotConnectedCardMoveRepository`, `appModules(isDebug = false)`
- Technique: equivalence class
- Arrange: the object; Koin with the release modules.
- Act: `moveCard(...)`.
- Expect: `Result.Error(CardMoveError.Failed)` both times.
- Must fail when: the release build binds nothing or the temporary in-memory data.
- Note: the binding part (`AppModulesTest.boardSourcesFailUntilTheConnectChanges`) was dropped. The user decided this on 2026-12-17: tests that only resolve Koin definitions or only test stand-ins are removed.

### `CardMoveQueue` (`:feature:boards:presentation`, package `detail`)

Arrange for all: `FakeCardMoveRepository`, `FakeToastController`, a real `BoardListReloader` over `FakeBoardRepository`, a test scope. `confirm(content)` was called with fixture M unless stated otherwise. "On screen" means `attach(boardId)` with `isOnScreen = true`, "covered" an attachment with `isOnScreen = false`, "left" no open attachment. The test calls `reloadFinished` in the place of the ViewModel. Toast names: *failed* = `board_view_move_card_failed`, *stale* = `board_view_move_card_stale`, *refresh* = `board_view_refresh_failed`.

### C12: Each position uses the latest confirmed order, also without a board screen
- Source: design 3 > Sending, Events; `card-moves` > Leaving the board keeps saving
- Level: Unit
- Unit under test: `enqueue`, `waiting`
- Technique: state transition, ordering
- Arrange: nobody collects `events`. A board with ten cards in "To do" and one in "Done". Ten moves, one per card, to the end of "Done" with placements from the shown board; each is held back. The first answer holds a new card N on top of "Done".
- Act: enqueue all, then release them one by one.
- Expect: `waiting` lists all ten in drop order, including the running one, and shrinks by one per answer. Calls are in drop order, never two at once. From the second call on, positions count N as well.
- Must fail when: the queue doesn't apply the answer to its own confirmed board, only the ViewModel feeds back confirmed orders, or nobody collecting blocks the queue.

### C13: Boards don't wait for each other
- Source: design 3 > Order ("one fair `Mutex` per board"), `waiting(boardId)`
- Level: Unit
- Unit under test: `enqueue`, `waiting`
- Technique: equivalence class (ownership)
- Arrange: a held-back move on board 1.
- Act: enqueue a move on board 2.
- Expect: it is sent at once. `waiting` of each board holds only its own move.
- Must fail when: one lock serves all boards.

### C14: A move that has become pointless isn't sent
- Source: design 3 > Sending
- Level: Unit
- Unit under test: `enqueue`
- Technique: state transition
- Arrange: A moves from "To do" to "Done" and back to its old place; the first move fails.
- Act: enqueue both, fail the first.
- Expect: one call. Events: `Undone` for the first, `Confirmed` with `moved = null` for the second. `waiting` is empty, no toast.
- Must fail when: the second is sent with an unchanged position.

### C15: A target column missing from the confirmed order
- Source: design 3 > Sending ("sent with `placement.index` and the server decides")
- Level: Unit
- Unit under test: `enqueue`
- Technique: equivalence class
- Arrange: a placement with index 2 for a column that a later `confirm` no longer contains.
- Act: enqueue.
- Expect: one call with position 2.
- Must fail when: the move is dropped silently or sent with 0.

### C16: One line for moves and other work, also after trouble
- Source: design 3 > Order, Events ("emits before it releases the board's lock"), `inOrder`
- Level: Unit
- Unit under test: `inOrder`, `events`
- Technique: ordering, state transition
- Arrange: a held-back move, then `inOrder` block 1 (will be cancelled while it waits), block 2 (throws), block 3 (returns 7), then another move. A collector records the repository's call count on each `Confirmed`.
- Act: cancel block 1, release the first move.
- Expect: block 1 never runs; blocks 2 and 3 run after the first move's answer and before the second move; 3 returns 7; 2's exception reaches its caller. On the first `Confirmed` the call count is still 1.
- Must fail when: a cancelled or failed block keeps the lock, so the last move is never sent, or the event comes after the next write started.

### C17: One failure, one message, at the right time
- Source: design 3 > Failure, Reload; `card-moves` > Failed move is undone, Move rejected because the board changed
- Level: Unit
- Unit under test: `enqueue`, `events`, `BoardAttachment.reloadFinished`
- Technique: decision table
- Arrange: on screen. Results success, `Failed`, `Stale`.
- Act: one move of `CRD-115` from "In progress" for each, then `reloadFinished(Loaded)` for the two failures.
- Expect: success: `Confirmed` with the answer, no toast. `Failed`: `Undone` and at once one error toast *failed* with `CRD-115`, "In progress"; nothing more after the reload. `Stale`: `Undone` at once, no toast yet; after the reload one error toast *stale* with `CRD-115`. A second `reloadFinished(Loaded)` shows nothing.
- Must fail when: the stale text shows before the reload, or a noted message isn't removed once shown.

### C18: Chains of moves of the same card
- Source: design 3 > Failure (`fromColumnId` and `fromColumnName` are taken over); `card-moves` > Same card moved again
- Level: Unit
- Unit under test: `enqueue`
- Technique: decision table
- Arrange: on screen. A card goes "To do" > "Review" > "Done", and in two rows on to "In progress", all enqueued before the first answer. `reloadFinished(Loaded)` follows the last failure.
- Act: the results in the table.
- Expect:
  - ok, `Failed`: *failed* with "Review".
  - `Stale`, `Failed`: only *failed* with "To do".
  - `Failed`, `Stale`: only *stale*.
  - `Stale`, ok: no toast, also not after the reload.
  - `Failed`, `Failed`, `Failed`: one *failed* with "To do".
  - `Failed`, ok, `Failed`: one *failed* with "Done".
  - ok, `Stale`: only *stale*, and the `Undone` move has "Review" as its `fromColumnId`.
  - `Failed`, ok, `Stale`: only *stale*, and the `Undone` move has "Done" as its `fromColumnId`.
  - `Failed`, with only a move of *another* card waiting: *failed* with "To do".
- Must fail when: the first column is handed on past a move that worked, a silenced rejection is still noted for after the reload, or any waiting move silences the toast.

### C19: Board gone, on and off screen
- Source: design 3 > Board gone, `attach` ("A board can be open more than once", "Starts as false"); `card-moves` > Board gone after leaving; `board-view` > Missing board
- Level: Unit
- Unit under test: `attach`, `BoardAttachment.isOnScreen`, `BoardAttachment.close`, `enqueue`
- Technique: decision table
- Arrange: three waiting moves on board 1, one on board 2; the first answers `BoardNotFound`. The list refresh is held back. Cases for board 1: never attached; attached and untouched; on screen; on screen, then covered; on screen, then closed; two attachments, one covered and one on screen; only board 2 on screen.
- Act: release the first move, then the refresh.
- Expect: always: one `BoardGone` event, no more calls for board 1, its `waiting` is empty, board 2's move is sent. With an attachment on screen: no toast and no list refresh. All other cases: one list refresh, and after it exactly one *stale* toast with the first move's display ID.
- Must fail when: the flag isn't kept per attachment (closing or covering one copy hides the other), or each dropped move shows its own message.

### C20: The list reload after a missing board fails
- Source: design 3 > Board gone ("there is never a second toast")
- Level: Unit
- Unit under test: `enqueue`
- Technique: collaborator failure
- Arrange: left. Two moves of different cards: the first answers `Stale`, the second `BoardNotFound`. Once with a working list refresh, once with a failing one.
- Act: enqueue both.
- Expect: working: one *stale* toast, for the second card. Failing: one *refresh* toast ("Couldn't refresh the board. Check your connection and try again."), not "Couldn't refresh your boards. …".
- Must fail when: the message noted for the first move shows as well, or the toast of the board list is used.

### C56: What shows when the reload after failed moves ends
- Source: design 3 > Reload; D29 in decisions.md; `card-moves` > Move rejected because the board changed, Reload after a failed move, Board gone after leaving
- Level: Unit
- Unit under test: `BoardAttachment.reloadFinished`, `close`, the queue's own list reload
- Technique: decision table
- Arrange: moves of two cards, results as in the table, all answered.
- Act: `reloadFinished(outcome)`, or for a left board the list refresh.
- Expect (toasts after the reload; every `Failed` move already showed its own *failed*):
  - `Stale`, `Stale`; on screen; `Loaded`: *stale* for each card, in order.
  - `Stale`, `Stale`; on screen or covered; `Failed`: one *refresh*.
  - `Failed`, `Stale`; on screen; `Failed`: one *refresh*.
  - `Failed`, `Failed`; on screen; `Failed`: nothing.
  - `Stale`; on screen; `BoardMissing`: nothing, no list refresh.
  - `Stale`; covered; `BoardMissing`: one list refresh, then one *stale*. If the list refresh fails: one *refresh* instead.
  - `Stale`, `Stale`; covered; `BoardMissing`: exactly one *stale*, naming the card of the last rejected move.
  - `Failed`; covered; `BoardMissing`: one list refresh and no toast, whether it works or fails.
  - `Stale`; left; list refresh works: *stale*. It fails: one *refresh*.
  - `Failed`; left; list refresh works or fails: nothing.
  - Attached: the queue doesn't refresh the list for `Loaded` and `Failed`.
- Must fail when: a network failure gets a second toast, or the stale text shows although nothing was reloaded.

### C57: The list reloads once, after the last move, also when the board closes late
- Source: design 3 > Reload ("once no move of the board is waiting", "also when the last attachment closes before that call")
- Level: Unit
- Unit under test: `enqueue`, `BoardAttachment.close`
- Technique: state transition, ordering
- Arrange: (a) left, three waiting moves: `Failed`, ok, `Stale`. (b) covered, one move answers `Stale`, nobody calls `reloadFinished`; two attachments are open.
- Act: (a) release one by one. (b) close the first attachment, then the second.
- Expect: (a) no list refresh until the third is answered, then exactly one. (b) nothing after the first close; one list refresh and then one *stale* after the second.
- Must fail when: the message is lost with the screen that should have reported the reload.

### C58: Which column name a failure uses
- Source: design 2 (`fromColumnName` "only used if the queue doesn't know the column"), design 3 > Failure; D26
- Level: Unit
- Unit under test: `confirm`, `enqueue`
- Technique: decision table
- Arrange: a move out of "Doing", held back, will answer `Failed`. Before the answer: `confirm` with the column renamed to "In progress"; the same and then every attachment closed; `confirm` without that column; no `confirm` at all. Plus a chain of two failing moves of the card with the first column renamed in between.
- Act: release.
- Expect: "In progress"; "In progress"; "Doing"; "Doing"; for the chain "In progress".
- Must fail when: the queue forgets the names when the board closes, or the chain takes over only the old name and not the column.

### C21: Moves and results during and after a delete
- Source: design 3 > Delete; D28 (a); `card-moves` > Moves of a deleted board
- Level: Unit
- Unit under test: `deleteBoard`
- Technique: decision table
- Arrange: left board. A running move and a waiting one. The delete is held back. Results of the running move: ok, `Failed`, `Stale`, `BoardNotFound`, each arriving during the delete or after it.
- Act: start the delete, answer, let the delete work or fail.
- Expect:
  - The delete starts at once, while the first move is still running.
  - While it runs: no toast, no list refresh, and the waiting move isn't sent, also after the first was answered.
  - Delete worked: no toast, no list refresh and no event for that board in any case, also for a result that comes later. The waiting move is never sent and `waiting` is empty.
  - Delete failed: the held result is handled once, as in C17, C19 and C56. The *failed* toast of a held `Failed` is already recorded when `deleteBoard` returns. The waiting move is sent, except after `BoardNotFound`.
  - `deleteBoard` returns the delete's own result.
  - A move of another board is sent and its failure shows at once, during the delete.
- Must fail when: the next move goes out during the delete, the delete waits for the running move, a late result still shows, or the held results are released only after the caller got its answer.

### C22: `clear()` forgets everything
- Source: design 3 > Sign-out ("A running move, delete or board list reload may finish, but its result is ignored"); `card-moves` > Waiting moves at sign-out
- Level: Unit
- Unit under test: `clear`
- Technique: state transition
- Arrange: board 1: a held-back move and a waiting one. Board 2: a delete in progress with a held result. Board 3: a `Stale` result whose message waits for `reloadFinished`. Board 4, left: a `Stale` result whose own list reload is running and held back. Board 5, left: the same after `BoardNotFound`.
- Act: `clear()`; enqueue a new move for board 1 (same ID); then fail the old move and the delete, call `reloadFinished(Loaded)` for board 3, and let the list reload end, once with success and once with a failure.
- Expect: `waiting` is empty after `clear`. The running list reload causes no toast, whether it works or fails. The caller of the running delete still gets the delete's result. The new move is sent while the old one is still running. The old results cause no toast, no event, no list refresh, and the new move stays in `waiting` until its own answer. The old waiting move is never sent.
- Must fail when: the old result removes or unlocks the new user's move, a held result or a noted message survives, or the session number is only compared after a move and not after the list reload.

### C61: `awaitDelete` knows running and finished deletes
- Source: design 3 (KDoc of `awaitDelete`, Delete, Sign-out)
- Level: Unit
- Unit under test: `awaitDelete`
- Technique: state transition
- Arrange: one queue, board 1 and board 2.
- Act and expect:
  - No delete so far: false at once.
  - A delete runs: the call suspends until the delete is answered, then true after a success and false after a failure. Two callers get the same answer.
  - A delete worked earlier: true at once, also when asked again.
  - A delete failed earlier: false at once. Then a second delete runs and works: the call waits for it and returns true.
  - A delete of board 2 runs: false at once for board 1.
  - After a successful delete and `clear()`: false at once.
- Must fail when: a delete that finished before the question counts as "no delete", or the result of the first failed delete is kept.

### C62: A cancelled delete counts as failed
- Source: design 3 > Delete ("If the caller of `deleteBoard` is cancelled")
- Level: Unit
- Unit under test: `deleteBoard`, `awaitDelete`
- Technique: collaborator failure
- Arrange: left board, a running move of `CRD-115`, a waiting move of another card, a delete that never answers, one caller of `awaitDelete`.
- Act: answer the running move with `Failed` (held back), then cancel the coroutine that called `deleteBoard`.
- Expect: one *failed* toast after the cancel, the waiting move is sent, `awaitDelete` returns false, the list reloads once after the last move. The caller ends as cancelled. A new `deleteBoard` call for the board runs normally.
- Must fail when: the board stays locked after the cancel, so its moves are never sent and its messages never show.

### `BoardViewModel` (`:feature:boards:presentation`, on `BoardViewModelTestBase`)

### C23: Which labels stay selected after a load
- Source: design 4 (prunes selected labels), design 5 ("Saved label IDs are pruned after the first load")
- Level: Unit
- Unit under test: `BoardViewModel`, `BoardAction.LabelFilterToggle`
- Technique: decision table
- Arrange: `api`, `web` and the text `token` set.
- Act: a refresh where `api` is gone; a refresh that fails; a restore where `web` was deleted while the app was gone.
- Expect: only `web` and the text stay; both stay; only `api` stays after the load.
- Must fail when: a failed load counts as "no labels", or one deleted label clears the whole filter.

### C24: New cards go through the filter
- Source: `board-filter` > Filter follows the loaded board; design 4 (recomputes the matches)
- Level: Unit
- Unit under test: `BoardState.visibleCards`, `matchCount`
- Technique: equivalence class
- Arrange: fixture F, text `token`. On the server: a new "Token bucket" and a new "Other" in "Review".
- Act: once by a refresh, once by the answer to a card move into "Review".
- Expect: both times "Token bucket" is visible, "Other" isn't, `matchCount` goes up by one and the column holds both.
- Must fail when: matches are only computed when the filter changes.

### C25: A load that finishes after a drop doesn't bring the old place back
- Source: `card-moves` > Moves show at once ("also after a reload")
- Level: Unit
- Unit under test: `BoardViewModel`
- Technique: ordering
- Arrange: a refresh is running and held back; its result has A in "To do".
- Act: `MoveCard` A to "Done", then let the refresh finish, then let the move finish.
- Expect: A is in "Done" in every state after the drop. The move is sent after the load.
- Must fail when: the loaded board replaces the shown one without the waiting moves.

### C26: When and how often the board reloads
- Source: `card-moves` > Reload after a failed move, Failed move is undone ("SHALL NOT send the move again"); design 4
- Level: Unit
- Unit under test: `BoardViewModel` with the real queue, `OnScreenChange(true)`
- Technique: decision table
- Arrange: result lists for moves that all wait together: [`Failed`, `Failed`, `Failed`]; [`Stale`, ok, `Stale`]; [ok, ok]; [`Failed`, ok] for the same card. Plus [`Failed`] and [`Stale`] with a failing reload, once because of the board and once because of the labels.
- Act: release all.
- Expect: 1, 1, 0 and 1 extra "load", always after the last "moveCard". With the failing reload the board stays as shown; the only toast is *failed* for [`Failed`] and *refresh* for [`Stale`]. The number of moves sent equals the number of drops.
- Must fail when: each failure reloads, a silenced failure skips the reload, the outcome isn't passed to the queue, or the ViewModel adds its own refresh toast (two toasts for [`Stale`]).

### C27: What is restored before and after the load
- Source: design 5 (query, label IDs and `isSearchOpen` in `SavedStateHandle`)
- Level: Unit
- Unit under test: `BoardViewModel`
- Technique: state transition
- Arrange: (a) text and label set; (b) the phone field open and empty.
- Act: a new ViewModel from the same handle. In (a) the first load fails and `Retry` works.
- Expect: (a) the filter is set in the error state and applied after the retry. (b) `isSearchOpen` is true.
- Must fail when: a failed first load drops the saved labels, or the open field is forgotten.

### C28: Up, down and "move to", with and without a filter
- Source: `card-moves` > Accessibility move actions, Dropping while filtered; D28 (f) in decisions.md
- Level: Unit
- Unit under test: `BoardAction.MoveCardUp`, `MoveCardDown`, `MoveCardToColumn`
- Technique: decision table
- Arrange: a column V1, h, V2, V3 (h hidden) and "Done" D1, d2 (d2 hidden) with the filter on; a column A, B, C without a filter.
- Act and expect:
  - No filter: B up: B, A, C. B down: A, C, B.
  - Filter: V3 up: V1, V3, h, V2. V2 up: V2, V1, h, V3. V1 down: h, V2, V1, V3. V1 to "Done": D1, d2, V1.
  - Nothing happens and nothing is sent for: the first visible card up, the last visible card down, an unknown card, an unknown column.
- Must fail when: up and down swap with a hidden neighbor, which looks like nothing happened.

### C29: The announcement event
- Source: design 4 (`CardMoved`, 1-based, counting visible cards, after the three accessibility actions only); `card-moves` > Move announcement; D28 (e)
- Level: Unit
- Unit under test: `BoardEvent.CardMoved`
- Technique: equivalence class
- Arrange: "Done" with D1, d2, D3 (d2 hidden by a filter), X visible in "To do"; moves are held back.
- Act: `MoveCardToColumn` X to "Done"; `MoveCardUp` X; a drop of X with `MoveCard`.
- Expect: `CardMoved("Done", 3, 3)` before the server answers, then `CardMoved("Done", 2, 3)`, and no event for the drop.
- Must fail when: hidden cards are counted, the position starts at 0, or drops are announced too.

### C30: Every other write waits for a running move
- Source: design 3 > Order ("loads, column writes, card creates and moves of a board share one line")
- Level: Unit, one table
- Unit under test: `BoardViewModel`
- Technique: ordering
- Arrange: a held-back move.
- Act: one of: refresh, add column, rename column, move column, quick add.
- Expect: the call isn't recorded until the move is answered, and then it is.
- Must fail when: one of these paths still uses the old lock.

### Matching (`:feature:boards:presentation`)

### C31: Break vectors for the search text
- Source: `board-filter` > Text search; design 5; shared `text-length` > Text is normalized before validation
- Level: Unit, one table
- Unit under test: `CardMatcher.matchingIds`
- Technique: break vector: unicode, literal characters, field edges
- Arrange: one card per row.
- Act and expect (match yes/no):
  - title "Straße", text "STRASSE": yes
  - title "Cafe" + U+0301, text "CAFÉ": yes; the same in a description: yes
  - title "Order ΟΔΟΣ", text "οδος": yes
  - title "Ship 🚀 now", text "🚀": yes
  - title "مرحبا بالعالم", text "بالعالم": yes
  - title "ﬁx" (U+FB01), text "FIX": yes
  - title "ISPARTA", text "isparta": yes; title "İstanbul" (U+0130), text "istanbul": no. In `androidHostTest` the two rows run again with the default locale `tr`, with the same result.
  - title "a.b", text ".": yes; title "ab", text ".*": no
  - title "a  b" (two spaces), text "a b": no
  - title "Fix token", description "refresh it", text "token refresh": no
  - title "Token" with a Cyrillic "о", text "token": no
  - text "\n\ttoken　": the same as "token"
- Must fail when: `lowercase()` replaces case folding, the device language changes the result, only the text is normalized and not the card, the text is used as a pattern, or the fields are joined.

### C32: Cached text follows the card
- Source: design 5 ("Keeps each card's folded text"); `board-filter` > Filter follows the loaded board
- Level: Unit
- Unit under test: `CardMatcher.matchingIds`, one instance
- Technique: state transition
- Arrange: card 1 "Old title".
- Act: match `old`; change the title of the same card ID to "New title", then its description, then its labels; match again each time.
- Expect: each call uses the current card: `old` finds nothing after the change, `new` finds it, the new description and label count.
- Must fail when: the cache is keyed by the card ID alone.

### C33: Active or not, and null versus empty
- Source: design 5 (`isActive`, "null: no active filter"); `board-filter` > Text search > Spaces only
- Level: Unit
- Unit under test: `BoardFilter.isActive`, `matchingIds`, `BoardState.visibleCards`, `matchCount`
- Technique: decision table
- Arrange: text "", "   ", "　\n", "a"; labels none or one; `isSearchOpen`, `isLabelListOpen` and `labelQuery` set on their own.
- Act: read `isActive` and `matchingIds`.
- Expect: active only for "a" or a selected label. Inactive gives null, `visibleCards` returns all cards in order and `matchCount` is the number of all cards. Active without a match gives an empty set, no visible cards and a `matchCount` of 0.
- Must fail when: an open field or the label search text turns the filter on, or "no match" and "no filter" are mixed up.

### C34: Text and labels on the same card
- Source: `board-filter` > Label filter
- Level: Unit
- Unit under test: `CardMatcher.matchingIds`
- Technique: decision table
- Arrange: cards for every mix of text match yes/no and labels none, `api`, `bug`, both, other.
- Act: text with none, one and two selected labels.
- Expect: a card matches when the text matches and it has at least one selected label; without selected labels the text decides alone; without a text the labels decide alone. A card without labels never matches a label filter.
- Must fail when: an empty selection means "no card matches".

### C35: The phone search icon in every state
- Source: design 4 and 5 (`SearchClick` acts on the visible state); `board-filter` > Search field on phones
- Level: Unit
- Unit under test: `BoardAction.SearchClick`
- Technique: state transition
- Arrange: `api` selected. States (`isSearchOpen`, query): (false, ""), (true, ""), (true, "token"), (false, "token").
- Act: `SearchClick` once.
- Expect: open and empty; then closed with an empty query for the other three. `labelIds` is unchanged.
- Must fail when: the action only flips the flag: in the last state the field would stay open with its text.

### C36: The field stays open however its text goes away
- Source: `board-filter` > Search field on phones ("The X SHALL clear the text and keep the field open"), Clear filters ("an open search field SHALL stay open")
- Level: Component UI, `BoardRoot` with the real ViewModel
- Unit under test: the phone search field after a resize
- Technique: state transition
- Arrange: type `token` on a tablet, then switch to the phone class, so the field shows because of its text.
- Act: one of: X; "Clear filters"; delete the text with the keyboard.
- Expect: `SEARCH` still exists and is empty.
- Must fail when: the field's visibility is only "flag or text", so it vanishes as soon as the text is empty.

### C59: The layout decides whether the field counts as open
- Source: design 5 (`LayoutChange`); D27 (d); `board-filter` > Search field on phones
- Level: Unit
- Unit under test: `BoardAction.LayoutChange`
- Technique: decision table
- Arrange: every mix of `isSearchOpen` (true, false) and the text ("", "token").
- Act: `LayoutChange(isPhone = true)`; `LayoutChange(isPhone = false)`. Then on a phone with "token": `SearchTextClear`.
- Expect: phone: "token" makes `isSearchOpen` true; with "" it stays as it was, so a restored open and empty field stays open. Wide: always false, the text is unchanged. After the clear on the phone: still true with an empty text.
- Must fail when: the first `LayoutChange` after a restore closes an open empty field.

### Dragging in the UI (`:feature:boards:presentation`)

### C37: The slot under the pointer
- Source: `card-moves` > Drop target ("while the pointer is above that card's vertical center, and as above the pointer otherwise"); design 6 (`dropTargetAt`, "above that card's vertical center", "The column's own height doesn't matter")
- Level: Unit
- Unit under test: `dropTargetAt`
- Technique: boundary
- Arrange: `BoardBounds(800, 1000, …)`. One column, cards at 100..200, 210..310 and 320..420. The dragged card is from another column.
- Act: y = 1, 149, 150, 151, 264, 999.
- Expect: slots 0, 0, 1, 1, 2, 3. (At the exact center the pointer isn't above it.) With the second card as the dragged one: y 999 gives 2 and y 260 gives 1. A column without cards gives 0 for any y on the board. A column scrolled so that its cards lie at -300..-200 and 50..150 gives 1 for y 20.
- Must fail when: the card's edge decides instead of its center, the dragged card counts as a slot, or the space below the last card gives no target.

### C38: No target outside the columns and outside the board
- Source: design 6 (`dropTargetAt`: null outside the visible area and outside every column's range); `card-moves` > Drop target; D28 (d)
- Level: Unit
- Unit under test: `dropTargetAt`
- Technique: boundary
- Arrange: `BoardBounds(700, 800, …)`. Columns at -200..76, 88..364 and 376..652.
- Act: at y 400: x = 10, 75, 77, 82, 87, 89, 363, 370, 377, 651, 660, and x = -10 and 710. At x 100: y = -1, 1, 799, 801. An empty column list.
- Expect: first, first, null, null, null, second, second, null, third, third, null; null and null. Then null, second, second, null. Null for the empty list.
- Must fail when: the nearest column is taken, or a column that reaches past the board's edge is a target there (x = -10).

### C39: Auto-scroll speed
- Source: `card-moves` > Auto-scroll ("less than 56 dp from the edge"); design 6 (`autoScrollSpeed`, edge zone, maximum)
- Level: Unit
- Unit under test: `autoScrollSpeed`
- Technique: boundary
- Arrange: viewport 400, edge 56, maximum 900.
- Act: positions 0, 10, 40, 55, 56, 57, 200, 343, 344, 345, 360, 390, 400, and -1, -5000, 401, 5000.
- Expect: -900 at 0 and 900 at 400. 0 at 56, 57, 200, 343 and 344. Not 0 at 55 and 345. Between, the speed grows strictly towards the edge, is negative at the start and positive at the end, and 10/390 and 40/360 mirror each other. Beyond the edge it stays at the maximum: -900 at -1 and -5000, 900 at 401 and 5000.
- Must fail when: the sign is the same on both sides, the speed keeps growing beyond the edge, or it drops to 0 there.

### C40: One vibration per lift
- Source: `card-moves` > Lifting a card; design 6 > Vibration
- Level: Component UI, with a recording `LocalHapticFeedback`
- Unit under test: the strip's gesture
- Technique: equivalence class
- Arrange: fixture M.
- Act: tap a card; swipe; lift, drag over two columns and drop.
- Expect: no call for the first two, exactly one `HapticFeedbackType.LongPress` for the third.
- Must fail when: both the gesture and the tile vibrate, or every new target does.

### C41: Tap and click still open the card
- Source: `card-moves` > Lifting a card ("A short tap or click SHALL still open the card")
- Level: Component UI (Feature UI setup)
- Unit under test: the strip's gesture
- Technique: equivalence class (touch, mouse)
- Arrange: fixture M.
- Act: a short tap on `CRD-101`; a mouse press and release without a move on `CRD-102`.
- Expect: `onCardClick` gets 101, then 102. `DRAGGED_CARD` never exists, no move is sent.
- Must fail when: the mouse lifts on press and swallows the click.

### C42: Columns scroll up and down during a drag
- Source: `card-moves` > Auto-scroll ("Near the top or bottom of a column", "every window class", "beyond the edge")
- Level: Component UI (phone, tablet, desktop)
- Unit under test: the drag's frame loop
- Technique: equivalence class
- Arrange: "To do" with 30 cards, "Done" with one. Lift the first card of "To do".
- Act: hold it near the bottom of "To do" without moving the pointer until the column stops, then drop; hold another card near the bottom of "Done". Once more with the first card of "To do", held 30 dp below the board's bottom edge and released there.
- Expect: later cards come into view. The card is last in "To do" and position 29 is sent, so the target followed the scrolling. "Done" doesn't move. Below the board, "To do" scrolls to its end as well, but the release sends nothing. While the pointer is over "Done", "To do" keeps its scroll offset.
- Must fail when: the target is only computed on pointer moves (an early slot is sent), or columns scroll on phones only.

### C43: The left edge
- Source: `card-moves` > Auto-scroll, Auto-scroll hint on phones ("the left and right edge")
- Level: Component UI (phone)
- Unit under test: the drag's frame loop, `AutoScrollHint`
- Technique: boundary
- Arrange: fixture M. Once with the board at its start, once scrolled by one column.
- Act: hold a lifted card at the left edge.
- Expect: at the start: no hint and no scrolling. Scrolled: `SCROLL_HINT_LEFT` shows and the board scrolls back until the start, then the hint is gone.
- Must fail when: left and right are swapped, or only one side is built.

### C60: Scrolling goes on beyond the edge, dropping doesn't work there
- Source: `card-moves` > Auto-scroll ("go on while the pointer is beyond the edge"), Drop target > Outside every column; D28 (c), (d)
- Level: Component UI (phone)
- Unit under test: the drag's frame loop
- Technique: boundary
- Arrange: fixture M.
- Act: lift `CRD-101`, move it 30 px past the strip's right edge without stopping at the edge, run the clock until the board stops, release there.
- Expect: the strip scrolls to its end. No `DROP_INDICATOR` while the pointer is outside. After the release nothing has moved and no move is sent.
- Must fail when: leaving the strip stops the scrolling, or the column that reaches the edge takes the card.

### C66: The edge zone and the speed are in dp
- Source: `card-moves` > Auto-scroll ("less than 56 dp from the edge"); design 6 (56 dp, 900 dp per second)
- Level: Component UI (phone), with `LocalDensity` set to 1 and to 3
- Unit under test: the drag's frame loop, `AutoScrollHint`
- Technique: boundary
- Arrange: 8 columns with 30 cards each, the board scrolled by two columns and the column under the pointer scrolled to its middle. A card is lifted.
- Act: hold the card for 2 seconds at 57 dp and at 55 dp from the right, left, top and bottom edge of the strip, with the other axis in the middle. Then hold it exactly at the right edge for 500 ms.
- Expect: at 57 dp nothing scrolls and no hint shows. At 55 dp the board or the column scrolls towards that edge (any movement counts), and the matching hint shows on the left and right. At the edge the board moves by 450 dp (40 dp tolerance for the first frames), the same at both densities.
- Must fail when: 56 or 900 is used as pixels, or is converted twice. At density 3 the zone would be 19 dp or 168 dp wide.

### C67: Dragging in a right-to-left layout
- Source: design 6 > Auto-scroll (right-to-left); `card-moves` > Auto-scroll, Auto-scroll hint on phones
- Level: Component UI (phone), `LocalLayoutDirection` is `Rtl`
- Unit under test: the drag's frame loop, the hint, the reported bounds
- Technique: equivalence class
- Arrange: fixture M. The board starts with "To do" on the right.
- Act: lift `CRD-101`, hold it at the right edge, then at the left edge until the board stops, then at the right edge for 500 ms, then at the left edge again until it stops. Drop it over "Done".
- Expect: first nothing scrolls and no hint shows. At the left edge `SCROLL_HINT_LEFT` shows, in the left half of the strip, and "Review" and "Done" come into view; at the end of the board no hint shows. Then `SCROLL_HINT_RIGHT` shows and the board scrolls back. The card ends in "Done" and one move is sent.
- Must fail when: the speed isn't negated, so the board doesn't move at the left edge, or the hints are swapped.

### C44: A cancelled gesture is not a drop
- Source: `card-moves` > Interrupted drag; design 6 > End of drag
- Level: Component UI (Feature UI setup)
- Unit under test: the strip's gesture
- Technique: state transition
- Arrange: `CRD-101` lifted and held over "Done".
- Act: cancel the pointer. Then lift `CRD-102` and drop it in "Done".
- Expect: after the cancel: `DRAGGED_CARD` gone, 101 first in "To do", no move. The second drag works and sends one move.
- Must fail when: a cancel runs the same code as a release, or the state isn't reset.

### C45: Move actions at the edges, also while filtered
- Source: `card-moves` > Accessibility move actions
- Level: Component UI
- Unit under test: the card tile's custom actions
- Technique: boundary
- Arrange: columns "To do", "Review", "Done"; "To do" holds a, V1, V2, b, and a search shows only V1 and V2.
- Act: read the action labels of V1 and V2; clear the filter and read those of a and b.
- Expect: V1: "Move down", "Move to “Review”", "Move to “Done”". V2: "Move up" and both "Move to". Then a: no "Move up"; b: no "Move down".
- Must fail when: the first and last card are taken from the full column, so V1 offers a "Move up" that does nothing visible.

### C68: Which "Move to" actions a special board offers
- Source: `card-moves` > Move actions on special boards; design 4 (at most 31 actions)
- Level: Component UI
- Unit under test: the card tile's custom actions
- Technique: boundary
- Arrange: n columns "Column 1" to "Column n", three cards in the column under test, read for the middle card.
- Act and expect (the "Move to" targets, listed in board order from left to right):
  - n = 29, card in column 1: 2 to 29 (28 actions).
  - n = 30, card in column 1: 2 to 30 (29 actions, nothing left out).
  - n = 31, card in column 1: 2 to 30. Card in column 31: 2 to 30. Card in column 16: 1 to 30 without 16, so column 31 is left out and not the equally close column 1.
  - n = 40, card in column 40: 11 to 39. Card in column 20: 5 to 34 without 20.
  - Every row also has "Move up" and "Move down", never more than 31 actions.
  - "To do", "Review", "Review", card in column 2: "Move to “To do”" and "Move to “Review”, column 3".
  - n = 40 with "Review" as column 2 and column 35, card in column 1: "Move to “Review”, column 2", although the other "Review" isn't offered.
- Must fail when: the targets are listed by distance, the limit is one too high or too low, the first 29 columns are taken instead of the closest, the tie goes to the right, or names are only compared among the offered columns.

### Header, label list and bar

### C46: The wide search field's own limits
- Source: `board-filter` > Search field on wide windows ("up to 240 dp", "down to 137 dp", "with an X while it holds text"); design 7
- Level: Component UI (desktop)
- Unit under test: the header's search field
- Technique: boundary
- Arrange: a short board name, 1440 dp.
- Act: measure; type `t`; tap "Clear search".
- Expect: 240 dp wide (0.5 dp tolerance). The X exists only while there is text. After the tap the field is empty and still there.
- Must fail when: the field fills all the free space.

### C47: What each layout of the label list holds
- Source: `board-filter` > Label list per window class; design 7 (`LabelFilterContent`)
- Level: Component UI in `:core:designsystem`, package `components.labelpicker`, with a host like `PickerHost`
- Unit under test: `LabelFilterContent`
- Technique: equivalence class
- Arrange: `api`, `bug`, `web` with `api` selected, `matchCount` 2.
- Act: phone, then tablet and desktop. Tap the row `bug`, "Clear" and, on the phone, the button.
- Expect: all: "Filter by label", `api` checked, the others not. Phone: "Any selected label", "Show 2 cards", no text field. Wide: "Shows cards with any selected label", a "Find a label" field, no "Show …" button. Each tap calls exactly one of `onToggle("bug-id")`, `onClear`, `onClose`, and the content changes nothing by itself.
- Must fail when: a layout follows the device instead of the window class, or "Clear" also closes.

### C48: A leftover label search doesn't hide labels on a phone
- Source: `board-filter` > Label list ("with all labels of the user"), Label list per window class (no "Find a label" on phones)
- Level: Component UI in `:core:designsystem`
- Unit under test: `LabelFilterContent`
- Technique: state transition
- Arrange: tablet layout with the query `zzz` showing "No labels match “zzz”."
- Act: switch to phone.
- Expect: all rows show and the "No labels match" text is gone.
- Must fail when: the phone layout also applies the query, which the user can't see or change there.

### C49: The queue's wiring
- Source: design 3 ("a Koin `single`", "also bound as `SessionScopedStore`", Toasts at sign-out)
- Level: Unit in `:composeApp`, `AppModulesTest`
- Unit under test: `boardsPresentationModule` and the toast binding in `appModules()`
- Technique: equivalence class
- Arrange: Koin as in `AppModulesTest`.
- Act: resolve `CardMoveQueue` twice, `getAll<SessionScopedStore>()`, `AppToastController`, `ToastController`, `BoardViewModel` and `DeleteBoardViewModel`.
- Expect: the same queue both times. The stores are exactly the board repository, that queue and the app's toast controller, in any order. `ToastController` is that same toast controller. Both ViewModels resolve.
- Must fail when: sign-out clears another toast controller than the one that shows toasts, or the queue is a factory, so the delete dialog talks to another queue than the board.
- Note: the part that resolves `BoardViewModel` and `DeleteBoardViewModel` was dropped. The user decided this on 2026-12-17: tests that only resolve Koin definitions or only test stand-ins are removed.

### C50: Many selected labels
- Source: `board-filter` > Active filter summary ("sorted by name and scroll sideways")
- Level: Component UI (phone and desktop)
- Unit under test: the label chips of the filter bar and the phone tools row
- Technique: boundary
- Arrange: 20 labels `l01`..`l20` plus `Bug` and `api`, selected in mixed order.
- Act: read the order; scroll to the last chip.
- Expect: `api`, `Bug`, `l01`, ..., `l20` from left to right on one line. The last chip can be scrolled into view, and "Clear filters" is inside the window before and after.
- Must fail when: chips follow the order of selection, wrap, or push "Clear filters" out.

### C51: An open inline field gets Android back first
- Source: `board-filter` > Search field on phones ("An open inline field SHALL get Android back first")
- Level: Device UI (phone)
- Unit under test: the board's back handlers
- Technique: ordering
- Arrange: the quick add field is open, then the search field is opened with `token`.
- Act: back, back, back.
- Expect: first the quick add field closes and the search stays; then the search closes; then the board is left.
- Must fail when: the search's back handler is registered last and wins.

### C52: Names and touch targets of the filter controls
- Source: `board-filter` > Filter accessibility; `openspec/specs/board-view` > Accessibility labels (48 dp); design 8
- Level: Component UI (phone and desktop)
- Unit under test: the board's filter controls
- Technique: equivalence class
- Arrange: fixture F, the search field with text.
- Act: read the names with 0, 1 and 2 selected labels on the phone.
- Expect: "Filter by label", "Filter by label, 1 selected", "Filter by label, 2 selected". "Clear search" on the X, "Remove “api” from the filter" on the chip. Each of these and the search icon has a touch target of at least 48 dp on both sizes where it shows.
- Must fail when: the phone button reads "0 selected", or the small X and chip have small touch targets.

### C72: Header buttons on the other screens stay at the right edge
- Source: design 7 > `PageHeader` ("whose content stays aligned to the end", "their buttons must stay at the right edge")
- Level: Component UI: the board list in `BoardListUiTest`, the Labels page in `LabelsRootStatesUiTest` (`:feature:labels:presentation`), the board in `BoardFilterPartsUiTest`
- Unit under test: `PageHeader` as used by the three screens
- Technique: equivalence class
- Arrange: the loaded screen with a short title.
- Act: show it at two widths of the same window class: tablet 700 and 834 dp, desktop 1000 and 1440 dp.
- Expect: within a class, the distance from the last header button's right edge to the page's right edge is the same at both widths (1 dp tolerance). Last button: "Import" or "New board", whichever is further right, "New label", "Board actions".
- Must fail when: the actions slot takes the free space but starts its content at the left, so the gap grows with the window. (Regression test for the board list and Labels. It passes before the change.)

### Sign-out in the app (`:composeApp`)

### C69: Clearing the toast controller
- Source: design 3 > Toasts at sign-out
- Level: Unit, `AppToastControllerTest`
- Unit under test: `AppToastController.clear`
- Technique: state transition
- Arrange: nobody collects `messages`.
- Act: show "first", `clear()`, collect; then show "second". Separately: `clear()` twice on an empty controller, then show.
- Expect: "first" never arrives, "second" does. The message after the empty clears arrives too.
- Must fail when: `clear()` leaves the waiting message, or closes the channel so later toasts are lost.

### C70: The toast host at a clear
- Source: design 3 > Toasts at sign-out ("drops a message whose text is still being resolved", "also reaches a host that wasn't collecting in the background"); `card-moves` > Waiting moves at sign-out
- Level: Component UI in `:composeApp`, `AppToastHostUiTest`, with the real `App` and a `LocalLifecycleOwner` the test controls
- Unit under test: `AppToastHost` with `AppToastController`
- Technique: state transition
- Arrange: signed in, the board list shows.
- Act: three cases.
  - (a) In one main-thread block: `show(error)`, then `clear()`.
  - (b) An error toast is on screen. Move the lifecycle to CREATED, `clear()`, back to RESUMED.
  - (c) Lifecycle in CREATED: `show(error)`, `clear()`, back to RESUMED.
  - After each: show another message.
- Expect: in (a) and (c) the first text never shows. In (b) it is gone after the return. The later message shows each time.
- Must fail when: the clear is a one-time event that a stopped host misses, or a message the host has already taken shows after the clear.

### C71: The app opens already signed out
- Source: design 3 > Sign-out without an activity; `openspec/specs/session-lifecycle` > Signing out clears user data in memory ("for any reason")
- Level: Unit, `AppViewModelTest`. Replaces `noClearWhileSignedInOrBetweenSignedOutStates`.
- Unit under test: `AppViewModel`
- Technique: state transition
- Arrange: two recording stores. The session's state when the ViewModel is created and the state `restore()` leads to are set per case.
- Act: create the ViewModel; then sign in.
- Expect:
  - Signed out from the start, with each of `NoSession`, `Expired`, `LoggedOut`: every store is cleared once, before the signed-out state is published. The sign-in afterwards clears nothing.
  - `Restoring`, then signed out: every store is cleared before that state is published.
  - `Restoring` or signed in from the start, then signed in as the same user: no clear.
- Must fail when: the first state is only stored as the starting point for later comparisons, or the stores are also cleared on every start of a signed-in user.

### `BoardViewModel` and the queue together

### C53: A confirmed move doesn't flicker
- Source: design 4 ("One state update removes a move and applies its answer, so nothing flickers")
- Level: Unit
- Unit under test: `BoardViewModel`
- Technique: state transition
- Arrange: record every state. Two waiting moves, A to "Done" and B to "Review"; the answer to A holds a new card N in "Done".
- Act: release A, then B.
- Expect: in every recorded state after the two drops, A is in "Done", B is in "Review" and each exists once.
- Must fail when: the move is removed from the waiting list in one update and the answer applied in the next.

### C54: An answer for a column the board doesn't know
- Source: design 4 ("If an answered column isn't on the board, the ViewModel reloads")
- Level: Unit
- Unit under test: `BoardViewModel`
- Technique: equivalence class
- Arrange: the answer holds cards for an unknown column ID.
- Act: `MoveCard`.
- Expect: one extra "load", no toast.
- Must fail when: the cards of that column vanish from the board until the next refresh.

### C55: The board is gone while its screen is covered
- Source: design 4 ("`BoardGone`, or a missing board in the reload after a failed move"); D25; `board-view` > Missing board
- Level: Unit
- Unit under test: `BoardAction.OnScreenChange`
- Technique: state transition, decision table
- Arrange: `OnScreenChange(true)`, a held-back move, `OnScreenChange(false)`. Results: the move answers `BoardNotFound`; `Failed`, then the load `BoardNotFound`; `Stale`, then the load `BoardNotFound`.
- Act: release the move; then `OnScreenChange(true)`, `false`, `true`.
- Expect: while covered: no missing-board event, and only the queue's one toast (*stale*, *failed*, *stale*). After the first return: one missing-board event and one toast "This board no longer exists.", as for a missing board on load. Nothing more after the second return.
- Must fail when: only the `BoardGone` event is remembered and the reload's result isn't, the covered board is left at once, or the return reports twice.

### C63: A missing board reported during the user's delete
- Source: design 3 > Delete ("A load that reports the missing board while `deleteBoard` runs is held back too"); `card-moves` > Moves of a deleted board > Running reload during the delete
- Level: Unit
- Unit under test: `BoardViewModel` with the real queue, `OnScreenChange(true)`
- Technique: decision table
- Arrange: the load answers `BoardNotFound`. It is one of: the reload after a `Failed` move, a pull to refresh. The delete runs on the queue.
- Act: the load answers while the delete runs, or after the delete worked. The delete works, or fails.
- Expect: while the delete runs: no missing-board event and no toast about the board. Delete worked, in both orders: never an event, never "This board no longer exists." Delete failed: one missing-board event and that toast once, after the delete's result reached its caller.
- Must fail when: only the reload after a move asks `awaitDelete`, or a load that answers just after the delete still reports the board.

### C64: Two open copies of the same board
- Source: design 4 ("recomputes it on `OnScreenChange(true)`"); design 3 (`attach`: "A board can be open more than once")
- Level: Unit
- Unit under test: `BoardViewModel`, two instances on one queue
- Technique: state transition
- Arrange: copies 1 and 2 have loaded fixture M. Copy 1 is covered (`OnScreenChange(false)`), copy 2 is on screen. The move is held back.
- Act: `MoveCard` `CRD-101` to "Done" in copy 2. Cover copy 2, `OnScreenChange(true)` in copy 1. Then answer the move: (a) success, (b) `Stale` with working reloads.
- Expect: copy 1 shows `CRD-101` in "Done" as soon as it is on screen, before the answer. (a) Both copies show it there. (b) Both show it in "To do" and exactly one *stale* toast shows.
- Must fail when: a copy only applies its own moves, or each copy shows its own message.

### C65: A running reload doesn't hold up the queue
- Source: design 3 > Events ("it starts reloads in a separate coroutine")
- Level: Unit
- Unit under test: `BoardViewModel` as collector of `CardMoveQueue.events`
- Technique: ordering
- Arrange: a `BoardViewModel` for board 1 whose move answers `Failed` and whose reload is held back.
- Act: while that reload runs, enqueue two moves of board 2 on the queue.
- Expect: both moves of board 2 are sent and leave `waiting`. Then the reload of board 1 finishes and shows the server's board.
- Must fail when: the ViewModel loads inside the collector, so the next event waits for the reload, or the reload and the board's lock wait for each other.

## Open questions

None.
