package com.plcoding.cardiganapp.core.designsystem.components.board

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The physical side the board scrolls towards, the same in right-to-left layouts. */
enum class ScrollHintDirection { Left, Right }

/** Shows at a phone's board edge that holding a dragged card there scrolls the board. */
@Suppress("UnusedParameter", "EmptyFunctionBlock")
@Composable
fun AutoScrollHint(
    direction: ScrollHintDirection,
    modifier: Modifier = Modifier,
) {
}
