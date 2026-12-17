package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cardiganapp.feature.boards.presentation.generated.resources.Res
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_clear
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_labels
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_labels_action
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_labels_action_count
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_matches
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_none
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_none_search
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_query
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_remove_label
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_search
import cardiganapp.feature.boards.presentation.generated.resources.board_filter_search_clear
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganIconButton
import com.plcoding.cardiganapp.core.designsystem.components.actions.FilterButton
import com.plcoding.cardiganapp.core.designsystem.components.actions.IconButtonSize
import com.plcoding.cardiganapp.core.designsystem.components.inputs.Input
import com.plcoding.cardiganapp.core.designsystem.components.inputs.InputIconSize
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelFilterContent
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerOption
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.TextLink
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelChip
import com.plcoding.cardiganapp.core.designsystem.components.overlays.BottomSheet
import com.plcoding.cardiganapp.core.designsystem.components.overlays.Popover
import com.plcoding.cardiganapp.core.designsystem.components.overlays.PopupAlignment
import com.plcoding.cardiganapp.core.designsystem.icons.CardiganIcons
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.sortedForCard
import com.plcoding.cardiganapp.core.domain.text.normalizeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.Uuid

private val SearchMinWidth = 137.dp
private val SearchMaxWidth = 240.dp
private val LabelPopoverWidth = 280.dp

private val BoardState.sortedLabels: List<Label>
    get() =
        loaded
            ?.labelsById
            ?.values
            ?.toList()
            .orEmpty()
            .sortedForCard()

private val BoardState.selectedLabels: List<Label> get() = sortedLabels.filter { it.id in filter.labelIds }

/** The search field and the label filter in the header of a wide window. */
@Composable
internal fun RowScope.HeaderFilter(
    state: BoardState,
    onAction: (BoardAction) -> Unit,
) {
    val filter = state.filter
    SearchCardsField(
        filter = filter,
        showClear = filter.query.isNotEmpty(),
        onAction = onAction,
        modifier =
            Modifier
                .weight(1f, fill = false)
                .widthIn(min = SearchMinWidth, max = SearchMaxWidth)
                .fillMaxWidth(),
    )
    if (state.sortedLabels.isEmpty()) return
    Box {
        FilterButton(
            label = stringResource(Res.string.board_filter_labels),
            selectedCount = filter.labelIds.size,
            onClick = { onAction(BoardAction.LabelFilterClick) },
            modifier =
                Modifier
                    .height(AppTheme.height.controlMd)
                    .testTag(BoardTestTags.LABEL_FILTER),
        )
        Popover(
            expanded = filter.isLabelListOpen,
            onDismissRequest = { onAction(BoardAction.LabelFilterDismiss) },
            alignment = PopupAlignment.End,
            modifier =
                Modifier
                    .width(LabelPopoverWidth)
                    .testTag(BoardTestTags.LABEL_LIST),
            gap = AppTheme.space.s6,
        ) {
            LabelFilterList(state, onAction)
        }
    }
}

/** The search and label filter icons in the phone app bar. */
@Composable
internal fun PhoneFilterButtons(
    state: BoardState,
    onSearchClick: () -> Unit,
    onAction: (BoardAction) -> Unit,
) {
    CardiganIconButton(
        icon = CardiganIcons.Search,
        contentDescription = stringResource(Res.string.board_filter_search),
        onClick = onSearchClick,
        size = IconButtonSize.Large,
        selected = state.filter.showsPhoneSearch,
        modifier = Modifier.testTag(BoardTestTags.SEARCH_TOGGLE),
    )
    if (state.sortedLabels.isEmpty()) return
    val count = state.filter.labelIds.size
    CardiganIconButton(
        icon = CardiganIcons.Filter,
        contentDescription =
            if (count == 0) {
                stringResource(Res.string.board_filter_labels_action)
            } else {
                pluralStringResource(Res.plurals.board_filter_labels_action_count, count, count)
            },
        onClick = { onAction(BoardAction.LabelFilterClick) },
        size = IconButtonSize.Large,
        selected = count > 0,
        badge = if (count > 0) count.toString() else null,
        modifier = Modifier.testTag(BoardTestTags.LABEL_FILTER),
    )
}

/** The open search field and the selected labels below the phone app bar. */
@Composable
internal fun PhoneFilterTools(
    state: BoardState,
    focusSearch: Boolean,
    onSearchFocus: () -> Unit,
    onAction: (BoardAction) -> Unit,
) {
    val labels = state.selectedLabels
    if (!state.filter.showsPhoneSearch && labels.isEmpty()) return
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalInsetsPadding()
                .padding(
                    start = AppTheme.space.s12,
                    end = AppTheme.space.s12,
                    top = AppTheme.space.s2,
                    bottom = AppTheme.space.s8,
                ),
        verticalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
    ) {
        if (state.filter.showsPhoneSearch) PhoneSearchField(state.filter, focusSearch, onSearchFocus, onAction)
        if (labels.isNotEmpty()) {
            ChipRow(gap = AppTheme.space.s8) {
                labels.forEach { label ->
                    LabelChip(
                        name = label.name,
                        color = label.color.toPalette(),
                        onRemove = { onAction(BoardAction.LabelFilterToggle(label.id)) },
                        removeContentDescription = stringResource(Res.string.board_filter_remove_label, label.name),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneSearchField(
    filter: BoardFilter,
    focusOnOpen: Boolean,
    onFocus: () -> Unit,
    onAction: (BoardAction) -> Unit,
) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (focusOnOpen) {
            requester.requestFocus()
            onFocus()
        }
    }
    SearchCardsField(
        filter = filter,
        showClear = true,
        onAction = onAction,
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRequester(requester),
    )
}

@Composable
private fun SearchCardsField(
    filter: BoardFilter,
    showClear: Boolean,
    onAction: (BoardAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.board_filter_search)
    Input(
        value = filter.query,
        onValueChange = { onAction(BoardAction.SearchTextChange(it)) },
        modifier =
            modifier
                .testTag(BoardTestTags.SEARCH)
                .semantics { contentDescription = label },
        placeholder = label,
        leadingIcon = {
            Icon(CardiganIcons.Search, contentDescription = null, modifier = Modifier.size(InputIconSize))
        },
        trailingIcon =
            if (showClear) {
                { ClearSearchButton(onClick = { onAction(BoardAction.SearchTextClear) }) }
            } else {
                null
            },
    )
}

@Composable
private fun ClearSearchButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(InputIconSize),
        colors = IconButtonDefaults.iconButtonColors(contentColor = AppTheme.colors.text.muted),
    ) {
        Icon(
            CardiganIcons.Close,
            contentDescription = stringResource(Res.string.board_filter_search_clear),
            modifier = Modifier.size(InputIconSize),
        )
    }
}

/** The bar that sums up an active filter. Wide windows also show the search text and the labels in it. */
@Composable
internal fun FilterBar(
    state: BoardState,
    phone: Boolean,
    onAction: (BoardAction) -> Unit,
) {
    val space = AppTheme.space
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(BoardTestTags.FILTER_BAR)
                .background(AppTheme.colors.background.app)
                .lines(color = AppTheme.colors.border.default, top = phone)
                .horizontalInsetsPadding()
                .padding(
                    start = if (phone) space.s16 else space.s20,
                    end = if (phone) space.s16 else space.s20,
                    top = if (phone) space.s9 else space.s8,
                    bottom = space.s9,
                ),
        horizontalArrangement = Arrangement.spacedBy(space.s10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = matchText(state, phone),
            modifier = if (phone) Modifier.weight(1f) else Modifier,
            style = AppTheme.textStyles.sans13Regular145,
            color = AppTheme.colors.text.muted,
        )
        if (!phone) WideFilterSummary(state)
        TextLink(
            text = stringResource(Res.string.board_filter_clear),
            onClick = { onAction(BoardAction.ClearFilters) },
            style = AppTheme.textStyles.sans13Medium145,
        )
    }
}

@Composable
private fun RowScope.WideFilterSummary(state: BoardState) {
    if (state.filter.hasText) {
        Text(
            text = stringResource(Res.string.board_filter_query, normalizeText(state.filter.query)),
            modifier = Modifier.widthIn(max = SearchMaxWidth),
            style = AppTheme.textStyles.mono12Regular145,
            color = AppTheme.colors.text.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val labels = state.selectedLabels
    if (labels.isNotEmpty()) {
        ChipRow(gap = AppTheme.space.s10, modifier = Modifier.weight(1f, fill = false)) {
            labels.forEach { LabelChip(name = it.name, color = it.color.toPalette()) }
        }
    }
}

@Composable
private fun ChipRow(
    gap: Dp,
    modifier: Modifier = Modifier,
    chips: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
        content = chips,
    )
}

/** Announces the match count. It has no look, and no text while no filter is active. */
@Composable
internal fun MatchAnnouncement(
    state: BoardState,
    phone: Boolean,
) {
    val text = if (state.filter.isActive) matchText(state, phone) else ""
    Announcement(text = text, tag = BoardTestTags.MATCH_ANNOUNCEMENT)
}

/** An invisible polite live region that reads [text] whenever it changes. */
@Composable
internal fun Announcement(
    text: String,
    tag: String,
) {
    Box(
        Modifier
            // Screen readers skip a node without a size.
            .size(1.dp)
            .testTag(tag)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = text
            },
    )
}

@Composable
private fun matchText(
    state: BoardState,
    phone: Boolean,
): String {
    val all =
        state.loaded
            ?.content
            ?.cardCount ?: 0
    return when {
        state.matchCount > 0 -> stringResource(Res.string.board_filter_matches, state.matchCount, all)
        state.filter.hasText && !phone -> stringResource(Res.string.board_filter_none_search)
        else -> stringResource(Res.string.board_filter_none)
    }
}

/** The label list on phones. Wide windows show it in a popover at the header's button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelFilterSheet(
    state: BoardState,
    onAction: (BoardAction) -> Unit,
) {
    if (!state.filter.isLabelListOpen || state.sortedLabels.isEmpty()) return
    BottomSheet(
        onDismissRequest = { onAction(BoardAction.LabelFilterDismiss) },
        modifier = Modifier.testTag(BoardTestTags.LABEL_LIST),
    ) {
        LabelFilterList(state, onAction)
    }
}

@Composable
private fun LabelFilterList(
    state: BoardState,
    onAction: (BoardAction) -> Unit,
) {
    LabelFilterContent(
        options = state.sortedLabels.map { LabelPickerOption(it.id.toString(), it.name, it.color.toPalette()) },
        selectedIds =
            state.filter.labelIds
                .map { it.toString() }
                .toSet(),
        onToggle = { onAction(BoardAction.LabelFilterToggle(Uuid.parse(it))) },
        query = state.filter.labelQuery,
        onQueryChange = { onAction(BoardAction.LabelQueryChange(it)) },
        matchCount = state.matchCount,
        onClear = { onAction(BoardAction.LabelFilterClear) },
        onClose = { onAction(BoardAction.LabelFilterDismiss) },
    )
}

@Composable
private fun Modifier.horizontalInsetsPadding(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))

private fun Modifier.lines(
    color: Color,
    top: Boolean,
): Modifier =
    drawBehind {
        val stroke = 1.dp.toPx()
        val bottomY = size.height - stroke / 2
        drawLine(color, Offset(0f, bottomY), Offset(size.width, bottomY), stroke)
        if (top) drawLine(color, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
    }
