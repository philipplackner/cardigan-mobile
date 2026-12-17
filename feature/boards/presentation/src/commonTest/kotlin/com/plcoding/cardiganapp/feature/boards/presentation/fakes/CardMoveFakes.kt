package com.plcoding.cardiganapp.feature.boards.presentation.fakes

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import com.plcoding.cardiganapp.feature.boards.presentation.detail.CardMoveQueue
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardListReloader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlin.uuid.Uuid

/** What the server does with the next move. */
sealed interface MoveAnswer {
    /** Moves the card, as without a scripted answer. */
    data object Applied : MoveAnswer

    /** Fails and leaves the server as it was. */
    data class Rejected(
        val error: CardMoveError,
    ) : MoveAnswer

    /** Moves the card, but the app only sees a failure. */
    data object LostResponse : MoveAnswer

    /** Answers with [moved] and takes over its columns. */
    data class Returned(
        val moved: MovedCards,
    ) : MoveAnswer

    companion object {
        val Failed = Rejected(CardMoveError.Failed)
        val Stale = Rejected(CardMoveError.Stale)
        val BoardNotFound = Rejected(CardMoveError.BoardNotFound)
    }
}

/**
 * Moves cards on the server of the board with the called ID in [boards]. Also adds "moveCard" to that
 * board's calls, so a test can read the order against other writes. Each call takes the next entry of
 * [answers] and [gates] when it arrives; a gate holds the call back until it completes.
 */
class FakeCardMoveRepository(
    private vararg val boards: FakeBoardDetailRepository,
) : CardMoveRepository {
    data class Call(
        val boardId: Uuid,
        val cardId: Uuid,
        val columnId: Uuid,
        val position: Int,
    )

    val calls = mutableListOf<Call>()
    val answers = ArrayDeque<MoveAnswer>()
    val gates = ArrayDeque<CompletableDeferred<Unit>>()

    /** The highest number of calls of one board that ran at the same time. */
    var mostAtOnce = 0
        private set
    private val running = mutableListOf<Uuid>()

    /** Runs inside the call, right before the result is returned. */
    var beforeAnswer: (() -> Unit)? = null

    /** Holds the next call back until the returned gate completes. */
    fun holdBack(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { gates += it }

    override suspend fun moveCard(
        boardId: Uuid,
        cardId: Uuid,
        columnId: Uuid,
        position: Int,
    ): Result<MovedCards, CardMoveError> {
        val board = boards.single { it.server.board.id == boardId }
        val call = Call(boardId, cardId, columnId, position)
        calls += call
        board.calls += MOVE_CARD
        val answer = answers.removeFirstOrNull() ?: MoveAnswer.Applied
        running += boardId
        mostAtOnce = maxOf(mostAtOnce, running.count { it == boardId })
        try {
            gates.removeFirstOrNull()?.await()
        } finally {
            running -= boardId
        }
        val result = board.answer(answer, call)
        beforeAnswer?.invoke()
        return result
    }

    private fun FakeBoardDetailRepository.answer(
        answer: MoveAnswer,
        call: Call,
    ): Result<MovedCards, CardMoveError> =
        when (answer) {
            MoveAnswer.Applied -> {
                move(call)
            }

            is MoveAnswer.Rejected -> {
                Result.Error(answer.error)
            }

            MoveAnswer.LostResponse -> {
                move(call)
                Result.Error(CardMoveError.Failed)
            }

            is MoveAnswer.Returned -> {
                server =
                    server.copy(
                        columns =
                            server.columns.map { column ->
                                column.copy(cards = answer.moved.cardsByColumn[column.id] ?: column.cards)
                            },
                    )
                Result.Success(answer.moved)
            }
        }

    private fun FakeBoardDetailRepository.move(call: Call): Result<MovedCards, CardMoveError> {
        val source = server.columns.firstOrNull { column -> column.cards.any { it.id == call.cardId } }
        val target = server.columns.firstOrNull { it.id == call.columnId }
        val others = target?.cards?.filterNot { it.id == call.cardId }
        if (source == null || others == null || call.position !in 0..others.size) {
            return Result.Error(CardMoveError.Stale)
        }
        val card = source.cards.single { it.id == call.cardId }
        server = server.moved(card.id, target.id, others.toMutableList().apply { add(call.position, card) })
        return Result.Success(
            MovedCards(
                server.columns
                    .filter { it.id == source.id || it.id == target.id }
                    .associate { it.id to it.cards },
            ),
        )
    }

    private fun BoardContent.moved(
        cardId: Uuid,
        targetId: Uuid,
        targetCards: List<Card>,
    ) = copy(
        columns =
            columns.map { column ->
                column.copy(
                    cards = if (column.id == targetId) targetCards else column.cards.filterNot { it.id == cardId },
                )
            },
    )

    companion object {
        const val MOVE_CARD = "moveCard"
    }
}

/** A real queue over the fakes. [scope] must run on the test's main dispatcher. */
fun cardMoveQueue(
    moves: FakeCardMoveRepository,
    toasts: FakeToastController,
    scope: CoroutineScope,
    boardList: FakeBoardRepository = FakeBoardRepository(emptyList()),
) = CardMoveQueue(moves, toasts, BoardListReloader(boardList, scope), scope)

/** Each error toast as its string key and arguments, in order. Fails on a toast of another kind. */
fun FakeToastController.described(): List<String> =
    messages.map { message ->
        check(message.type == ToastType.Error) { "unexpected success toast" }
        val text = message.text as UiText.Resource
        listOf(text.id.key, *text.args).joinToString("|")
    }

fun failedToast(
    displayId: String,
    columnName: String,
) = "board_view_move_card_failed|$displayId|$columnName"

fun staleToast(displayId: String) = "board_view_move_card_stale|$displayId"

const val REFRESH_FAILED_TOAST = "board_view_refresh_failed"
const val BOARD_GONE_TOAST = "board_view_board_gone"

/** Fixture M of tests.md: the board of the move tests. */
object MoveFixture {
    val alpha = card(101, "Alpha")
    val beta = card(102, "Beta")
    val tokenCache = card(115, "Token cache")
    val sync = card(116, "Sync")
    val c104 = card(104)
    val c105 = card(105)
    val c110 = card(110)
    val todo = column("To do", alpha, beta)
    val doing = column("In progress", tokenCache, sync)
    val review = column("Review", c104, c105)
    val done = column("Done", c110)
    val board = boardContent(todo, doing, review, done)
}

/** The numbers of the cards in the column called [name], top to bottom. */
fun BoardContent.numbersIn(name: String): List<Long> =
    columns
        .single { it.name == name }
        .cards
        .map { it.number }
