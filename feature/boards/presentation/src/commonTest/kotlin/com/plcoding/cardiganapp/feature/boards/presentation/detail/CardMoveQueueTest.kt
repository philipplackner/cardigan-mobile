package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.failedToast
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.staleToast
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors: positions from the drop instead of the confirmed order, one lock for all boards, a move
 * that has become pointless, a target the confirmed board doesn't know, a cancelled or failing block that
 * keeps the lock, a message shown too early or twice, a chain of moves of one card, a renamed column.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CardMoveQueueTest {
    // tests.md: mob-card-dnd-search-filter C12
    @Test
    fun positionsUseTheLatestConfirmedOrderWithoutABoardScreen() =
        runTest {
            val cards = (1L..10L).map { card(it) }
            val first = card(11)
            val added = card(12, "From another device")
            val todo = column("To do", *cards.toTypedArray())
            val done = column("Done", first)
            val setup = QueueSetup(this, content = boardContent(todo, done))
            val queue = setup.queue
            val gates = cards.map { setup.moves.holdBack() }
            setup.moves.answers +=
                MoveAnswer.Returned(
                    MovedCards(mapOf(todo.id to cards.drop(1), done.id to listOf(added, first, cards.first()))),
                )
            val moves =
                cards.mapIndexed { i, card ->
                    move(setup.board, card, todo, done, after = cards.getOrNull(i - 1) ?: first, index = i + 1)
                }

            moves.forEach(queue::enqueue)
            runCurrent()

            gates.forEachIndexed { i, gate ->
                assertThat(queue.waiting(setup.boardId), "waiting after $i answers").isEqualTo(moves.drop(i))
                assertThat(setup.moves.calls.size, "calls after $i answers").isEqualTo(i + 1)
                gate.release()
                runCurrent()
            }
            assertThat(queue.waiting(setup.boardId)).isEmpty()
            assertThat(
                setup.moves.calls
                    .map { it.cardId },
            ).isEqualTo(cards.map { it.id })
            assertThat(
                setup.moves.calls
                    .map { it.position },
            ).isEqualTo(listOf(1) + (3..11))
            assertThat(setup.moves.mostAtOnce).isEqualTo(1)
            assertThat(setup.shownToasts).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter C13
    @Test
    fun boardsDoNotWaitForEachOther() =
        runTest {
            val other = OtherBoard()
            val setup = QueueSetup(this, other.content)
            val fixture = setup.fixture
            repeat(2) { setup.moves.holdBack() }
            val onFirst = move(setup.board, fixture.alpha, fixture.todo, fixture.done)
            val onSecond = other.moveFirst()

            setup.queue.enqueue(onFirst)
            runCurrent()
            setup.queue.enqueue(onSecond)
            runCurrent()

            assertThat(
                setup.moves.calls
                    .map { it.boardId },
            ).containsExactly(setup.boardId, other.id)
            assertThat(setup.queue.waiting(setup.boardId)).containsExactly(onFirst)
            assertThat(setup.queue.waiting(other.id)).containsExactly(onSecond)
        }

    // tests.md: mob-card-dnd-search-filter C14
    @Test
    fun aMoveThatHasBecomePointlessIsNotSent() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            setup.collectEvents(this)
            val gate = setup.moves.holdBack()
            setup.moves.answers += MoveAnswer.Failed
            val there = move(setup.board, fixture.alpha, fixture.todo, fixture.done)
            val back =
                move(
                    setup.board,
                    fixture.alpha,
                    fixture.done,
                    fixture.todo,
                    after = null,
                    before = fixture.beta,
                )

            setup.queue.enqueue(there)
            setup.queue.enqueue(back)
            gate.release()
            runCurrent()

            assertThat(setup.moves.calls.size).isEqualTo(1)
            assertThat(setup.events.size).isEqualTo(2)
            assertThat(setup.events[0]).isEqualTo(CardMoveEvent.Undone(setup.boardId, there))
            val confirmed = setup.events[1] as CardMoveEvent.Confirmed
            assertThat(confirmed.move.id).isEqualTo(back.id)
            assertThat(confirmed.moved).isNull()
            assertThat(setup.queue.waiting(setup.boardId)).isEmpty()
            assertThat(setup.shownToasts).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter C15
    @Test
    fun aTargetMissingFromTheConfirmedBoardIsSentWithTheStoredIndex() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            setup.queue.confirm(
                setup.board.copy(
                    columns =
                        setup.board.columns
                            .filterNot { it.id == fixture.review.id },
                ),
            )

            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.review, index = 2))
            runCurrent()

            val call =
                setup.moves.calls
                    .single()
            assertThat(call.columnId).isEqualTo(fixture.review.id)
            assertThat(call.position).isEqualTo(2)
        }

    private class BlockFailed : Exception()

    // tests.md: mob-card-dnd-search-filter C16
    @Test
    fun movesAndOtherWorkShareOneLineAlsoAfterTrouble() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            val gate = setup.moves.holdBack()
            val callsAtConfirm = mutableListOf<Int>()
            backgroundScope.launch {
                setup.queue.events.collect {
                    if (it is CardMoveEvent.Confirmed) callsAtConfirm += setup.moves.calls.size
                }
            }
            runCurrent()
            val ran = mutableListOf<String>()
            var caught: BlockFailed? = null

            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            runCurrent()
            val cancelled = launch { setup.queue.inOrder(setup.boardId) { ran += "cancelled block" } }
            runCurrent()
            launch {
                try {
                    setup.queue.inOrder(setup.boardId) {
                        ran += "failing block after ${setup.moves.calls.size} calls"
                        throw BlockFailed()
                    }
                } catch (e: BlockFailed) {
                    caught = e
                }
            }
            runCurrent()
            val result =
                async {
                    setup.queue.inOrder(setup.boardId) {
                        ran += "last block after ${setup.moves.calls.size} calls"
                        7
                    }
                }
            runCurrent()
            setup.queue.enqueue(move(setup.board, fixture.beta, fixture.todo, fixture.done))
            runCurrent()
            assertThat(ran, "before the first answer").isEmpty()

            cancelled.cancel()
            runCurrent()
            gate.release()
            runCurrent()

            assertThat(ran).containsExactly("failing block after 1 calls", "last block after 1 calls")
            assertThat(caught).isNotNull()
            assertThat(result.await()).isEqualTo(7)
            assertThat(
                setup.moves.calls
                    .map { it.cardId },
            ).containsExactly(fixture.alpha.id, fixture.beta.id)
            assertThat(callsAtConfirm).containsExactly(1, 2)
        }

    private fun TestScope.oneMove(answer: MoveAnswer): QueueSetup {
        val setup = QueueSetup(this)
        setup.collectEvents(this)
        setup.moves.answers += answer
        return setup
    }

    private fun QueueSetup.tokenCacheToReview() = move(board, fixture.tokenCache, fixture.doing, fixture.review)

    // tests.md: mob-card-dnd-search-filter C17
    @Test
    fun aSuccessIsConfirmedWithTheAnswerAndNoMessage() =
        runTest {
            val setup = oneMove(MoveAnswer.Applied)
            val fixture = setup.fixture
            setup.attached(onScreen = true)
            val move = setup.tokenCacheToReview()

            setup.queue.enqueue(move)
            runCurrent()

            val answer =
                MovedCards(
                    mapOf(
                        fixture.doing.id to listOf(fixture.sync),
                        fixture.review.id to listOf(fixture.c104, fixture.c105, fixture.tokenCache),
                    ),
                )
            assertThat(setup.events).containsExactly(CardMoveEvent.Confirmed(setup.boardId, move, answer))
            assertThat(setup.shownToasts).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter C17
    @Test
    fun aFailureIsShownAtOnceAndOnlyOnce() =
        runTest {
            val setup = oneMove(MoveAnswer.Failed)
            val attachment = setup.attached(onScreen = true)
            val move = setup.tokenCacheToReview()

            setup.queue.enqueue(move)
            runCurrent()
            assertThat(setup.events).containsExactly(CardMoveEvent.Undone(setup.boardId, move))
            assertThat(setup.shownToasts).containsExactly(failedToast("CRD-115", "In progress"))

            attachment.reloadFinished(ReloadOutcome.Loaded)
            runCurrent()
            assertThat(setup.shownToasts).containsExactly(failedToast("CRD-115", "In progress"))
        }

    // tests.md: mob-card-dnd-search-filter C17
    @Test
    fun aRejectionIsShownOnceAfterTheReload() =
        runTest {
            val setup = oneMove(MoveAnswer.Stale)
            val attachment = setup.attached(onScreen = true)
            val move = setup.tokenCacheToReview()

            setup.queue.enqueue(move)
            runCurrent()
            assertThat(setup.events).containsExactly(CardMoveEvent.Undone(setup.boardId, move))
            assertThat(setup.shownToasts, "before the reload").isEmpty()

            repeat(2) {
                attachment.reloadFinished(ReloadOutcome.Loaded)
                runCurrent()
                assertThat(setup.shownToasts, "after reload ${it + 1}").containsExactly(staleToast("CRD-115"))
            }

            setup.moves.answers += MoveAnswer.Failed
            setup.queue.enqueue(move(setup.board, setup.fixture.alpha, setup.fixture.todo, setup.fixture.done))
            runCurrent()
            attachment.reloadFinished(ReloadOutcome.Loaded)
            runCurrent()
            assertThat(setup.shownToasts, "after the reload of a later failure")
                .containsExactly(staleToast("CRD-115"), failedToast("CRD-101", "To do"))
        }

    // Moves one card from "To do" to "Review", "Done" and "In progress", one step per answer, all waiting together.
    private fun TestScope.chain(vararg answers: MoveAnswer): QueueSetup {
        val setup = QueueSetup(this)
        val fixture = setup.fixture
        setup.collectEvents(this)
        val attachment = setup.attached(onScreen = true)
        val gate = setup.moves.holdBack()
        setup.moves.answers += answers
        val stops: List<Column> = listOf(fixture.todo, fixture.review, fixture.done, fixture.doing)
        answers.indices.forEach { i ->
            setup.queue.enqueue(move(setup.board, fixture.alpha, stops[i], stops[i + 1]))
        }
        gate.release()
        runCurrent()
        assertThat(setup.moves.calls.size, "moves sent").isEqualTo(answers.size)
        attachment.reloadFinished(ReloadOutcome.Loaded)
        runCurrent()
        return setup
    }

    private val QueueSetup.lastUndoneFrom get() =
        events
            .filterIsInstance<CardMoveEvent.Undone>()
            .last()
            .move.fromColumnId

    // tests.md: mob-card-dnd-search-filter C18
    @Test
    fun theMessageNamesTheColumnOfTheLastSuccess() =
        runTest {
            assertThat(chain(MoveAnswer.Applied, MoveAnswer.Failed).shownToasts, "ok, failed")
                .containsExactly(failedToast("CRD-101", "Review"))
            assertThat(
                chain(MoveAnswer.Failed, MoveAnswer.Applied, MoveAnswer.Failed).shownToasts,
                "failed, ok, failed",
            ).containsExactly(failedToast("CRD-101", "Done"))
        }

    // tests.md: mob-card-dnd-search-filter C18
    @Test
    fun onlyTheLastFailureOfAChainShows() =
        runTest {
            assertThat(chain(MoveAnswer.Stale, MoveAnswer.Failed).shownToasts, "stale, failed")
                .containsExactly(failedToast("CRD-101", "To do"))
            assertThat(chain(MoveAnswer.Failed, MoveAnswer.Stale).shownToasts, "failed, stale")
                .containsExactly(staleToast("CRD-101"))
            assertThat(
                chain(MoveAnswer.Failed, MoveAnswer.Failed, MoveAnswer.Failed).shownToasts,
                "failed, failed, failed",
            ).containsExactly(failedToast("CRD-101", "To do"))
        }

    // tests.md: mob-card-dnd-search-filter C18
    @Test
    fun aRejectionFollowedByASuccessShowsNothing() =
        runTest {
            assertThat(chain(MoveAnswer.Stale, MoveAnswer.Applied).shownToasts).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter C18
    @Test
    fun aRejectionAfterASuccessIsUndoneToTheColumnOfThatSuccess() =
        runTest {
            val afterOne = chain(MoveAnswer.Applied, MoveAnswer.Stale)
            assertThat(afterOne.shownToasts).containsExactly(staleToast("CRD-101"))
            assertThat(afterOne.lastUndoneFrom).isEqualTo(afterOne.fixture.review.id)

            val afterTwo = chain(MoveAnswer.Failed, MoveAnswer.Applied, MoveAnswer.Stale)
            assertThat(afterTwo.shownToasts).containsExactly(staleToast("CRD-101"))
            assertThat(afterTwo.lastUndoneFrom).isEqualTo(afterTwo.fixture.done.id)
        }

    // tests.md: mob-card-dnd-search-filter C18
    @Test
    fun aWaitingMoveOfAnotherCardHidesNothing() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            setup.attached(onScreen = true)
            val gates = List(2) { setup.moves.holdBack() }
            setup.moves.answers += MoveAnswer.Failed

            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.review))
            setup.queue.enqueue(move(setup.board, fixture.beta, fixture.todo, fixture.review))
            gates.first().release()
            runCurrent()

            assertThat(
                setup.queue
                    .waiting(setup.boardId)
                    .map { it.cardId },
            ).containsExactly(fixture.beta.id)
            assertThat(setup.shownToasts).containsExactly(failedToast("CRD-101", "To do"))
        }

    private class RenameCase(
        test: TestScope,
        confirmed: Boolean = true,
    ) {
        val card: Card = card(115, "Token cache")
        val doing = column("Doing", card, card(116))
        val review = column("Review", card(104))
        val done = column("Done")
        val setup = QueueSetup(test, confirmed = confirmed, content = boardContent(doing, review, done))
        val renamed =
            setup.board.copy(columns = listOf(doing.copy(name = "In progress"), review, done))
        val withoutColumn = setup.board.copy(columns = listOf(review, done))
        private val attachments = List(2) { setup.attached(onScreen = it == 0) }

        fun closeAll() = attachments.forEach { it.close() }
    }

    private fun TestScope.nameAfter(
        confirmed: Boolean = true,
        meanwhile: RenameCase.() -> Unit,
    ): List<String> {
        val case = RenameCase(this, confirmed)
        val gate =
            case.setup.moves
                .holdBack()
        case.setup.moves.answers += MoveAnswer.Failed
        case.setup.queue
            .enqueue(move(case.setup.board, case.card, case.doing, case.review))
        runCurrent()
        assertThat(case.setup.moves.calls.size, "the move is running").isEqualTo(1)
        case.meanwhile()
        gate.release()
        runCurrent()
        return case.setup.shownToasts
    }

    // tests.md: mob-card-dnd-search-filter C58
    @Test
    fun aFailureUsesTheLatestKnownColumnName() =
        runTest {
            assertThat(nameAfter { setup.queue.confirm(renamed) }, "renamed")
                .containsExactly(failedToast("CRD-115", "In progress"))
            assertThat(
                nameAfter {
                    setup.queue.confirm(renamed)
                    closeAll()
                },
                "renamed, then closed",
            ).containsExactly(failedToast("CRD-115", "In progress"))
        }

    // tests.md: mob-card-dnd-search-filter C58
    @Test
    fun aFailureFallsBackToTheNameAtTheDrop() =
        runTest {
            assertThat(nameAfter { setup.queue.confirm(withoutColumn) }, "column gone")
                .containsExactly(failedToast("CRD-115", "Doing"))
            assertThat(nameAfter(confirmed = false) {}, "never confirmed")
                .containsExactly(failedToast("CRD-115", "Doing"))
        }

    // tests.md: mob-card-dnd-search-filter C58
    @Test
    fun aChainUsesTheLatestNameOfItsFirstColumn() =
        runTest {
            val case = RenameCase(this)
            val queue = case.setup.queue
            val gates =
                List(2) {
                    case.setup.moves
                        .holdBack()
                }
            repeat(2) { case.setup.moves.answers += MoveAnswer.Failed }
            queue.enqueue(move(case.setup.board, case.card, case.doing, case.review))
            queue.enqueue(move(case.setup.board, case.card, case.review, case.done))

            gates[0].release()
            runCurrent()
            queue.confirm(case.renamed)
            gates[1].release()
            runCurrent()

            assertThat(case.setup.shownToasts).containsExactly(failedToast("CRD-115", "In progress"))
        }
}
