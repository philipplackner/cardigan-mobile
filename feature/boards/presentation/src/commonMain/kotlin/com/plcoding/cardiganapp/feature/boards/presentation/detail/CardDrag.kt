package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.plcoding.cardiganapp.core.designsystem.components.board.AutoScrollHint
import com.plcoding.cardiganapp.core.designsystem.components.board.DropIndicator
import com.plcoding.cardiganapp.core.designsystem.components.board.ScrollHintDirection
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.label.Label
import kotlin.uuid.Uuid

private val AutoScrollEdge = 56.dp
private val AutoScrollMaxSpeed = 900.dp

private val LiftedExtraWidth = 16.dp
private const val NANOS_PER_SECOND = 1_000_000_000f

/**
 * Lifts a card on a long press (touch, stylus) or once the pressed mouse has moved, and reports a drop
 * over a column to [onDrop]. It sits on the strip, so the drag goes on when the card's column leaves the
 * composition, and it consumes in the Initial pass, so nothing below scrolls or clicks during a drag.
 */
@Composable
internal fun Modifier.cardDrag(
    dragState: BoardDragState,
    board: BoardContent,
    onDrop: (cardId: Uuid, target: DropTarget) -> Unit,
): Modifier {
    val currentBoard by rememberUpdatedState(board)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val haptics = LocalHapticFeedback.current
    return pointerInput(dragState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val cardId = dragState.cardAt(down.position) ?: return@awaitEachGesture
            val position = awaitLift(down) ?: return@awaitEachGesture
            val card = currentBoard.findCard(cardId) ?: return@awaitEachGesture
            dragState.lift(card, position)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            awaitDrop(down.id, dragState)?.let { currentOnDrop(cardId, it) }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitLift(down: PointerInputChange): Offset? =
    if (down.type == PointerType.Mouse) awaitMouseDrag(down) else awaitLongPress(down)

// Returns the target of a drop, or null if there is none or the drag was interrupted.
private suspend fun AwaitPointerEventScope.awaitDrop(
    pointerId: PointerId,
    dragState: BoardDragState,
): DropTarget? =
    try {
        val isDropped = trackPointer(pointerId, dragState)
        dragState.updateTarget(lineGap = 0f)
        dragState.target.takeIf { isDropped }
    } finally {
        dragState.end()
    }

private fun BoardContent.findCard(cardId: Uuid): Card? =
    columns.firstNotNullOfOrNull { column -> column.cards.firstOrNull { it.id == cardId } }

// The position where the long press fired, or null if the pointer moved, went up or was taken before.
private suspend fun AwaitPointerEventScope.awaitLongPress(down: PointerInputChange): Offset? {
    var position = down.position
    val cancelled =
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var isPending = true
            while (isPending) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == down.id }
                // The tile consumes the down itself, so only later changes count as taken.
                isPending = change != null && change.pressed && event.changes.size == 1 &&
                    !(change.previousPressed && change.isConsumed) &&
                    (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                position = change?.position ?: position
            }
        }
    return position.takeIf { cancelled == null }
}

private suspend fun AwaitPointerEventScope.awaitMouseDrag(down: PointerInputChange): Offset? {
    if (!currentEvent.buttons.isPrimaryPressed) return null
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
        if (change == null || !change.pressed) return null
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            change.consume()
            return change.position
        }
    }
}

// why: the system's cancel arrives as a consumed up, and a drag ended by a rotation swallows the rest.
private suspend fun AwaitPointerEventScope.trackPointer(
    pointerId: PointerId,
    dragState: BoardDragState,
): Boolean {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == pointerId }
        if (change == null || change.isConsumed) return false
        event.changes.forEach { it.consume() }
        if (dragState.card != null) dragState.pointer = change.position
        if (!change.pressed) return dragState.card != null
    }
}

/** Auto-scrolls and updates the target on every frame, and ends the drag when it is interrupted. */
@Composable
internal fun CardDragEffects(
    dragState: BoardDragState,
    stripState: LazyListState,
    board: BoardContent,
    insets: PaddingValues,
) {
    val density = LocalDensity.current
    val lineGap =
        with(density) {
            AppTheme.space.s8
                .toPx()
        }
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val leftInset = insets.calculateLeftPadding(layoutDirection)
    val rightInset = insets.calculateRightPadding(layoutDirection)
    val isDragging = dragState.card != null
    LaunchedEffect(isDragging, density, isRtl, leftInset, rightInset) {
        if (!isDragging) return@LaunchedEffect
        val limits =
            with(density) {
                AutoScrollLimits(
                    edgeSize = AutoScrollEdge.toPx(),
                    maxSpeed = AutoScrollMaxSpeed.toPx(),
                    leftInset = leftInset.toPx(),
                    rightInset = rightInset.toPx(),
                )
            }
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                dragState.autoScroll((now - last) / NANOS_PER_SECOND, limits, stripState, isRtl)
                dragState.updateTarget(lineGap)
                last = now
            }
        }
    }

    val windowSize = LocalWindowInfo.current.containerSize
    LaunchedEffect(windowSize) { dragState.end() }
    LifecycleStartEffect(dragState) { onStopOrDispose { dragState.end() } }
    val isGone = dragState.card?.let { board.findCard(it.id) == null } ?: false
    LaunchedEffect(isGone) { if (isGone) dragState.end() }
}

/** The drop line, the lifted card and, on phones, the auto-scroll hint above the strip. */
@Composable
internal fun BoxScope.CardDragOverlay(
    dragState: BoardDragState,
    boardKey: String,
    labelsById: Map<Uuid, Label>,
    phone: Boolean,
    insets: PaddingValues,
) {
    val card = dragState.card ?: return
    val density = LocalDensity.current
    dragState.line?.let { line ->
        // Clipped, so the line of a column that is partly scrolled out doesn't cover the sidebar.
        Box(Modifier.matchParentSize().clipToBounds()) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .graphicsLayer {
                        translationX = line.start.x
                        translationY = line.start.y - size.height / 2
                    }.width(with(density) { line.width.toDp() })
                    .testTag(BoardTestTags.DROP_INDICATOR),
            ) {
                DropIndicator()
            }
        }
    }
    val tile = dragState.tile
    LiftedCard(
        card = card,
        boardKey = boardKey,
        labelsById = labelsById,
        modifier =
            Modifier
                .align(AbsoluteAlignment.TopLeft)
                .wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true)
                .graphicsLayer {
                    val corner = dragState.pointer - dragState.grabOffset
                    translationX = corner.x - LiftedExtraWidth.toPx() / 2
                    translationY = corner.y
                }.testTag(BoardTestTags.DRAGGED_CARD)
                .width(with(density) { tile.width.toDp() } + LiftedExtraWidth)
                .heightIn(min = with(density) { tile.height.toDp() }),
    )
    val hint = dragState.hint
    if (phone && hint != null) {
        val isLeft = hint == ScrollHintDirection.Left
        val layoutDirection = LocalLayoutDirection.current
        AutoScrollHint(
            direction = hint,
            edgeInset =
                if (isLeft) {
                    insets.calculateLeftPadding(layoutDirection)
                } else {
                    insets.calculateRightPadding(layoutDirection)
                },
            modifier =
                Modifier
                    .align(if (isLeft) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
                    .fillMaxHeight()
                    .testTag(if (isLeft) BoardTestTags.SCROLL_HINT_LEFT else BoardTestTags.SCROLL_HINT_RIGHT),
        )
    }
}
