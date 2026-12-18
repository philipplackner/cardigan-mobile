package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_cancel
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_delete_body
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_delete_confirm
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_delete_title
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_discard
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_discard_body
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_discard_title
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_keep_editing
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.components.interaction.isTouchSize
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerContent
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerLoadState
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerOption
import com.plcoding.cardiganapp.core.designsystem.components.overlays.BottomSheet
import com.plcoding.cardiganapp.core.designsystem.components.overlays.CardiganDialog
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import org.jetbrains.compose.resources.stringResource
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneLabelPicker(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    val picker = state.picker ?: return
    if (AppTheme.windowClass != WindowClass.Phone) return
    BottomSheet(
        onDismissRequest = { onAction(CardDetailAction.PickerClose) },
        modifier = Modifier.testTag(CardDetailTestTags.PICKER_SHEET),
    ) {
        CardLabelPicker(picker, state.labels, onAction)
    }
}

@Composable
internal fun CardLabelPicker(
    picker: LabelPickerState,
    selected: List<LabelUi>,
    onAction: (CardDetailAction) -> Unit,
) {
    LabelPickerContent(
        options =
            picker.options
                .takeIf { picker.status == PickerStatus.Ready }
                ?.map {
                    LabelPickerOption(
                        it.label.id
                            .toString(),
                        it.label.name,
                        it.label.color
                            .toPalette(),
                    )
                },
        selectedIds = selected.map { it.id.toString() }.toSet(),
        query = picker.query,
        loadState =
            when (picker.status) {
                PickerStatus.Loading -> LabelPickerLoadState.Loading
                PickerStatus.Failed -> LabelPickerLoadState.Failed
                PickerStatus.Ready -> LabelPickerLoadState.Idle
            },
        onQueryChange = { onAction(CardDetailAction.PickerQueryChange(it)) },
        onToggle = { id -> Uuid.parseOrNull(id)?.let { onAction(CardDetailAction.PickerToggle(it)) } },
        onRetry = { onAction(CardDetailAction.PickerRetry) },
        onDismiss = { onAction(CardDetailAction.PickerClose) },
        onManageLabels = { onAction(CardDetailAction.ManageLabelsClick) },
        onGoToLabels = { onAction(CardDetailAction.ManageLabelsClick) },
    )
}

@Composable
internal fun CardDetailDialogs(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    when (val dialog = state.dialog) {
        CardDialog.Discard -> DiscardDialog(state.displayId, onAction)
        is CardDialog.Delete -> DeleteDialog(state.displayId, dialog, onAction)
        null -> Unit
    }
}

@Composable
private fun DiscardDialog(
    displayId: String,
    onAction: (CardDetailAction) -> Unit,
) {
    CardiganDialog(
        title = stringResource(Res.string.card_detail_discard_title),
        description = stringResource(Res.string.card_detail_discard_body, displayId),
        onDismissRequest = { onAction(CardDetailAction.DiscardDismiss) },
        actions = {
            CardiganButton(
                text = stringResource(Res.string.card_detail_keep_editing),
                onClick = { onAction(CardDetailAction.DiscardDismiss) },
                style = ButtonStyle.Secondary,
                modifier = if (isTouchSize) Modifier.weight(1f) else Modifier,
            )
            CardiganButton(
                text = stringResource(Res.string.card_detail_discard),
                onClick = { onAction(CardDetailAction.DiscardConfirm) },
                style = ButtonStyle.Danger,
                modifier = if (isTouchSize) Modifier.weight(1f) else Modifier,
            )
        },
    )
}

@Composable
private fun DeleteDialog(
    displayId: String,
    dialog: CardDialog.Delete,
    onAction: (CardDetailAction) -> Unit,
) {
    CardiganDialog(
        title = stringResource(Res.string.card_detail_delete_title, displayId),
        description = stringResource(Res.string.card_detail_delete_body, dialog.title),
        onDismissRequest = { onAction(CardDetailAction.DeleteDismiss) },
        actions = {
            CardiganButton(
                text = stringResource(Res.string.card_detail_cancel),
                onClick = { onAction(CardDetailAction.DeleteDismiss) },
                style = ButtonStyle.Secondary,
                enabled = !dialog.isDeleting,
                modifier = if (isTouchSize) Modifier.weight(1f) else Modifier,
            )
            CardiganButton(
                text = stringResource(Res.string.card_detail_delete_confirm),
                onClick = { onAction(CardDetailAction.DeleteConfirm) },
                style = ButtonStyle.Danger,
                isLoading = dialog.isDeleting,
                modifier = if (isTouchSize) Modifier.weight(1f) else Modifier,
            )
        },
    )
}

internal fun LabelColor.toPalette(): PaletteColor = PaletteColor.valueOf(name)
