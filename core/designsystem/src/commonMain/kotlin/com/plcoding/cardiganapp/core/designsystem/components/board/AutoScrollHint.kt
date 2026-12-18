package com.plcoding.cardiganapp.core.designsystem.components.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plcoding.cardiganapp.core.designsystem.icons.CardiganIcons
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme

private val HintWidth = 56.dp
private val HintIconSize = 16.dp
private const val EDGE_ALPHA = 0.18f

/** The physical side the board scrolls towards, the same in right-to-left layouts. */
enum class ScrollHintDirection { Left, Right }

/**
 * Shows at a phone's board edge that holding a dragged card there scrolls the board. The caller sets
 * the height and places it at the edge. [edgeInset] is the part of that edge under a display cutout or a
 * system bar: the hint gets wider by it, and the arrow stays next to it.
 */
@Composable
fun AutoScrollHint(
    direction: ScrollHintDirection,
    modifier: Modifier = Modifier,
    edgeInset: Dp = 0.dp,
) {
    val accent = AppTheme.colors.accent.default
    val isLeft = direction == ScrollHintDirection.Left
    val colors = listOf(accent.copy(alpha = 0f), accent.copy(alpha = EDGE_ALPHA))
    Box(
        modifier =
            modifier
                .width(HintWidth + edgeInset)
                .background(Brush.horizontalGradient(if (isLeft) colors.reversed() else colors))
                .absolutePadding(left = if (isLeft) edgeInset else 0.dp, right = if (isLeft) 0.dp else edgeInset),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = if (isLeft) CardiganIcons.ChevronLeft else CardiganIcons.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(HintIconSize),
            tint = accent,
        )
    }
}

@Composable
private fun HintSamples() {
    Row(modifier = Modifier.background(AppTheme.colors.background.app).height(240.dp)) {
        AutoScrollHint(ScrollHintDirection.Left, Modifier.height(240.dp))
        Spacer(Modifier.width(120.dp))
        AutoScrollHint(ScrollHintDirection.Right, Modifier.height(240.dp))
    }
}

@Preview(name = "Auto-scroll hint · Light")
@Composable
private fun AutoScrollHintLightPreview() {
    AppTheme(darkTheme = false) { HintSamples() }
}

@Preview(name = "Auto-scroll hint · Dark")
@Composable
private fun AutoScrollHintDarkPreview() {
    AppTheme(darkTheme = true) { HintSamples() }
}
