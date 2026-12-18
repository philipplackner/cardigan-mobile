package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isCloseTo
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import kotlin.test.Test

/*
 * Break vectors: a vibration per target, a mouse press that swallows the click, a target computed only when
 * the pointer moves, left and right swapped, scrolling that stops beyond the edge, distances taken as px, a
 * cancel that runs the drop, actions taken from the full column while filtered, too many actions.
 */
@OptIn(ExperimentalTestApi::class)
class CardDragPartsUiTest {
    private val fixture = MoveFixture

    private class RecordingHaptics : HapticFeedback {
        val performed = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            performed += hapticFeedbackType
        }
    }

    // [count] cards with the numbers from [firstNumber] on.
    private fun cards(
        firstNumber: Long,
        count: Int = 30,
    ) = Array(count) { card(firstNumber + it) }

    // tests.md: mob-card-dnd-search-filter C40
    @Test
    fun aLiftVibratesOnce() =
        runComposeUiTest {
            val haptics = RecordingHaptics()
            val robot =
                BoardRobot(this, fixture.board).show(surroundings = BoardSurroundings(haptics = haptics))
            val start = robot.cardBounds("CRD-101").center - robot.strip.topLeft
            onNodeWithTag(BoardTestTags.STRIP).performTouchInput { click(start) }
            waitForIdle()
            assertThat(haptics.performed, "after a tap").isEmpty()
            onNodeWithTag(BoardTestTags.STRIP).performTouchInput { swipe(start, start - Offset(0f, 200f), 100) }
            waitForIdle()
            assertThat(haptics.performed, "after a swipe").isEmpty()

            robot.lift("CRD-101")
            robot.dragTo(robot.endOf("Review"))
            robot.dragTo(robot.endOf("Done"))
            robot.drop()

            assertThat(haptics.performed).containsExactly(HapticFeedbackType.LongPress)
            assertThat(robot.moves.calls.size).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter C41
    @Test
    fun aTapAndAClickStillOpenTheCard() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board).show()
            val touched = robot.cardBounds("CRD-101").center - robot.strip.topLeft
            onNodeWithTag(BoardTestTags.STRIP).performTouchInput { click(touched) }
            waitForIdle()
            assertThat(robot.opened).containsExactly("CRD-101")

            val clicked = robot.cardBounds("CRD-102").center
            robot.mouse { origin ->
                moveTo(clicked - origin)
                press()
            }
            assertThat(robot.isDragging).isFalse()
            robot.mouse { release() }
            waitForIdle()

            assertThat(robot.opened).containsExactly("CRD-101", "CRD-102")
            assertThat(robot.isDragging).isFalse()
            assertThat(robot.moves.calls).isEmpty()
        }

    private val longBoard = boardContent(column("To do", *cards(1)), column("Done", card(100)))

    // An x over "Done" that isn't near an edge. On phones only a strip of the column shows.
    private fun BoardRobot.overDone(y: Float): Offset = endOf("Done").copy(y = y)

    private fun ComposeUiTest.assertColumnScrollsDuringADrag(size: DpSize) {
        val robot = BoardRobot(this, longBoard).show(size)

        robot.lift("CRD-1")
        robot.dragToEdge(Edge.Bottom, 20.dp)
        robot.holdUntilStill { robot.columnScroll("To do") }
        assertThat(robot.columnScroll("To do"), "To do is at its end").isEqualTo(robot.maxColumnScroll("To do"))
        assertThat(robot.columnScroll("To do")).isGreaterThan(0f)
        robot.drop()
        assertThat(robot.cardsOf("To do").last()).isEqualTo("CRD-1")
        assertThat(
            robot.moves.calls
                .single()
                .position,
        ).isEqualTo(29)

        val scrolled = robot.columnScroll("To do")
        robot.lift("CRD-100")
        robot.dragTo(robot.overDone(y = robot.strip.bottom - robot.px(20.dp)))
        robot.advanceBy(2_000)
        assertThat(robot.columnScroll("Done"), "Done").isEqualTo(0f)
        assertThat(robot.columnScroll("To do"), "To do while the pointer is over Done").isEqualTo(scrolled)
        robot.cancelDrag()
    }

    // tests.md: mob-card-dnd-search-filter C42
    @Test
    fun columnsScrollDuringADragOnAPhone() = runComposeUiTest { assertColumnScrollsDuringADrag(PhoneSize) }

    // tests.md: mob-card-dnd-search-filter C42
    @Test
    fun columnsScrollDuringADragOnATablet() = runComposeUiTest { assertColumnScrollsDuringADrag(TabletSize) }

    // tests.md: mob-card-dnd-search-filter C42
    @Test
    fun columnsScrollDuringADragOnADesktop() = runComposeUiTest { assertColumnScrollsDuringADrag(DesktopSize) }

    private fun ComposeUiTest.assertColumnScrollsBelowTheBoard(size: DpSize) {
        val robot = BoardRobot(this, longBoard).show(size)
        val before = robot.cardsOf("To do")

        robot.lift("CRD-1")
        robot.dragToEdge(Edge.Bottom, (-30).dp)
        robot.holdUntilStill { robot.columnScroll("To do") }
        assertThat(robot.columnScroll("To do")).isGreaterThan(0f)
        assertThat(robot.columnScroll("To do"), "To do is at its end").isEqualTo(robot.maxColumnScroll("To do"))
        robot.drop()

        assertThat(robot.cardsOf("To do")).isEqualTo(before)
        assertThat(robot.moves.calls).isEmpty()
    }

    // tests.md: mob-card-dnd-search-filter C42
    @Test
    fun columnsScrollBelowTheBoardOnAPhone() = runComposeUiTest { assertColumnScrollsBelowTheBoard(PhoneSize) }

    // tests.md: mob-card-dnd-search-filter C42
    @Test
    fun columnsScrollBelowTheBoardOnATablet() = runComposeUiTest { assertColumnScrollsBelowTheBoard(TabletSize) }

    // tests.md: mob-card-dnd-search-filter C42
    @Test
    fun columnsScrollBelowTheBoardOnADesktop() = runComposeUiTest { assertColumnScrollsBelowTheBoard(DesktopSize) }

    private val BoardRobot.leftHint get() = exists(BoardTestTags.SCROLL_HINT_LEFT)
    private val BoardRobot.rightHint get() = exists(BoardTestTags.SCROLL_HINT_RIGHT)

    // tests.md: mob-card-dnd-search-filter C43
    @Test
    fun theLeftEdgeDoesNothingAtTheStartOfTheBoard() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board).show(PhoneSize)
            val start = robot.boardScroll()
            robot.lift("CRD-101")
            assertThat(robot.isDragging).isTrue()
            robot.dragToEdge(Edge.Left, 10.dp)
            robot.frames(30)

            assertThat(robot.leftHint || robot.rightHint, "a hint shows").isFalse()
            assertThat(robot.boardScroll()).isEqualTo(start)
            robot.cancelDrag()
        }

    // tests.md: mob-card-dnd-search-filter C43
    @Test
    fun theLeftEdgeScrollsBackToTheStart() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board).show(PhoneSize)
            val start = robot.boardScroll()
            robot.scrollBoardToColumn(1)
            val scrolled = robot.boardScroll()
            assertThat(scrolled).isGreaterThan(start)

            robot.lift("CRD-115")
            robot.dragToEdge(Edge.Left, 10.dp)
            assertThat(robot.leftHint, "left hint").isTrue()
            assertThat(robot.rightHint, "right hint").isFalse()
            robot.holdUntilStill { robot.boardScroll() }

            assertThat(robot.boardScroll()).isCloseTo(start, 1f)
            assertThat(robot.leftHint, "left hint at the start").isFalse()
            robot.cancelDrag()
        }

    // tests.md: mob-card-dnd-search-filter C60
    @Test
    fun scrollingGoesOnBeyondTheEdgeButDroppingThereDoesNothing() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board).show(PhoneSize)
            robot.lift("CRD-101")
            robot.dragTo(Offset(robot.strip.right + 30f, robot.strip.center.y), steps = 1)
            robot.holdUntil("Done scrolls into view") {
                assertThat(robot.showsLine, "a line shows outside the board").isFalse()
                "Done" in robot.columnNames()
            }
            robot.holdUntilStill { robot.boardScroll() }
            assertThat(robot.showsLine, "a line shows at the end").isFalse()
            robot.drop()

            assertThat(robot.isDragging).isFalse()
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110")
            assertThat(robot.moves.calls).isEmpty()
            robot.scrollBoardToColumn(0)
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101", "CRD-102")
        }

    private fun BoardRobot.heldBoardScroll(
        edge: Edge,
        distance: Float,
    ): Float {
        val before = boardScroll()
        dragToEdge(edge, distance.dp)
        advanceBy(2_000)
        return boardScroll() - before
    }

    private fun BoardRobot.heldColumnScroll(
        edge: Edge,
        distance: Float,
        column: String,
    ): Float {
        val before = columnScroll(column)
        dragToEdge(edge, distance.dp)
        advanceBy(2_000)
        return columnScroll(column) - before
    }

    private fun ComposeUiTest.assertEdgeZoneAndSpeed(density: Float) {
        val columns = (1..8).map { column("Column $it", *cards(it * 100L)) }
        val robot =
            BoardRobot(this, boardContent(*columns.toTypedArray()))
                .show(PhoneSize, BoardSurroundings(density = Density(density)))
        robot.scrollBoardToColumn(2)
        robot.columnNames().forEach { robot.scrollColumnBy(it, robot.maxColumnScroll(it) / 2) }
        val middle = robot.strip.center
        val name = robot.columnNames().first { robot.bounds(BoardTestTags.column(it)).right > middle.x }
        val card =
            robot.cardsOf(name).minByOrNull { (robot.cardBounds(it).center - middle).getDistance() }
                ?: throw AssertionError("no card tile in $name")
        robot.lift(card)
        assertThat(robot.isDragging, "the card is lifted").isTrue()

        fun assertHint(
            edge: Edge,
            near: Boolean,
        ) {
            assertThat(robot.leftHint, "$edge, near: $near, left hint").isEqualTo(near && edge == Edge.Left)
            assertThat(robot.rightHint, "$edge, near: $near, right hint").isEqualTo(near && edge == Edge.Right)
        }

        for ((edge, sign) in listOf(Edge.Right to 1f, Edge.Left to -1f)) {
            robot.dragTo(middle)
            assertThat(robot.heldBoardScroll(edge, 57f), "$edge at 57 dp").isEqualTo(0f)
            assertHint(edge, near = false)
            assertThat(robot.heldBoardScroll(edge, 55f) * sign, "$edge at 55 dp").isGreaterThan(0f)
            assertHint(edge, near = true)
        }
        for ((edge, sign) in listOf(Edge.Bottom to 1f, Edge.Top to -1f)) {
            robot.dragTo(middle)
            val column = robot.columnNames().first { robot.bounds(BoardTestTags.column(it)).right > middle.x }
            assertThat(robot.heldColumnScroll(edge, 57f, column), "$edge at 57 dp").isEqualTo(0f)
            assertHint(edge, near = false)
            assertThat(robot.heldColumnScroll(edge, 55f, column) * sign, "$edge at 55 dp").isGreaterThan(0f)
            assertHint(edge, near = false)
        }

        robot.dragTo(middle)
        val before = robot.boardScroll()
        robot.dragToEdge(Edge.Right, 0.dp, steps = 1)
        robot.advanceBy(500)
        assertThat((robot.boardScroll() - before) / density, "dp in 500 ms at the edge").isCloseTo(450f, 40f)
        robot.cancelDrag()
    }

    // tests.md: mob-card-dnd-search-filter C66
    @Test
    fun theEdgeZoneAndTheSpeedAreInDpAtDensityOne() = runComposeUiTest { assertEdgeZoneAndSpeed(1f) }

    // tests.md: mob-card-dnd-search-filter C66
    @Test
    fun theEdgeZoneAndTheSpeedAreInDpAtDensityThree() = runComposeUiTest { assertEdgeZoneAndSpeed(3f) }

    // tests.md: mob-card-dnd-search-filter C67
    @Test
    fun draggingInARightToLeftLayout() =
        runComposeUiTest {
            val robot =
                BoardRobot(this, fixture.board)
                    .show(PhoneSize, BoardSurroundings(layoutDirection = LayoutDirection.Rtl))
            val start = robot.boardScroll()
            robot.lift("CRD-101")
            assertThat(robot.isDragging).isTrue()
            robot.dragToEdge(Edge.Right, 10.dp)
            robot.frames(30)
            assertThat(robot.boardScroll(), "at the right edge, where the board starts").isEqualTo(start)
            assertThat(robot.leftHint || robot.rightHint, "a hint shows at the start").isFalse()

            robot.dragToEdge(Edge.Left, 10.dp)
            assertThat(robot.leftHint, "left hint").isTrue()
            assertThat(robot.rightHint, "right hint").isFalse()
            assertThat(robot.bounds(BoardTestTags.SCROLL_HINT_LEFT).right, "the hint is in the left half")
                .isLessThan(robot.strip.center.x)
            robot.holdUntil("Review scrolls into view") { "Review" in robot.columnNames() }
            robot.holdUntil("Done scrolls into view") { "Done" in robot.columnNames() }
            robot.holdUntilStill { robot.boardScroll() }
            assertThat(robot.leftHint || robot.rightHint, "a hint shows at the end").isFalse()

            val end = robot.bounds(BoardTestTags.column("Done")).left
            robot.dragToEdge(Edge.Right, 10.dp)
            assertThat(robot.rightHint, "right hint").isTrue()
            assertThat(robot.leftHint, "left hint").isFalse()
            robot.advanceBy(500)
            val doneAfter = robot.nodes(inTag(BoardTestTags.column("Done"))).firstOrNull()
            assertThat(doneAfter == null || doneAfter.positionInRoot.x < end, "the board scrolls back").isTrue()

            robot.dragToEdge(Edge.Left, 10.dp)
            robot.holdUntilStill { robot.boardScroll() }
            robot.dragTo(robot.endOf("Done"))
            robot.drop()

            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-101")
            assertThat(robot.moves.calls.size).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter C44
    @Test
    fun aCancelledGestureIsNotADrop() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board).show()
            robot.lift("CRD-101")
            robot.dragTo(robot.endOf("Done"))
            assertThat(robot.isDragging).isTrue()
            robot.cancelDrag()

            assertThat(robot.isDragging).isFalse()
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101", "CRD-102")
            assertThat(robot.moves.calls).isEmpty()

            robot.dragAndDrop("CRD-102", robot.endOf("Done"))
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-102")
            assertThat(
                robot.moves.calls
                    .map { it.cardId },
            ).containsExactly(fixture.beta.id)
        }

    // tests.md: mob-card-dnd-search-filter C45
    @Test
    fun moveActionsAtTheEdgesFollowTheVisibleCards() =
        runComposeUiTest {
            val todo =
                column("To do", card(1, "a"), card(2, "V1 zeta"), card(3, "V2 zeta"), card(4, "b"))
            val robot = BoardRobot(this, boardContent(todo, column("Review"), column("Done"))).show()
            robot.search("zeta")
            val toOthers = arrayOf("Move to “Review”", "Move to “Done”")
            assertThat(robot.actionsOf("CRD-2"), "first visible card").containsExactly("Move down", *toOthers)
            assertThat(robot.actionsOf("CRD-3"), "last visible card").containsExactly("Move up", *toOthers)

            robot.search("")
            assertThat(robot.actionsOf("CRD-1"), "first card").containsExactly("Move down", *toOthers)
            assertThat(robot.actionsOf("CRD-4"), "last card").containsExactly("Move up", *toOthers)
        }

    // [count] columns "Column 1" and so on, except the [names] at their 1-based positions.
    private fun wideBoard(
        count: Int,
        cardsIn: Int,
        names: Map<Int, String> = emptyMap(),
    ): BoardContent =
        boardContent(
            *(1..count)
                .map {
                    val name = names[it] ?: "Column $it"
                    if (it == cardsIn) column(name, card(1), card(2), card(3)) else column(name)
                }.toTypedArray(),
        )

    private fun BoardRobot.actionsOfMiddleCard(column: Int): List<String> {
        scrollBoardToColumn(column - 1)
        return actionsOf("CRD-2")
    }

    private fun upAndDownPlus(targets: List<String>) = listOf("Move up", "Move down") + targets

    private fun toColumns(columns: Iterable<Int>) = upAndDownPlus(columns.map { "Move to “Column $it”" })

    // tests.md: mob-card-dnd-search-filter C68
    @Test
    fun theClosest29ColumnsAreOffered() =
        runComposeUiTest {
            val robot = BoardRobot(this, wideBoard(count = 29, cardsIn = 1)).show()
            assertThat(robot.actionsOfMiddleCard(1), "29 columns, card in 1").isEqualTo(toColumns(2..29))

            val rows =
                listOf(
                    Triple(30, 1, 2..30),
                    Triple(31, 1, 2..30),
                    Triple(31, 31, 2..30),
                    Triple(31, 16, (1..30) - 16),
                    Triple(40, 40, 11..39),
                    Triple(40, 20, (5..34) - 20),
                )
            for ((count, own, targets) in rows) {
                robot.openInstead(wideBoard(count, cardsIn = own))
                val actions = robot.actionsOfMiddleCard(own)
                assertThat(actions, "$count columns, card in $own").isEqualTo(toColumns(targets))
                assertThat(actions.size, "$count columns, card in $own: actions").isEqualTo(31)
            }
        }

    // tests.md: mob-card-dnd-search-filter C68
    @Test
    fun columnsWithTheSameNameAreNumberedByTheirPosition() =
        runComposeUiTest {
            val sameNames = wideBoard(count = 3, cardsIn = 2, names = mapOf(1 to "To do", 2 to "Review", 3 to "Review"))
            val robot = BoardRobot(this, sameNames).show()
            assertThat(robot.actionsOfMiddleCard(2))
                .isEqualTo(upAndDownPlus(listOf("Move to “To do”", "Move to “Review”, column 3")))

            robot.openInstead(wideBoard(count = 40, cardsIn = 1, names = mapOf(2 to "Review", 35 to "Review")))
            val actions = robot.actionsOfMiddleCard(1)
            assertThat(actions)
                .isEqualTo(upAndDownPlus(listOf("Move to “Review”, column 2") + (3..30).map { "Move to “Column $it”" }))
            assertThat(actions).doesNotContain("Move to “Review”, column 35")
        }
}
