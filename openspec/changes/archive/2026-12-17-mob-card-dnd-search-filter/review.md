# Artifact review: mob-card-dnd-search-filter

**Verdict:** Ready
**Reviewed:** 2026-12-16, schema `careful-planning-tdd`, repo kind `code`

No blocker is open and all four reviewers completed, which is what "Ready" requires. All findings are settled: 32 were applied and 1 was rejected (A3 / T5, major). The new wording itself has not been reviewed.

| Reviewer | Blocker | Major | Minor |
|---|---|---|---|
| Testability | 0 | 4 | 12 |
| Security | 0 | 2 | 3 |
| Hidden assumptions | 0 | 5 | 6 |
| Design contract | 0 | 1 | 3 |

The table counts the findings as reported (36). Three pairs describe the same defect and were merged (A4 / T2, A3 / T5, A7 / S5), which leaves 33: 11 major and 22 minor.

The review was merged in the session that wrote these artifacts, at the user's request. The reviewers themselves started without that history.

## Conflicts between reviewers

### A3 / T5: how to make an identical announcement be read again
- **A3** adds a trailing U+200B to every second event, so the text always differs.
- **T5** clears the text for one frame before each event.
- **Why not both:** they are two mechanisms for the same node, and the planned test differs. With T5 it looks for an empty frame, with A3 it looks for a changed text.
- **User's decision:** neither. The finding is rejected.

### A7 / S5: where the text matching of a large board runs
- **A7** folds each card's text on `Dispatchers.Default` when a board is applied. Matching stays on the main thread, and a search uses the previous result until the folding is done. Alternative: accept the freeze under Risks.
- **S5** runs the whole matching on an injected background dispatcher, cancels older runs and applies only the latest result. Alternative: accept the freeze under Risks.
- **Why not both:** they put matching on different threads, so state updates after a keystroke are synchronous with A7 and asynchronous with S5. The ViewModel tests depend on that.
- **User's decision:** the freeze is accepted as a risk. Matching stays on the main thread.

## Findings

### T1: The "Column renamed meanwhile" scenario can't happen as written
**Status:** applied

- Severity: major - a literal test contradicts "Moves are saved in drop order", and the plan's own test uses a different setup.
- Location: specs/card-moves/spec.md > Failed move is undone > Column renamed meanwhile
- Current text: "**WHEN** a card is moved out of "Doing", "Doing" is renamed to "In progress" while the move is waiting, and the move fails"
- Problem: Moves are sent "in order with the board's other writes and loads". A rename made after the drop therefore waits behind the move. If the move fails, the column is still called "Doing". The new name can only arrive through something that was ahead of the move in line. A88 does that with a refresh that is already running, but the scenario doesn't say so.
- Failure scenario: A tester drops the card, renames the column in the app and fails the move. A correct app says "It's back in Doing.", so the test fails. Someone could "fix" that by letting renames overtake moves.
- Proposed fix: in specs/card-moves/spec.md, replace the WHEN with: "**WHEN** a refresh is running, the user moves a card out of "Doing", the refresh then delivers that column with the name "In progress", and the move fails with a network error"
- Upstream: no
- Test sketch:
  - Level: UI (A88 already fits)
  - Arrange and act: Hold back a refresh that brings the new name, drop the card, release the refresh, fail the move.
  - Passes when: the toast ends with "It's back in In progress."
  - Fails when: the queue uses the name stored at the drop, so the toast says "Doing".

### T3: Nothing checks that an open "Add column" field survives a filter
**Status:** applied

- Severity: major - typed text would be lost silently, which D8 rules out, and the planned tests would still pass.
- Location: specs/board-filter/spec.md > Adding while filtered
- Current text: "An inline field that is already open SHALL stay open and usable until it is closed."
- Problem: All three scenarios, and A79-A81, use only the quick add field. The "Add column" field is an inline field too. In `BoardScreen.kt` the field and its button share one `LazyRow` item (`ADD_COLUMN_KEY`), so hiding that item hides both.
- Failure scenario: The implementer wraps the item in `if (!filter.isActive)`. A79 passes, because the button is gone. A user with "Blocked" typed into "Add column" starts a search, and the field disappears.
- Proposed fix: in specs/board-filter/spec.md, add under "Adding while filtered":
  "#### Scenario: Open add column field
  - **WHEN** the "Add column" field holds "Blocked" and the user searches for `token`
  - **THEN** the field stays open with "Blocked", submitting it adds the column, and afterwards no "Add column" button shows while the filter is active"
  
  Add a matching Feature UI test next to A79 in tests.md.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: Open "Add column", type "Blocked", search `token`, submit.
  - Passes when: `INLINE_FIELD` holds "Blocked" after the search, one add-column call is recorded, and `ADD_COLUMN` doesn't exist afterwards.
  - Fails when: the whole strip item is hidden while filtered, so `INLINE_FIELD` is gone.

### T4: Column scrolling beyond the top or bottom edge is promised, untested, and not what the design says
**Status:** applied

- Severity: major - the spec and the design lead to different behavior, and no test shows it.
- Location: specs/card-moves/spec.md > Auto-scroll; design.md > 6 > Auto-scroll
- Current text: "Both SHALL work on every window class and go on while the pointer is beyond the edge." and "a frame loop while dragging scrolls the strip and the column under the pointer."
- Problem: "Both" includes the vertical scrolling of a column. Above the strip no column is "under the pointer", and `dropTargetAt` returns null there. C60 only tests past the right edge. C42 only tests near the bottom.
- Failure scenario: A user drags a card up until the finger is over the header. The implementation takes the column from `dropTargetAt`, so scrolling stops. This breaks D28 (c), and all tests pass.
- Proposed fix:
  - specs/card-moves/spec.md, add under "Auto-scroll":
    "#### Scenario: Above a scrolled column
    - **WHEN** a column is scrolled down and the user holds a dragged card above the board's top edge, within that column's left and right edges
    - **THEN** the column scrolls up until its start, and releasing there puts the card back and sends nothing"
  - design.md §6, replace "the column under the pointer" with "the column whose left..right range holds the pointer's x, also when the pointer is above or below the board".
  - tests.md: extend C60 with this case.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: Scroll a 30-card column down, lift a card, hold it 30 px above the strip, run the clock, release.
  - Passes when: the first card comes into view and no move is recorded.
  - Fails when: the scrolled column comes from `dropTargetAt`, so the column stands still.

### S1: A move toast that is already showing survives sign-out
**Status:** applied with edits (a toast may still fade out while the login screen appears)

**Needs a user choice:** The recommended fix clears the toasts of every feature at sign-out, not only those about moves.

- Severity: major - it breaks a stated requirement in an ordinary flow and shows one user's data to the next person, but only a card ID and a column name.
- Location: specs/card-moves/spec.md > Waiting moves at sign-out; design.md > §3, Sign-out
- Current text: "No toast about a move SHALL show afterwards, also not for a move that was already running."
- Problem: `clear()` only resets the queue. Error toasts use `SnackbarDuration.Indefinite` (`core/designsystem/.../feedback/Toast.kt`), so they stay until closed. The toast host sits in `App()` outside the session gate and keeps its state across sign-out. `AppToastController` also holds the last message in a conflated channel while the app is in the background. Nothing in the change clears either one.
- Failure scenario: (a) A's move fails and "Couldn’t move CRD-115. It’s back in In progress." shows. A logs out without closing it. It stays on the login screen and on B's board list. (b) A move fails while the app is in the background, then the session expires. When the app opens again, the login screen shows the toast. A40 passes, because it only fails the move after the logout.
- Proposed fix: this clears toasts of every feature at sign-out, which the user should confirm. Recommended:
  - specs/card-moves/spec.md, add to "Waiting moves at sign-out":
    ```
    A toast that is still showing, or that waits to be shown, when the session ends SHALL be removed before the login screen shows.

    #### Scenario: Toast still showing
    - **WHEN** a move has failed, its toast is showing, and the user logs out
    - **THEN** the login screen shows no toast
    ```
  - design.md §3, add to "Sign-out": "`AppToastController` (`:composeApp`) is also bound as `SessionScopedStore`. Its `clear()` empties the channel and tells `AppToastHost` to dismiss the current toast. A message whose text is still being resolved at that moment is dropped too."
  - tests.md: add an App UI test for the scenario, and one for a message sent while the host isn't collecting. Change C49 to expect exactly the board repository, the queue and the toast controller.
  - tasks.md 3.1 and 3.4, and proposal.md Impact (`:composeApp`): add the toast controller.
  - Alternative: limit the requirement to moves that finish after sign-out and accept that an open toast stays.
- Upstream: no

### S3: Nothing clears the stores when the session ends without an activity
**Status:** applied

- Severity: major - it can show A's board list to B, but it needs an older Android version and a session that expires in a short window.
- Location: design.md > Context and §3, Scope
- Current text: "`SessionScopedStore`s are cleared on the main thread before the login screen shows (`AppViewModel`)."
- Problem: this only holds while an `AppViewModel` exists. The queue's scope is app-wide and outlives it. On Android 8 to 11 (minSdk is 26), back on the board list finishes the activity and clears `AppViewModel`, while the process and the queue go on. If the session ends then, nobody calls `clear()`. The next `AppViewModel` starts with `SignedOut` as its first state. `endsUserData` returns false for `SignedOut` to `SignedOut` and for `SignedOut` to `SignedIn`, so the stores are never cleared. The gap in `AppViewModel` exists today, but this change adds the requests that go on after the activity is gone.
- Failure scenario: A drops two cards on a bad network and presses back twice. The first move triggers a token refresh whose answer is lost. The second move triggers another refresh, which is rejected, and the session ends. A opens the app again and sees the login screen. B logs in on the same device. `boards` is still set, so `ensureLoaded()` loads nothing and B sees A's board list. The queue also still holds A's card orders and column names.
- Proposed fix:
  - design.md §3, add to "Sign-out": "The queue can outlive `AppViewModel`, because Android 8 to 11 finish the activity on back while the process goes on. `AppViewModel` therefore also clears every `SessionScopedStore` when the first state it sees is `SignedOut`. On a normal start the stores are empty and this does nothing."
  - specs/card-moves/spec.md, add to "Waiting moves at sign-out":
    ```
    #### Scenario: Session ends while the app is closed
    - **WHEN** the user closes the app with back while moves are waiting, the session then ends on its own, and another user logs in without the process having ended
    - **THEN** no move of the first user is sent, and none of their boards or messages show
    ```
  - tests.md: add a unit test for `AppViewModel`: a new instance whose session manager is already `SignedOut` clears every store.
  - tasks.md 3.2 and 3.4: add the test and the `AppViewModel` change.
- Upstream: no

### A1: Two columns with the same name make the "Move to" action pick the wrong column on Android
**Status:** applied with edits (in the new requirement "Move actions on special boards")

**Decision check:** D15 fixes the wording "Move to “{column}”". The proposed text adds to it for duplicate names only, so the user has to confirm it.

- Severity: major - the card goes to the wrong column without an error, but only on boards with duplicate column names and with a screen reader.
- Location: specs/card-moves/spec.md > Accessibility move actions
- Assumption: column names are unique within a board, so "Move to “{column}”" identifies one column.
- Current text: "Each card tile SHALL offer screen readers the actions "Move up", "Move down" and "Move to “{column}”" for every other column."
- Problem: The shared spec `domain-column` "Column name" says names "SHALL NOT need to be unique within a board". Compose on Android finds a custom action by its label and runs the first one that matches (`AndroidComposeViewAccessibilityDelegateCompat`: `if (customAction.label == label) return customAction.action()`).
- Failure scenario: A board has two columns named "Review". A TalkBack user sees "Move to “Review”" twice and picks the second. The card lands in the first. The announcement "Moved to “Review”, …" hides the mistake. No test has two columns with the same name.
- Proposed fix: The wording is the user's choice. I recommend adding the column's position only when the name is not unique. In specs/card-moves/spec.md, add after the sentence ending "for every other column.": "When several columns of the board have the same name, the action for each of them SHALL read "Move to “{column}”, column {n}", with the column's 1-based position on the board, so every action has its own name." Add the scenario: "#### Scenario: Columns with the same name / - **WHEN** a board has the columns "To do", "Review" and "Review", and the user picks "Move to “Review”, column 3" on a card in "To do" / - **THEN** the card is at the end of the third column". Add the string `board_view_card_move_to_numbered` "Move to “%1$s”, column %2$d" to design.md §8. Alternative: always include the position.
- Upstream: no

### A2: A board with 31 or more columns crashes on Android when an accessibility service is on
**Status:** applied with edits (in the new requirement "Move actions on special boards"; ties keep the left column, and the actions are listed in board order)

**Decision check:** D15 says "for every other column". The proposed cap of 29 narrows D15, so the user has to confirm it. The finding is kept because the decision was made without knowing about this platform limit, and following it literally crashes.

- Severity: major - it is a crash, but only on boards with many columns.
- Location: specs/card-moves/spec.md > Accessibility move actions
- Assumption: a tile can have any number of accessibility actions.
- Current text: ""Move to “{column}”" for every other column"
- Problem: Compose on Android throws `IllegalStateException("Can't have more than 32 custom actions for one widget")` as soon as a node has 32 or more custom actions. A middle card on a board with n columns has n + 1 actions, so 31 columns are enough. Columns per board have no limit in `domain-column`, and `board-export-format` "Import item limits" allows 200 columns in one import.
- Failure scenario: The user imports a board with 40 columns and opens it with TalkBack on. The app crashes when the first card's node info is built, so the board can't be used.
- Proposed fix: In specs/card-moves/spec.md, add to the requirement: "A card SHALL offer at most 29 "Move to" actions. On a board with more than 30 columns, these SHALL be the 29 columns closest to the card's own column." In design.md §4, after the list of new actions, add: "Compose on Android throws at 32 or more custom actions on one node, so a tile never gets more than 31: up, down and 29 columns." Add a component test with 40 columns to tests.md. The alternative is to move the remaining columns into a second action that opens a list, but that needs a design.
- Upstream: no

### A3 / T5: A second move with the same announcement text stays silent
**Status:** rejected (the user accepts that a repeated announcement with the same text can stay silent)

**Conflict:** see "Conflicts between reviewers". The higher severity (A3, major) applies.

- Severity: major - a common sequence loses the only feedback a screen reader user gets after a move.
- Location: design.md > 8. Strings and test tags (announcements); specs/card-moves/spec.md > Move announcement
- Assumption: every announcement text differs from the one before.
- Current text: "The other is an invisible node with the tag `MOVE_ANNOUNCEMENT` that holds the text of the last `CardMoved` event."
- Problem: A live region is only read when its text changes. Android skips properties that are equal to the old value, and iOS posts the announcement only if `oldLabel != newLabel || oldValue != newValue`.
- Failure scenario: "To do" holds A, B, C. The user picks "Move up" on C and hears "Moved to “To do”, position 2 of 3". B is now last, and "Move up" on B produces the same text. Nothing is read, so the user thinks the move didn't work and repeats it. A44 and A93 each run only one action.
- Proposed fix: In design.md §8, replace the sentence with: "The other is an invisible node with the tag `MOVE_ANNOUNCEMENT` that holds the text of the last `CardMoved` event. Live regions are only read when their text changes, so every second event gets a trailing U+200B, and two equal announcements in a row are both read." In specs/card-moves/spec.md > Move announcement, add: "Every such action SHALL be announced, also when the text is the same as for the action before." Add a test to tests.md that moves two cards to the same position one after the other and checks that the node's text changed.
- Upstream: no

#### Same defect as reported in T5: A repeated announcement with the same text isn't a change, and no test notices

- Severity: minor - affects only screen reader users who repeat an action.
- Location: specs/card-moves/spec.md > Move announcement; design.md > 8
- Current text: "an invisible node with the tag `MOVE_ANNOUNCEMENT` that holds the text of the last `CardMoved` event."
- Problem: A live region is read when its content changes. A44 and A93 only check the text once. They can't tell whether a second, identical announcement would be read.
- Failure scenario: "Move to "Done"" fails and is undone. The user picks it again. The text is again "Moved to "Done", position 4 of 4", so nothing changes and nothing is read.
- Proposed fix:
  - specs/card-moves/spec.md, add under "Move announcement":
    "#### Scenario: Same action after a failure
    - **WHEN** "Move to "Done"" was announced, the move failed, and the user picks the same action again
    - **THEN** the same text is announced again"
  - design.md §8, add after the quoted sentence: "Each event first clears the text for one frame, so an identical text is announced again."
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: Run the action, fail the move, run it again with a paused clock and read the node frame by frame.
  - Passes when: the node is empty for a frame between the two identical texts.
  - Fails when: the text is plain state, so the node never changes.

### A4 / T2: On iOS a rotation doesn't end the drag
**Status:** applied with edits (one scenario for both findings)

- Severity: major - a required behavior fails on one of the two platforms, and no automated test covers it.
- Location: design.md > 6. Dragging in the UI
- Assumption: a rotation recreates the composition, so state that isn't saved is lost.
- Current text: "It isn't saved, so a rotation ends the drag."
- Problem: This holds on Android, where `MainActivity` has no `configChanges`. On iOS one `ComposeUIViewController` lives through a rotation or a Split View resize, so `remember` keeps its value. `App()` also keeps the NavHost in `movableContentOf`, so a change between the phone and tablet shell doesn't reset it either. specs/card-moves/spec.md > Interrupted drag requires that a rotation ends the drag.
- Failure scenario: An iPad user lifts a card and the device rotates. The drag goes on with a pointer position and column bounds from the old layout, and the release drops the card in a column the user didn't aim at. Only the manual check 8.2 could find this.
- Proposed fix: In design.md §6, replace the sentence with: "It isn't saved. On Android a rotation recreates the activity and ends the drag. On iOS the composition survives a rotation or a window resize, so the drag also ends when the window size changes (`LocalWindowInfo`)." In specs/card-moves/spec.md > Interrupted drag, change "a rotation," to "a rotation or another change of the window size," and add: "#### Scenario: Window size changes / - **WHEN** the window size changes during a drag / - **THEN** the card is back in its old place and no move is sent". Add a matching UI test to tests.md that changes the window size during a drag.
- Upstream: no

#### Same defect as reported in T2: "A rotation" ends the drag, but no scenario or test covers it, and the design doesn't do it on iOS

- Severity: major - probably a real defect on one platform, and only a manual check would catch it.
- Location: specs/card-moves/spec.md > Interrupted drag; design.md > 6. Dragging in the UI
- Current text: "When a drag is interrupted by the system, a rotation, or the app going to the background" and "It isn't saved, so a rotation ends the drag."
- Problem: The requirement names four triggers. Only background and reload have scenarios. C44 covers a system cancel. Rotation is only in manual task 8.2. The design relies on the composition being recreated. That holds on Android, because `MainActivity` declares no `configChanges`. On iOS the Compose host stays alive when the window rotates, so a `remember`ed `BoardDragState` survives.
- Failure scenario: An iPad is rotated during a drag. The drag goes on with old bounds, and the release drops the card in the wrong column and sends a move.
- Proposed fix:
  - specs/card-moves/spec.md, add under "Interrupted drag":
    "#### Scenario: Rotation
    - **WHEN** the window changes its size, for example by a rotation, while a card is dragged, and the user then lifts the finger
    - **THEN** the card is back in its old place and no move is sent"
  - design.md §6, replace "It isn't saved, so a rotation ends the drag." with "It isn't saved. A change of the window size also resets it, because iOS keeps the composition when the window rotates."
  - tests.md: add a Feature UI test for this scenario, and add it to task 1.1 or 7.2.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: Lift `CRD-101`, hold it over "Done", change the `LocalWindowInfo` size in the same composition, release.
  - Passes when: `DRAGGED_CARD` is gone after the size change, the order is unchanged and no move is recorded.
  - Fails when: only losing the composition ends the drag. The overlay stays and one move is sent.

### A5: Auto-scroll assumes a left-to-right layout
**Status:** applied

- Severity: major - reaching an off-screen column by dragging doesn't work for users with a right-to-left system language on Android.
- Location: design.md > 6. Dragging in the UI (`autoScrollSpeed`, Auto-scroll)
- Assumption: the strip's start is always on the left.
- Current text: "Pixels per second: 0 outside the edge zones, rising to [maxSpeed] at the edge, negative towards the start."
- Problem: "English only" doesn't fix the layout direction. The Android manifest sets `supportsRtl="true"`, so with an Arabic or Hebrew system language Compose uses a right-to-left layout. The `LazyRow` then starts on the right, and a positive scroll moves towards the left. Pointer x and the hint's `Left`/`Right` are physical sides.
- Failure scenario: On a phone set to Arabic, the board starts at the right edge. The user drags a card to the left edge to reach the next column. The speed is negative, which scrolls towards the start, so the board doesn't move.
- Proposed fix: In design.md §6 > Auto-scroll, add: "Pointer positions, bounds and the hint use physical left and right. In a right-to-left layout the strip starts on the right, so the horizontal speed is negated before it is passed to the strip, and the hint checks `canScrollForward` for the left edge and `canScrollBackward` for the right one." Add a case to C43 in tests.md that runs with `LocalLayoutDirection` set to `Rtl`. The alternative is to set `supportsRtl="false"` for the whole app, which is a product decision outside this change.
- Upstream: no

### D1: `dropTargetAt` has more parameters than detekt allows
**Status:** applied

- Severity: major - the signature is fixed in the scaffold and used by the tests, so the detekt failure comes when changing it means changing test code the implementer may not touch.
- Location: design.md > Decisions > 6. Dragging in the UI (also tasks.md 7.1)
- Current text: "fun dropTargetAt(x: Float, y: Float, boardWidth: Float, boardHeight: Float, columns: List<ColumnBounds>, draggedCardId: Uuid): DropTarget?"
- Problem: The function has 6 parameters without defaults. `LongParameterList` is active with detekt's default `allowedFunctionParameters: 5`. `config/detekt/detekt.yml` only exempts `@Composable` functions and default parameters. I checked this in the default config and rule source of detekt 2.0.0-alpha.6. The repo has no baseline file.
- Failure scenario: Task 7.1 adds the signature and 7.2 writes `DropTargetTest` against it. Task 11.2 requires `./gradlew detekt` to pass, and it fails. The implementer then has to add a `@Suppress` or change a signature that the finished tests call.
- Proposed fix: In design.md §6, replace the `ColumnBounds` line and the `dropTargetAt` KDoc and signature with:

```kotlin
data class ColumnBounds(val columnId: Uuid, val left: Float, val right: Float, val cards: List<CardBounds>)  // visible cards, top to bottom
/** The board's visible area, origin 0, 0, with the columns laid out in it. */
data class BoardBounds(val width: Float, val height: Float, val columns: List<ColumnBounds>)

/**
 * Null outside the board's visible area and outside every column's left..right range. The column's own
 * height doesn't matter. The dragged card is ignored when slots are counted.
 */
fun dropTargetAt(x: Float, y: Float, board: BoardBounds, draggedCardId: Uuid): DropTarget?
```

  In tasks.md 7.1, replace "Add `ColumnBounds`, `CardBounds`, `DropTarget`," with "Add `BoardBounds`, `ColumnBounds`, `CardBounds`, `DropTarget`,". C37 and C38 in tests.md only give values, so they stay as they are.
- Upstream: no

### T6: The scenario for announcing the match count leaves out the first letter
**Status:** applied

- Severity: minor - the bar stays readable, but the first result may not be announced.
- Location: specs/board-filter/spec.md > Filter accessibility > Results change
- Current text: "**WHEN** the user types a letter and the bar changes to "2 of 12 cards match""
- Problem: The WHEN doesn't say whether a filter was already active. Without one there is no bar (A55), so the live region is inserted together with its text, and that isn't reliably read as a change. A86 starts with an active filter, so it never covers this case.
- Failure scenario: A TalkBack user types the first letter. The bar appears, and nothing is read until the second letter.
- Proposed fix:
  - specs/board-filter/spec.md, replace the scenario with two:
    "#### Scenario: First letter
    - **WHEN** no filter is active and the user types a letter that 3 of 12 cards match
    - **THEN** "3 of 12 cards match" is announced

    #### Scenario: Results change
    - **WHEN** a filter is active and the next letter changes the bar from "3 of 12 cards match" to "2 of 12 cards match"
    - **THEN** "2 of 12 cards match" is announced"
  - design.md §8: replace "The match text in `FILTER_BAR` is one." with "One is an invisible node with the tag `MATCH_ANNOUNCEMENT` that always exists on a loaded board. It is empty without a filter and otherwise holds the bar's match text."
  - tests.md: point A86 to that node and add the first-letter case.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: Check the node on an unfiltered board, then type one letter.
  - Passes when: the polite live region exists and is empty before, and holds the match text after.
  - Fails when: the live region is part of the bar and doesn't exist before the first letter.

### T7: "The board SHALL disappear from the board list" has no case for a failed list reload
**Status:** applied

- Severity: minor - rare, but the requirement can't hold in that case.
- Location: specs/card-moves/spec.md > Board gone after leaving
- Current text: "A rejected move SHALL show the toast from "Move rejected because the board changed" once. ... and the board SHALL disappear from the board list and the sidebar."
- Problem: The design removes the board only by reloading the list. If that reload fails, the board stays listed and the refresh toast shows instead (design §3, C20). The spec states both outcomes without a condition.
- Failure scenario: A tester writing from the spec expects the stale toast and no board in the list. C20 expects the refresh toast. Both tests are valid, and they disagree.
- Proposed fix: in specs/card-moves/spec.md, add under "Board gone after leaving":
  "#### Scenario: Board list reload fails
  - **WHEN** a move reports that the board no longer exists after the user left it, and the board list reload fails
  - **THEN** only "Couldn't refresh the board. Check your connection and try again." shows, and the board stays in the list until the next successful reload"
  
  Also change the end of the requirement to "and the board SHALL disappear from the board list and the sidebar once the list has reloaded." Alternative: remove the board from the list locally without waiting for the reload. That needs a design change.
- Upstream: no
- Test sketch:
  - Level: unit (C20), plus one App UI case for the list
  - Arrange and act: Leave the board, answer the move with `BoardNotFound`, fail the list refresh.
  - Passes when: exactly one refresh toast shows and the board is still listed.
  - Fails when: the stale text shows although nothing was reloaded.

### T8: "Same card moved again" doesn't say what a rejected last move shows
**Status:** applied with edits (shortened, because strict validation allows 500 characters per requirement)

- Severity: minor - the plan has the right answers (C18), but the spec text contradicts one of them.
- Location: specs/card-moves/spec.md > Same card moved again
- Current text: "If that move fails too, the card SHALL return to the column it was in before the first failed move, and the toast SHALL name that column."
- Problem: The rejection toast names no column. C18 expects only that toast for `Failed`, `Stale`. Also, "the first failed move" is ambiguous when a move in between succeeded: C18 expects "Done" for `Failed`, ok, `Failed`.
- Failure scenario: A test from the spec for "network error, then out of range" looks for a column name and fails against a correct app.
- Proposed fix: in specs/card-moves/spec.md, replace the sentence with: "If that move fails too, the card SHALL return to the column it was in after its last successful move, or before the first of these moves if none succeeded. Only the toast for the last failure SHALL show: after a network or server error the one from "Failed move is undone", naming that column, and after a rejection the one from "Move rejected because the board changed"."
- Upstream: no
- Test sketch:
  - Level: unit
  - Arrange and act: Queue two moves of one card, answer `Failed`, then `Stale`, then finish the reload.
  - Passes when: exactly one toast shows, the rejection text.
  - Fails when: the first failure is also reported, or the failure text is used for a rejection.

### T9: "The later one replacing the earlier one" doesn't say which toast stays
**Status:** applied

- Severity: minor - decides only which of two error messages the user can read.
- Location: specs/card-moves/spec.md > Moves of a deleted board > Delete fails
- Current text: "a toast for each failure is shown, the later one replacing the earlier one, and the waiting moves are sent"
- Problem: The move failed first, but its message is held back until the delete is answered. Either order fits the text, and A39 only checks "once each". Only one toast is visible at a time, so the order decides what the user sees.
- Failure scenario: One implementation leaves the move toast visible, another the delete toast. Both pass.
- Proposed fix: in specs/card-moves/spec.md, replace the THEN with: "**THEN** the move's failure toast shows first and the delete's failure toast replaces it, and the waiting moves are sent". In A39, change "once each" to "once each, in this order". The design already gives this order, because held results are released before `deleteBoard` returns. Alternative: the move's toast last.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: As A39.
  - Passes when: the recorded toasts are [move failed, delete failed].
  - Fails when: held results are released after the caller has shown its toast.

### T10: The spec doesn't say when the pointer counts as above or below a card
**Status:** applied

- Severity: minor - the design settles it, but two tests written from the spec could disagree.
- Location: specs/card-moves/spec.md > Drop target
- Current text: "The card SHALL land between the visible cards above and below the pointer."
- Problem: While dragging, the pointer is usually on top of a card. The text doesn't say which side that card is on. The rule, its vertical center, is only in design §6.
- Failure scenario: Someone tests the upper quarter of a card and expects "after it". The app puts the dragged card before it.
- Proposed fix: in specs/card-moves/spec.md, add after the quoted sentence: "A card SHALL count as below the pointer while the pointer is above that card's vertical center, and as above the pointer otherwise."
- Upstream: no
- Test sketch:
  - Level: unit (C37)
  - Arrange and act: Call `dropTargetAt` 1 px above and 1 px below a card's center.
  - Passes when: the slots are before and after that card.
  - Fails when: the card's edge decides, so both positions give the same slot.

### T11: "As soon as the pressed pointer moves" conflicts with the design's movement threshold
**Status:** applied

- Severity: minor - a strict test fails a correct app, and a strict implementation breaks clicks.
- Location: specs/card-moves/spec.md > Lifting a card
- Current text: "A mouse SHALL lift it as soon as the pressed pointer moves."
- Problem: The design and A03 wait until the pointer has passed the touch slop. C41 only tests a click with no movement at all.
- Failure scenario: The app lifts on the first 1 px move, as the spec says. A normal click with a little jitter no longer opens the card, and no test fails.
- Proposed fix: in specs/card-moves/spec.md, replace the sentence with: "A mouse SHALL lift it once the pressed pointer has moved past the platform's drag threshold, without waiting. A smaller movement SHALL still count as a click." In C41, add a mouse press, a 1 px move and a release, and expect `onCardClick`.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: Press a tile with the mouse, move 1 px, release.
  - Passes when: `onCardClick` is called and `DRAGGED_CARD` never exists.
  - Fails when: any movement lifts the card and swallows the click.

### T12: "Near" an edge has no size
**Status:** applied

- Severity: minor - the number exists in the design, but no test checks that the screen uses it.
- Location: specs/card-moves/spec.md > Auto-scroll; Auto-scroll hint on phones
- Current text: "While a card is dragged near the left or right edge of the board, the board SHALL scroll in that direction."
- Problem: "Near" has no bound. C39 passes 56 to the pure function itself, and A12 holds the card 10 dp from the edge. A screen with a 12 dp or 150 dp zone passes both.
- Failure scenario: The zone is wired in px instead of dp. At density 3 it is about 19 dp wide and hard to hit, and all tests pass if they run at density 1.
- Proposed fix: in specs/card-moves/spec.md, add to "Auto-scroll": "Near SHALL mean less than 56 dp from the edge." In A12, add holds at 50 dp (scrolls) and 60 dp (doesn't), at density 2.
- Upstream: no
- Test sketch:
  - Level: UI
  - Arrange and act: At density 2, hold a lifted card 60 dp and then 50 dp from the right edge.
  - Passes when: the strip stands still and then scrolls.
  - Fails when: 56 is used as px, so nothing scrolls at 50 dp.

### T13: Header fit has no upper width value, and is only checked at 834 dp
**Status:** applied

- Severity: minor - layout only, and the main tablet size is covered.
- Location: specs/board-filter/spec.md > Search field on wide windows
- Current text: "up to its designed width and down to 137 dp. ... No header controls SHALL overlap."
- Problem: "Its designed width" can't be tested without the design doc (240 dp there). "No header controls SHALL overlap" applies to every wide window, but the tablet class starts at 600 dp (`WindowBreakpoints.TabletMinWidth`). That is the tightest case, and nothing tests it.
- Failure scenario: At 600 dp with the sidebar, the fixed parts don't fit and the board menu is cut off. A68 and A69 pass at 834 dp.
- Proposed fix: in specs/board-filter/spec.md, replace "up to its designed width" with "up to 240 dp" (update it if the Figma check in task 6.4 finds another value), and add:
  "#### Scenario: Narrowest tablet window
  - **WHEN** the board shows in a 600 dp wide window with the sidebar
  - **THEN** the search field is at least 137 dp wide, and the search field, the label filter and the board menu are fully visible and don't overlap"
  
  Run A68 at 600 dp too.
- Upstream: no
- Test sketch:
  - Level: UI (App UI)
  - Arrange and act: Open fixture F at 600 dp with the sidebar.
  - Passes when: all three bounds lie inside the window and don't intersect.
  - Fails when: the title keeps a minimum width and pushes the menu out of the window.

### T14: "Compared case-insensitively" doesn't define the comparison
**Status:** applied

- Severity: minor - the plan picks the right rule, but the spec doesn't support that test.
- Location: specs/board-filter/spec.md > Text search
- Current text: "compared case-insensitively"
- Problem: C31 expects "STRASSE" to find "Straße". Plain `ignoreCase` doesn't do that and still fits the spec text. The main `labels` spec uses the precise term, "full Unicode default case folding".
- Failure scenario: An implementer uses `contains(text, ignoreCase = true)`. C31 fails, and the spec can't settle who is right.
- Proposed fix: in specs/board-filter/spec.md, replace it with "compared after full Unicode default case folding, independent of the device language", and add:
  "#### Scenario: Case folding beyond lowercase
  - **WHEN** a card is titled "Straße" and the search text is `STRASSE`
  - **THEN** the card matches"
- Upstream: no
- Test sketch:
  - Level: unit (C31)
  - Arrange and act: Match "STRASSE" against a card titled "Straße".
  - Passes when: the card matches.
  - Fails when: `lowercase()` or `ignoreCase` is used, so it doesn't.

### T15: The "Filtered board" scenario lacks its precondition and a checkable second half
**Status:** applied

- Severity: minor - A46 fills the gap with a fixture.
- Location: specs/board-view/spec.md > Board content area > Filtered board
- Current text: "**WHEN** a filter is active on the board **THEN** the header still shows "12 cards" and the columns show their counts, cards and buttons as `board-filter` defines"
- Problem: The WHEN never says the board has 12 cards or that the filter hides any. If every card matches, a header that counts matches passes too. The second half only points to another spec.
- Failure scenario: A test uses a filter that matches all cards. A header showing the match count still reads "12 cards".
- Proposed fix: in specs/board-view/spec.md, replace it with: "**WHEN** a board has 12 cards and a filter matches 2 of them **THEN** the header still shows "12 cards""
- Upstream: no
- Test sketch:
  - Level: UI (A46)
  - Arrange and act: Fixture F, search `token`.
  - Passes when: the header shows "12 cards".
  - Fails when: the header counts visible cards and shows "3 cards".

### T16: Two promises of the filter's lifetime have no scenario, and returning from another screen has no test
**Status:** applied

- Severity: minor - the design probably handles it, but the resent `LayoutChange` makes a regression possible.
- Location: specs/board-filter/spec.md > Lifetime of a filter
- Current text: "after a refresh, when the user returns from a screen opened on top, after a rotation and after the system ended and restored the app"
- Problem: Only the system restore has a scenario. C23 covers a refresh at unit level. No test covers returning from a screen on top. The screen sends `LayoutChange` again when it shows again, and that action changes filter state.
- Failure scenario: The filter is reset when the board's screen enters the composition. A83 and A84 pass, and the user loses the search after opening a card.
- Proposed fix: in specs/board-filter/spec.md, add:
  "#### Scenario: Back from a screen on top
  - **WHEN** `token` and `api` are set on a phone, and the user opens a screen on top of the board and goes back
  - **THEN** the search field is open with `token`, `api` is selected and the same cards show"
  
  Add an App UI test that opens the Labels page on top, as A96 does.
- Upstream: no
- Test sketch:
  - Level: UI (App UI)
  - Arrange and act: Set both filters, push the Labels page through the nav controller, go back.
  - Passes when: the field text, the chip and the visible cards are unchanged.
  - Fails when: the first `LayoutChange` or a new composition resets the filter.

### S2: The queue's own board list reload isn't covered at sign-out
**Status:** applied

- Severity: minor - the window is one request long and only a card ID shows, but the test plan would not catch it.
- Location: design.md > §3, Sign-out; tests.md > C22
- Current text: "`clear()` forgets all boards, orders, locks and held results, and raises a session number. A running request may finish, but its result is ignored."
- Problem: for a board that was left or is gone, the queue suspends in `boardListReloader.reload()` and then shows a toast. The text can be read as covering only the move request. C22 has a running move, a running delete and a message waiting for `reloadFinished`, but no running list reload. The reload won't fail either: `InMemoryBoardRepository.refresh()` still returns success when a sign-out dropped its data.
- Failure scenario: A leaves the board and a move is rejected as out of range. The list reload takes several seconds, and A logs out meanwhile. The reload returns success and the login screen shows "Couldn't move CRD-115. The board changed on another device, so it was reloaded."
- Proposed fix:
  - design.md §3, replace the second sentence of "Sign-out" with: "A running move, delete or board list reload may finish, but its result is ignored: after every suspension the queue compares the session number before it sends, emits, notes or shows anything."
  - tests.md C22, add to Arrange: "Board 4: left, a `Stale` result, and the list refresh is held back." Add to Act: "then let the list refresh finish". Add to Must fail when: "the toast after the queue's own list reload still shows".
- Upstream: no

### S4: No test for a session that ends on its own, or that a move ends
**Status:** applied

- Severity: minor - the design probably handles it, but half of the requirement has no test and real use depends on an order that no artifact states.
- Location: tests.md > A40; specs/card-moves/spec.md > Waiting moves at sign-out
- Current text: "When the session ends by logout or on its own, all waiting moves SHALL be dropped."
- Problem: both scenarios and A40, A41 use logout. In production, the request that finds the session ended is often the move itself. Its 401 comes back as a failure at almost the same time as the `SignedOut` state. The queue must be cleared before it handles that failure, otherwise it shows a toast and sends the next move.
- Failure scenario: A's session was ended on the server. A drops two cards. The first gets a 401 and the refresh is rejected. If the failure is handled before `clear()`, the login screen shows "Couldn’t move CRD-115. …" next to the expired banner. Every planned test stays green.
- Proposed fix:
  - specs/card-moves/spec.md, add to "Waiting moves at sign-out":
    ```
    #### Scenario: A move finds the session ended
    - **WHEN** two moves are waiting, and the first is rejected because the session has ended
    - **THEN** the second move is not sent, and the login screen shows the session expired banner and no toast about a move
    ```
  - tests.md: add an App UI test where the fake repository sets the session to `SignedOut(Expired)` inside `moveCard` and then returns `Failed`. Expect one call, the banner and no toast.
  - tasks.md, "Workflow follow-up", add to the `mob-cards-connect` point: "It also repeats that test with `MockEngine`, the real session manager and a rejected refresh."
- Upstream: no

### S5 / A7: One search letter can block the main thread on a large imported board
**Status:** applied with edits (the alternative named in both findings: the freeze is accepted and listed under Risks in design.md)

- Severity: minor - it only freezes the app and needs an unusually large board, but the stated reason for the design is wrong.
- Location: design.md > §5
- Current text: "Matching runs in the ViewModel on the main thread. Boards are small, and the folded text is cached by card."
- Problem: board size isn't limited to small. `board-export-format` allows imports of 5 MB and 20,000 cards, and a description may have 10,000 characters. The cache helps from the second letter on. The first letter normalizes and folds the whole board at once on the main thread, which is also where the move queue runs.
- Failure scenario: a user imports a shared board file of almost 5 MB, with about 500 cards with full descriptions. The first letter in the search folds around 5 million characters on the main thread. The app stops reacting, noticeably so on slow phones.
- Proposed fix: design.md §5, replace the bullet with: "Matching runs in the ViewModel on an injected background dispatcher, because an imported board can hold up to 5 MB of text (`board-export-format` "Import size limits"). Only the result for the latest filter and board is applied; an older run is cancelled. The folded text is cached by card and only touched by that run." In tests.md, add to C32: "A filter change during a running match: only the result of the last one is applied." Alternative: keep the main thread and list the freeze under Risks as accepted.
- Upstream: no

#### Same defect as reported in A7: "Boards are small" contradicts the import limits

- Severity: minor - typical boards are fine, and the effect on large ones is a freeze, not wrong data.
- Location: design.md > 5. Filter state and matching
- Assumption: a board's whole text can be folded on the main thread without a visible delay.
- Current text: "Matching runs in the ViewModel on the main thread. Boards are small, and the folded text is cached by card."
- Problem: `domain-card` allows 10,000 characters per description, and `board-export-format` allows imports with up to 20,000 cards and 5 MB. The cache doesn't help with the first search, which normalizes and folds everything at once.
- Failure scenario: The user imports a board with several MB of descriptions and types the first letter. The UI thread processes millions of characters, and the keyboard freezes. I didn't measure how long.
- Proposed fix: In design.md §5, replace the sentence with: "Matching runs in the ViewModel on the main thread. The folded text of each card is computed on `Dispatchers.Default` when a board is applied, because an import can hold up to 5 MB of text (`board-export-format`). Until it is ready, a search uses the previous result." Alternative: keep the simple version and add to Risks: "[A board near the import limit of 5 MB] → The first typed letter can freeze the UI for a moment. Accepted."
- Upstream: no

### A6: The user's own delete can run beside a board load, and it can be cancelled
**Status:** applied with edits (the design also gets `CardMoveQueue.awaitDelete`, and a scenario for a failed delete)

- Severity: minor - the timing window is small and the result is a wrong toast, not lost data.
- Location: design.md > 3. `CardMoveQueue` > Delete
- Assumption: only moves can return a "board not found" while the user's delete runs, and the delete always runs to its end.
- Current text: "The delete doesn't wait for the line. Results that arrive meanwhile are held back."
- Problem: The held results are those of moves. The background reload after a failed move can run at the same time as the delete. A dialog on top counts as on screen, so the ViewModel reports the missing board at once. That pops the back stack to the board list, removes the delete dialog and cancels `DeleteBoardViewModel` in the middle of `deleteBoard`. What the queue does then isn't stated.
- Failure scenario: A move fails on a slow connection and the reload starts. The user confirms "Delete board". The server deletes the board first, then answers the reload with `NOT_FOUND`. "This board no longer exists." shows for a board the user just deleted, and the board stays marked as "delete running" in the queue.
- Proposed fix: In design.md §3 > Delete, add: "A load that reports the missing board while `deleteBoard` runs is held back too: the ViewModel waits for the delete's answer, drops the report after a success and shows it after a failure. If the caller of `deleteBoard` is cancelled, the queue treats it as a failed delete and releases the held results." In specs/card-moves/spec.md > Moves of a deleted board, change "a move that was running SHALL show no message" to "a move or a reload that was running SHALL show no message". Add both cases to C21 or C55 in tests.md.
- Upstream: no

### A8: Opening a board again assumes that waiting moves are answered quickly
**Status:** applied

- Severity: minor - the data is right in the end, but the visible behavior is unstated and can be read in two ways.
- Location: specs/card-moves/spec.md > Moves show at once > Board opened again
- Assumption: the waiting moves are answered soon, so the first load can stand in line behind them.
- Current text: "**WHEN** the user drops a card, leaves the board while the move is waiting, and opens the board again / **THEN** the card shows in its new place"
- Problem: Loads share one line with the moves (design §3 > Order), so the first load is sent only after every waiting move was answered. The client's request timeout is 30 seconds per request (`HttpClientFactory.REQUEST_TIMEOUT`). Until then the board shows the loading skeleton, although the requirement says moves show "without a loading state".
- Failure scenario: The server hangs. The user drops four cards, goes to the board list and opens the board again. The skeleton can show for up to two minutes. One implementer accepts that, another lets the first load skip the line and gets a board that doesn't match the confirmed order.
- Proposed fix: In specs/card-moves/spec.md, replace the THEN line with: "**THEN** the loading skeleton shows until the waiting moves are answered and the board has loaded, and the card then shows in its new place". In design.md > Risks, add: "[A board opened again loads only after its waiting moves were answered] → On a hanging connection the skeleton can show for up to 30 seconds per waiting move. Accepted, because a load beside a running move has an unclear result."
- Upstream: no

### A9: The event order only holds if the collector applies events without suspending
**Status:** applied

- Severity: minor - the natural implementation works, but the stated guarantee is wrong in general.
- Location: design.md > 3. `CardMoveQueue` > Events
- Assumption: a `SharedFlow` without a buffer lets `emit` return only after the collector has handled the event.
- Current text: "`events` has no buffer, and the queue emits before it releases the board's lock. The ViewModel has therefore applied the answer before the next write starts."
- Problem: `emit` waits until every subscriber has taken the value, not until it has handled it. In `SharedFlowImpl.collect`, `tryTakeValue` resumes the emitter before the collector's body runs. The order only holds if the ViewModel collects on `Main.immediate`, is idle when the event comes, and applies it without suspending.
- Failure scenario: The ViewModel runs the reload directly inside `collect` for `Undone`. While it waits for the board's line, it takes no other event, so moves of every other board stop at their next `emit`. The event taken after that can be applied after the next write has started.
- Proposed fix: In design.md §3 > Events, replace the second sentence with: "`emit` only waits until the collector has taken the event. The ViewModel therefore collects on `Dispatchers.Main.immediate` and applies every event without suspending; it starts reloads in a separate coroutine. Then the answer is applied before the next write starts."
- Upstream: no

### A10: A missing description in the move response would go unnoticed
**Status:** applied

- Severity: minor - the proposal names the dependency, but nothing catches it in the connect change.
- Location: tasks.md > Workflow follow-up; design.md > 1. Domain model and repository
- Assumption: whoever builds the real `CardMoveRepository` remembers to map the description.
- Current text: "`mob-boards-connect` maps the card description from the board response."
- Problem: `Card.description` has the default `""`, so a mapper that leaves it out compiles. The cards from a move answer replace all cards of both columns on the board. Only proposal.md says that the move endpoint must deliver the description. The follow-up and design.md name only `mob-boards-connect`.
- Failure scenario: `mob-cards-connect` maps the move answer without the description. After any successful move, the search no longer finds cards in those two columns by their description until the board is reloaded.
- Proposed fix: In tasks.md > Workflow follow-up, add: "- `mob-cards-connect` maps the description of every card in the move response and the create response. `Card.description` has a default, so a missing mapping compiles but breaks the search after a move. Cover it with a mapper test." In design.md §1, change "`mob-boards-connect` sets it." to "`mob-boards-connect` sets it for loaded boards, `mob-cards-connect` for move and create answers."
- Upstream: no

### A11: "App restored by the system" doesn't exist on iOS
**Status:** applied

**Decision check:** The fix narrows D9 ("the system ending the app") on iOS. The user has to confirm it.

- Severity: minor - no data is lost, but the scenario can't pass on one platform.
- Location: specs/board-filter/spec.md > Lifetime of a filter > App restored by the system
- Assumption: both platforms restore the back stack and saved state after the system ended the app.
- Current text: "**WHEN** `token` and `api` are set and the system ends and restores the app / **THEN** the board shows filtered by both once it has loaded"
- Problem: Compose on iOS keeps the saved state only in a field of the running view controller (`ComposeContainer.ios.kt`, `savedState`). After iOS ends the app, it starts on the board list, so there is no open board to restore. `SavedStateHandle` (design §5) can't change that.
- Failure scenario: A tester checks the scenario on an iPhone and reports a bug, or an implementer adds extra storage for iOS, which AGENTS.md rules out without asking.
- Proposed fix: In specs/board-filter/spec.md, change "and after the system ended and restored the app" to "and, on Android, after the system ended and restored the app", and rename the scenario to "App restored by the system (Android)". Add to the requirement: "On iOS the app starts on the board list after the system ended it, so no filter is restored." This narrows the wording of D9 on iOS, so confirm it with the user.
- Upstream: no

### D2: The `PageHeader` change affects two other screens, and no artifact covers them
**Status:** applied

- Severity: minor - it is a visible regression on two screens, but easy to spot and fix.
- Location: design.md > Decisions > 7. Header and label list
- Current text: "`PageHeader`: the free space goes to the actions slot, and the title gives way last."
- Problem: `PageHeader` is also used by `BoardListScreen` ("Import", "New board") and `LabelsScreen` ("New label"). Today a `Box(Modifier.weight(1f))` spacer pushes the actions to the right edge, and the actions `Row` uses `Arrangement.spacedBy`, which aligns to the start. If the weight simply moves to the actions slot, those buttons sit right next to the title. The design doesn't state the alignment or name these callers. C46, A68 and A69 only check the board header, and task 6.4 only compares the board's frames.
- Failure scenario: The implementer removes the spacer and gives the actions `Row` `weight(1f)`. All planned tests pass. On tablets, "Import", "New board" and "New label" move from the right edge to next to the title.
- Proposed fix: In design.md §7, replace the quoted sentence with: "`PageHeader`: the free space goes to the actions slot, whose content stays aligned to the end, and the title gives way last. The board list and the Labels page use the same header, and their buttons must stay at the right edge."
  In tasks.md 6.4, add at the end: "Check that the board list and Labels headers look as before on tablet and desktop (actions at the right edge)."
- Upstream: no

### D3: The design doesn't say that the queue applies answers to its own confirmed order
**Status:** applied

- Severity: minor - test C12 would catch it, but the design reads as if only the ViewModel does this.
- Location: design.md > Decisions > 3. `CardMoveQueue` (Sending, Events)
- Current text: "when a move's turn comes, the queue takes its placement and the confirmed order and computes the position."
- Problem: The only described way to update the confirmed order is `confirm(content)`, which §4 gives to the `BoardViewModel`. The queue has to outlive that ViewModel (D22), and "Without a collector, events are dropped". So after the board is left, nothing in the design updates the order between two moves. C12 expects the queue to do it ("Must fail when: only the ViewModel feeds back confirmed orders") and names design 3 as its source, but design 3 doesn't state it.
- Failure scenario: The user drops two cards into "Done" and leaves the board. An implementer who follows the text sends the second move with a position from the order before the first answer. The card lands one place off, or the move is rejected as out of range and a wrong "The board changed on another device" toast shows.
- Proposed fix: In design.md §3, add to the **Sending** bullet: "After a successful move, the queue applies the answer to its own confirmed board with `withMovedCards` before it emits `Confirmed`. Positions therefore stay right when no ViewModel is attached. `confirm` replaces that board whenever a ViewModel has a newer one."
- Upstream: no

### D4: A second open copy of the same board doesn't learn about new moves
**Status:** applied

- Severity: minor - it only happens when the same board is in the back stack twice, and it corrects itself once the move is answered.
- Location: design.md > Decisions > 4. `BoardViewModel`
- Current text: "`BoardLoadState.Loaded.content` is always `confirmed.withMoves(waiting)`."
- Problem: The design accepts that "A board can be open more than once". This is real: `navigateToBoard` always pushes a new `BoardRoute`, and the tablet sidebar calls it. But `CardMoveEvent` only has `Confirmed`, `Undone` and `BoardGone`, and `waiting()` is a plain function. The other copy's ViewModel therefore has no trigger to recompute when a move is enqueued, so "always" doesn't hold. The `card-moves` requirement "Moves show at once" says "The shown board SHALL always include all waiting moves".
- Failure scenario: On a tablet, the user opens board A, then board B, then A again from the sidebar. They drag a card on a slow connection and press back twice. The first copy of A shows the card in its old place until the server answers.
- Proposed fix: In design.md §4, after the quoted sentence, add: "The ViewModel also recomputes it on `OnScreenChange(true)`, because a move may have been enqueued from another open copy of the same board."
- Upstream: no

## Security analysis

### Trust boundaries

#### Boundary: Sign-out, user A to user B on the same device
- Attacker position: the next person to log in on a shared device.
- Attack path: A has running or waiting moves, or a move toast on screen, and the session ends. B looks at the login screen or logs in.
- What they gain: A's card IDs and column names, and in one path A's board list.
- What stops it: partly "Waiting moves at sign-out" and design §3 "Sign-out" (`clear()`, session number, new locks). These cover waiting moves, the running move and the delete. They don't cover a toast already showing (S1), the queue's own list reload (S2), or a session that ends while no `AppViewModel` exists (S3).

#### Boundary: Access tokens on queued moves
- Attacker position: a late request from A's session while B is signed in.
- Attack path: A's running move gets a 401 after B logged in and is retried with B's token, or A's waiting move is sent in B's session.
- What they gain: a request of A's with B's token. The backend answers 404, because B doesn't own the board.
- What stops it: waiting moves are dropped at sign-out (C22 covers it). `mob-auth-connect` design §4 and §5 tie each request to a session ID and answer `SessionEnded` for an old one. S3 is the exception for the dropping part.

#### Boundary: Backend responses to a move or reload
- Attacker position: another device of the same user, or a broken response.
- Attack path: the answer holds unknown columns, extra cards or an unknown error code.
- What they gain: at most a wrong display until the next reload.
- What stops it: `withMovedCards` removes answered cards from every other column, the ViewModel reloads on an unknown column, and unknown codes become `Failed`. Ownership and position range are enforced by the backend. Telling `NOT_FOUND` cases apart is out of scope and recorded as work for `mob-cards-connect`.

#### Boundary: Imported boards and card text into the search
- Attacker position: someone who gets the user to import a prepared board file.
- Attack path: a file near the 5 MB import limit, with hundreds of cards that each have a 10,000-character description. The user opens the board and types one letter into the search.
- What they gain: the app freezes on the first letter. No data access.
- What stops it: nothing. Design §5 assumes "Boards are small" (S5). Injection isn't possible: matching uses `contains`, not a pattern, and the text is shown as plain text.

#### Boundary: Saved state on the device
- Attacker position: the next user after the system ended the app.
- Attack path: A filters a board and the system ends the app. The session is rejected at the next start, and B logs in hoping to see A's search text.
- What they gain: nothing.
- What stops it: the filter lives in the back stack entry's `SavedStateHandle` (D9). `SessionGate` replaces a restored back stack that doesn't fit a signed-out session, and the handle goes with it.

#### Boundary: Debug data and release builds
- Attacker position: a user of a release build that still holds the temporary data.
- Attack path: the in-memory repositories are bound in release, or stay in the repo.
- What they gain: wrong data, no access.
- What stops it: D16, design §10 ("Debug builds only"), C11 (release modules bind the placeholder) and task 8.3 (removal).

### Test versus production

#### Invariant: Waiting moves at sign-out
- What a test would do: A40 and A41 hold a move back, log out through the UI and then fail the move. C22 calls `clear()` directly with a held move, a held delete and a noted message.
- What differs in production: error toasts have no timeout. The queue may be waiting for its own list reload. The session may end because of the move itself, or with no activity alive.
- How it fails: see S1 to S4. In each case all planned tests stay green.
- What would close the gap: the fixes in S1 to S4.

#### Invariant: The next user's moves are independent
- What a test would do: A41 logs Bob in with the same fixture while Ann's move is held back.
- What differs in production: real tokens and a real retry after a 401.
- How it fails: no realistic failure found. The queue uses new locks after `clear()`, and `mob-auth-connect` refuses to retry a request from an old session.
- What would close the gap: nothing needed.

#### Invariant: Moves of a deleted board
- What a test would do: A37 to A39 and C21 hold the move and the delete back in each order.
- What differs in production: the server can apply the delete before the running move.
- How it fails: no realistic failure found. The move then reports a missing board. C21 covers that result both during and after the delete.
- What would close the gap: nothing needed.

#### Invariant: A move isn't sent again on its own
- What a test would do: count calls on the fake repository after a failure.
- What differs in production: Ktor repeats a request after a 401.
- How it fails: it doesn't. `api-conventions` "Retries after a lost response" allows a repeat after 401 `UNAUTHENTICATED`, because that request was not applied.
- What would close the gap: nothing needed.

## Assumptions safe to leave implicit

| Assumption | Where it is implied | Why it is safe |
|---|---|---|
| Every move gets an answer, so the line never blocks forever | design §3 > Order | `HttpClientFactory` sets connect, request and socket timeouts for every request. A timeout is a network failure. |
| The app keeps running while moves wait, also when it goes to the background | design §3 > Scope | If iOS suspends the app and the request fails, the normal path applies: toast, then reload. The toast channel keeps the last message until the UI is back. The loss when the app is ended is listed under Risks. |
| The labels don't change while the board is open | board-filter > Label list | `add-labels-ui` decided against a shared label store: the board shows label changes after a refresh or when it is opened again. |
| The board list reload succeeds, so a missing board disappears | card-moves > Board gone after leaving | If the reload fails, opening the stale entry leads to the existing "Missing board" flow. The board view already relies on the same reload. |
| Repeating a move after a `401` doesn't count as sending it again | card-moves > Failed move is undone | `api-conventions` "Retries after a lost response" allows it, because the request was not applied. |
| Stored titles and descriptions are normalized | design §5 | The backend returns NFC text (`text-length`), and the design folds the card's text in the same way anyway. |
| The slot at release still fits the board in the ViewModel | design §4 > `MoveCard` | Both run on the main thread, and the placement is stored by neighbors. At most one frame lies between them. |
| The board key doesn't change, so a saved display ID stays right | design §2 > `CardMove.displayId` | `domain-card` says a display ID never changes while the card exists. |
| Duplicate column names in toasts and announcements | card-moves > Failed move is undone | The text is ambiguous, but the card is visibly in the right place. Only the action labels cause a wrong move (A1). |

## New abstractions

| Abstraction | Verdict |
|---|---|
| `Card.description` (default `""`) | Fine as is. The reason for the default is documented, and the follow-up names who sets it. |
| `CardMoveRepository`, `MovedCards`, `CardMoveError` | Fine as is. Same pattern as `CardCreateRepository`, which has no move today. The reason for a separate interface is given. |
| `NotConnectedCardMoveRepository` | Fine as is. Existing placeholder pattern. |
| `CardPlacement`, `CardMove` and the placement functions | Fine as is. The reason for storing neighbors instead of an index is documented. Nothing equivalent exists. |
| `CardMoveQueue` | Fine as is, apart from D3. The need to outlive the ViewModel, the place in presentation (toasts, `BoardListReloader`) and the alternatives are documented. `BoardListReloader` is an existing app-wide single in the same module. |
| `inOrder` | Fine as is. It replaces `BoardViewModel.writeLock`. |
| `BoardAttachment`, `ReloadOutcome`, `CardMoveEvent` | Fine as is. The interface has one implementation, but it only serves as a handle that hides the queue's state, and its purpose is in the KDoc. |
| `BoardFilter`, `Loaded.visibleCardIds` | Fine as is. The reason for filtering outside the composables is documented. |
| `CardMatcher` | Fine as is. The cache reason is documented. It reuses `normalizeText` and `caseFold`. |
| `BoardDragState`, `ColumnBounds`, `CardBounds`, `DropTarget`, `dropTargetAt`, `autoScrollSpeed` | Fine as is, apart from the signature in D1. D13 covers why this is own code. |
| `AutoScrollHint`, `ScrollHintDirection` | Fine as is. A Figma component with no existing equivalent. |
| `LabelFilterContent` | Fine as is. The difference to `LabelPickerContent` is explained, and it reuses the picker's rows, search field and `filterLabelOptions`. |
| `fixture/` data | Fine as is. Temporary, decided in D16, with a removal task. |

## Coverage
- Artifacts reviewed: proposal.md, design.md, tasks.md, specs/board-filter/spec.md, specs/board-view/spec.md, specs/card-moves/spec.md, tests.md, decisions.md. The reviewers for security, hidden assumptions and design contract read only parts of tests.md.
- Missing artifacts: none
- Reviewers that did not complete: none
- Findings dropped because their evidence did not exist: 0
- Findings dropped because they challenged decisions.md: 0. A1, A2 and A11 touch a decision and are marked.
- Checked while merging: every quoted text exists in the artifacts. The limit of 32 accessibility actions, the choice of an action by its label, the iOS check for changed announcement text, how `SharedFlow.emit` hands over values and detekt's limit of 5 parameters were confirmed in the library sources. Nothing was run.

### Testability
I checked all 41 requirements (card-moves 22, board-filter 16, board-view 3) and all 111 scenarios (56, 47, 8) by name, and compared them with the A and C tests in tests.md. I flagged 14 requirements, 5 of them through one existing scenario. I also read proposal.md, design.md, tasks.md, decisions.md, `openspec/config.yaml`, the main `board-view` spec (first 150 lines), `.claude/tdd/project.md`, the relevant shared requirements and the code the findings cite. I ran no tests or builds.

**Not fully checkable:**
- The stylus long press has no planned test, and I didn't confirm whether the Compose test API can send stylus input. Adding "stylus" to manual task 8.2 would cover it.
- Whether TalkBack and VoiceOver really read an announcement can only be checked by hand. T5 and T6 test the semantics only.
- The iOS part of T2 comes from how the Compose host behaves there. I didn't run it.

### Security
Examined 6 trust boundaries and 4 security-relevant invariants.

**Read:**
- proposal.md, design.md, tasks.md, decisions.md and the three spec deltas in full.
- tests.md: the coverage and heading overview, and in full the delete and sign-out tests (A37-A41), filter restore (A83, A84), the queue tests (C12-C22, C56-C58), C27-C30 and C49. Other tests only by title and keyword search.
- `session-lifecycle` and the `mob-auth-connect` design. From the shared store: `domain-ordering` and `domain-card` in full, and the relevant parts of `api-conventions`, `api-errors`, `api-auth-tokens` and `board-export-format`.
- Code: `AppViewModel`, `SessionGate`, `App`, the toast controller, host and component, `BoardListReloader`, `InMemoryBoardRepository`, `DeleteBoardViewModel`, the text rules and most of `BoardViewModel`.

**Not checked:**
- The real move endpoint, because it isn't in the API spec yet.
- The real session manager, because `mob-auth-connect` isn't implemented.
- The actual freeze time in S5, because nothing was run.

No secrets and no text aimed at reviewers were found in what I read.

### Hidden assumptions
I read all 6 standard artifacts, tests.md, decisions.md, `openspec/config.yaml`, AGENTS/CLAUDE.md, and the main specs `board-view` and `session-lifecycle`. From the shared store I read 4 specs in full or nearly so (`api-conventions`, `domain-ordering`, `domain-card`, `text-length`) and the relevant parts of `domain-column` and `board-export-format`. In tests.md, I read most of A01-A78 and C12-C30, C31, C32, C37, C39, C43-C45 and C53-C58, some with long lines cut off. I only saw the remaining tests in the coverage table. For evidence I read the board ViewModel and screen, the board list store and reloader, the toast controller, the app entry points and the manifests.

All 11 areas of the brief were checked. Findings: platform (A2, A4, A11), locale and text (A1, A5), data (A7, A10), concurrency (A6, A9), network (A8), dependencies (A1, A2, A3, A9). Process lifetime gave A11 and one table row. Not applicable: time (no clocks or time zones; order comes from positions), permissions (none needed) and disk space or quotas (nothing is stored). Rollout only matters through the connect changes (A10).

Not checked: Figma, `api-errors` and `domain-label`. I ran nothing, so the size of the delay in A7 and the behavior in A4 and A5 come from reading the code, not from a device.

### Design contract
- **Artifacts:** I read proposal, design, tasks, decisions and all 3 spec deltas in full. Of tests.md I read the helpers, the coverage table, the queue and ViewModel tests and selected others, about half of the file.
- **Project context:** I read `openspec/config.yaml`, AGENTS.md/CLAUDE.md, `.claude/tdd/project.md`, the detekt config and 4 Konsist test files. I read the main specs `board-view` and `session-lifecycle`, most of `design-system`, and only the requirement names of `board-list`, `card-detail` and `label-picker`.
- **Shared specs:** The `domain-card`, `domain-ordering`, `api-conventions` and `api-errors` requirements named in the proposal exist.
- **Code references:** The classes, components and functions I looked up exist and mostly behave as described. These include `SessionScopedStore`, `AppViewModel`, `ToastController`, `BoardListReloader`, `BoardCardState`, `DropIndicator`, `FilterButton`, `LabelChip`, `filterLabelOptions`, `caseFold` and `normalizeText`. The change adds no new library.
- **Deltas:** The 3 modified `board-view` requirements match the names in the main spec, and I found no conflict with other requirements I read.
- **Other active changes:** 1, `mob-auth-connect` (proposal, design and tasks read, not its specs or tests). Both changes touch `appModules`, `AppModulesTest` and AGENTS.md. The design already says to apply them one after the other. It doesn't list AGENTS.md, but the two edits are in different sections.
- **Not checked:** Figma values (240 dp, 137 dp, 56 dp), the backend's planned move endpoint, and gesture behavior at runtime.

## Applied changes
- Files changed: proposal.md, design.md, tasks.md, specs/card-moves/spec.md, specs/board-filter/spec.md, specs/board-view/spec.md, and tests.md (with the user's confirmation, by the test designer; the three answers below were added afterwards).
- Decided by the user while updating tests.md: "Move to" actions are listed in board order; after a failed delete, "This board no longer exists." replaces the delete's failure toast; a toast may fade out while the login screen appears.
- Stale non-standard artifacts the user chose not to update: none
- Contradictions with decisions.md (not edited):
  - D15 says "Move to “{column}”" for every other column. The spec now offers at most 29 and adds the column's position to duplicate names (A1, A2).
  - D9 says the filter survives the system ending the app. The spec now limits that to Android (A11).
- Accepted risks: no rejected blockers. Rejected major: A3 / T5. Accepted under Risks in design.md: the first typed letter can freeze the UI on a board near the import limit (A7 / S5).
