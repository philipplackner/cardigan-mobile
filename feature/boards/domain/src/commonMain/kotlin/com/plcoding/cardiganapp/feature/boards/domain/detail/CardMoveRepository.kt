package com.plcoding.cardiganapp.feature.boards.domain.detail

import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlin.uuid.Uuid

/** Moves cards. Every call waits for the server. */
interface CardMoveRepository {
    /** Moves the card to the final [position] and returns the cards of the affected columns, in order. */
    suspend fun moveCard(
        boardId: Uuid,
        cardId: Uuid,
        columnId: Uuid,
        position: Int,
    ): Result<MovedCards, CardMoveError>
}

/** All cards of the source and the target column, by column ID. */
data class MovedCards(
    val cardsByColumn: Map<Uuid, List<Card>>,
)
