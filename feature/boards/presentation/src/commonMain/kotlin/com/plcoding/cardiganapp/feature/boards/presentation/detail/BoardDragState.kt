package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.toSize
import com.plcoding.cardiganapp.core.designsystem.components.board.ScrollHintDirection
import com.plcoding.cardiganapp.core.domain.board.Card
import kotlin.uuid.Uuid

/** The running card drag, in strip coordinates. Not saved: a recreated strip starts without a drag. */
@Stable
internal class BoardDragState {
    /** The lifted card, or null when no drag is running. */
    var card: Card? by mutableStateOf(null)
        private set

    var pointer: Offset by mutableStateOf(Offset.Zero)

    /** Where the pointer holds the card, from the card's top left corner. */
    var grabOffset: Offset by mutableStateOf(Offset.Zero)
        private set

    /** The lifted card's tile in its column, for the size of the overlay. */
    var tile: Rect by mutableStateOf(Rect.Zero)
        private set

    /** Where the card lands if it is dropped now, or null if it would go back. */
    var target: DropTarget? by mutableStateOf(null)
        private set

    /** The start and the width of the drop line, or null without a target. */
    var line: DropLine? by mutableStateOf(null)
        private set

    /** The side the board can still scroll to while the pointer is near that edge. */
    var hint: ScrollHintDirection? by mutableStateOf(null)
        private set

    /** The strip itself. Positions are read from the coordinates when needed, so they are never outdated. */
    var strip: LayoutCoordinates? = null
    private val columns = mutableMapOf<Uuid, ColumnLayout>()

    fun register(
        columnId: Uuid,
        layout: ColumnLayout,
    ) {
        columns[columnId] = layout
    }

    fun unregister(
        columnId: Uuid,
        layout: ColumnLayout,
    ) {
        if (columns[columnId] === layout) columns.remove(columnId)
    }

    /** The card whose visible part is at [position]. */
    fun cardAt(position: Offset): Uuid? {
        val strip = strip ?: return null
        return columns.values.firstNotNullOfOrNull { column ->
            column
                .tiles()
                .firstOrNull { (_, tile) -> position in strip.localBoundingBoxOf(tile) }
                ?.first
        }
    }

    fun lift(
        card: Card,
        position: Offset,
    ) {
        val strip = strip ?: return
        val coordinates =
            columns.values.firstNotNullOfOrNull { column ->
                column
                    .tiles()
                    .firstOrNull { (id, _) -> id == card.id }
                    ?.second
            } ?: return
        tile = strip.boundsOf(coordinates)
        pointer = position
        grabOffset = position - tile.topLeft
        this.card = card
        updateTarget(lineGap = 0f)
    }

    fun end() {
        card = null
        target = null
        line = null
        hint = null
    }

    /** Scrolls the strip and the column under the pointer by one frame of [seconds]. */
    fun autoScroll(
        seconds: Float,
        limits: AutoScrollLimits,
        stripState: LazyListState,
        isRtl: Boolean,
    ) {
        val size = strip?.size?.toSize() ?: return
        val toTheRight =
            autoScrollSpeed(
                position = pointer.x,
                viewportSize = size.width,
                edgeSize = limits.edgeSize,
                maxSpeed = limits.maxSpeed,
                startInset = limits.leftInset,
                endInset = limits.rightInset,
            )
        val canScrollRight = if (isRtl) stripState.canScrollBackward else stripState.canScrollForward
        val canScrollLeft = if (isRtl) stripState.canScrollForward else stripState.canScrollBackward
        hint =
            when {
                toTheRight > 0 && canScrollRight -> ScrollHintDirection.Right
                toTheRight < 0 && canScrollLeft -> ScrollHintDirection.Left
                else -> null
            }
        if (hint != null) stripState.dispatchRawDelta((if (isRtl) -toTheRight else toTheRight) * seconds)

        val down = autoScrollSpeed(pointer.y, size.height, limits.edgeSize, limits.maxSpeed)
        if (down != 0f) columnAtPointer()?.scroll?.dispatchRawDelta(down * seconds)
    }

    /** Reads the target and the line from the current layout. [lineGap] is the space between two cards. */
    fun updateTarget(lineGap: Float) {
        val card = card ?: return
        target = dropTargetAt(pointer.x, pointer.y, bounds(), card.id)
        line = target?.let { lineFor(it, card.id, lineGap) }
    }

    private fun columnAtPointer(): ColumnLayout? {
        val strip = strip ?: return null
        return columns.values.firstOrNull { layout ->
            layout.column?.takeIf { it.isAttached }?.let {
                val bounds = strip.boundsOf(it)
                pointer.x in bounds.left..bounds.right
            } ?: false
        }
    }

    private fun bounds(): BoardBounds {
        val strip = strip ?: return BoardBounds(0f, 0f, emptyList())
        val size = strip.size.toSize()
        return BoardBounds(
            width = size.width,
            height = size.height,
            columns =
                columns.mapNotNull { (id, layout) ->
                    val column = layout.column?.takeIf { it.isAttached } ?: return@mapNotNull null
                    val bounds = strip.boundsOf(column)
                    ColumnBounds(
                        columnId = id,
                        left = bounds.left,
                        right = bounds.right,
                        cards =
                            layout.tiles().map { (cardId, tile) ->
                                strip.boundsOf(tile).let { CardBounds(cardId, it.top, it.bottom) }
                            },
                    )
                },
        )
    }

    // Centered in the gap above the card that follows, or below the last one. Never over the column's header.
    private fun lineFor(
        target: DropTarget,
        draggedId: Uuid,
        gap: Float,
    ): DropLine? {
        val strip = strip ?: return null
        val layout = columns[target.columnId] ?: return null
        val list =
            layout.list
                ?.takeIf { it.isAttached }
                ?.let { strip.boundsOf(it) } ?: return null
        val others =
            layout
                .tiles()
                .filter { (id, _) -> id != draggedId }
                .map { (_, tile) -> strip.boundsOf(tile) }
        val center =
            when {
                others.isEmpty() -> list.top - gap / 2
                target.visibleSlot < others.size -> others[target.visibleSlot].top - gap / 2
                else -> others.last().bottom + gap / 2
            }
        return DropLine(Offset(list.left, center.coerceIn(list.top - gap / 2, list.bottom + gap / 2)), list.width)
    }

    private fun LayoutCoordinates.boundsOf(other: LayoutCoordinates): Rect =
        Rect(localPositionOf(other, Offset.Zero), other.size.toSize())
}

/** The drop line's vertical center at its left end, and its width. */
internal data class DropLine(
    val start: Offset,
    val width: Float,
)

/**
 * How near the edge auto-scroll starts, in px, and its speed at the edge, in px per second. [leftInset] and
 * [rightInset] are the parts of the strip under a display cutout or a system bar, in px.
 */
internal class AutoScrollLimits(
    val edgeSize: Float,
    val maxSpeed: Float,
    val leftInset: Float,
    val rightInset: Float,
)

/** Where a composed column and its tiles are. */
internal class ColumnLayout(
    val scroll: ScrollState,
) {
    var column: LayoutCoordinates? = null

    /** The visible part of the card list, without the header. */
    var list: LayoutCoordinates? = null

    /** The column's visible cards, top to bottom. */
    var cardIds: List<Uuid> = emptyList()
    private val tiles = mutableMapOf<Uuid, LayoutCoordinates>()

    fun place(
        cardId: Uuid,
        coordinates: LayoutCoordinates,
    ) {
        tiles[cardId] = coordinates
    }

    fun tiles(): List<Pair<Uuid, LayoutCoordinates>> =
        cardIds.mapNotNull { id -> tiles[id]?.takeIf { it.isAttached }?.let { id to it } }
}

/** The layout of one column, known to this drag state while the column is composed. */
@Composable
internal fun BoardDragState.rememberColumnLayout(
    columnId: Uuid,
    cards: List<Card>,
    scroll: ScrollState,
): ColumnLayout {
    val layout = remember(this, columnId, scroll) { ColumnLayout(scroll) }
    SideEffect { layout.cardIds = cards.map { it.id } }
    DisposableEffect(this, columnId, layout) {
        register(columnId, layout)
        onDispose { unregister(columnId, layout) }
    }
    return layout
}
