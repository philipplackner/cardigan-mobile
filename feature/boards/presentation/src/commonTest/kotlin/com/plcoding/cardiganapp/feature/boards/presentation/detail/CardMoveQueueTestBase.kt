package com.plcoding.cardiganapp.feature.boards.presentation.detail

import com.plcoding.cardiganapp.core.domain.board.Board
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.core.domain.board.displayId
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMove
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardPlacement
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardMoveRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.cardMoveQueue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.described
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.uuid.Uuid

/** A queue with everything around it. Create one per case, so cases of a table don't see each other. */
@OptIn(ExperimentalCoroutinesApi::class)
class QueueSetup(
    test: TestScope,
    vararg otherBoards: BoardContent,
    confirmed: Boolean = true,
    content: BoardContent? = null,
) {
    val fixture = MoveFixture
    val board = content ?: fixture.board
    val boardId: Uuid = board.board.id
    val server = FakeBoardDetailRepository(board)
    val moves = FakeCardMoveRepository(server, *otherBoards.map { FakeBoardDetailRepository(it) }.toTypedArray())
    val toasts = FakeToastController()
    val boardList = FakeBoardRepository(emptyList())
    val queue =
        cardMoveQueue(moves, toasts, test.backgroundScope + UnconfinedTestDispatcher(test.testScheduler), boardList)
    val events = mutableListOf<CardMoveEvent>()

    init {
        if (confirmed) (listOf(board) + otherBoards).forEach(queue::confirm)
    }

    fun collectEvents(test: TestScope) {
        test.backgroundScope.launch(UnconfinedTestDispatcher(test.testScheduler)) {
            queue.events.collect { events += it }
        }
    }

    fun callsOf(boardId: Uuid) = moves.calls.filter { it.boardId == boardId }

    fun attached(onScreen: Boolean): BoardAttachment = queue.attach(boardId).also { it.isOnScreen = onScreen }

    val shownToasts: List<String> get() = toasts.described()
}

/** A move of [card] from [from] to [to], by default to its end, with the names and order shown in [board]. */
fun move(
    board: BoardContent,
    card: Card,
    from: Column,
    to: Column,
    after: Card? = to.cards.lastOrNull(),
    before: Card? = null,
    index: Int = after?.let { to.cards.indexOf(it) + 1 } ?: 0,
) = CardMove(
    id = Uuid.random(),
    boardId = board.board.id,
    cardId = card.id,
    displayId = card.displayId(board.board.key),
    fromColumnId = from.id,
    fromColumnName = from.name,
    placement = CardPlacement(to.id, after?.id, before?.id, index),
)

/** Another board with two cards in "Open" and one in "Closed". */
class OtherBoard(
    key: String = "RAY",
) {
    val first = card(1, "First")
    val second = card(2, "Second")
    val open = column("Open", first, second)
    val closed = column("Closed", card(3, "Third"))
    val content = boardContent(open, closed).copy(board = Board(Uuid.random(), "Board $key", key))
    val id: Uuid = content.board.id

    fun moveFirst() = move(content, first, open, closed)

    fun moveSecond() = move(content, second, open, closed)
}

fun CompletableDeferred<Unit>.release() {
    complete(Unit)
}
