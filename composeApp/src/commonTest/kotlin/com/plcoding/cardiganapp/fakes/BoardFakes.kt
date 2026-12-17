package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.data.detail.NotConnectedBoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import kotlinx.coroutines.CompletableDeferred
import kotlin.uuid.Uuid

/** Loads [server], unless a scripted result is queued. A queued gate holds the next load back. */
class StableBoardDetailRepository(
    var server: BoardContent,
) : BoardDetailRepository by NotConnectedBoardDetailRepository {
    var loads = 0
        private set
    val loadResults = ArrayDeque<Result<BoardContent, BoardLoadError>>()
    val gates = ArrayDeque<CompletableDeferred<Unit>>()

    /** Holds the next load back until the returned gate completes. */
    fun holdBack(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { gates += it }

    override suspend fun loadBoard(boardId: Uuid): Result<BoardContent, BoardLoadError> {
        loads++
        gates.removeFirstOrNull()?.await()
        return loadResults.removeFirstOrNull() ?: Result.Success(server)
    }
}

/**
 * Moves cards to the end of another column on the server of [boards], the only move the app tests make; any
 * other position is rejected. Each call takes the next entry of [answers] when it arrives and runs it when it
 * answers. An error leaves the server as it was; null or no entry moves the card.
 */
class FakeCardMoveRepository(
    private val boards: StableBoardDetailRepository,
) : CardMoveRepository {
    /** The IDs of the cards to move, in the order of the calls. */
    val movedCards = mutableListOf<Uuid>()
    val answers = ArrayDeque<() -> CardMoveError?>()
    private val gates = ArrayDeque<CompletableDeferred<Unit>>()

    /** Holds the next call back until the returned gate completes. */
    fun holdBack(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { gates += it }

    override suspend fun moveCard(
        boardId: Uuid,
        cardId: Uuid,
        columnId: Uuid,
        position: Int,
    ): Result<MovedCards, CardMoveError> {
        movedCards += cardId
        val answer = answers.removeFirstOrNull()
        gates.removeFirstOrNull()?.await()
        val error = answer?.invoke()
        return if (error != null) Result.Error(error) else moveToEnd(cardId, columnId, position)
    }

    private fun moveToEnd(
        cardId: Uuid,
        columnId: Uuid,
        position: Int,
    ): Result<MovedCards, CardMoveError> {
        val before = boards.server.columns
        val card = before.flatMap { it.cards }.single { it.id == cardId }
        if (position !=
            before
                .single { it.id == columnId }
                .cards.size
        ) {
            return Result.Error(CardMoveError.Stale)
        }
        val after =
            before.map { column ->
                val rest = column.cards - card
                column.copy(cards = if (column.id == columnId) rest + card else rest)
            }
        boards.server = boards.server.copy(columns = after)
        return Result.Success(MovedCards((after - before.toSet()).associate { it.id to it.cards }))
    }
}

class FixedLabelSource(
    private val labels: List<Label>,
) : LabelSource {
    override suspend fun labels(): Result<List<Label>, DataError> = Result.Success(labels)
}
