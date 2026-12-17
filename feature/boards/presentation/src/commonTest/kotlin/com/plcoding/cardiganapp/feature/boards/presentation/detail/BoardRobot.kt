package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerTestTags
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.designsystem.theme.windowClassOf
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.displayId
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardMoveRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeLabelSource
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.cardMoveQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.math.abs

val PhoneSize = DpSize(390.dp, 844.dp)
val TabletSize = DpSize(834.dp, 1112.dp)
val DesktopSize = DpSize(1440.dp, 900.dp)

enum class Edge { Left, Top, Right, Bottom }

/** The surroundings of the board that a test can replace. Null keeps what the test runner provides. */
class BoardSurroundings(
    val density: Density? = null,
    val layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    val haptics: HapticFeedback? = null,
    val lifecycleOwner: LifecycleOwner? = null,
    /** Wraps the board, for example in a NavHost. */
    val host: @Composable (board: @Composable () -> Unit) -> Unit = { it() },
)

/** A lifecycle the test moves on its own. Change [state] on the UI thread. */
class TestLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    override val lifecycle: Lifecycle get() = registry
    var state: Lifecycle.State
        get() = registry.currentState
        set(value) {
            registry.currentState = value
        }
}

/**
 * Shows [BoardRoot] with the real ViewModel and move queue over fakes, and drives it like a user.
 * While a card is dragged the clock only moves when the robot moves it, because a drag draws every frame.
 * All positions are in root coordinates.
 */
@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions")
class BoardRobot(
    private val test: ComposeUiTest,
    content: BoardContent,
    labels: List<Label> = emptyList(),
) {
    val repository = FakeBoardDetailRepository(content)
    val moves = FakeCardMoveRepository(repository)
    val cards = FakeCardCreateRepository(repository)
    val labelSource = FakeLabelSource(labels)
    val toasts = FakeToastController()

    /** Display IDs of the cards that were opened. */
    val opened = mutableListOf<String>()
    var backs = 0
        private set

    private var size by mutableStateOf(DesktopSize)
    private var viewModel by mutableStateOf<BoardViewModel?>(null)
    private var handle = newHandle()
    private var ownDensity: Density? = null
    private var columnPitch: Float? = null

    val density: Density get() = ownDensity ?: test.density

    fun px(dp: Dp): Float = with(density) { dp.toPx() }

    private fun newHandle() =
        SavedStateHandle(
            mapOf(
                BoardViewModel.ARG_BOARD_ID to
                    repository.server.board.id
                        .toString(),
            ),
        )

    private fun newViewModel() =
        BoardViewModel(
            repository,
            cards,
            labelSource,
            toasts,
            handle,
            cardMoveQueue(moves, toasts, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)),
        )

    /** Shows the board in a window of [size]. Waits for the columns or the empty state, unless [awaitBoard] is false. */
    fun show(
        size: DpSize = DesktopSize,
        surroundings: BoardSurroundings = BoardSurroundings(),
        awaitBoard: Boolean = true,
    ): BoardRobot {
        this.size = size
        ownDensity = surroundings.density
        test.runOnUiThread { viewModel = newViewModel() }
        test.setContent {
            val density = surroundings.density ?: LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides density,
                LocalLayoutDirection provides surroundings.layoutDirection,
                LocalWindowInfo provides FixedWindowInfo(this.size, density),
                LocalHapticFeedback provides (surroundings.haptics ?: LocalHapticFeedback.current),
                LocalLifecycleOwner provides (surroundings.lifecycleOwner ?: LocalLifecycleOwner.current),
            ) {
                AppTheme(darkTheme = false, windowClass = windowClassOf(this.size.width, this.size.height)) {
                    // The test window can be smaller than the frame, so the frame isn't limited to it.
                    Box(
                        Modifier
                            .wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true)
                            .requiredSize(this.size.width, this.size.height),
                    ) {
                        surroundings.host { Board() }
                    }
                }
            }
        }
        if (awaitBoard) awaitBoard()
        return this
    }

    @Composable
    private fun Board() {
        val current = viewModel ?: return
        key(current) {
            BoardRoot(
                viewModel = current,
                onBack = { backs++ },
                onCardClick = { opened += displayIdOf(it) },
                onExportClick = { _, _ -> },
                onRenameBoardClick = {},
                onDeleteBoardClick = {},
                onBoardMissing = {},
                onBoardDeleted = {},
            )
        }
    }

    private fun displayIdOf(cardId: String): String =
        repository.server.columns
            .flatMap { it.cards }
            .single { it.id.toString() == cardId }
            .displayId(repository.server.board.key)

    fun awaitBoard() {
        await("the board is loaded") {
            columnNames().isNotEmpty() || showsText("This board has no columns")
        }
        test.waitForIdle()
    }

    /** Replaces everything that lives in memory, as after the system ended and restored the app. */
    fun restoreAfterProcessDeath() {
        test.runOnUiThread { viewModel = newViewModel() }
        test.waitForIdle()
    }

    /** Opens another board in place of this one, with nothing kept from before. */
    fun openInstead(content: BoardContent) {
        repository.server = content
        handle = newHandle()
        columnPitch = null
        restoreAfterProcessDeath()
        awaitBoard()
    }

    fun resize(newSize: DpSize) {
        test.runOnUiThread { size = newSize }
        if (test.mainClock.autoAdvance) test.waitForIdle() else frames(5)
    }

    fun act(action: BoardAction) {
        test.runOnUiThread { viewModel!!.onAction(action) }
        test.waitForIdle()
    }

    fun await(
        what: String,
        condition: () -> Boolean,
    ) = test.waitUntil(conditionDescription = what, timeoutMillis = 5_000, condition = condition)

    suspend fun toastTexts(): List<String> = toasts.messages.map { it.text.asStringAsync() }

    // Reading the screen

    fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
        test
            .onAllNodes(matcher, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }

    private fun only(
        what: String,
        matcher: SemanticsMatcher,
    ): SemanticsNode {
        val found = nodes(matcher)
        return found.singleOrNull() ?: throw AssertionError("expected one node for $what, found ${found.size}")
    }

    private val SemanticsNode.rect get() = Rect(positionInRoot, size.toSize())
    private val SemanticsNode.tag get() = config.getOrNull(SemanticsProperties.TestTag).orEmpty()

    fun exists(tag: String): Boolean = nodes(hasTestTag(tag)).isNotEmpty()

    fun count(tag: String): Int = nodes(hasTestTag(tag)).size

    fun bounds(tag: String): Rect = only("tag $tag", hasTestTag(tag)).rect

    fun boundsOfText(text: String): Rect = only("text $text", hasText(text)).rect

    fun boundsOfDescription(description: String): Rect =
        only("description $description", hasContentDescription(description)).rect

    fun showsText(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    fun showsTextIn(
        tag: String,
        text: String,
    ): Boolean = nodes(hasText(text) and inTag(tag)).isNotEmpty()

    fun describes(description: String): Boolean = nodes(hasContentDescription(description)).isNotEmpty()

    /** Every text and content description inside [tag]. */
    fun textsIn(tag: String): List<String> =
        nodes(inTag(tag)).flatMap { node ->
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text } +
                node.config
                    .getOrNull(SemanticsProperties.ContentDescription)
                    .orEmpty()
        }

    /** What a screen reader reads from the live region [tag], or an empty text. */
    fun announcement(tag: String): String = textsIn(tag).joinToString("")

    fun isPoliteLiveRegion(tag: String): Boolean =
        only("tag $tag", hasTestTag(tag)).config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite

    fun liveRegionsIn(tag: String): Int =
        nodes(inTag(tag)).count { it.config.getOrNull(SemanticsProperties.LiveRegion) != null }

    private val isColumn =
        SemanticsMatcher("is a column") {
            it.tag.startsWith(BoardTestTags.column("")) && !it.tag.startsWith(BoardTestTags.columnCards(""))
        }

    private val isCard =
        SemanticsMatcher("is a card tile") {
            it.tag.startsWith(BoardTestTags.card("")) && it.tag != BoardTestTags.CARD_GAP
        }

    /** The composed columns from left to right. */
    fun columnNames(): List<String> =
        nodes(isColumn).sortedBy { it.rect.left }.map { it.tag.removePrefix(BoardTestTags.column("")) }

    private fun List<SemanticsNode>.displayIds() =
        sortedBy { it.rect.top }.map { it.tag.removePrefix(BoardTestTags.card("")) }

    /** The display IDs of the cards in the column called [name], top to bottom. */
    fun cardsOf(name: String): List<String> =
        nodes(isCard and hasAnyAncestor(hasTestTag(BoardTestTags.columnCards(name)))).displayIds()

    /** Like [cardsOf] for the [index]th composed column, for columns with the same name. */
    fun cardsOfColumnAt(index: Int): List<String> {
        val column = nodes(isColumn).sortedBy { it.rect.left }[index].rect
        return nodes(isCard).filter { column.contains(it.rect.center) }.displayIds()
    }

    /** The numbers of all cards on the board, sorted. */
    fun visibleNumbers(): List<Int> =
        nodes(isCard)
            .displayIds()
            .map { it.substringAfter("-").toInt() }
            .sorted()

    /** The count in the header of the column called [name], such as "4" or "1/4". */
    fun countOf(name: String): String =
        nodes(hasAnyAncestor(hasTestTag(BoardTestTags.column(name))))
            .flatMap {
                it.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
            }.map { it.text }
            .single { Regex("\\d+(/\\d+)?").matches(it) }

    fun cardBounds(displayId: String): Rect = bounds(BoardTestTags.card(displayId))

    val strip: Rect get() = bounds(BoardTestTags.STRIP)

    /** How far the board is scrolled, in px from the first column at the root's left edge. */
    fun boardScroll(): Float {
        val names =
            repository.server.columns
                .map { it.name }
        val lefts =
            nodes(isColumn).associate { names.indexOf(it.tag.removePrefix(BoardTestTags.column(""))) to it.rect.left }
        val first = lefts.keys.min()
        lefts[first + 1]?.let { columnPitch = it - lefts.getValue(first) }
        return first * (columnPitch ?: error("needs two columns next to each other")) - lefts.getValue(first)
    }

    private fun columnRange(name: String) =
        nodes(hasTestTag(BoardTestTags.columnCards(name))).single().config[SemanticsProperties.VerticalScrollAxisRange]

    fun columnScroll(name: String): Float = columnRange(name).value()

    fun maxColumnScroll(name: String): Float = columnRange(name).maxValue()

    // Dragging

    private var pointer = Offset.Zero

    private fun touch(block: TouchInjectionScope.(origin: Offset) -> Unit) {
        val origin = strip.topLeft
        test.onNodeWithTag(BoardTestTags.STRIP).performTouchInput { block(origin) }
    }

    fun mouse(block: MouseInjectionScope.(origin: Offset) -> Unit) {
        val origin = strip.topLeft
        test.onNodeWithTag(BoardTestTags.STRIP).performMouseInput { block(origin) }
    }

    fun frames(count: Int = 1) = repeat(count) { test.mainClock.advanceTimeByFrame() }

    fun advanceBy(millis: Long) = test.mainClock.advanceTimeBy(millis)

    fun press(displayId: String) {
        pointer = grabPoint(displayId)
        test.mainClock.autoAdvance = false
        touch { origin -> down(pointer - origin) }
    }

    /** Presses a card until the long press has fired. */
    fun lift(displayId: String) {
        press(displayId)
        var timeout = 0L
        touch { timeout = viewConfiguration.longPressTimeoutMillis }
        advanceBy(timeout + 100)
        frames(2)
    }

    /** Moves the finger in a straight line to [target], one frame per step. */
    fun dragTo(
        target: Offset,
        steps: Int = 5,
    ) {
        val start = pointer
        for (step in 1..steps) {
            pointer = start + (target - start) * (step / steps.toFloat())
            touch { origin -> moveTo(pointer - origin) }
            frames()
        }
        if (steps > 1) frames()
    }

    fun dragBy(delta: Offset) = dragTo(pointer + delta)

    /** Moves the finger to [distance] inside [edge] of the board. A negative distance is beyond it. */
    fun dragToEdge(
        edge: Edge,
        distance: Dp,
        steps: Int = 5,
    ) {
        val inside = px(distance)
        val target =
            when (edge) {
                Edge.Left -> Offset(strip.left + inside, pointer.y)
                Edge.Right -> Offset(strip.right - inside, pointer.y)
                Edge.Top -> Offset(pointer.x, strip.top + inside)
                Edge.Bottom -> Offset(pointer.x, strip.bottom - inside)
            }
        dragTo(target, steps)
    }

    fun drop() {
        touch { up() }
        settle()
    }

    fun cancelDrag() {
        test.cancelPointerInput(BoardTestTags.STRIP)
        settle()
    }

    private fun settle() {
        frames(2)
        // Waiting for idle would never end while a drag still draws every frame.
        if (isDragging) throw AssertionError("the drag hasn't ended")
        test.mainClock.autoAdvance = true
        test.waitForIdle()
    }

    fun dragAndDrop(
        displayId: String,
        target: Offset,
    ) {
        lift(displayId)
        dragTo(target)
        drop()
    }

    /** Runs the clock until [condition] holds, for at most [maxFrames]. */
    fun holdUntil(
        what: String,
        maxFrames: Int = 1_000,
        condition: () -> Boolean,
    ) {
        repeat(maxFrames) {
            if (condition()) return
            frames()
        }
        error("not reached after $maxFrames frames: $what")
    }

    /** Runs the clock until [value] hasn't changed for half a second. */
    fun holdUntilStill(value: () -> Float) {
        var last = value()
        var still = 0
        holdUntil("it stands still", maxFrames = 3_000) {
            val now = value()
            still = if (now == last) still + 1 else 0
            last = now
            still > 30
        }
    }

    val isDragging: Boolean get() = exists(BoardTestTags.DRAGGED_CARD)
    val showsLine: Boolean get() = exists(BoardTestTags.DROP_INDICATOR)

    // Places to drop a card

    // An x inside [bounds] that isn't near the board's edges, so nothing scrolls.
    private fun xInside(bounds: Rect): Float {
        val left = maxOf(bounds.left, strip.left + px(57.dp))
        val right = minOf(bounds.right, strip.right - px(57.dp))
        check(left < right) { "$bounds can't be reached without scrolling" }
        return (left + right) / 2
    }

    private fun xIn(name: String): Float = xInside(bounds(BoardTestTags.column(name)))

    /** Where the robot presses a card. Dropping it there again puts it back into its gap. */
    fun grabPoint(displayId: String): Offset {
        val card = cardBounds(displayId)
        return Offset(xInside(card), card.center.y)
    }

    fun between(
        name: String,
        upper: String,
        lower: String,
    ) = Offset(xIn(name), (cardBounds(upper).bottom + cardBounds(lower).top) / 2)

    fun above(
        name: String,
        displayId: String,
    ) = Offset(xIn(name), cardBounds(displayId).top + px(2.dp))

    /** Below the last shown card, or in the middle of a column that shows none. */
    fun endOf(name: String): Offset {
        val last = cardsOf(name).lastOrNull()
        val y = last?.let { cardBounds(it).bottom + px(2.dp) } ?: bounds(BoardTestTags.column(name)).center.y
        return Offset(xIn(name), y)
    }

    // Other controls

    fun scrollBoardBy(x: Float) = scroll(BoardTestTags.STRIP, x, 0f)

    fun scrollBoardToColumn(index: Int) {
        test.onNodeWithTag(BoardTestTags.STRIP).performScrollToIndex(index)
        test.waitForIdle()
    }

    fun scrollColumnBy(
        name: String,
        y: Float,
    ) = scroll(BoardTestTags.columnCards(name), 0f, y)

    private fun scroll(
        tag: String,
        x: Float,
        y: Float,
    ) {
        test.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.ScrollBy) { it(x, y) }
        test.waitForIdle()
    }

    /** The labels of the accessibility actions of a card, in order. */
    fun actionsOf(displayId: String): List<String> = customActions(displayId).map { it.label }

    private fun customActions(displayId: String) =
        nodes(inTag(BoardTestTags.card(displayId)))
            .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.CustomActions) }
            .orEmpty()

    /** Runs a card's accessibility action. */
    fun pick(
        displayId: String,
        actionLabel: String,
    ) {
        val action =
            customActions(displayId).singleOrNull { it.label == actionLabel }
                ?: throw AssertionError("$displayId has no single action $actionLabel: ${actionsOf(displayId)}")
        test.runOnUiThread { action.action() }
        test.waitForIdle()
    }

    fun tapText(text: String) {
        test.onNode(hasText(text) and hasClickAction()).performClick()
        test.waitForIdle()
    }

    fun tapDescription(description: String) {
        test.onNodeWithContentDescription(description).performClick()
        test.waitForIdle()
    }

    fun tapTag(tag: String) {
        test.onNodeWithTag(tag).performClick()
        test.waitForIdle()
    }

    /** Pulls the column called [name] down, like the user's refresh. */
    fun pullToRefresh(name: String) {
        test.onNodeWithTag(BoardTestTags.columnCards(name)).performTouchInput {
            swipeDown(startY = top + 1f, endY = top + 600f, durationMillis = 400)
        }
        test.waitForIdle()
    }

    fun deleteColumn(name: String) {
        tapDescription("Actions for column “$name”")
        tapText("Delete column")
        await("the delete dialog is open") { showsText("Delete column “$name”?") }
        val confirm =
            SemanticsMatcher("is the confirm button") { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .any { it.text.startsWith("Delete column") }
            }
        test.onNode(confirm and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        test.waitForIdle()
    }

    fun openQuickAdd(
        column: String,
        text: String,
    ) {
        tapDescription("Add card to “$column”")
        typeInline(text)
    }

    fun typeInline(text: String) {
        test.onNodeWithTag(BoardTestTags.INLINE_FIELD).performTextReplacement(text)
        test.waitForIdle()
    }

    fun submitInline() {
        test.onNodeWithTag(BoardTestTags.INLINE_FIELD).performImeAction()
        test.waitForIdle()
    }

    private fun editableTextIn(tag: String): String =
        nodes(inTag(tag)).firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.EditableText) }?.text
            ?: throw AssertionError("no text field in $tag")

    val inlineText: String get() = editableTextIn(BoardTestTags.INLINE_FIELD)

    // Filter

    val searchText: String get() = editableTextIn(BoardTestTags.SEARCH)

    private fun fieldIn(tag: String): SemanticsNodeInteraction =
        test.onNode(hasSetTextAction() and inTag(tag), useUnmergedTree = true)

    val isSearchFocused: Boolean
        get() = nodes(inTag(BoardTestTags.SEARCH)).any { it.config.getOrNull(SemanticsProperties.Focused) == true }

    /** Types [text] into the search field, on phones after opening it. */
    fun search(text: String) {
        if (!exists(BoardTestTags.SEARCH)) tapTag(BoardTestTags.SEARCH_TOGGLE)
        fieldIn(BoardTestTags.SEARCH).performTextReplacement(text)
        test.waitForIdle()
    }

    fun openLabels() {
        tapTag(BoardTestTags.LABEL_FILTER)
        await("the label list is open") { labelsOpen }
        test.waitForIdle()
    }

    val labelsOpen: Boolean get() = exists(BoardTestTags.LABEL_LIST)

    private fun named(name: String): Label = labelSource.labels.single { it.name == name }

    private fun row(name: String) = LabelPickerTestTags.row(named(name).id.toString())

    fun tapLabel(name: String) {
        test
            .onNodeWithTag(row(name))
            .performScrollTo()
            .performClick()
        test.waitForIdle()
    }

    /** Closes the list: with its button on phones, otherwise with a tap beside it. */
    fun closeLabels() {
        if (windowClassOf(size.width, size.height) == WindowClass.Phone) {
            test.onNode(isShowCards and hasClickAction()).performClick()
        } else {
            val strip = strip
            val beside = Offset(3f, minOf(strip.height / 2, px(500.dp)))
            test.onNodeWithTag(BoardTestTags.STRIP).performTouchInput { click(beside) }
        }
        await("the label list is closed") { !labelsOpen }
        test.waitForIdle()
    }

    private val isShowCards =
        SemanticsMatcher("is the button that shows the cards") { node ->
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .any { Regex("Show \\d+ cards?").matches(it.text) }
        }

    /** Checks or unchecks [names] and closes the list again. */
    fun selectLabel(vararg names: String) {
        openLabels()
        names.forEach(::tapLabel)
        closeLabels()
    }

    /** The label rows of the open list, top to bottom. */
    fun labelRows(): List<String> =
        labelSource.labels
            .filter { exists(LabelPickerTestTags.row(it.id.toString())) }
            .sortedBy { bounds(LabelPickerTestTags.row(it.id.toString())).top }
            .map { it.name }

    fun isChecked(name: String): Boolean =
        nodes(inTag(row(name))).any { it.config.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On }

    fun findLabel(text: String) {
        fieldIn(BoardTestTags.LABEL_LIST).performTextReplacement(text)
        test.waitForIdle()
    }

    val labelSearchText: String get() = editableTextIn(BoardTestTags.LABEL_LIST)

    val showsAddCardButton: Boolean
        get() = nodes(hasContentDescription("Add card to “", substring = true)).isNotEmpty()

    /** The touch target of the button called [description], in dp. A text field with that name doesn't count. */
    fun touchTargetOf(description: String): DpSize {
        val button = hasContentDescription(description) and hasClickAction() and !hasSetTextAction()
        val bounds =
            test
                .onNode(button)
                .fetchSemanticsNode()
                .touchBoundsInRoot
        return with(density) { DpSize(bounds.width.toDp(), bounds.height.toDp()) }
    }

    /** True if [first] and [second] describe the same place, up to half a px. */
    fun samePlace(
        first: Rect,
        second: Rect,
    ) = abs(first.left - second.left) < 0.5f && abs(first.top - second.top) < 0.5f &&
        abs(first.right - second.right) < 0.5f && abs(first.bottom - second.bottom) < 0.5f
}

/** The node tagged [tag] or any node inside it; use with the unmerged tree. */
fun inTag(tag: String): SemanticsMatcher = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))

private class FixedWindowInfo(
    size: DpSize,
    density: Density,
) : WindowInfo {
    override val isWindowFocused: Boolean = true
    override val containerDpSize: DpSize = size
    override val containerSize: IntSize =
        with(density) { IntSize(size.width.roundToPx(), size.height.roundToPx()) }
}
