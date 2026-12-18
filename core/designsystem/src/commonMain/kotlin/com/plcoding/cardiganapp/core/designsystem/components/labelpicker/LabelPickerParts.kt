package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import cardiganapp.core.designsystem.generated.resources.Res
import cardiganapp.core.designsystem.generated.resources.label_picker_done
import cardiganapp.core.designsystem.generated.resources.label_picker_empty_body
import cardiganapp.core.designsystem.generated.resources.label_picker_empty_title
import cardiganapp.core.designsystem.generated.resources.label_picker_footer
import cardiganapp.core.designsystem.generated.resources.label_picker_go_to_labels
import cardiganapp.core.designsystem.generated.resources.label_picker_load_failed
import cardiganapp.core.designsystem.generated.resources.label_picker_load_failed_body
import cardiganapp.core.designsystem.generated.resources.label_picker_manage
import cardiganapp.core.designsystem.generated.resources.label_picker_no_match
import cardiganapp.core.designsystem.generated.resources.label_picker_retry
import cardiganapp.core.designsystem.generated.resources.label_picker_search
import cardiganapp.core.designsystem.generated.resources.label_picker_title
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.components.feedback.EmptyState
import com.plcoding.cardiganapp.core.designsystem.components.feedback.EmptyStateType
import com.plcoding.cardiganapp.core.designsystem.components.feedback.Skeleton
import com.plcoding.cardiganapp.core.designsystem.components.inputs.Input
import com.plcoding.cardiganapp.core.designsystem.components.inputs.InputIconSize
import com.plcoding.cardiganapp.core.designsystem.components.inputs.Option
import com.plcoding.cardiganapp.core.designsystem.components.interaction.isTouchSize
import com.plcoding.cardiganapp.core.designsystem.components.labels.Label
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor
import com.plcoding.cardiganapp.core.designsystem.icons.CardiganIcons
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.text.toNfc
import org.jetbrains.compose.resources.stringResource

private const val SKELETON_ROWS = 5
private val SkeletonCheckboxSize = 16.dp
private val SkeletonDotSize = 7.dp
private val SkeletonTextHeight = 12.dp
private val SkeletonTextWidths = listOf(48.dp, 72.dp, 40.dp, 64.dp, 56.dp)

@Composable
internal fun PickerList(
    body: PickerBody,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        when (body) {
            PickerBody.Loading -> SkeletonRows()
            PickerBody.Failed -> LoadError(onRetry = onRetry)
            is PickerBody.NoMatch -> NoMatch(query = body.query)
            is PickerBody.Rows -> OptionRows(body.options, selectedIds, onToggle)
            PickerBody.Empty -> Unit
        }
    }
}

@Composable
private fun ColumnScope.OptionRows(
    options: List<LabelPickerOption>,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
) {
    options.forEach { option ->
        Option(
            checked = option.id in selectedIds,
            onCheckedChange = { onToggle(option.id) },
            modifier = Modifier.fillMaxWidth().testTag(LabelPickerTestTags.row(option.id)),
        ) {
            Label(name = option.name, color = option.color)
        }
    }
}

@Composable
private fun SkeletonRows() {
    val padding = optionPadding()
    Column(modifier = Modifier.fillMaxWidth().testTag(LabelPickerTestTags.SKELETON)) {
        SkeletonTextWidths.take(SKELETON_ROWS).forEach { width ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(padding),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s10),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Skeleton(modifier = Modifier.size(SkeletonCheckboxSize))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s5),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Skeleton(modifier = Modifier.size(SkeletonDotSize), shape = CircleShape)
                    Skeleton(modifier = Modifier.width(width).height(SkeletonTextHeight))
                }
            }
        }
    }
}

@Composable
private fun LoadError(onRetry: () -> Unit) {
    EmptyState(
        icon = CardiganIcons.CloudOff,
        title = stringResource(Res.string.label_picker_load_failed),
        description = stringResource(Res.string.label_picker_load_failed_body),
        modifier = Modifier.fillMaxWidth().testTag(LabelPickerTestTags.ERROR),
        type = EmptyStateType.Error,
        actions = {
            CardiganButton(
                text = stringResource(Res.string.label_picker_retry),
                onClick = onRetry,
                style = ButtonStyle.Secondary,
            )
        },
    )
}

@Composable
private fun NoMatch(query: String) {
    Text(
        text = stringResource(Res.string.label_picker_no_match, query),
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(LabelPickerTestTags.NO_MATCH)
                .padding(optionPadding()),
        style = AppTheme.textStyles.sans13_5Regular145,
        color = AppTheme.colors.text.muted,
    )
}

@Composable
internal fun EmptyContent(
    onGoToLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag(LabelPickerTestTags.EMPTY),
        verticalArrangement = Arrangement.spacedBy(AppTheme.space.s12),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = AppTheme.space.s8, bottom = AppTheme.space.s4),
            verticalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
        ) {
            Text(
                text = stringResource(Res.string.label_picker_empty_title),
                style = AppTheme.textStyles.sans15SemiBold145,
                color = AppTheme.colors.text.primary,
            )
            Text(
                text = stringResource(Res.string.label_picker_empty_body),
                style = AppTheme.textStyles.sans13_5Regular145,
                color = AppTheme.colors.text.muted,
            )
        }
        CardiganButton(
            text = stringResource(Res.string.label_picker_go_to_labels),
            onClick = onGoToLabels,
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Secondary,
            leadingIcon = CardiganIcons.Label,
        )
    }
}

@Composable
internal fun PickerTitle(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.label_picker_title),
        modifier = modifier.semantics { heading() },
        style = AppTheme.textStyles.sans16Bold145,
        color = AppTheme.colors.text.primary,
    )
}

@Composable
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val label = stringResource(Res.string.label_picker_search)
    Input(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(LabelPickerTestTags.SEARCH)
                .semantics { contentDescription = label },
        placeholder = label,
        leadingIcon = {
            Icon(
                painter = CardiganIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(InputIconSize),
            )
        },
    )
}

@Composable
internal fun WideFooter(
    hint: String,
    linkText: String,
    onLinkClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .dividerAt(AppTheme.colors.border.default, top = true)
                .padding(
                    start = AppTheme.space.s12,
                    end = AppTheme.space.s12,
                    top = AppTheme.space.s10,
                    bottom = AppTheme.space.s9,
                ),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = hint,
            modifier = Modifier.weight(1f),
            style = AppTheme.textStyles.sans12_5Regular145,
            color = AppTheme.colors.text.muted,
        )
        TextLink(
            text = linkText,
            onClick = onLinkClick,
            style = AppTheme.textStyles.sans12_5Medium145,
        )
    }
}

/** A text button without padding, for links next to other text. */
@Composable
fun TextLink(
    text: String,
    onClick: () -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier =
            modifier
                .clip(RoundedCornerShape(AppTheme.radius.r4))
                .clickable(role = Role.Button, onClick = onClick),
        style = style,
        color = AppTheme.colors.accent.default,
    )
}

@Composable
private fun optionPadding(): PaddingValues =
    if (isTouchSize) {
        PaddingValues(horizontal = AppTheme.space.s6, vertical = AppTheme.space.s12)
    } else {
        PaddingValues(AppTheme.space.s8)
    }

internal fun Modifier.dividerAt(
    color: Color,
    top: Boolean,
): Modifier =
    drawBehind {
        val stroke = 1.dp.toPx()
        val y = if (top) stroke / 2 else size.height - stroke / 2
        drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
    }
