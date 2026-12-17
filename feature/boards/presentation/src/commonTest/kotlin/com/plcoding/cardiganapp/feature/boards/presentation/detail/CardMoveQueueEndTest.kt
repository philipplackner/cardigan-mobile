package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.BoardSaveError
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.failedToast
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.staleToast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vectors: a move sent while the delete runs, the delete waiting for the running move, a result that
 * arrives after the delete, held results released too late or twice, a cancelled delete that keeps the board
 * locked, and everything that can still be running when the user signs out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CardMoveQueueEndTest {
    private val deleted: EmptyResult<BoardSaveError> = Result.Success(Unit)
    private val deleteFailed: EmptyResult<BoardSaveError> =
        Result.Error(BoardSaveError.Network(DataError.Network.NO_INTERNET))

    /** The user's delete of one board, answered by the test. */
    private class Delete(
        val setup: QueueSetup,
        private val boardId: Uuid,
    ) {
        private val answer = CompletableDeferred<EmptyResult<BoardSaveError>>()
        lateinit var caller: Deferred<EmptyResult<BoardSaveError>>
            private set
        var started = false
            private set
        var toastsAtReturn: List<String>? = null
            private set

        fun start(test: TestScope): Delete {
            caller =
                // Unconfined, like the main-immediate scope of the delete dialog's ViewModel.
                test.async(UnconfinedTestDispatcher(test.testScheduler)) {
                    val result =
                        setup.queue.deleteBoard(boardId) {
                            started = true
                            answer.await()
                        }
                    toastsAtReturn = setup.shownToasts
                    result
                }
            test.runCurrent()
            return this
        }

        fun answer(
            test: TestScope,
            result: EmptyResult<BoardSaveError>,
        ) {
            answer.complete(result)
            test.runCurrent()
        }
    }

    /** A left board with a running move of CRD-115 that will get [answer], and a waiting move of CRD-101. */
    private inner class DeleteCase(
        private val test: TestScope,
        private val answer: MoveAnswer,
    ) {
        val setup = QueueSetup(test)
        private val gate = setup.moves.holdBack()
        val delete: Delete

        init {
            setup.collectEvents(test)
            setup.moves.answers += answer
            val fixture = setup.fixture
            setup.queue.enqueue(move(setup.board, fixture.tokenCache, fixture.doing, fixture.review))
            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            test.runCurrent()
            delete = Delete(setup, setup.boardId).start(test)
            assertThat(delete.started, "$answer: the delete starts at once").isTrue()
            assertQuiet("the delete runs")
        }

        fun answerMove() {
            gate.release()
            test.runCurrent()
        }

        fun assertQuiet(name: String) {
            assertThat(setup.moves.calls.size, "$answer, $name: calls").isEqualTo(1)
            assertThat(setup.shownToasts, "$answer, $name: toasts").isEmpty()
            assertThat(setup.boardList.refreshCalls, "$answer, $name: list refreshes").isEqualTo(0)
        }
    }

    private val answers = listOf(MoveAnswer.Applied, MoveAnswer.Failed, MoveAnswer.Stale, MoveAnswer.BoardNotFound)

    // tests.md: mob-card-dnd-search-filter C21
    @Test
    fun aSuccessfulDeleteDropsMovesAndResults() =
        runTest {
            for (answer in answers) {
                for (duringDelete in listOf(true, false)) {
                    val case = DeleteCase(this, answer)
                    if (duringDelete) {
                        case.answerMove()
                        case.assertQuiet("answered during the delete")
                        case.delete.answer(this, deleted)
                    } else {
                        case.delete.answer(this, deleted)
                        case.answerMove()
                    }

                    case.assertQuiet("deleted, during: $duringDelete")
                    assertThat(case.setup.events, "$answer, during: $duringDelete: events").isEmpty()
                    assertThat(
                        case.setup.queue
                            .waiting(case.setup.boardId),
                        "$answer: waiting",
                    ).isEmpty()
                    assertThat(
                        case.delete.caller
                            .await(),
                    ).isEqualTo(deleted)
                }
            }
        }

    private fun assertHandled(
        case: DeleteCase,
        answer: MoveAnswer,
        name: String,
    ) {
        val setup = case.setup
        val expectedToasts =
            when (answer) {
                MoveAnswer.Failed -> listOf(failedToast("CRD-115", "In progress"))
                MoveAnswer.Stale, MoveAnswer.BoardNotFound -> listOf(staleToast("CRD-115"))
                else -> emptyList()
            }
        val sentCards =
            listOf(setup.fixture.tokenCache.id) +
                if (answer == MoveAnswer.BoardNotFound) emptyList() else listOf(setup.fixture.alpha.id)
        assertThat(
            setup.moves.calls
                .map { it.cardId },
            "$name: sent",
        ).isEqualTo(sentCards)
        assertThat(setup.shownToasts, "$name: toasts").isEqualTo(expectedToasts)
        assertThat(setup.boardList.refreshCalls, "$name: list refreshes")
            .isEqualTo(if (answer == MoveAnswer.Applied) 0 else 1)
        val firstEvent = setup.events.first()
        val handled =
            when (answer) {
                MoveAnswer.Applied -> firstEvent is CardMoveEvent.Confirmed
                MoveAnswer.BoardNotFound -> firstEvent is CardMoveEvent.BoardGone
                else -> firstEvent is CardMoveEvent.Undone
            }
        assertThat(handled, "$name: first event $firstEvent").isTrue()
        assertThat(setup.events.size, "$name: one event per answer").isEqualTo(sentCards.size)
        assertThat(setup.queue.waiting(setup.boardId), "$name: waiting").isEmpty()
    }

    // tests.md: mob-card-dnd-search-filter C21
    @Test
    fun aFailedDeleteHandlesTheHeldResultOnce() =
        runTest {
            for (answer in answers) {
                val case = DeleteCase(this, answer)
                case.answerMove()
                case.assertQuiet("answered during the delete")
                assertThat(case.setup.events, "$answer: held back").isEmpty()

                case.delete.answer(this, deleteFailed)

                assertHandled(case, answer, "$answer during a failed delete")
                assertThat(
                    case.delete.caller
                        .await(),
                ).isEqualTo(deleteFailed)
                if (answer == MoveAnswer.Failed) {
                    assertThat(case.delete.toastsAtReturn, "toasts when deleteBoard returns")
                        .isEqualTo(listOf(failedToast("CRD-115", "In progress")))
                }
            }
        }

    // tests.md: mob-card-dnd-search-filter C21
    @Test
    fun aResultAfterAFailedDeleteIsHandledAsUsual() =
        runTest {
            for (answer in answers) {
                val case = DeleteCase(this, answer)
                case.delete.answer(this, deleteFailed)
                case.assertQuiet("the first move still runs")
                assertThat(
                    case.delete.caller
                        .await(),
                ).isEqualTo(deleteFailed)

                case.answerMove()

                assertHandled(case, answer, "$answer after a failed delete")
            }
        }

    // tests.md: mob-card-dnd-search-filter C21
    @Test
    fun aDeleteDoesNotHoldUpAnotherBoard() =
        runTest {
            val other = OtherBoard()
            val setup = QueueSetup(this, other.content)
            Delete(setup, setup.boardId).start(this).also { delete ->
                setup.moves.answers += MoveAnswer.Failed
                setup.queue.enqueue(other.moveFirst())
                runCurrent()

                assertThat(setup.callsOf(other.id).size).isEqualTo(1)
                assertThat(setup.shownToasts).containsExactly(failedToast("RAY-1", "Open"))
                delete.answer(this, deleted)
            }
        }

    // Signs out with every kind of unfinished work, then lets all of it end.
    private fun TestScope.assertSignOutForgetsEverything(listReloads: Boolean) {
        val name = "list reload works: $listReloads"
        val others = listOf("TWO", "TRE", "FOR", "FIV").map { OtherBoard(it) }
        val (deleting, reported, leftStale) = others
        val leftGone = others.last()
        val setup = QueueSetup(this, *others.map { it.content }.toTypedArray())
        val queue = setup.queue
        val fixture = setup.fixture
        setup.collectEvents(this)
        val refresh = CompletableDeferred<Unit>().also { setup.boardList.gate = it }
        if (!listReloads) setup.boardList.refreshResult = Result.Error(DataError.Network.NO_INTERNET)
        setup.moves.answers +=
            listOf(
                MoveAnswer.Failed,
                MoveAnswer.Failed,
                MoveAnswer.Stale,
                MoveAnswer.Stale,
                MoveAnswer.BoardNotFound,
            )
        val oldMove = setup.moves.holdBack()
        queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
        queue.enqueue(move(setup.board, fixture.beta, fixture.todo, fixture.done))
        val heldMove = setup.moves.holdBack()
        queue.enqueue(deleting.moveFirst())
        val delete = Delete(setup, deleting.id).start(this)
        heldMove.release()
        val attachment = queue.attach(reported.id)
        listOf(reported, leftStale, leftGone).forEach { queue.enqueue(it.moveFirst()) }
        runCurrent()
        assertThat(setup.boardList.refreshCalls, "$name: the left boards reload the list").isEqualTo(1)
        val eventsBefore = setup.events.toList()

        queue.clear()
        (listOf(setup.boardId) + others.map { it.id }).forEach { id ->
            assertThat(queue.waiting(id), "$name: waiting after clear").isEmpty()
        }
        queue.confirm(setup.board)
        val newGate = setup.moves.holdBack()
        val newMove = move(setup.board, fixture.tokenCache, fixture.doing, fixture.review)
        queue.enqueue(newMove)
        runCurrent()
        assertThat(setup.callsOf(setup.boardId).map { it.cardId }, "$name: sent beside the old move")
            .containsExactly(fixture.alpha.id, fixture.tokenCache.id)

        oldMove.release()
        runCurrent()
        delete.answer(this, deleteFailed)
        attachment.reloadFinished(ReloadOutcome.Loaded)
        refresh.release()
        runCurrent()

        assertThat(delete.caller.isCompleted, "$name: the delete's caller gets its answer").isTrue()
        assertThat(setup.shownToasts, "$name: toasts").isEmpty()
        assertThat(setup.events, "$name: events").isEqualTo(eventsBefore)
        assertThat(setup.boardList.refreshCalls, "$name: list refreshes").isEqualTo(1)
        assertThat(queue.waiting(setup.boardId), "$name: the new move waits").containsExactly(newMove)

        newGate.release()
        runCurrent()
        assertThat(queue.waiting(setup.boardId), "$name: the new move is answered").isEmpty()
        assertThat(setup.callsOf(setup.boardId).size, "$name: the old waiting move is never sent").isEqualTo(2)
    }

    // tests.md: mob-card-dnd-search-filter C22
    @Test
    fun clearForgetsEverythingWhenTheListReloadWorks() = runTest { assertSignOutForgetsEverything(listReloads = true) }

    // tests.md: mob-card-dnd-search-filter C22
    @Test
    fun clearForgetsEverythingWhenTheListReloadFails() = runTest { assertSignOutForgetsEverything(listReloads = false) }

    // tests.md: mob-card-dnd-search-filter C22
    @Test
    fun theCallerOfARunningDeleteGetsItsResultAfterClear() =
        runTest {
            for (result in listOf(deleted, deleteFailed)) {
                val setup = QueueSetup(this)
                val delete = Delete(setup, setup.boardId).start(this)

                setup.queue.clear()
                delete.answer(this, result)

                assertThat(delete.caller.await()).isEqualTo(result)
            }
        }

    // tests.md: mob-card-dnd-search-filter C61
    @Test
    fun awaitDeleteWaitsForARunningDelete() =
        runTest {
            for ((result, expected) in listOf(deleted to true, deleteFailed to false)) {
                val setup = QueueSetup(this)
                val delete = Delete(setup, setup.boardId).start(this)
                val callers = List(2) { async { setup.queue.awaitDelete(setup.boardId) } }
                runCurrent()
                assertThat(callers.any { it.isCompleted }, "waits for the delete").isFalse()

                delete.answer(this, result)

                assertThat(callers.map { it.await() }).containsExactly(expected, expected)
            }
        }

    // tests.md: mob-card-dnd-search-filter C61
    @Test
    fun awaitDeleteKnowsEarlierDeletes() =
        runTest {
            val setup = QueueSetup(this)
            val queue = setup.queue
            assertThat(queue.awaitDelete(setup.boardId), "no delete so far").isFalse()

            Delete(setup, setup.boardId).start(this).answer(this, deleteFailed)
            assertThat(queue.awaitDelete(setup.boardId), "after a failed delete").isFalse()

            val second = Delete(setup, setup.boardId).start(this)
            val waiting = async { queue.awaitDelete(setup.boardId) }
            runCurrent()
            assertThat(waiting.isCompleted, "waits for the second delete").isFalse()
            second.answer(this, deleted)
            assertThat(waiting.await(), "the second delete worked").isTrue()

            repeat(2) { assertThat(queue.awaitDelete(setup.boardId), "asked again").isTrue() }
            queue.clear()
            assertThat(queue.awaitDelete(setup.boardId), "after clear").isFalse()
        }

    // tests.md: mob-card-dnd-search-filter C61
    @Test
    fun awaitDeleteIgnoresTheDeleteOfAnotherBoard() =
        runTest {
            val other = OtherBoard()
            val setup = QueueSetup(this, other.content)
            val delete = Delete(setup, other.id).start(this)

            assertThat(setup.queue.awaitDelete(setup.boardId)).isFalse()
            delete.answer(this, deleted)
        }

    // tests.md: mob-card-dnd-search-filter C62
    @Test
    fun aCancelledDeleteCountsAsFailed() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            val gates = List(2) { setup.moves.holdBack() }
            setup.moves.answers += MoveAnswer.Failed
            setup.queue.enqueue(move(setup.board, fixture.tokenCache, fixture.doing, fixture.review))
            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            val caller =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    setup.queue.deleteBoard<BoardSaveError>(setup.boardId) { awaitCancellation() }
                }
            runCurrent()
            val awaiting = async { setup.queue.awaitDelete(setup.boardId) }
            gates[0].release()
            runCurrent()
            assertThat(setup.shownToasts, "held back during the delete").isEmpty()
            assertThat(setup.moves.calls.size, "calls during the delete").isEqualTo(1)

            caller.cancel()
            runCurrent()

            assertThat(caller.isCancelled).isTrue()
            assertThat(setup.shownToasts).containsExactly(failedToast("CRD-115", "In progress"))
            assertThat(
                setup.moves.calls
                    .map { it.cardId },
            ).containsExactly(fixture.tokenCache.id, fixture.alpha.id)
            assertThat(awaiting.await()).isFalse()
            assertThat(setup.boardList.refreshCalls, "refreshes before the last move is answered").isEqualTo(0)
            gates[1].release()
            runCurrent()
            assertThat(setup.boardList.refreshCalls, "refreshes after the last move").isEqualTo(1)
            assertThat(setup.shownToasts).containsExactly(failedToast("CRD-115", "In progress"))

            val next = Delete(setup, setup.boardId).start(this)
            next.answer(this, deleted)
            assertThat(next.caller.await()).isEqualTo(deleted)
        }
}
