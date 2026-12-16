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
@Suppress("UnusedParameter")
fun dropTargetAt(
    x: Float,
    y: Float,
    board: BoardBounds,
    draggedCardId: Uuid,
): DropTarget? = TODO()

/**
 * Pixels per second: 0 outside the edge zones, rising to [maxSpeed] at the edge, negative towards the start.
 * Beyond the edge it stays at [maxSpeed].
 */
@Suppress("UnusedParameter")
fun autoScrollSpeed(
    position: Float,
    viewportSize: Float,
    edgeSize: Float,
    maxSpeed: Float,
): Float = TODO()
