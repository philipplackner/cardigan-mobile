package com.plcoding.cardiganapp.feature.boards.domain.detail

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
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
fun BoardContent.placementFor(
    cardId: Uuid,
    columnId: Uuid,
    visibleSlot: Int,
    visibleCardIds: Set<Uuid>? = null,
): CardPlacement? {
    val column = columns.firstOrNull { it.id == columnId }
    if (column == null || findCard(cardId) == null) return null

    val visible =
        column.cards
            .map { it.id }
            .filter { visibleCardIds == null || it in visibleCardIds }
    val visibleOthers = visible - cardId
    val slot = visibleSlot.coerceIn(0, visibleOthers.size)
    if (visible.indexOf(cardId) == slot) return null

    val others = column.cards.map { it.id } - cardId
    val index =
        when {
            visibleOthers.isEmpty() -> others.size
            slot == 0 -> others.indexOf(visibleOthers.first())
            else -> others.indexOf(visibleOthers[slot - 1]) + 1
        }
    val afterCardId = if (slot == 0 && visibleOthers.isNotEmpty()) null else others.getOrNull(index - 1)
    return CardPlacement(columnId, afterCardId, others.getOrNull(index), index)
}

/** The placement at the real end of the column, or null if the card is already there or unknown. */
fun BoardContent.placementAtEnd(
    cardId: Uuid,
    columnId: Uuid,
): CardPlacement? {
    val cardIds =
        columns
            .firstOrNull { it.id == columnId }
            ?.cards
            ?.map { it.id }
    if (cardIds == null || findCard(cardId) == null || cardIds.lastOrNull() == cardId) return null
    val others = cardIds - cardId
    return CardPlacement(columnId, afterCardId = others.lastOrNull(), beforeCardId = null, index = others.size)
}

/** The final position among [otherCardIds], the target column's cards without the moved one. */
fun CardPlacement.positionIn(otherCardIds: List<Uuid>): Int {
    val after = otherCardIds.indexOf(afterCardId)
    val before = otherCardIds.indexOf(beforeCardId)
    return when {
        after >= 0 -> after + 1
        before >= 0 -> before
        else -> index.coerceIn(0, otherCardIds.size)
    }
}

/** The board with [moves] applied in order. A move whose card or column is missing is skipped. */
fun BoardContent.withMoves(moves: List<CardMove>): BoardContent =
    moves.fold(this) { board, move -> board.withMove(move) }

/** The board with the server's answer. The answered cards are removed from every other column. */
fun BoardContent.withMovedCards(moved: MovedCards): BoardContent {
    val answeredIds =
        moved.cardsByColumn.values
            .flatten()
            .map { it.id }
            .toSet()
    return copy(
        columns =
            columns.map { column ->
                column.copy(
                    cards = moved.cardsByColumn[column.id] ?: column.cards.filterNot { it.id in answeredIds },
                )
            },
    )
}

private fun BoardContent.withMove(move: CardMove): BoardContent {
    val card = findCard(move.cardId)
    if (card == null || columns.none { it.id == move.placement.columnId }) return this
    return copy(
        columns =
            columns.map { column ->
                val others = column.cards.filterNot { it.id == card.id }
                if (column.id == move.placement.columnId) {
                    val position = move.placement.positionIn(others.map { it.id })
                    column.copy(cards = others.take(position) + card + others.drop(position))
                } else {
                    column.copy(cards = others)
                }
            },
    )
}

private fun BoardContent.findCard(cardId: Uuid): Card? =
    columns.firstNotNullOfOrNull { column -> column.cards.firstOrNull { it.id == cardId } }
