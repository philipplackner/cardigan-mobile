package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_cancel
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_close_description
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_column_board
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_delete
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_delete_description
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_in_column
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_save
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_save_changes
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_saving
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganIconButton
import com.plcoding.cardiganapp.core.designsystem.components.actions.IconButtonSize
import com.plcoding.cardiganapp.core.designsystem.components.carddetail.Panel
import com.plcoding.cardiganapp.core.designsystem.components.navigation.CenteredAppBar
import com.plcoding.cardiganapp.core.designsystem.icons.CardiganIcons
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import org.jetbrains.compose.resources.stringResource

/**
 * The card detail layout, chosen from the window class: full screen on Phone, the side panel on
 * Tablet and Desktop. While [CardDetailState.picker] is set, it shows `LabelPickerContent` from
 * `:core:designsystem` in a `BottomSheet` ([CardDetailTestTags.PICKER_SHEET]) on Phone or a
 * `Popover` ([CardDetailTestTags.PICKER_POPOVER]) on Tablet and Desktop.
 */
@Composable
fun CardDetailScreen(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (AppTheme.windowClass) {
        WindowClass.Phone -> PhoneCardDetail(state, onAction, modifier)
        WindowClass.Tablet -> PanelCardDetail(state, onAction, modifier.width(AppTheme.width.panelTablet))
        WindowClass.Desktop -> PanelCardDetail(state, onAction, modifier.width(AppTheme.width.panelDesktop))
    }
    CardDetailDialogs(state, onAction)
    PhoneLabelPicker(state, onAction)
}

@Composable
private fun PhoneCardDetail(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLoaded = state.content == CardContent.Loaded
    Column(modifier = modifier.fillMaxSize().background(AppTheme.colors.background.surface)) {
        CenteredAppBar(
            title = state.displayId,
            navigationIcon = {
                CardiganIconButton(
                    icon = CardiganIcons.Close,
                    contentDescription = stringResource(Res.string.card_detail_close_description),
                    onClick = { onAction(CardDetailAction.CloseClick) },
                    size = IconButtonSize.Large,
                    enabled = !state.isSaving,
                )
            },
        )
        if (isLoaded) {
            Text(
                text = stringResource(Res.string.card_detail_column_board, state.columnName, state.boardName),
                style = AppTheme.textStyles.sans12_5Regular145,
                color = AppTheme.colors.text.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppTheme.space.s16, vertical = AppTheme.space.s8),
            )
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(AppTheme.space.s16),
            verticalArrangement = Arrangement.spacedBy(AppTheme.space.s20),
        ) {
            CardDetailBody(state, onAction)
        }
        if (isLoaded) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppTheme.space.s12, vertical = AppTheme.space.s12),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeleteButton(state, onAction)
                Box(modifier = Modifier.weight(1f))
                SaveButton(state, onAction)
            }
        }
    }
}

@Composable
private fun PanelCardDetail(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLoaded = state.content == CardContent.Loaded
    Panel(
        cardId = state.displayId,
        columnText = if (isLoaded) stringResource(Res.string.card_detail_in_column, state.columnName) else "",
        onCloseClick = { onAction(CardDetailAction.CloseClick) },
        closeContentDescription = stringResource(Res.string.card_detail_close_description),
        modifier = modifier,
        isCloseEnabled = !state.isSaving,
        footer = {
            if (isLoaded) {
                DeleteButton(state, onAction)
                Box(modifier = Modifier.weight(1f))
                CardiganButton(
                    text = stringResource(Res.string.card_detail_cancel),
                    onClick = { onAction(CardDetailAction.CloseClick) },
                    style = ButtonStyle.Secondary,
                    enabled = !state.isSaving,
                )
                SaveButton(state, onAction)
            }
        },
    ) {
        CardDetailBody(state, onAction)
    }
}

@Composable
private fun ColumnScope.CardDetailBody(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    when (state.content) {
        CardContent.Loading -> CardDetailSkeleton(modifier = Modifier.testTag(CardDetailTestTags.SKELETON))
        CardContent.LoadFailed -> CardDetailLoadError(onRetry = { onAction(CardDetailAction.RetryLoad) })
        CardContent.Loaded -> CardDetailFields(state, onAction)
    }
}

@Composable
private fun RowScope.DeleteButton(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    val description = stringResource(Res.string.card_detail_delete_description, state.displayId)
    CardiganButton(
        text = stringResource(Res.string.card_detail_delete),
        onClick = { onAction(CardDetailAction.DeleteClick) },
        style = ButtonStyle.DangerGhost,
        enabled = !state.isSaving,
        leadingIcon = CardiganIcons.Trash,
        modifier = Modifier.contentDescription(description),
    )
}

@Composable
private fun SaveButton(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    val text =
        when {
            state.isSaving -> Res.string.card_detail_saving
            state.isChanged -> Res.string.card_detail_save_changes
            else -> Res.string.card_detail_save
        }
    CardiganButton(
        text = stringResource(text),
        onClick = { onAction(CardDetailAction.SaveClick) },
        enabled = state.titleError == null && state.descriptionError == null,
        isLoading = state.isSaving,
    )
}
