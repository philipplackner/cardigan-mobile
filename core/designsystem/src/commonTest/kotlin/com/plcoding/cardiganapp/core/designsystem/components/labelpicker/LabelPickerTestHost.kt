package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isGreaterThanOrEqualTo
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass

val apiOption = LabelPickerOption("api-id", "api", LabelColor.Blue)
val bugOption = LabelPickerOption("bug-id", "bug", LabelColor.Red)
val webOption = LabelPickerOption("web-id", "web", LabelColor.Green)
val backendOption = LabelPickerOption("backend-id", "backend", LabelColor.Violet)

/**
 * Holds what a host would pass to [LabelPickerContent] and records every callback. It never reacts
 * to a callback: the test changes the state itself, as card detail would.
 */
class PickerHost(
    options: List<LabelPickerOption>?,
    selectedIds: Set<String> = emptySet(),
    query: String = "",
    loadState: LabelPickerLoadState = LabelPickerLoadState.Idle,
) {
    var options by mutableStateOf(options)
    var selectedIds by mutableStateOf(selectedIds)
    var query by mutableStateOf(query)
    var loadState by mutableStateOf(loadState)
    val log = mutableListOf<String>()

    companion object {
        fun toggle(id: String) = "toggle:$id"

        fun query(text: String) = "query:$text"

        const val RETRY = "retry"
        const val DISMISS = "dismiss"
        const val MANAGE_LABELS = "manageLabels"
        const val GO_TO_LABELS = "goToLabels"
    }
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showPicker(
    host: PickerHost,
    windowClass: WindowClass = WindowClass.Phone,
) {
    val (width, height) =
        when (windowClass) {
            WindowClass.Phone -> 390.dp to 844.dp
            WindowClass.Tablet -> 834.dp to 1112.dp
            WindowClass.Desktop -> 1440.dp to 900.dp
        }
    setContent {
        AppTheme(darkTheme = false, windowClass = windowClass) {
            Box(Modifier.requiredSize(width, height)) {
                LabelPickerContent(
                    options = host.options,
                    selectedIds = host.selectedIds,
                    query = host.query,
                    loadState = host.loadState,
                    onQueryChange = { host.log += PickerHost.query(it) },
                    onToggle = { host.log += PickerHost.toggle(it) },
                    onRetry = { host.log += PickerHost.RETRY },
                    onDismiss = { host.log += PickerHost.DISMISS },
                    onManageLabels = { host.log += PickerHost.MANAGE_LABELS },
                    onGoToLabels = { host.log += PickerHost.GO_TO_LABELS },
                )
            }
        }
    }
}

/** The node tagged [tag] or any node inside it; use with the unmerged tree. */
fun inTag(tag: String): SemanticsMatcher = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertTouchTarget(
    node: SemanticsNodeInteraction,
    min: Dp = 48.dp,
) {
    val bounds = node.fetchSemanticsNode().touchBoundsInRoot
    val minPx = with(density) { min.toPx() }
    assertThat(bounds.width, "touch width").isGreaterThanOrEqualTo(minPx)
    assertThat(bounds.height, "touch height").isGreaterThanOrEqualTo(minPx)
}
