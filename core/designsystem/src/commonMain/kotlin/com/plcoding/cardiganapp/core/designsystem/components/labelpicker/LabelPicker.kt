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

/** One label the picker can show. [id] is the label's id as a string. */
@Immutable
data class LabelPickerOption(
    val id: String,
    val name: String,
    val color: LabelColor,
)

/** The host's loading state for the picker's options. */
enum class LabelPickerLoadState { Idle, Loading, Failed }

/**
 * The picker's content without a container: the phone layout in the Phone window class, the wide
 * layout otherwise. The host shows it in a `BottomSheet` (Phone) or `Popover` (Tablet, Desktop).
 * [options] is null when nothing is cached yet; otherwise it is the full, unfiltered list.
 */
@Composable
fun LabelPickerContent(
    options: List<LabelPickerOption>?,
    selectedIds: Set<String>,
    query: String,
    loadState: LabelPickerLoadState,
    onQueryChange: (String) -> Unit,
    onToggle: (id: String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onManageLabels: () -> Unit,
    onGoToLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val body = pickerBody(options, query, loadState)
    val list: @Composable (Modifier) -> Unit = { listModifier ->
        PickerList(
            body = body,
            selectedIds = selectedIds,
            onToggle = onToggle,
            onRetry = onRetry,
            modifier = listModifier,
        )
    }
    if (AppTheme.windowClass == WindowClass.Phone) {
        PhonePicker(
            body = body,
            query = query,
            onQueryChange = onQueryChange,
            onDismiss = onDismiss,
            onManageLabels = onManageLabels,
            onGoToLabels = onGoToLabels,
            list = list,
            modifier = modifier,
        )
    } else {
        WidePicker(
            body = body,
            query = query,
            onQueryChange = onQueryChange,
            onManageLabels = onManageLabels,
            onGoToLabels = onGoToLabels,
            list = list,
            modifier = modifier,
        )
    }
}

/** The options whose name contains the trimmed, NFC-normalized [query], case-insensitively; all for a blank query. */
fun filterLabelOptions(
    options: List<LabelPickerOption>,
    query: String,
): List<LabelPickerOption> {
    val needle = query.trim().toNfc()
    if (needle.isEmpty()) return options
    return options.filter { it.name.contains(needle, ignoreCase = true) }
}

object LabelPickerTestTags {
    const val SKELETON = "label_picker_skeleton"
    const val SEARCH = "label_picker_search"
    const val ERROR = "label_picker_error"
    const val EMPTY = "label_picker_empty"
    const val NO_MATCH = "label_picker_no_match"

    fun row(id: String): String = "label_picker_row_$id"
}

private sealed interface PickerBody {
    data object Loading : PickerBody

    data object Failed : PickerBody

    data object Empty : PickerBody

    data class Rows(
        val options: List<LabelPickerOption>,
    ) : PickerBody

    data class NoMatch(
        val query: String,
    ) : PickerBody
}

private fun pickerBody(
    options: List<LabelPickerOption>?,
    query: String,
    loadState: LabelPickerLoadState,
): PickerBody =
    when {
        options == null -> if (loadState == LabelPickerLoadState.Loading) PickerBody.Loading else PickerBody.Failed
        options.isEmpty() -> PickerBody.Empty
        else -> {
            val matches = filterLabelOptions(options, query)
            if (matches.isEmpty()) PickerBody.NoMatch(query.trim()) else PickerBody.Rows(matches)
        }
    }

@Composable
private fun PhonePicker(
    body: PickerBody,
    query: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onManageLabels: () -> Unit,
    onGoToLabels: () -> Unit,
    list: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppTheme.space.s12),
    ) {
        if (body == PickerBody.Empty) {
            PickerTitle()
            EmptyContent(onGoToLabels = onGoToLabels)
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PickerTitle(modifier = Modifier.weight(1f))
            TextLink(
                text = stringResource(Res.string.label_picker_manage),
                onClick = onManageLabels,
                style = AppTheme.textStyles.sans14Medium145,
            )
        }
        SearchField(query = query, onQueryChange = onQueryChange)
        list(Modifier.weight(1f, fill = false))
        CardiganButton(
            text = stringResource(Res.string.label_picker_done),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WidePicker(
    body: PickerBody,
    query: String,
    onQueryChange: (String) -> Unit,
    onManageLabels: () -> Unit,
    onGoToLabels: () -> Unit,
    list: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (body == PickerBody.Empty) {
        EmptyContent(
            onGoToLabels = onGoToLabels,
            modifier = modifier.fillMaxWidth().padding(AppTheme.space.s12),
        )
        return
    }
    val divider = AppTheme.colors.border.default
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .dividerAt(divider, top = false)
                    .padding(
                        start = AppTheme.space.s12,
                        end = AppTheme.space.s12,
                        top = AppTheme.space.s10,
                        bottom = AppTheme.space.s11,
                    ),
        ) {
            SearchField(query = query, onQueryChange = onQueryChange)
        }
        list(Modifier.weight(1f, fill = false).padding(AppTheme.space.s4))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .dividerAt(divider, top = true)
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
                text = stringResource(Res.string.label_picker_footer),
                modifier = Modifier.weight(1f),
                style = AppTheme.textStyles.sans12_5Regular145,
                color = AppTheme.colors.text.muted,
            )
            TextLink(
                text = stringResource(Res.string.label_picker_manage),
                onClick = onManageLabels,
                style = AppTheme.textStyles.sans12_5Medium145,
            )
        }
    }
}

@Composable
private fun PickerList(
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
private fun EmptyContent(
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
private fun PickerTitle(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.label_picker_title),
        modifier = modifier.semantics { heading() },
        style = AppTheme.textStyles.sans16Bold145,
        color = AppTheme.colors.text.primary,
    )
}

@Composable
private fun SearchField(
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
private fun TextLink(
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

private fun Modifier.dividerAt(
    color: Color,
    top: Boolean,
): Modifier =
    drawBehind {
        val stroke = 1.dp.toPx()
        val y = if (top) stroke / 2 else size.height - stroke / 2
        drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
    }
