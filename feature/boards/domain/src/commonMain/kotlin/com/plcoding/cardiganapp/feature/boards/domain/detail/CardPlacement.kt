package com.plcoding.cardiganapp.feature.boards.domain.detail

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import kotlin.uuid.Uuid

/** Where a card goes: after [afterCardId], else before [beforeCardId], else at [index]. */
data class CardPlacement(
    val columnId: Uuid,
    val afterCardId: Uuid?,
    val beforeCardId: Uuid?,
    val index: Int,
)

/** [fromColumnName] is the name at the drop. It is only used if the queue doesn't know the column. */
data class CardMove(
    val id: Uuid,
    val boardId: Uuid,
    val cardId: Uuid,
    val displayId: String,
    val fromColumnId: Uuid,
    val fromColumnName: String,
    val placement: CardPlacement,
)

/**
 * The placement for dropping [cardId] into [columnId] at [visibleSlot], or null if nothing changes.
 * [visibleSlot] counts the column's visible cards without the dragged one: 0 is above the first.
 * [visibleCardIds] is null when no filter is active.
 */
@Suppress("UnusedParameter")
fun BoardContent.placementFor(
    cardId: Uuid,
    columnId: Uuid,
    visibleSlot: Int,
    visibleCardIds: Set<Uuid>? = null,
): CardPlacement? = TODO()

/** The placement at the real end of the column, or null if the card is already there or unknown. */
@Suppress("UnusedParameter")
fun BoardContent.placementAtEnd(
    cardId: Uuid,
    columnId: Uuid,
): CardPlacement? = TODO()

/** The final position among [otherCardIds], the target column's cards without the moved one. */
@Suppress("UnusedParameter")
fun CardPlacement.positionIn(otherCardIds: List<Uuid>): Int = TODO()

/** The board with [moves] applied in order. A move whose card or column is missing is skipped. */
@Suppress("UnusedParameter")
fun BoardContent.withMoves(moves: List<CardMove>): BoardContent = TODO()

/** The board with the server's answer. The answered cards are removed from every other column. */
@Suppress("UnusedParameter")
fun BoardContent.withMovedCards(moved: MovedCards): BoardContent = TODO()
