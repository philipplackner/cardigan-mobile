package com.plcoding.cardiganapp.feature.boards.presentation.detail

import kotlin.uuid.Uuid

/** A column's horizontal range and its visible cards, top to bottom. */
data class ColumnBounds(
    val columnId: Uuid,
    val left: Float,
    val right: Float,
    val cards: List<CardBounds>,
)

data class CardBounds(
    val cardId: Uuid,
    val top: Float,
    val bottom: Float,
)

/** The board's visible area, origin 0, 0, with the columns laid out in it. */
data class BoardBounds(
    val width: Float,
    val height: Float,
    val columns: List<ColumnBounds>,
)

data class DropTarget(
    val columnId: Uuid,
    val visibleSlot: Int,
)

/**
 * Null outside the board's visible area and outside every column's left..right range. The column's own
 * height doesn't matter. The dragged card is ignored when slots are counted.
 */
fun dropTargetAt(
    x: Float,
    y: Float,
    board: BoardBounds,
    draggedCardId: Uuid,
): DropTarget? {
    if (x !in 0f..board.width || y !in 0f..board.height) return null
    val column = board.columns.firstOrNull { x in it.left..it.right } ?: return null
    val slot = column.cards.count { it.cardId != draggedCardId && (it.top + it.bottom) / 2 <= y }
    return DropTarget(column.columnId, slot)
}

/**
 * Pixels per second: 0 outside the edge zones, rising to [maxSpeed] at the edge, negative towards the start.
 * Beyond the edge it stays at [maxSpeed]. The edges are [startInset] and [endInset] inside the viewport, so
 * a display cutout doesn't cover the zones.
 */
fun autoScrollSpeed(
    position: Float,
    viewportSize: Float,
    edgeSize: Float,
    maxSpeed: Float,
    startInset: Float = 0f,
    endInset: Float = 0f,
): Float {
    val towardsStart = ((startInset + edgeSize - position) / edgeSize).coerceIn(0f, 1f)
    val towardsEnd = ((position - (viewportSize - endInset - edgeSize)) / edgeSize).coerceIn(0f, 1f)
    return maxSpeed * (towardsEnd - towardsStart)
}
