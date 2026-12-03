package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isGreaterThanOrEqualTo
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeToastController

/**
 * Shows [LabelsRoot] with a real [LabelsViewModel] over [repository] and [toasts], in a window of the
 * Figma size for [windowClass]. The first load starts as soon as the content is set.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showLabels(
    repository: FakeLabelRepository,
    toasts: FakeToastController,
    windowClass: WindowClass = WindowClass.Phone,
    onBack: () -> Unit = {},
) {
    val (width, height) =
        when (windowClass) {
            WindowClass.Phone -> 390.dp to 844.dp
            WindowClass.Tablet -> 834.dp to 1112.dp
            WindowClass.Desktop -> 1440.dp to 900.dp
        }
    setContent {
        AppTheme(darkTheme = false, windowClass = windowClass) {
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width, height)) {
                val viewModel = remember { LabelsViewModel(repository, toasts) }
                LabelsRoot(onBack = onBack, viewModel = viewModel)
            }
        }
    }
}

private const val TIMEOUT = 5_000L

/** The node tagged [tag] or any node inside it; use with the unmerged tree. */
fun inTag(tag: String): SemanticsMatcher = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))

/** The pull-to-refresh indicator, which reads "Refreshing". */
val refreshingIndicator: SemanticsMatcher = hasText("Refreshing") or hasContentDescription("Refreshing")

/** Any node showing a label count such as "1 label" or "7 labels". */
val labelCount: SemanticsMatcher =
    SemanticsMatcher("shows a label count") { node ->
        node.config
            .getOrNull(SemanticsProperties.Text)
            .orEmpty()
            .any { Regex("\\d+ labels?").matches(it.text) }
    }

/** Nodes whose test tag marks a color swatch of the editor dialog. */
val anySwatch: SemanticsMatcher =
    SemanticsMatcher("is a swatch") { node ->
        node.config
            .getOrNull(SemanticsProperties.TestTag)
            ?.startsWith("labels_swatch_") == true
    }

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitNode(
    matcher: SemanticsMatcher,
    useUnmergedTree: Boolean = false,
) = waitUntil(timeoutMillis = TIMEOUT) {
    onAllNodes(matcher, useUnmergedTree).fetchSemanticsNodes().isNotEmpty()
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitNoNode(
    matcher: SemanticsMatcher,
    useUnmergedTree: Boolean = false,
) = waitUntil(timeoutMillis = TIMEOUT) {
    onAllNodes(matcher, useUnmergedTree).fetchSemanticsNodes().isEmpty()
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitText(text: String) = awaitNode(hasText(text), useUnmergedTree = true)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitGone(text: String) = awaitNoNode(hasText(text), useUnmergedTree = true)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitTag(tag: String) = awaitNode(hasTestTag(tag), useUnmergedTree = true)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitNoTag(tag: String) = awaitNoNode(hasTestTag(tag), useUnmergedTree = true)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitUntil(condition: () -> Boolean) = waitUntil(timeoutMillis = TIMEOUT, condition = condition)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitRow(label: Label) = awaitTag(LabelsTestTags.row(label.id))

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitNoRow(label: Label) = awaitNoTag(LabelsTestTags.row(label.id))

/** The row of [label] showing [name]. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.rowText(
    label: Label,
    name: String = label.name,
): SemanticsNodeInteraction = onNode(hasText(name) and inTag(LabelsTestTags.row(label.id)), useUnmergedTree = true)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.rowTop(label: Label): Float =
    onNodeWithTag(LabelsTestTags.row(label.id), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot.top

/** Taps "New label": the + icon button on Phone, the header button otherwise. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.tapNewLabel(windowClass: WindowClass) {
    if (windowClass == WindowClass.Phone) {
        onNodeWithContentDescription("New label").performClick()
    } else {
        onAllNodes(hasText("New label") and hasClickAction()).onFirst().performClick()
    }
    awaitTag(LabelsTestTags.EDITOR_DIALOG)
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.button(text: String): SemanticsNodeInteraction = onNode(hasText(text) and hasClickAction())

/** The Name field of the editor dialog, found by its editable text so a disabled field is found too. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.nameField(): SemanticsNodeInteraction =
    onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and
            hasAnyAncestor(hasTestTag(LabelsTestTags.EDITOR_DIALOG)),
    )

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.typeName(name: String) = nameField().performTextReplacement(name)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.swatch(name: String): SemanticsNodeInteraction = onNodeWithTag("labels_swatch_$name")

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.pullToRefresh(node: SemanticsNodeInteraction) {
    node.performTouchInput { swipeDown(startY = top + 1f, endY = top + 600f, durationMillis = 400) }
}

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.pullListToRefresh() = pullToRefresh(onNodeWithTag(LabelsTestTags.LIST))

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
