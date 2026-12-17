package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.BoardSaveError
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors: a failure that was already followed by its reload causing another reload later, a drop after
 * the user deleted the board.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CardMoveQueueSettledTest {
    // adversary: mob-card-dnd-search-filter card-moves > Reload after a failed move ("lead to one reload")
    @Test
    fun aFailureReloadsTheListOnlyOnceAlsoWhenTheBoardIsOpenedLater() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            setup.moves.answers += MoveAnswer.Failed
            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            runCurrent()
            assertThat(setup.boardList.refreshCalls, "after the failure").isEqualTo(1)

            val attachment = setup.attached(onScreen = true)
            setup.queue.enqueue(move(setup.board, fixture.beta, fixture.todo, fixture.done))
            runCurrent()
            attachment.close()
            runCurrent()

            assertThat(setup.moves.calls.size, "moves sent").isEqualTo(2)
            assertThat(setup.boardList.refreshCalls, "after a later success").isEqualTo(1)
        }

    // adversary: mob-card-dnd-search-filter card-moves > Moves of a deleted board
    @Test
    fun aDropAfterTheUserDeletedTheBoardIsNotSent() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            setup.queue.deleteBoard<BoardSaveError>(setup.boardId) { Result.Success(Unit) }

            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            runCurrent()

            assertThat(setup.moves.calls).isEmpty()
            assertThat(setup.queue.waiting(setup.boardId)).isEmpty()
            assertThat(setup.shownToasts).isEmpty()
        }
}
