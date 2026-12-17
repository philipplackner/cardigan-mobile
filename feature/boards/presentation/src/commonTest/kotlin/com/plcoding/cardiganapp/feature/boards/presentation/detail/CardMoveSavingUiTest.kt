package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.numbersIn
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test

/** Acceptance tests of how dropped cards are saved: the real board screen, ViewModel and move queue over fakes. */
@OptIn(ExperimentalTestApi::class)
class CardMoveSavingUiTest {
    private val fixture = MoveFixture
    private val refreshFailed = "Couldn't refresh the board. Check your connection and try again."

    private fun failed(
        displayId: String,
        column: String,
    ) = "Couldn’t move $displayId. It’s back in $column."

    private fun stale(displayId: String) =
        "Couldn't move $displayId. The board changed on another device, so it was reloaded."

    private fun ComposeUiTest.board(content: BoardContent = fixture.board) = BoardRobot(this, content).show()

    private fun ComposeUiTest.release(gate: CompletableDeferred<Unit>) {
        gate.release()
        waitForIdle()
    }

    private val BoardRobot.loads get() = repository.calls.count { it == "load" }

    private fun BoardRobot.dropInto(
        displayId: String,
        column: String,
    ) = dragAndDrop(displayId, endOf(column))

    // tests.md: mob-card-dnd-search-filter A20
    @Test
    fun movesShowAtOnceWhileTheServerIsSlow() =
        runComposeUiTest {
            val robot = board()
            robot.moves.holdBack()
            robot.dropInto("CRD-101", "Done")
            robot.dropInto("CRD-102", "Review")

            assertThat(robot.moves.calls.size, "answered or running moves").isEqualTo(1)
            assertThat(robot.cardsOf("To do")).isEmpty()
            assertThat(robot.countOf("To do")).isEqualTo("0")
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-101")
            assertThat(robot.countOf("Done")).isEqualTo("2")
            assertThat(robot.cardsOf("Review")).containsExactly("CRD-104", "CRD-105", "CRD-102")
            assertThat(robot.countOf("Review")).isEqualTo("3")
            assertThat(robot.exists(BoardTestTags.SKELETON), "skeleton").isFalse()
            assertThat(robot.nodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)), "spinners").isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A22
    @Test
    fun theSecondMoveWaitsForTheAnswerToTheFirst() =
        runComposeUiTest {
            val robot = board()
            val first = robot.moves.holdBack()
            robot.dropInto("CRD-101", "Done")
            robot.dropInto("CRD-102", "Review")
            assertThat(
                robot.moves.calls
                    .map { it.cardId },
            ).containsExactly(fixture.alpha.id)

            release(first)
            robot.await("the second move is sent") { robot.moves.calls.size == 2 }
            assertThat(
                robot.moves.calls
                    .map { it.cardId },
            ).containsExactly(fixture.alpha.id, fixture.beta.id)
        }

    // tests.md: mob-card-dnd-search-filter A23
    @Test
    fun aFailedEarlierMoveDoesNotPushALaterOneToAWrongPlace() =
        runComposeUiTest {
            val a = card(1, "A")
            val b = card(2, "B")
            val robot = board(boardContent(column("To do", a, b), column("Done", card(3, "C"))))
            val first = robot.moves.holdBack()
            robot.moves.answers += MoveAnswer.Failed
            robot.dropInto("CRD-1", "Done")
            robot.dropInto("CRD-2", "Done")
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-3", "CRD-1", "CRD-2")

            release(first)
            robot.await("both moves are sent") { robot.moves.calls.size == 2 }
            waitForIdle()
            assertThat(
                robot.moves.calls
                    .last()
                    .cardId,
            ).isEqualTo(b.id)
            assertThat(
                robot.moves.calls
                    .last()
                    .position,
            ).isEqualTo(1)
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-3", "CRD-2")
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-1")
        }

    // tests.md: mob-card-dnd-search-filter A24
    @Test
    fun deletingAColumnWaitsForAMoveIntoIt() =
        runComposeUiTest {
            val robot = board()
            val move = robot.moves.holdBack()
            robot.dropInto("CRD-101", "Done")
            robot.deleteColumn("Done")
            assertThat(robot.repository.calls).containsExactly("load", "moveCard")

            release(move)
            robot.await("the column is deleted") { "deleteColumn" in robot.repository.calls }
            assertThat(robot.repository.calls).containsExactly("load", "moveCard", "deleteColumn")
        }

    // tests.md: mob-card-dnd-search-filter A25
    @Test
    fun theAnswerBringsCardsFromAnotherDevice() =
        runComposeUiTest {
            val robot = board()
            val done = fixture.done.copy(cards = fixture.done.cards + card(200, "From another device"))
            robot.repository.server =
                fixture.board.copy(columns = listOf(fixture.todo, fixture.doing, fixture.review, done))
            robot.dropInto("CRD-101", "Done")

            robot.await("the new card shows") { "CRD-200" in robot.cardsOf("Done") }
            assertThat(robot.cardsOf("Done")).isEqualTo(
                robot.repository.server
                    .numbersIn("Done")
                    .map { "CRD-$it" },
            )
            assertThat("CRD-101" in robot.cardsOf("Done"), "the moved card shows").isEqualTo(true)
            assertThat(robot.loads).isEqualTo(1)
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A26
    @Test
    fun aServerErrorPutsTheCardBackAndSaysSo() =
        runComposeUiTest {
            val robot = board()
            robot.moves.answers += MoveAnswer.Failed
            robot.dragAndDrop("CRD-115", robot.between("Review", "CRD-104", "CRD-105"))

            robot.await("a toast shows") {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-115", "CRD-116")
            assertThat(robot.cardsOf("Review")).containsExactly("CRD-104", "CRD-105")
            assertThat(robot.toastTexts()).containsExactly(failed("CRD-115", "In progress"))
        }

    // tests.md: mob-card-dnd-search-filter A27
    @Test
    fun onlyTheFailedMoveIsUndone() =
        runComposeUiTest {
            val robot = board()
            val first = robot.moves.holdBack()
            robot.moves.answers += MoveAnswer.Failed
            robot.dropInto("CRD-101", "Done")
            robot.dropInto("CRD-102", "Review")
            robot.repository.gates += CompletableDeferred<Unit>()
            release(first)
            robot.await("the reload runs") { robot.loads == 2 }
            waitForIdle()

            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101")
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110")
            assertThat(robot.cardsOf("Review")).containsExactly("CRD-104", "CRD-105", "CRD-102")
            assertThat(robot.toastTexts()).containsExactly(failed("CRD-101", "To do"))
        }

    // tests.md: mob-card-dnd-search-filter A28
    @Test
    fun aMoveRejectedAsOutOfRangeReloadsTheBoardAndThenSaysSo() =
        runComposeUiTest {
            val robot = board()
            robot.moves.answers += MoveAnswer.Stale
            val reload = CompletableDeferred<Unit>().also { robot.repository.gates += it }
            robot.dropInto("CRD-115", "Review")
            robot.await("the reload runs") { robot.loads == 2 }
            waitForIdle()
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-115", "CRD-116")
            assertThat(robot.toasts.messages, "toasts during the reload").isEmpty()
            val doing = fixture.doing.copy(cards = fixture.doing.cards + card(300, "From another device"))
            robot.repository.server =
                fixture.board.copy(columns = listOf(fixture.todo, doing, fixture.review, fixture.done))

            release(reload)
            robot.await("a toast shows") {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()
            assertThat(robot.toastTexts()).containsExactly(stale("CRD-115"))
            assertThat(robot.loads).isEqualTo(2)
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-115", "CRD-116", "CRD-300")
            assertThat(robot.cardsOf("Review")).containsExactly("CRD-104", "CRD-105")
        }

    // tests.md: mob-card-dnd-search-filter A29
    @Test
    fun aDeletedTargetColumnIsGoneAfterTheReload() =
        runComposeUiTest {
            val robot = board()
            robot.repository.server =
                fixture.board.copy(columns = listOf(fixture.todo, fixture.doing, fixture.done))
            robot.dropInto("CRD-115", "Review")

            robot.await("a toast shows") {
                robot.toasts.messages
                    .isNotEmpty()
            }
            robot.await("Review is gone") { "Review" !in robot.columnNames() }
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-115", "CRD-116")
            assertThat(robot.toastTexts()).containsExactly(stale("CRD-115"))
        }

    // tests.md: mob-card-dnd-search-filter A88
    @Test
    fun theToastNamesTheColumnAsItIsCalledNow() =
        runComposeUiTest {
            val doing = column("Doing", fixture.tokenCache, fixture.sync)
            val robot = board(boardContent(doing, fixture.review))
            val load = CompletableDeferred<Unit>().also { robot.repository.gates += it }
            robot.repository.server = boardContent(doing.copy(name = "In progress"), fixture.review)
            robot.moves.answers += MoveAnswer.Failed
            robot.pullToRefresh("Review")
            robot.await("the refresh runs") { robot.loads == 2 }

            robot.dropInto("CRD-115", "Review")
            assertThat(robot.moves.calls, "moves during the refresh").isEmpty()
            release(load)

            robot.await("a toast shows") {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()
            assertThat(robot.toastTexts()).containsExactly(failed("CRD-115", "In progress"))
        }

    // tests.md: mob-card-dnd-search-filter A89
    @Test
    fun aRejectedMoveWhoseReloadFailsShowsOnlyTheRefreshError() =
        runComposeUiTest {
            val robot = board()
            robot.moves.answers += MoveAnswer.Stale
            robot.repository.loadResults += Result.Error(BoardLoadError.Failed)
            robot.dropInto("CRD-115", "Review")

            robot.await("a toast shows") {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-115", "CRD-116")
            assertThat(robot.toastTexts()).containsExactly(refreshFailed)
        }

    // tests.md: mob-card-dnd-search-filter A30
    @Test
    fun aLostResponseCorrectsItself() =
        runComposeUiTest {
            val robot = board()
            robot.moves.answers += MoveAnswer.LostResponse
            robot.dropInto("CRD-115", "Review")

            robot.await("the board is reloaded") { robot.loads == 2 }
            robot.await("the card shows in Review") { "CRD-115" in robot.cardsOf("Review") }
            waitForIdle()
            assertThat(robot.toastTexts()).containsExactly(failed("CRD-115", "In progress"))
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-116")
            assertThat(robot.moves.calls.size).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A31
    @Test
    fun theReloadWaitsForTheOtherMoves() =
        runComposeUiTest {
            val robot = board()
            val gates = List(3) { robot.moves.holdBack() }
            robot.moves.answers += MoveAnswer.Failed
            robot.dropInto("CRD-101", "Done")
            robot.dropInto("CRD-102", "Done")
            robot.dropInto("CRD-115", "Review")

            gates.forEachIndexed { i, gate ->
                robot.await("move ${i + 1} is sent") { robot.moves.calls.size == i + 1 }
                waitForIdle()
                assertThat(robot.loads, "loads before answer ${i + 1}").isEqualTo(1)
                release(gate)
            }
            robot.await("the board is reloaded") { robot.loads == 2 }
            waitForIdle()
            assertThat(robot.repository.calls).containsExactly("load", "moveCard", "moveCard", "moveCard", "load")
        }

    // tests.md: mob-card-dnd-search-filter A32
    @Test
    fun aLaterMoveOfTheSameCardHidesTheFirstFailure() =
        runComposeUiTest {
            val robot = board()
            val gates = List(2) { robot.moves.holdBack() }
            robot.moves.answers += MoveAnswer.Failed
            robot.dropInto("CRD-101", "Review")
            robot.dropInto("CRD-101", "Done")

            release(gates[0])
            robot.await("the second move is sent") { robot.moves.calls.size == 2 }
            waitForIdle()
            assertThat(robot.cardsOf("Done"), "Done after the failure").containsExactly("CRD-110", "CRD-101")
            assertThat(robot.cardsOf("To do"), "To do after the failure").containsExactly("CRD-102")

            release(gates[1])
            robot.await("the board is reloaded") { robot.loads == 2 }
            waitForIdle()
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-110", "CRD-101")
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A33
    @Test
    fun whenBothMovesOfACardFailOneToastNamesTheFirstColumn() =
        runComposeUiTest {
            val robot = board()
            val first = robot.moves.holdBack()
            repeat(2) { robot.moves.answers += MoveAnswer.Failed }
            robot.dropInto("CRD-101", "Review")
            robot.dropInto("CRD-101", "Done")

            release(first)
            robot.await("a toast shows") {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()
            assertThat(robot.moves.calls.size).isEqualTo(2)
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101", "CRD-102")
            assertThat(robot.toastTexts()).containsExactly(failed("CRD-101", "To do"))
        }
}
