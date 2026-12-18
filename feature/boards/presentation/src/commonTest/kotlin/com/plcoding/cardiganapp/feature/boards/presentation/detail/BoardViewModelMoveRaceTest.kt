package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.lifecycle.ViewModelStore
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.BoardSaveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.BOARD_GONE_TOAST
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardMoveRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeLabelSource
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.REFRESH_FAILED_TOAST
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.cardMoveQueue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.described
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.failedToast
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.numbersIn
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.staleToast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors: a pull to refresh that runs, or waits in line, around a card move: it brings a new order, a
 * card that another device moved, a missing board or an error. And a board that is opened again while a
 * rejected move still waits for its reload.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelMoveRaceTest : BoardViewModelTestBase() {
    private val fixture = MoveFixture

    private inner class Setup(
        private val test: TestScope,
    ) {
        val server = FakeBoardDetailRepository(fixture.board)
        val moves = FakeCardMoveRepository(server)
        val toasts = FakeToastController()
        val boardList = FakeBoardRepository(emptyList())
        val queue =
            cardMoveQueue(moves, toasts, test.backgroundScope + UnconfinedTestDispatcher(test.testScheduler), boardList)
        private val store = ViewModelStore()
        val shownToasts: List<String> get() = toasts.described()

        fun open(): BoardViewModel {
            val viewModel =
                BoardViewModel(server, FakeCardCreateRepository(server), FakeLabelSource(), toasts, handle(), queue)
            store.put("board", viewModel)
            viewModel.onAction(BoardAction.OnScreenChange(true))
            test.runCurrent()
            return viewModel
        }

        fun leave() {
            store.clear()
            test.runCurrent()
        }

        fun holdNextLoad() = CompletableDeferred<Unit>().also { server.gates += it }

        fun release(gate: CompletableDeferred<Unit>) {
            gate.release()
            test.runCurrent()
        }
    }

    private fun BoardViewModel.refresh() = onAction(BoardAction.Refresh(fixture.todo.id))

    private fun BoardViewModel.dropAlphaAtTheEndOf(column: Column) =
        onAction(BoardAction.MoveCard(fixture.alpha.id, column.id, Int.MAX_VALUE))

    private fun BoardContent.changed(
        column: Column,
        change: (Column) -> Column,
    ) = copy(columns = columns.map { if (it.id == column.id) change(it) else it })

    // adversary: mob-card-dnd-search-filter card-moves > Moves are saved in drop order ("as confirmed at that moment")
    @Test
    fun aMoveIsSentWithItsPositionInTheOrderOfTheRefreshBeforeIt() =
        runTest {
            val setup = Setup(this)
            val viewModel = setup.open()
            val added = card(200, "From another device")
            setup.server.server = fixture.board.changed(fixture.done) { it.copy(cards = listOf(added) + it.cards) }
            val refresh = setup.holdNextLoad()
            viewModel.refresh()

            viewModel.dropAlphaAtTheEndOf(fixture.done)
            setup.release(refresh)

            assertThat(
                setup.moves.calls
                    .single()
                    .position,
            ).isEqualTo(2)
            assertThat(viewModel.board.numbersIn("Done")).containsExactly(200L, 110L, 101L)
        }

    // adversary: mob-card-dnd-search-filter card-moves > Failed move is undone ("the column the card is back in")
    @Test
    fun theToastNamesTheColumnTheCardIsReallyBackIn() =
        runTest {
            val setup = Setup(this)
            val viewModel = setup.open()
            setup.server.server =
                fixture.board
                    .changed(fixture.todo) { it.copy(cards = it.cards - fixture.alpha) }
                    .changed(fixture.review) { it.copy(cards = it.cards + fixture.alpha) }
            val refresh = setup.holdNextLoad()
            setup.moves.answers += MoveAnswer.Failed
            viewModel.refresh()

            viewModel.dropAlphaAtTheEndOf(fixture.done)
            setup.release(refresh)

            assertThat(viewModel.board.numbersIn("Review"), "the card is back in Review")
                .containsExactly(104L, 105L, 101L)
            assertThat(setup.shownToasts).containsExactly(failedToast("CRD-101", "Review"))
        }

    // A move that is rejected after the board was left and opened again. The first load then ends as scripted.
    private fun TestScope.openedAgainBeforeARejection(load: Result<BoardContent, BoardLoadError>?): Setup {
        val setup = Setup(this)
        val move = setup.moves.holdBack()
        setup.moves.answers += MoveAnswer.Stale
        setup.open().dropAlphaAtTheEndOf(fixture.done)
        setup.leave()
        setup.open()
        load?.let { setup.server.loadResults += it }
        assertThat(setup.server.calls, "the load waits for the move").containsExactly("load", "moveCard")

        setup.release(move)
        assertThat(setup.server.calls, "one load after the rejection").containsExactly("load", "moveCard", "load")
        return setup
    }

    // adversary: mob-card-dnd-search-filter card-moves > Move rejected because the board changed
    @Test
    fun theFirstLoadOfAReopenedBoardIsTheReloadAfterARejection() =
        runTest {
            val loaded = openedAgainBeforeARejection(load = null)
            assertThat(loaded.shownToasts, "loaded").containsExactly(staleToast("CRD-101"))
            loaded.leave()
            assertThat(loaded.boardList.refreshCalls, "loaded: list refreshes").isEqualTo(0)

            val failed = openedAgainBeforeARejection(Result.Error(BoardLoadError.Failed))
            assertThat(failed.shownToasts, "load failed").containsExactly(REFRESH_FAILED_TOAST)
        }

    // adversary: mob-card-dnd-search-filter board-view > Missing board ("with only the toast"), design 3 > Reload
    @Test
    fun aReopenedBoardThatIsMissingShowsOnlyThatItIsGone() =
        runTest {
            val setup = openedAgainBeforeARejection(Result.Error(BoardLoadError.BoardNotFound))
            assertThat(setup.shownToasts).containsExactly(BOARD_GONE_TOAST)

            setup.leave()
            assertThat(setup.shownToasts, "after the board view closed").containsExactly(BOARD_GONE_TOAST)
        }

    // adversary: mob-card-dnd-search-filter card-moves > Board gone after leaving (scenario "Back to the covered board")
    @Test
    fun aRefreshBehindTheMoveDoesNotReportACoveredBoardAgain() =
        runTest {
            val setup = Setup(this)
            val viewModel = setup.open()
            val events = events(viewModel)
            val move = setup.moves.holdBack()
            setup.moves.answers += MoveAnswer.BoardNotFound
            setup.server.loadResults += Result.Error(BoardLoadError.BoardNotFound)
            viewModel.dropAlphaAtTheEndOf(fixture.done)
            viewModel.refresh()
            viewModel.onAction(BoardAction.OnScreenChange(false))

            setup.release(move)
            assertThat(setup.shownToasts, "toasts while covered").containsExactly(staleToast("CRD-101"))
            assertThat(events.withoutFocus, "events while covered").isEmpty()

            viewModel.onAction(BoardAction.OnScreenChange(true))
            runCurrent()
            assertThat(events.withoutFocus, "events after the return").containsExactly(BoardEvent.BoardMissing)
            assertThat(setup.shownToasts, "toasts after the return")
                .containsExactly(staleToast("CRD-101"), BOARD_GONE_TOAST)
        }

    // adversary: mob-card-dnd-search-filter card-moves > Moves of a deleted board ("a reload that was running")
    @Test
    fun aRunningRefreshThatFailsAfterTheUsersDeleteShowsNothing() =
        runTest {
            val setup = Setup(this)
            val viewModel = setup.open()
            val refresh = setup.holdNextLoad()
            setup.server.loadResults += Result.Error(BoardLoadError.Failed)
            viewModel.refresh()
            runCurrent()

            setup.queue.deleteBoard<BoardSaveError>(fixture.board.board.id) { Result.Success(Unit) }
            setup.release(refresh)

            assertThat(setup.shownToasts).isEmpty()
        }
}
