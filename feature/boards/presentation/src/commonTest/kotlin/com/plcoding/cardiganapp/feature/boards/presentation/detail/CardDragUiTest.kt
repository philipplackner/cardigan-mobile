package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isBetween
import assertk.assertions.isCloseTo
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isLessThan
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import kotlinx.coroutines.CompletableDeferred
import kotlin.math.abs
import kotlin.test.Test

/** Acceptance tests of dragging cards: the real board screen, ViewModel and move queue over fakes. */
@OptIn(ExperimentalTestApi::class)
class CardDragUiTest {
    private val fixture = MoveFixture

    private fun ComposeUiTest.board(
        content: BoardContent = fixture.board,
        size: DpSize = DesktopSize,
        surroundings: BoardSurroundings = BoardSurroundings(),
    ) = BoardRobot(this, content).show(size, surroundings)

    private fun cards(
        firstNumber: Long,
        count: Int,
    ) = Array(count) { card(firstNumber + it) }

    private fun BoardRobot.assertAlphaIsBack() {
        assertThat(isDragging, "a card is still dragged").isFalse()
        assertThat(showsLine, "a line still shows").isFalse()
        assertThat(cardsOf("To do")).containsExactly("CRD-101", "CRD-102")
        assertThat(moves.calls).isEmpty()
        assertThat(toasts.messages).isEmpty()
    }

    // tests.md: mob-card-dnd-search-filter A01
    @Test
    fun aLongPressLiftsTheCardWhichFollowsTheFingerAndDoesNotOpen() =
        runComposeUiTest {
            val robot = board(size = PhoneSize)
            val home = robot.grabPoint("CRD-101")
            robot.press("CRD-101")
            robot.advanceBy(300)
            assertThat(robot.isDragging, "lifted before the long press").isFalse()
            robot.advanceBy(400)
            robot.frames(2)
            assertThat(robot.isDragging, "lifted by the long press").isTrue()

            val before = robot.bounds(BoardTestTags.DRAGGED_CARD)
            robot.dragBy(Offset(40f, 60f))
            val after = robot.bounds(BoardTestTags.DRAGGED_CARD)
            assertThat(after.left - before.left).isCloseTo(40f, 1f)
            assertThat(after.top - before.top).isCloseTo(60f, 1f)

            robot.dragTo(home)
            robot.drop()
            robot.assertAlphaIsBack()
            assertThat(robot.opened).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A02
    @Test
    fun aSwipeScrollsAndLiftsNothing() =
        runComposeUiTest {
            val content = boardContent(column("To do", *cards(1, 20)), column("Two"), column("Three"), column("Four"))
            val robot = board(content, PhoneSize)
            val start = robot.cardBounds("CRD-5").center - robot.strip.topLeft
            val laterCard = robot.cardBounds("CRD-12").top

            fun swipeBy(delta: Offset) {
                onNodeWithTag(BoardTestTags.STRIP).performTouchInput {
                    swipe(start, start + delta, durationMillis = 200)
                }
                waitForIdle()
                assertThat(robot.isDragging).isFalse()
            }

            swipeBy(Offset(0f, -200f))
            assertThat(robot.cardBounds("CRD-12").top, "a later card after a swipe up").isLessThan(laterCard)

            val column = robot.boardScroll()
            swipeBy(Offset(-120f, 0f))
            assertThat(robot.boardScroll(), "the board after a swipe to the left").isGreaterThan(column)
            assertThat(robot.moves.calls).isEmpty()
            assertThat(robot.opened).isEmpty()
        }

    private fun ComposeUiTest.moveWithTheMouse(pastTheSlop: Float): Pair<BoardRobot, Boolean> {
        val robot = board()
        val start = robot.grabPoint("CRD-101")
        mainClock.autoAdvance = false
        robot.mouse { origin ->
            moveTo(start - origin)
            press()
        }
        robot.frames()
        robot.mouse { moveBy(Offset(viewConfiguration.touchSlop + pastTheSlop, 0f)) }
        robot.frames(2)
        val wasDragging = robot.isDragging
        robot.mouse { origin -> moveTo(start - origin) }
        robot.frames()
        robot.mouse { release() }
        robot.frames(2)
        mainClock.autoAdvance = true
        waitForIdle()
        return robot to wasDragging
    }

    // tests.md: mob-card-dnd-search-filter A03
    @Test
    fun aMouseLiftsTheCardWithoutWaiting() =
        runComposeUiTest {
            val (robot, wasDragging) = moveWithTheMouse(pastTheSlop = 2f)
            assertThat(wasDragging).isTrue()
            robot.assertAlphaIsBack()
            assertThat(robot.opened).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A03
    @Test
    fun aShakyMouseClickStillOpensTheCard() =
        runComposeUiTest {
            val (robot, wasDragging) = moveWithTheMouse(pastTheSlop = -2f)
            assertThat(wasDragging).isFalse()
            robot.assertAlphaIsBack()
            assertThat(robot.opened).containsExactly("CRD-101")
        }

    // tests.md: mob-card-dnd-search-filter A04
    @Test
    fun theLineMarksTheLandingPlaceAndNothingElseMoves() =
        runComposeUiTest {
            val robot = board()
            val others = listOf("CRD-116", "CRD-104", "CRD-105")
            val before = others.associateWith { robot.cardBounds(it) }

            robot.lift("CRD-115")
            robot.dragTo(robot.between("Review", "CRD-104", "CRD-105"))

            assertThat(robot.count(BoardTestTags.DROP_INDICATOR)).isEqualTo(1)
            val line = robot.bounds(BoardTestTags.DROP_INDICATOR)
            val review = robot.bounds(BoardTestTags.column("Review"))
            assertThat(line.left).isGreaterThanOrEqualTo(review.left)
            assertThat(line.right).isLessThanOrEqualTo(review.right)
            assertThat(line.center.y)
                .isBetween(robot.cardBounds("CRD-104").bottom, robot.cardBounds("CRD-105").top)

            assertThat(robot.count(BoardTestTags.CARD_GAP)).isEqualTo(1)
            val gap = robot.bounds(BoardTestTags.CARD_GAP).center
            assertThat(
                robot.bounds(BoardTestTags.column("In progress")).contains(gap),
                "gap in the old column",
            ).isTrue()
            assertThat(robot.textsIn(BoardTestTags.CARD_GAP).filter { "Token cache" in it }).isEmpty()
            assertThat(
                robot.nodes(hasTestTag(BoardTestTags.card("CRD-115")) and inTag(BoardTestTags.CARD_GAP)),
                "a tile in the gap",
            ).isEmpty()

            others.forEach {
                assertThat(robot.samePlace(robot.cardBounds(it), before.getValue(it)), "$it stays").isTrue()
            }
            robot.cancelDrag()
        }

    private fun BoardRobot.assertLineAboveBox(
        column: String,
        boxText: String,
    ) {
        val box =
            nodes(hasText(boxText) and inTag(BoardTestTags.column(column)))
                .single()
        assertThat(count(BoardTestTags.DROP_INDICATOR)).isEqualTo(1)
        assertThat(bounds(BoardTestTags.DROP_INDICATOR).bottom).isLessThanOrEqualTo(box.positionInRoot.y + 0.5f)
    }

    // tests.md: mob-card-dnd-search-filter A05
    @Test
    fun overAnEmptyColumnTheLineShowsAboveTheBox() =
        runComposeUiTest {
            val robot = board(boardContent(fixture.todo, fixture.doing, fixture.review, column("Done")))
            robot.lift("CRD-101")
            robot.dragTo(robot.endOf("Done"))
            robot.assertLineAboveBox("Done", "No cards yet")
            robot.cancelDrag()
        }

    // tests.md: mob-card-dnd-search-filter A05
    @Test
    fun overAColumnWithoutMatchesTheLineShowsAboveTheBox() =
        runComposeUiTest {
            val robot = board(FilterFixture.board)
            robot.search("token")
            robot.lift("CRD-101")
            robot.dragTo(robot.endOf("Review"))
            robot.assertLineAboveBox("Review", "No matching cards")
            robot.cancelDrag()
        }

    private val a = card(1, "A")
    private val b = card(2, "B")
    private val c = card(3, "C")

    // tests.md: mob-card-dnd-search-filter A06
    @Test
    fun dropWithinAColumn() =
        runComposeUiTest {
            val todo = column("To do", a, b, c)
            val robot = board(boardContent(todo, column("Done")))
            robot.lift("CRD-1")
            robot.dragTo(robot.endOf("To do"))
            robot.drop()

            assertThat(robot.cardsOf("To do")).containsExactly("CRD-2", "CRD-3", "CRD-1")
            val call =
                robot.moves.calls
                    .single()
            assertThat(call.cardId).isEqualTo(a.id)
            assertThat(call.columnId).isEqualTo(todo.id)
            assertThat(call.position).isEqualTo(2)
        }

    // tests.md: mob-card-dnd-search-filter A07
    @Test
    fun dropBetweenTwoCardsOfAnotherColumn() =
        runComposeUiTest {
            val done = column("Done", c, card(4, "D"))
            val robot = board(boardContent(column("To do", a, b), done))
            robot.dragAndDrop("CRD-1", robot.between("Done", "CRD-3", "CRD-4"))

            assertThat(robot.cardsOf("To do")).containsExactly("CRD-2")
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-3", "CRD-1", "CRD-4")
            val call =
                robot.moves.calls
                    .single()
            assertThat(call.columnId).isEqualTo(done.id)
            assertThat(call.position).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A08
    @Test
    fun dropInTheFreeSpaceBelowAShortColumn() =
        runComposeUiTest {
            val robot = board()
            val done = robot.bounds(BoardTestTags.column("Done"))
            robot.dragAndDrop("CRD-101", Offset(done.center.x, done.bottom + 60f))

            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-101")
            assertThat(
                robot.moves.calls
                    .single()
                    .position,
            ).isEqualTo(1)
        }

    private fun ComposeUiTest.assertDropOutsideDoesNothing(target: BoardRobot.() -> Offset) {
        val robot = board()
        val outside = robot.target()
        robot.lift("CRD-101")
        robot.dragTo(robot.endOf("Done"))
        assertThat(robot.showsLine, "a line over Done").isTrue()

        robot.dragTo(outside)
        assertThat(robot.showsLine, "a line outside the columns").isFalse()
        robot.drop()

        robot.assertAlphaIsBack()
        assertThat(robot.exists(BoardTestTags.INLINE_FIELD), "an add column field").isFalse()
    }

    // tests.md: mob-card-dnd-search-filter A87
    @Test
    fun aDropOnAddColumnPutsTheCardBack() =
        runComposeUiTest { assertDropOutsideDoesNothing { bounds(BoardTestTags.ADD_COLUMN).center } }

    // tests.md: mob-card-dnd-search-filter A87
    @Test
    fun aDropRightOfAddColumnPutsTheCardBack() =
        runComposeUiTest {
            assertDropOutsideDoesNothing {
                val addColumn = bounds(BoardTestTags.ADD_COLUMN)
                check(addColumn.right + 4f < strip.right) { "no free space right of the Add column button" }
                Offset((addColumn.right + strip.right) / 2, addColumn.center.y)
            }
        }

    // tests.md: mob-card-dnd-search-filter A87
    @Test
    fun aDropOnTheHeaderPutsTheCardBack() =
        runComposeUiTest { assertDropOutsideDoesNothing { boundsOfText("Cardigan v1").center } }

    private fun ComposeUiTest.dropWhileFiltered(
        target: Column,
        place: BoardRobot.() -> Offset,
    ): BoardRobot {
        val robot = board(boardContent(column("To do", card(9, "X zeta")), target))
        robot.search("zeta")
        robot.dragAndDrop("CRD-9", robot.place())
        robot.tapText("Clear filters")
        return robot
    }

    private val BoardRobot.sentPosition get() =
        moves.calls
            .single()
            .position

    // tests.md: mob-card-dnd-search-filter A09
    @Test
    fun aDropWhileFilteredLandsRightAfterTheVisibleCardAbove() =
        runComposeUiTest {
            val target = column("Done", card(1, "A zeta"), b, c, card(4, "D zeta"))
            val robot = dropWhileFiltered(target) { between("Done", "CRD-1", "CRD-4") }
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-1", "CRD-9", "CRD-2", "CRD-3", "CRD-4")
            assertThat(robot.sentPosition).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A09
    @Test
    fun aDropWhileFilteredAboveTheFirstVisibleCardLandsRightBeforeIt() =
        runComposeUiTest {
            val robot = dropWhileFiltered(column("Done", a, card(2, "B zeta"), c)) { above("Done", "CRD-2") }
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-1", "CRD-9", "CRD-2", "CRD-3")
            assertThat(robot.sentPosition).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A09
    @Test
    fun aDropWhileFilteredIntoAColumnWithoutMatchesLandsAtItsEnd() =
        runComposeUiTest {
            val robot = dropWhileFiltered(column("Done", a, b)) { endOf("Done") }
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-1", "CRD-2", "CRD-9")
            assertThat(robot.sentPosition).isEqualTo(2)
        }

    // tests.md: mob-card-dnd-search-filter A10
    @Test
    fun aDropInTheGapSendsNothing() =
        runComposeUiTest {
            val robot = board(boardContent(column("To do", a, b, c), column("Done")))
            val home = robot.grabPoint("CRD-2")
            robot.lift("CRD-2")
            robot.dragTo(robot.endOf("Done"))
            assertThat(robot.isDragging).isTrue()
            robot.dragTo(home)
            robot.drop()

            assertThat(robot.cardsOf("To do")).containsExactly("CRD-1", "CRD-2", "CRD-3")
            assertThat(robot.repository.calls).containsExactly("load")
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A11
    @Test
    fun theSameVisiblePlaceSendsNothingWhenHiddenCardsLieBetween() =
        runComposeUiTest {
            val todo = column("To do", card(1, "A zeta"), b, card(3, "C zeta"))
            val robot = board(boardContent(todo, column("Done")))
            robot.search("zeta")
            val belowA = robot.between("To do", "CRD-1", "CRD-3")
            robot.lift("CRD-3")
            assertThat(robot.isDragging).isTrue()
            robot.dragTo(belowA)
            robot.drop()
            robot.tapText("Clear filters")

            assertThat(robot.cardsOf("To do")).containsExactly("CRD-1", "CRD-2", "CRD-3")
            assertThat(robot.moves.calls).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A12
    @Test
    fun holdingACardAtTheRightEdgeScrollsToAnOffScreenColumn() =
        runComposeUiTest {
            val robot = board(size = PhoneSize)
            assertThat("Done" in robot.columnNames(), "Done is on screen at the start").isFalse()
            robot.lift("CRD-101")
            robot.dragToEdge(Edge.Right, 10.dp)
            robot.holdUntil("Review is in view") { "Review" in robot.columnNames() }

            robot.dragTo(robot.strip.center)
            val position = robot.boardScroll()
            robot.advanceBy(500)
            assertThat(robot.boardScroll(), "the board while the finger is in the middle").isEqualTo(position)

            robot.dragToEdge(Edge.Right, 10.dp)
            robot.holdUntilStill { robot.boardScroll() }
            robot.dragTo(robot.endOf("Done"))
            robot.drop()
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-101")
            assertThat(robot.moves.calls.size).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A13
    @Test
    fun theDragSurvivesItsOldColumnLeavingTheScreen() =
        runComposeUiTest {
            val columns = (1..8).map { column("Column $it", card(it.toLong())) }
            val robot = board(boardContent(*columns.toTypedArray()), PhoneSize)
            robot.lift("CRD-1")
            robot.dragToEdge(Edge.Right, 10.dp)
            robot.holdUntil("the first column is gone") { !robot.exists(BoardTestTags.column("Column 1")) }

            assertThat(robot.isDragging).isTrue()
            val before = robot.bounds(BoardTestTags.DRAGGED_CARD)
            robot.dragBy(Offset(0f, 30f))
            assertThat(robot.bounds(BoardTestTags.DRAGGED_CARD).top - before.top).isCloseTo(30f, 1f)

            robot.holdUntilStill { robot.boardScroll() }
            robot.dragTo(robot.endOf("Column 8"))
            robot.drop()
            assertThat(robot.cardsOf("Column 8")).containsExactly("CRD-8", "CRD-1")
            assertThat(robot.moves.calls.size).isEqualTo(1)
        }

    private fun ComposeUiTest.assertColumnScrollsUpFromAboveTheBoard(size: DpSize) {
        val content = boardContent(column("To do", *cards(1, 30)), column("Review", *cards(101, 30)))
        val robot = board(content, size)
        listOf("To do", "Review").forEach { robot.scrollColumnBy(it, robot.maxColumnScroll(it) / 2) }
        val reviewScroll = robot.columnScroll("Review")
        assertThat(reviewScroll).isGreaterThan(0f)
        val order = robot.cardsOf("To do")
        val card =
            order.minByOrNull {
                abs(
                    robot
                        .cardBounds(it)
                        .center.y - robot.strip.center.y,
                )
            }
        assertThat(card != null, "a card tile shows in To do").isTrue()

        robot.lift(card!!)
        assertThat(robot.isDragging).isTrue()
        robot.dragToEdge(Edge.Top, (-30).dp)
        assertThat(robot.showsLine, "a line above the board").isFalse()
        robot.holdUntilStill { robot.columnScroll("To do") }

        assertThat(robot.columnScroll("To do"), "To do").isEqualTo(0f)
        assertThat(robot.cardBounds("CRD-1").top, "the first card is in view").isGreaterThanOrEqualTo(robot.strip.top)
        assertThat(robot.columnScroll("Review"), "Review").isEqualTo(reviewScroll)
        assertThat(robot.showsLine, "a line above the board").isFalse()
        robot.drop()

        assertThat(robot.cardsOf("To do")).isEqualTo(order)
        assertThat(robot.moves.calls).isEmpty()
    }

    // tests.md: mob-card-dnd-search-filter A102
    @Test
    fun holdingACardAboveThePhoneBoardScrollsTheColumnUp() =
        runComposeUiTest { assertColumnScrollsUpFromAboveTheBoard(PhoneSize) }

    // tests.md: mob-card-dnd-search-filter A102
    @Test
    fun holdingACardAboveTheDesktopBoardScrollsTheColumnUp() =
        runComposeUiTest { assertColumnScrollsUpFromAboveTheBoard(DesktopSize) }

    private val BoardRobot.hints get() =
        listOf(BoardTestTags.SCROLL_HINT_LEFT, BoardTestTags.SCROLL_HINT_RIGHT).filter { exists(it) }

    // tests.md: mob-card-dnd-search-filter A14
    @Test
    fun theHintShowsOnlyWhileTheBoardCanScrollThatWay() =
        runComposeUiTest {
            val robot = board(size = PhoneSize)
            robot.lift("CRD-101")
            robot.dragTo(robot.strip.center)
            assertThat(robot.isDragging).isTrue()
            assertThat(robot.hints, "hints in the middle").isEmpty()

            robot.dragToEdge(Edge.Right, 10.dp, steps = 1)
            robot.frames()
            assertThat(robot.hints, "hints at the right edge").containsExactly(BoardTestTags.SCROLL_HINT_RIGHT)

            robot.holdUntilStill { robot.boardScroll() }
            assertThat(robot.hints, "hints at the end of the board").isEmpty()
            robot.cancelDrag()
        }

    // tests.md: mob-card-dnd-search-filter A15
    @Test
    fun tabletsScrollWithoutAHint() =
        runComposeUiTest {
            val columns = (1..6).map { column("Column $it", card(it.toLong())) }
            val robot = board(boardContent(*columns.toTypedArray()), TabletSize)
            val start = robot.boardScroll()
            robot.lift("CRD-1")
            robot.dragToEdge(Edge.Right, 10.dp)
            repeat(20) {
                assertThat(robot.hints, "hints").isEmpty()
                robot.frames()
            }
            assertThat(robot.boardScroll()).isGreaterThan(start)
            robot.cancelDrag()
        }

    // tests.md: mob-card-dnd-search-filter A16
    @Test
    fun goingToTheBackgroundEndsTheDragWithoutAMove() =
        runComposeUiTest {
            val owner = TestLifecycleOwner()
            val robot = board(surroundings = BoardSurroundings(lifecycleOwner = owner))
            robot.lift("CRD-101")
            robot.dragTo(robot.endOf("Done"))
            assertThat(robot.isDragging).isTrue()

            runOnUiThread { owner.state = Lifecycle.State.CREATED }
            robot.frames(2)
            runOnUiThread { owner.state = Lifecycle.State.RESUMED }
            robot.frames(2)
            assertThat(robot.isDragging, "still dragged after the return").isFalse()
            robot.drop()

            robot.assertAlphaIsBack()
        }

    private fun ComposeUiTest.assertResizeEndsTheDrag(
        size: DpSize,
        newSize: DpSize,
        over: String,
    ) {
        val robot = board(size = size)
        robot.lift("CRD-101")
        robot.dragTo(robot.endOf(over))
        assertThat(robot.isDragging).isTrue()

        robot.resize(newSize)
        assertThat(robot.isDragging, "still dragged after the resize").isFalse()
        assertThat(robot.showsLine, "a line after the resize").isFalse()
        robot.drop()
        robot.assertAlphaIsBack()

        robot.lift("CRD-101")
        assertThat(robot.isDragging, "lifted again").isTrue()
        robot.cancelDrag()
    }

    // tests.md: mob-card-dnd-search-filter A103
    @Test
    fun rotatingAPhoneEndsTheDrag() =
        runComposeUiTest { assertResizeEndsTheDrag(PhoneSize, DpSize(844.dp, 390.dp), over = "In progress") }

    // tests.md: mob-card-dnd-search-filter A103
    @Test
    fun resizingADesktopWindowEndsTheDrag() =
        runComposeUiTest { assertResizeEndsTheDrag(DesktopSize, DpSize(1300.dp, 900.dp), over = "Done") }

    // tests.md: mob-card-dnd-search-filter A17
    @Test
    fun aReloadThatRemovesTheDraggedCardEndsTheDrag() =
        runComposeUiTest {
            val robot = board()
            val load = CompletableDeferred<Unit>().also { robot.repository.gates += it }
            robot.pullToRefresh("Review")
            robot.await("the refresh runs") {
                robot.repository.calls
                    .count { it == "load" } == 2
            }
            val todo = fixture.todo.copy(cards = listOf(fixture.beta))
            robot.repository.server =
                fixture.board.copy(columns = listOf(todo, fixture.doing, fixture.review, fixture.done))

            robot.lift("CRD-101")
            robot.dragTo(robot.endOf("Done"))
            assertThat(robot.isDragging).isTrue()
            load.release()
            robot.holdUntil("the drag has ended", maxFrames = 120) { !robot.isDragging }
            robot.drop()

            assertThat(robot.cardsOf("To do")).containsExactly("CRD-102")
            assertThat(robot.moves.calls).isEmpty()
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A18
    @Test
    fun anOpenQuickAddFieldSurvivesADrag() =
        runComposeUiTest {
            val robot = board()
            robot.openQuickAdd("Review", "Write docs")
            robot.dragAndDrop("CRD-101", robot.endOf("Done"))

            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-101")
            assertThat(robot.inlineText).isEqualTo("Write docs")
            assertThat(robot.showsText("Discard changes?")).isFalse()
        }

    // tests.md: mob-card-dnd-search-filter A19
    @Test
    fun draggingDownAtTheTopOfAColumnStartsNoRefresh() =
        runComposeUiTest {
            val robot = board(size = PhoneSize)
            val home = robot.grabPoint("CRD-101")
            robot.lift("CRD-101")
            robot.dragBy(Offset(0f, 600f))
            assertThat(robot.isDragging).isTrue()
            robot.advanceBy(500)
            robot.dragTo(home)
            robot.drop()

            assertThat(robot.repository.calls).containsExactly("load")
            robot.assertAlphaIsBack()
        }
}
