# Design

## Context

See proposal.md for the motivation. What shapes the approach:

- `BoardViewModel` holds the loaded board and runs every write and load through its own `writeLock`. It dies when the board is left, but waiting moves have to survive that (D22).
- `SessionScopedStore`s are cleared on the main thread before the login screen shows (`AppViewModel`).
- The strip is a `LazyRow`, so a column leaves the composition when it scrolls away. Cards inside a column sit in a plain scrolling `Column`.
- The card endpoints don't exist yet. `NotConnected…` objects stand in for the repositories.

## Goals / Non-Goals

**Goals:** one place that owns waiting moves; placement and matching rules as pure functions; no flicker between a waiting and a confirmed move.

**Non-Goals:** HTTP calls, keeping waiting moves after process death, a reusable drag library.

## Decisions

### 1. Domain model and repository

`:core:domain`, `core.domain.board`:

```kotlin
data class Card(val id: Uuid, val number: Long, val title: String, val labelIds: List<Uuid>, val description: String = "")
```

The default keeps existing callers and tests compiling. `mob-boards-connect` sets it for loaded boards, `mob-cards-connect` for move and create answers.

`:feature:boards:domain`, `feature.boards.domain.detail`:

```kotlin
interface CardMoveRepository {
    /** Moves the card to the final [position] and returns the cards of the affected columns, in order. */
    suspend fun moveCard(boardId: Uuid, cardId: Uuid, columnId: Uuid, position: Int): Result<MovedCards, CardMoveError>
}

/** All cards of the source and the target column, by column ID. */
data class MovedCards(val cardsByColumn: Map<Uuid, List<Card>>)

sealed interface CardMoveError : Error {
    data object BoardNotFound : CardMoveError
    /** Out of range, or the card or column no longer exists. */
    data object Stale : CardMoveError
    /** Network failure, 5xx or unknown code. */
    data object Failed : CardMoveError
}
```

A separate interface, not a method on `CardCreateRepository`, so existing fakes stay valid. `NotConnectedCardMoveRepository` in `data.detail` answers `Failed` and is bound in `boardsDataModule`.

The API uses one `NOT_FOUND` code for board, column and card. Telling `BoardNotFound` from `Stale` is the job of the real repository in `mob-cards-connect`.

### 2. Placement as pure functions

A drop is stored by its neighbors, not by a number, because an earlier move can still fail. `feature.boards.domain.detail`:

```kotlin
/** Where a card goes: after [afterCardId], else before [beforeCardId], else at [index]. */
data class CardPlacement(val columnId: Uuid, val afterCardId: Uuid?, val beforeCardId: Uuid?, val index: Int)

/** [fromColumnName] is the name at the drop. It is only used if the queue doesn't know the column. */
data class CardMove(
    val id: Uuid, val boardId: Uuid, val cardId: Uuid, val displayId: String,
    val fromColumnId: Uuid, val fromColumnName: String, val placement: CardPlacement,
)

/**
 * The placement for dropping [cardId] into [columnId] at [visibleSlot], or null if nothing changes.
 * [visibleSlot] counts the column's visible cards without the dragged one: 0 is above the first.
 * [visibleCardIds] is null when no filter is active.
 */
fun BoardContent.placementFor(cardId: Uuid, columnId: Uuid, visibleSlot: Int, visibleCardIds: Set<Uuid>? = null): CardPlacement?

/** The placement at the real end of the column, or null if the card is already there or unknown. */
fun BoardContent.placementAtEnd(cardId: Uuid, columnId: Uuid): CardPlacement?

/** The final position among [otherCardIds], the target column's cards without the moved one. */
fun CardPlacement.positionIn(otherCardIds: List<Uuid>): Int

/** The board with [moves] applied in order. A move whose card or column is missing is skipped. */
fun BoardContent.withMoves(moves: List<CardMove>): BoardContent

/** The board with the server's answer. The answered cards are removed from every other column. */
fun BoardContent.withMovedCards(moved: MovedCards): BoardContent
```

Rules:

- `placementFor` returns null for an unknown card or column. It also returns null if the column is the card's own and `visibleSlot` is the slot the card already has among the visible cards.
- With a visible card above the slot: `afterCardId` is that card and `beforeCardId` is the card that follows it in the full column, without the dragged card. Without one: `afterCardId` is null and `beforeCardId` is the first visible card. Without any visible card: `afterCardId` is the column's last card. `index` is the resulting position. `visibleSlot` is coerced into the valid range.
- `positionIn`: after `afterCardId` if it is in the list, else at `beforeCardId` if it is in the list, else `index` coerced to the list's size.

Alternative: send the position computed at the drop. Rejected, because a failed earlier move would put later ones in the wrong place.

### 3. `CardMoveQueue`: app-wide, on the main thread

`feature.boards.presentation.detail`, a Koin `single` in `boardsPresentationModule`, also bound as `SessionScopedStore`:

```kotlin
class CardMoveQueue(
    private val repository: CardMoveRepository,
    private val toastController: ToastController,
    private val boardListReloader: BoardListReloader,
    private val scope: CoroutineScope,
) : SessionScopedStore {
    val events: SharedFlow<CardMoveEvent>

    /** Moves of [boardId] that aren't confirmed yet, in drop order. */
    fun waiting(boardId: Uuid): List<CardMove>

    /** Tells the queue the confirmed board: the card order for positions, the column names for messages. */
    fun confirm(content: BoardContent)

    fun enqueue(move: CardMove)

    /** Runs [block] in order with the board's moves. */
    suspend fun <T> inOrder(boardId: Uuid, block: suspend () -> T): T

    /** Registers an open board until [BoardAttachment.close]. A board can be open more than once. */
    fun attach(boardId: Uuid): BoardAttachment

    /** Runs the user's [delete]. Holds messages of the board's moves back until the result is known. */
    suspend fun <E : Error> deleteBoard(boardId: Uuid, delete: suspend () -> EmptyResult<E>): EmptyResult<E>

    /** Waits for a running [deleteBoard]. True if the user deleted the board, also if that finished earlier. */
    suspend fun awaitDelete(boardId: Uuid): Boolean

    override fun clear()
}

interface BoardAttachment {
    /** False while another screen covers the board. Starts as false. */
    var isOnScreen: Boolean

    /** Reports the reload after failed moves, so the queue can show the messages that waited for it. */
    fun reloadFinished(outcome: ReloadOutcome)

    fun close()
}

enum class ReloadOutcome { Loaded, Failed, BoardMissing }

sealed interface CardMoveEvent {
    val boardId: Uuid
    data class Confirmed(override val boardId: Uuid, val move: CardMove, val moved: MovedCards?) : CardMoveEvent
    data class Undone(override val boardId: Uuid, val move: CardMove) : CardMoveEvent
    data class BoardGone(override val boardId: Uuid) : CardMoveEvent
}
```

- **Scope**: `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`. All state is touched on the main thread only, so it needs no locks of its own. Tests pass their own scope.
- **Order**: one fair `Mutex` per board. `enqueue` launches undispatched, so the moves line up in call order. `BoardViewModel` replaces its `writeLock` with `inOrder`, so loads, column writes, card creates and moves of a board share one line.
- **Sending**: when a move's turn comes, the queue takes its placement and the confirmed order and computes the position. If the card already has that column and position, nothing is sent and `Confirmed(moved = null)` follows. If the column is missing from the confirmed order, the move is sent with `placement.index` and the server decides. After a successful move, the queue applies the answer to its own confirmed board with `withMovedCards` before it emits `Confirmed`. Positions therefore stay right when no ViewModel is attached. `confirm` replaces that board whenever a ViewModel has a newer one.
- **Events**: `events` has no buffer, and the queue emits before it releases the board's lock. `emit` only waits until the collector has taken the event. The ViewModel therefore collects on `Dispatchers.Main.immediate` and applies every event without suspending; it starts reloads in a separate coroutine. Then the answer is applied before the next write starts. Without a collector, events are dropped, because the next open loads the board anyway.
- **Failure**: if a later move of the same card is waiting, that move takes over `fromColumnId` and `fromColumnName` and no toast shows (D20). Otherwise `Failed` shows `cardMoveFailed(displayId, columnName)` at once, with the confirmed name of `fromColumnId` or else `fromColumnName` (D26). `Stale` only notes its message until the reload is done. The queue shows these toasts, not the ViewModel, so they work on every screen.
- **Reload**: it runs once no move of the board is waiting. If the board is attached, the ViewModel reloads and calls `reloadFinished`. Otherwise, also when the last attachment closes before that call, the queue calls `boardListReloader.reload()`. `Loaded` shows the noted `cardMoveStale` messages. `Failed` shows `refreshFailed()` once if there are any, else nothing. `BoardMissing` drops them if the board is on screen, because the ViewModel reports the missing board. If it is covered, the board list reloads, and one `cardMoveStale` shows if any were noted, for the last rejected move (the one that stays visible by D28 b). Without a noted one, no second message shows. The result of the list reload counts as `Loaded` or `Failed` (D29).
- **Board gone**: the board's waiting moves are dropped and `BoardGone` is emitted. If the board isn't on screen, the queue calls `boardListReloader.reload()` and then shows `cardMoveStale` once for the failed move, or `refreshFailed()` if the list reload failed. Messages noted earlier for this board are dropped. `boardsReloadFailedToast()` isn't used here, so there is never a second toast.
- **Delete**: while `deleteBoard` runs, a move whose turn comes waits for the delete's answer (D28). The delete doesn't wait for the line. Results that arrive meanwhile are held back. Success drops them together with the waiting moves. A failure releases them before `deleteBoard` returns, so a move's toast comes before the delete's. A load that reports the missing board while `deleteBoard` runs is held back too: the ViewModel calls `awaitDelete`, drops the report after a success and shows it after a failure. `awaitDelete` resumes only after the caller of `deleteBoard` could handle its result, so "This board no longer exists." replaces the delete's failure toast. If the caller of `deleteBoard` is cancelled, the queue treats it as a failed delete and releases the held results.
- **Sign-out**: `clear()` forgets all boards, orders, locks and held results, and raises a session number. A running move, delete or board list reload may finish, but its result is ignored: after every suspension the queue compares the session number before it sends, emits, notes or shows anything. The next user's moves use new locks.
- **Toasts at sign-out**: `AppToastController` (`:composeApp`) is also bound as `SessionScopedStore`. Its `clear()` empties the channel and raises a counter, a `StateFlow` that `AppToastHost` observes. On a change, the host dismisses the current toast and drops a message whose text is still being resolved. A `StateFlow` also reaches a host that wasn't collecting in the background.
- **Sign-out without an activity**: the queue can outlive `AppViewModel`, because Android 8 to 11 finish the activity on back while the process goes on. `AppViewModel` therefore also clears every `SessionScopedStore` when the first state it sees is `SignedOut`. On a normal start the stores are empty and this does nothing.

Alternatives: a queue in the ViewModel (dies with the board); WorkManager or a background task (AGENTS.md: no background work).

### 4. `BoardViewModel`

```kotlin
class BoardViewModel(
    boardRepository: BoardDetailRepository,
    cardRepository: CardCreateRepository,
    labelSource: LabelSource,
    toastController: ToastController,
    savedStateHandle: SavedStateHandle,
    moves: CardMoveQueue,
)
```

- It keeps the confirmed board in a private field. `BoardLoadState.Loaded.content` is always `confirmed.withMoves(waiting)`. The ViewModel also recomputes it on `OnScreenChange(true)`, because a move may have been enqueued from another open copy of the same board. One state update removes a move and applies its answer, so nothing flickers.
- Every change of the confirmed board goes through one function that also calls `moves.confirm(...)`, prunes selected labels that no longer exist and recomputes the matches.
- It attaches to the queue when created and closes the attachment in `onCleared`.
- `Undone` marks the board for a reload. The reload runs once `waiting(boardId)` is empty, and its result goes to `reloadFinished`.
- `BoardGone`, or a missing board in the reload after a failed move: on screen, the existing `reportBoardMissing()`. Off screen, it is remembered, and reported when the board comes back on screen (D25).
- If an answered column isn't on the board, the ViewModel reloads.

New actions:

```kotlin
data class MoveCard(val cardId: Uuid, val columnId: Uuid, val visibleSlot: Int) : BoardAction   // a drop
data class MoveCardUp(val cardId: Uuid) : BoardAction
data class MoveCardDown(val cardId: Uuid) : BoardAction
data class MoveCardToColumn(val cardId: Uuid, val columnId: Uuid) : BoardAction
data class OnScreenChange(val onScreen: Boolean) : BoardAction
data class LayoutChange(val isPhone: Boolean) : BoardAction
data object SearchClick : BoardAction              // phone icon: opens, or closes and clears
data class SearchTextChange(val text: String) : BoardAction
data object SearchTextClear : BoardAction
data object LabelFilterClick : BoardAction
data object LabelFilterDismiss : BoardAction
data class LabelFilterToggle(val labelId: Uuid) : BoardAction
data object LabelFilterClear : BoardAction
data class LabelQueryChange(val text: String) : BoardAction
data object ClearFilters : BoardAction
```

New event: `BoardEvent.CardMoved(columnName: String, position: Int, count: Int)`, 1-based, counting visible cards, sent after the three accessibility actions only. `BoardRoot` sends `OnScreenChange` from a `LifecycleStartEffect`. A dialog destination on top keeps the board started, so it still counts as on screen.

Compose on Android throws at 32 or more custom actions on one node, so a tile never gets more than 31: up, down and 29 columns. It also finds an action by its label, so columns with the same name get `board_view_card_move_to_numbered`.

### 5. Filter state and matching

```kotlin
data class BoardFilter(
    val query: String = "",
    val labelIds: Set<Uuid> = emptySet(),
    val isSearchOpen: Boolean = false,
    val isLabelListOpen: Boolean = false,
    val labelQuery: String = "",
) { val isActive: Boolean }

data class BoardState(/* existing */ val filter: BoardFilter = BoardFilter()) {
    val matchCount: Int   // all cards when no filter is active
    fun visibleCards(column: Column): List<Card>
}

data class Loaded(val content: BoardContent, val labelsById: Map<Uuid, Label>, val visibleCardIds: Set<Uuid>? = null)

/** Matches cards against one filter. Keeps each card's folded text, so typing doesn't fold long descriptions again. */
class CardMatcher {
    fun matchingIds(content: BoardContent, filter: BoardFilter): Set<Uuid>?   // null: no active filter
}
```

- The text goes through `normalizeText` and `caseFold` from `:core:domain`. Title, description and display ID are folded the same way and compared with `contains`. The three fields are checked one by one, so a match can't span two of them.
- `isActive` is true if the normalized query isn't empty or a label is selected.
- The query, the label IDs and `isSearchOpen` go into `SavedStateHandle`. The handle dies with the back stack entry, which gives the lifetime of D9. On iOS the saved state only lives as long as the view controller, so nothing is restored after the system ended the app. Saved label IDs are pruned after the first load.
- On phones the field shows if `isSearchOpen` or the query isn't blank. `SearchClick` acts on that visible state. The screen sends `LayoutChange` when it first shows and when the layout changes: on phones, `isSearchOpen` becomes true if a text is set. On wide windows it becomes false, so a text cleared there leaves no open field (D27). `LabelFilterClick` resets `labelQuery`. A phone back handler closes it and is registered below the inline field's handler.
- Matching runs in the ViewModel on the main thread. The folded text is cached by card, so only the first search on a board folds everything (see Risks).

Alternative: filter in the composables. Rejected, because counts, dropping and tests need the same result.

### 6. Dragging in the UI

`BoardDragState` (compose state holder, remembered in `ColumnStrip`) holds the dragged card, the pointer position, the grab offset and the current target. It isn't saved. On Android a rotation recreates the activity and ends the drag. On iOS the composition survives a rotation or a window resize, so the drag also ends when the window size changes (`LocalWindowInfo`).

- **Gesture**: one `pointerInput` on the strip. It waits for a long press (touch, stylus) or for movement past the touch slop (mouse), finds the card under the pointer from the reported bounds, and then consumes all events in the `Initial` pass. That keeps taps, scrolling and pull to refresh out of the drag. It sits on the strip, not on the card, so it survives the old column leaving the composition.
- **Bounds**: columns and card tiles report theirs with `onGloballyPositioned` relative to the strip.
- **Target**, pure and testable:

```kotlin
data class ColumnBounds(val columnId: Uuid, val left: Float, val right: Float, val cards: List<CardBounds>)  // visible cards, top to bottom
data class CardBounds(val cardId: Uuid, val top: Float, val bottom: Float)
/** The board's visible area, origin 0, 0, with the columns laid out in it. */
data class BoardBounds(val width: Float, val height: Float, val columns: List<ColumnBounds>)
data class DropTarget(val columnId: Uuid, val visibleSlot: Int)

/**
 * Null outside the board's visible area and outside every column's left..right range. The column's own
 * height doesn't matter. The dragged card is ignored when slots are counted.
 */
fun dropTargetAt(x: Float, y: Float, board: BoardBounds, draggedCardId: Uuid): DropTarget?

/**
 * Pixels per second: 0 outside the edge zones, rising to [maxSpeed] at the edge, negative towards the start.
 * Beyond the edge it stays at [maxSpeed].
 */
fun autoScrollSpeed(position: Float, viewportSize: Float, edgeSize: Float, maxSpeed: Float): Float
```

  A slot lies above a card if the pointer is above that card's vertical center.
- **Auto-scroll**: a frame loop while dragging scrolls the strip and the column whose left..right range holds the pointer's x, also when the pointer is above or below the board. Edge zone 56 dp (the width of Figma's hint), maximum speed 900 dp per second. The target is recomputed every frame. Pointer positions, bounds and the hint use physical left and right. In a right-to-left layout the strip starts on the right, so the horizontal speed is negated before it is passed to the strip, and the hint checks `canScrollForward` for the left edge and `canScrollBackward` for the right one.
- **Drawing**: the lifted card is drawn in an overlay above the strip with `BoardCardState.Dragging`, moved in `graphicsLayer`. The old place uses `BoardCardState.Placeholder`. The line is `DropIndicator`, drawn between tiles without moving them. `AutoScrollHint(direction: ScrollHintDirection)` is new in `:core:designsystem` (`components/board`), with `enum class ScrollHintDirection { Left, Right }`.
- **Vibration**: `LocalHapticFeedback` with `HapticFeedbackType.LongPress`.
- **End of drag**: a release over a target sends `MoveCard`. A release without a target only resets the state. A cancelled gesture, a stopped lifecycle or a missing card only resets the state.

### 7. Header and label list

- `PageHeader`: the free space goes to the actions slot, whose content stays aligned to the end, and the title gives way last. The board list and the Labels page use the same header, and their buttons must stay at the right edge. The search field has `widthIn(min = 137.dp, max = 240.dp)`. 240 is the width in Figma's desktop frame and is checked again with `get_design_context` while building.
- New in `:core:designsystem`, `components/labelpicker`: `LabelFilterContent(options, selectedIds, onToggle, query, onQueryChange, matchCount, onClear, onClose)`. It has a phone and a wide layout like `LabelPickerContent` and reuses its rows, search field, `filterLabelOptions` and "No labels match" text. It is separate from the picker because title, footer and buttons differ. The host shows it in `BottomSheet` or `Popover`.
- `BoardFilterParts.kt` in the board's `detail` package holds the phone tools row and the filter bar.

### 8. Strings and test tags

New strings in `:feature:boards:presentation`:

| Key | Text |
|---|---|
| `board_view_move_card_failed` | Couldn’t move %1$s. It’s back in %2$s. |
| `board_view_move_card_stale` | Couldn't move %1$s. The board changed on another device, so it was reloaded. |
| `board_view_card_move_up` / `_move_down` | Move up / Move down |
| `board_view_card_move_to` | Move to “%1$s” |
| `board_view_card_move_to_numbered` | Move to “%1$s”, column %2$d |
| `board_view_card_moved` | Moved to “%1$s”, position %2$d of %3$d |
| `board_filter_search` | Search cards |
| `board_filter_search_clear` | Clear search |
| `board_filter_labels` | Labels |
| `board_filter_labels_action` | Filter by label |
| `board_filter_labels_action_count` (plurals) | Filter by label, %1$d selected |
| `board_filter_remove_label` | Remove “%1$s” from the filter |
| `board_filter_matches` | %1$d of %2$d cards match |
| `board_filter_none_search` / `_none` | No cards match your search / No cards match |
| `board_filter_query` | “%1$s” |
| `board_filter_clear` | Clear filters |
| `board_filter_column_count` | %1$d/%2$d |
| `board_filter_column_empty` | No matching cards |

New strings in `:core:designsystem`: `label_filter_title` "Filter by label", `label_filter_any` "Any selected label", `label_filter_hint` "Shows cards with any selected label", `label_filter_clear` "Clear", `label_filter_show` (plurals) "Show %1$d card" / "Show %1$d cards".

New `BoardTestTags`: `SEARCH` "board_search", `SEARCH_TOGGLE` "board_search_toggle", `LABEL_FILTER` "board_label_filter", `LABEL_LIST` "board_label_list", `FILTER_BAR` "board_filter_bar", `DROP_INDICATOR` "board_drop_indicator", `DRAGGED_CARD` "board_dragged_card", `SCROLL_HINT_LEFT` and `SCROLL_HINT_RIGHT` "board_scroll_hint_left"/"_right", `MOVE_ANNOUNCEMENT` "board_move_announcement", `MATCH_ANNOUNCEMENT` "board_match_announcement", `CARD_GAP` "board_card_gap" and `card(displayId)` "board_card_{displayId}". Label rows keep `LabelPickerTestTags.row(id)`.

Announcements are polite live regions. One is an invisible node with the tag `MATCH_ANNOUNCEMENT` that always exists on a loaded board. It is empty without a filter and otherwise holds the bar's match text. The other is an invisible node with the tag `MOVE_ANNOUNCEMENT` that holds the text of the last `CardMoved` event. The gap has the tag `CARD_GAP` and contains neither the card's title nor its `card(displayId)` tag.

`BoardViewMessages` gets `cardMoveFailed(displayId, columnName)` and `cardMoveStale(displayId)`.

### 9. `DeleteBoardViewModel`

It gets the queue as its last constructor parameter and wraps `repository.deleteBoard` in `moves.deleteBoard(...)`. `BoardRepository.deleteBoard` already reports a missing board as success.

### 10. Temporary board data

`fixture/` package in `:feature:boards:data`: in-memory `RemoteBoardDataSource`, `BoardDetailRepository`, `CardCreateRepository` and `CardMoveRepository` with the Figma board, plus a `LabelSource` with its labels. Debug builds only, bound in `appModules(isDebug)`. A card whose title starts with "Fail" fails its moves after a delay. It lands in its own commit and is removed in its own commit before archive.

## Risks / Trade-offs

- [Gesture conflicts between strip, column, tile and pull to refresh] → One gesture owner that consumes in the `Initial` pass. UI tests for tap, swipe and drag, and a manual check on both platforms.
- [`runComposeUiTest` can't show how a drag feels] → Placement, target and scroll speed are pure and tested. Feel and vibration are checked by hand with the fixture.
- [A lost response leaves the confirmed order outdated until the reload, so a waiting move can land one place off or be rejected] → Placement by neighbors limits this, and the reload corrects the board.
- [The app is ended while moves wait] → They are lost. The board shows the server's state on the next start. Accepted (no background work).
- [The board turns out to be gone while another screen covers it or the app is in the background] → The general message shows first, then "This board no longer exists." after returning. Decided (D25).
- [A rejected move's message waits for the reload] → On a slow network it comes seconds after the card jumped back. Needed so the text is true (D29).
- [A board opened again loads only after its waiting moves were answered] → On a hanging connection the skeleton can show for up to 30 seconds per waiting move. Accepted, because a load beside a running move has an unclear result.
- [A board near the import limit of 5 MB] → The first typed letter can freeze the UI for a moment, because the whole board is folded on the main thread. Accepted by the user.
- [`mob-auth-connect` works in the same checkout and also touches `appModules` and `AppModulesTest`] → Small conflicts in the module list. Apply the changes one after the other.

## Migration Plan

None. Nothing is stored. Rolling back means reverting the commits.
