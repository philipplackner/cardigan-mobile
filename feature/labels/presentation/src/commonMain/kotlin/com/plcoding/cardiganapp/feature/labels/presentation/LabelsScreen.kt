package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cardiganapp.feature.labels.presentation.generated.resources.Res
import cardiganapp.feature.labels.presentation.generated.resources.labels_back
import cardiganapp.feature.labels.presentation.generated.resources.labels_count
import cardiganapp.feature.labels.presentation.generated.resources.labels_delete_description
import cardiganapp.feature.labels.presentation.generated.resources.labels_edit_description
import cardiganapp.feature.labels.presentation.generated.resources.labels_empty_description
import cardiganapp.feature.labels.presentation.generated.resources.labels_empty_title
import cardiganapp.feature.labels.presentation.generated.resources.labels_hint
import cardiganapp.feature.labels.presentation.generated.resources.labels_load_error_description
import cardiganapp.feature.labels.presentation.generated.resources.labels_load_error_title
import cardiganapp.feature.labels.presentation.generated.resources.labels_new_label
import cardiganapp.feature.labels.presentation.generated.resources.labels_refreshing
import cardiganapp.feature.labels.presentation.generated.resources.labels_title
import cardiganapp.feature.labels.presentation.generated.resources.labels_try_again
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganIconButton
import com.plcoding.cardiganapp.core.designsystem.components.actions.IconButtonSize
import com.plcoding.cardiganapp.core.designsystem.components.feedback.EmptyState
import com.plcoding.cardiganapp.core.designsystem.components.feedback.EmptyStateType
import com.plcoding.cardiganapp.core.designsystem.components.feedback.RefreshBox
import com.plcoding.cardiganapp.core.designsystem.components.feedback.Skeleton
import com.plcoding.cardiganapp.core.designsystem.components.feedback.Spinner
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelRow
import com.plcoding.cardiganapp.core.designsystem.components.navigation.PageHeader
import com.plcoding.cardiganapp.core.designsystem.components.navigation.TitleAppBar
import com.plcoding.cardiganapp.core.designsystem.icons.CardiganIcons
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SKELETON_ROWS = 5
private val ListMaxWidth = 760.dp
private val SkeletonDotSize = 10.dp
private val SkeletonNameWidth = 120.dp
private val SkeletonNameHeight = 12.dp
private val SkeletonActionsWidth = 60.dp
private val SkeletonActionsHeight = 10.dp
private const val STATE_MIN_HEIGHT_FRACTION = 0.75f

/** What the page shows below its bar or header. */
private sealed interface LabelsContent {
    data object Loading : LabelsContent

    data object Failed : LabelsContent

    data object Empty : LabelsContent

    data class Rows(
        val labels: List<LabelUi>,
    ) : LabelsContent
}

private fun LabelsState.content(): LabelsContent {
    val shown = labels ?: createdWhileUnloaded.takeIf { it.isNotEmpty() }
    return when {
        shown != null && shown.isNotEmpty() -> LabelsContent.Rows(shown)
        shown != null -> LabelsContent.Empty
        loadFailed && !isLoading -> LabelsContent.Failed
        else -> LabelsContent.Loading
    }
}

@Composable
fun LabelsScreen(
    state: LabelsState,
    onAction: (LabelsAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPhone = AppTheme.windowClass == WindowClass.Phone
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(AppTheme.colors.background.app),
    ) {
        ProvideConsumedInsets {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isPhone) PhoneBar(onAction, onBack) else WideHeader(state, onAction)
                LabelsBody(state = state, onAction = onAction, isPhone = isPhone)
            }
        }
    }
    LabelsDialogs(state = state, onAction = onAction)
}

@Composable
private fun PhoneBar(
    onAction: (LabelsAction) -> Unit,
    onBack: () -> Unit,
) {
    TitleAppBar(
        title = stringResource(Res.string.labels_title),
        navigationIcon = {
            CardiganIconButton(
                icon = CardiganIcons.ChevronLeft,
                contentDescription = stringResource(Res.string.labels_back),
                onClick = onBack,
                size = IconButtonSize.Large,
            )
        },
        actions = {
            CardiganIconButton(
                icon = CardiganIcons.Plus,
                contentDescription = stringResource(Res.string.labels_new_label),
                onClick = { onAction(LabelsAction.NewLabelClick) },
                size = IconButtonSize.Large,
            )
        },
    )
}

@Composable
private fun WideHeader(
    state: LabelsState,
    onAction: (LabelsAction) -> Unit,
) {
    val count = state.labels?.size?.takeIf { it > 0 }
    PageHeader(
        title = stringResource(Res.string.labels_title),
        meta = count?.let { pluralStringResource(Res.plurals.labels_count, it, it) },
        actions = {
            CardiganButton(
                text = stringResource(Res.string.labels_new_label),
                onClick = { onAction(LabelsAction.NewLabelClick) },
                leadingIcon = CardiganIcons.Plus,
            )
        },
    )
}

@Composable
private fun LabelsBody(
    state: LabelsState,
    onAction: (LabelsAction) -> Unit,
    isPhone: Boolean,
) {
    val padding =
        if (isPhone) {
            PaddingValues(start = AppTheme.space.s16, end = AppTheme.space.s16, top = AppTheme.space.s4, bottom = AppTheme.space.s16)
        } else {
            PaddingValues(AppTheme.space.s24)
        }
    val content = state.content()
    RefreshBox(
        isRefreshing = false,
        onRefresh = { onAction(LabelsAction.Refresh) },
        modifier = Modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val stateMinHeight = maxHeight * STATE_MIN_HEIGHT_FRACTION
            val maxListWidth = if (isPhone) Dp.Unspecified else ListMaxWidth
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(LabelsTestTags.LIST),
                contentPadding = padding + contentInsets(),
                verticalArrangement = Arrangement.spacedBy(AppTheme.space.s18),
            ) {
                if (state.isRefreshing) item(key = "refreshing") { RefreshingRow() }
                bodyItems(content, onAction, stateMinHeight, maxListWidth)
            }
        }
    }
}

private fun LazyListScope.bodyItems(
    content: LabelsContent,
    onAction: (LabelsAction) -> Unit,
    stateMinHeight: Dp,
    maxListWidth: Dp,
) {
    val stateModifier = Modifier.fillMaxWidth().heightIn(min = stateMinHeight)
    when (content) {
        LabelsContent.Loading -> {
            item(key = "skeleton") { SkeletonList(Modifier.widthIn(max = maxListWidth)) }
        }

        LabelsContent.Failed -> {
            item(key = "error") { LoadErrorState(onAction, stateModifier) }
        }

        LabelsContent.Empty -> {
            item(key = "empty") { NoLabelsState(onAction, stateModifier) }
        }

        is LabelsContent.Rows -> {
            item(key = "hint") { Hint() }
            item(key = "list") { LabelList(content.labels, onAction, Modifier.widthIn(max = maxListWidth)) }
        }
    }
}

@Composable
private fun Hint() {
    Text(
        text = stringResource(Res.string.labels_hint),
        modifier = Modifier.fillMaxWidth(),
        style = AppTheme.textStyles.sans13Regular145,
        color = AppTheme.colors.text.muted,
    )
}

@Composable
private fun ListCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(AppTheme.radius.r10)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(AppTheme.colors.background.surface, shape)
                .border(AppTheme.space.s1, AppTheme.colors.border.default, shape)
                .padding(AppTheme.space.s1),
    ) {
        content()
    }
}

@Composable
private fun LabelList(
    labels: List<LabelUi>,
    onAction: (LabelsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListCard(modifier = modifier) {
        labels.forEachIndexed { index, label ->
            LabelRow(
                name = label.name,
                color = label.color,
                onEditClick = { onAction(LabelsAction.EditClick(label.id)) },
                editContentDescription = stringResource(Res.string.labels_edit_description, label.name),
                onDeleteClick = { onAction(LabelsAction.DeleteClick(label.id)) },
                deleteContentDescription = stringResource(Res.string.labels_delete_description, label.name),
                modifier = Modifier.testTag(LabelsTestTags.row(label.id)),
                showDivider = index < labels.lastIndex,
            )
        }
    }
}

@Composable
private fun SkeletonList(modifier: Modifier = Modifier) {
    val divider = AppTheme.colors.border.default
    ListCard(modifier = modifier.testTag(LabelsTestTags.SKELETON)) {
        repeat(SKELETON_ROWS) { index ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (index < SKELETON_ROWS - 1) Modifier.dividerBelow(divider) else Modifier)
                        .padding(
                            start = AppTheme.space.s16,
                            end = AppTheme.space.s8,
                            top = AppTheme.space.s10,
                            bottom = AppTheme.space.s11,
                        ),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Skeleton(modifier = Modifier.size(SkeletonDotSize), shape = CircleShape)
                Skeleton(modifier = Modifier.width(SkeletonNameWidth).height(SkeletonNameHeight))
                Spacer(modifier = Modifier.weight(1f))
                Skeleton(modifier = Modifier.width(SkeletonActionsWidth).height(SkeletonActionsHeight))
            }
        }
    }
}

@Composable
private fun NoLabelsState(
    onAction: (LabelsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyState(
        icon = CardiganIcons.Label,
        title = stringResource(Res.string.labels_empty_title),
        description = stringResource(Res.string.labels_empty_description),
        modifier = modifier,
        actions = {
            CardiganButton(
                text = stringResource(Res.string.labels_new_label),
                onClick = { onAction(LabelsAction.NewLabelClick) },
                leadingIcon = CardiganIcons.Plus,
            )
        },
    )
}

@Composable
private fun LoadErrorState(
    onAction: (LabelsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyState(
        icon = CardiganIcons.CloudOff,
        title = stringResource(Res.string.labels_load_error_title),
        description = stringResource(Res.string.labels_load_error_description),
        modifier = modifier,
        type = EmptyStateType.Error,
        actions = {
            CardiganButton(
                text = stringResource(Res.string.labels_try_again),
                onClick = { onAction(LabelsAction.RetryClick) },
                style = ButtonStyle.Secondary,
            )
        },
    )
}

@Composable
private fun RefreshingRow() {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(AppTheme.space.s10),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s8, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spinner(color = AppTheme.colors.text.muted)
        Text(
            text = stringResource(Res.string.labels_refreshing),
            style = AppTheme.textStyles.sans13_5Regular145,
            color = AppTheme.colors.text.muted,
        )
    }
}

private fun Modifier.dividerBelow(color: Color): Modifier =
    drawBehind {
        val y = size.height - 0.5.dp.toPx()
        drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
