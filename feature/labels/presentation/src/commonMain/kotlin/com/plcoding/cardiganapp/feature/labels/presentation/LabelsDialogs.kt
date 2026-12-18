package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import cardiganapp.feature.labels.presentation.generated.resources.Res
import cardiganapp.feature.labels.presentation.generated.resources.labels_create
import cardiganapp.feature.labels.presentation.generated.resources.labels_delete_body
import cardiganapp.feature.labels.presentation.generated.resources.labels_delete_confirm
import cardiganapp.feature.labels.presentation.generated.resources.labels_delete_title
import cardiganapp.feature.labels.presentation.generated.resources.labels_dialog_cancel
import cardiganapp.feature.labels.presentation.generated.resources.labels_dialog_color
import cardiganapp.feature.labels.presentation.generated.resources.labels_dialog_name
import cardiganapp.feature.labels.presentation.generated.resources.labels_dialog_preview
import cardiganapp.feature.labels.presentation.generated.resources.labels_edit_title
import cardiganapp.feature.labels.presentation.generated.resources.labels_new_label
import cardiganapp.feature.labels.presentation.generated.resources.labels_save
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.components.inputs.ErrorMessage
import com.plcoding.cardiganapp.core.designsystem.components.inputs.Field
import com.plcoding.cardiganapp.core.designsystem.components.inputs.Input
import com.plcoding.cardiganapp.core.designsystem.components.interaction.isTouchSize
import com.plcoding.cardiganapp.core.designsystem.components.labels.Label
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelChip
import com.plcoding.cardiganapp.core.designsystem.components.labels.Swatch
import com.plcoding.cardiganapp.core.designsystem.components.overlays.CardiganDialog
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

private const val SWATCHES_PER_ROW = 10

@Composable
internal fun LabelsDialogs(
    state: LabelsState,
    onAction: (LabelsAction) -> Unit,
) {
    when (val dialog = state.dialog) {
        is LabelDialog.Editor -> EditorDialog(dialog, onAction)
        is LabelDialog.Delete -> DeleteDialog(dialog, onAction)
        null -> Unit
    }
}

@Composable
private fun EditorDialog(
    editor: LabelDialog.Editor,
    onAction: (LabelsAction) -> Unit,
) {
    val isNew = editor.editingId == null
    val touch = isTouchSize
    CardiganDialog(
        title = stringResource(if (isNew) Res.string.labels_new_label else Res.string.labels_edit_title),
        onDismissRequest = { onAction(LabelsAction.DismissDialog) },
        modifier = Modifier.testTag(LabelsTestTags.EDITOR_DIALOG),
        content = { EditorFields(editor, onAction) },
        actions = {
            val modifier = if (touch) Modifier.weight(1f) else Modifier
            CardiganButton(
                text = stringResource(Res.string.labels_dialog_cancel),
                onClick = { onAction(LabelsAction.DismissDialog) },
                modifier = modifier,
                style = ButtonStyle.Secondary,
                enabled = !editor.isSaving,
            )
            CardiganButton(
                text = stringResource(if (isNew) Res.string.labels_create else Res.string.labels_save),
                onClick = { onAction(LabelsAction.SubmitClick) },
                modifier = modifier,
                enabled = editor.canSubmit,
                isLoading = editor.isSaving,
            )
        },
    )
}

@Composable
private fun EditorFields(
    editor: LabelDialog.Editor,
    onAction: (LabelsAction) -> Unit,
) {
    val editable = !editor.isSaving
    Field(label = stringResource(Res.string.labels_dialog_name), modifier = Modifier.fillMaxWidth()) {
        Input(
            value = editor.name,
            onValueChange = { onAction(LabelsAction.NameChange(it)) },
            modifier = Modifier.fillMaxWidth(),
            isError = editor.nameError != null,
            enabled = editable,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAction(LabelsAction.SubmitClick) }),
        )
        editor.nameError?.let { ErrorMessage(text = it.asString()) }
    }
    Field(label = stringResource(Res.string.labels_dialog_color), modifier = Modifier.fillMaxWidth()) {
        Palette(selected = editor.color, enabled = editable, onSelect = { onAction(LabelsAction.ColorSelect(it)) })
        Text(
            text = stringResource(editor.color.displayName),
            style = AppTheme.textStyles.sans12Regular145,
            color = AppTheme.colors.text.muted,
        )
    }
    Field(label = stringResource(Res.string.labels_dialog_preview), modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabelChip(name = editor.name, color = editor.color)
            Label(name = editor.name, color = editor.color)
        }
    }
}

@Composable
private fun Palette(
    selected: PaletteColor,
    enabled: Boolean,
    onSelect: (PaletteColor) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.space.s8)) {
        PaletteColor.entries.chunked(SWATCHES_PER_ROW).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
            ) {
                row.forEach { color ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Swatch(
                            color = color,
                            selected = color == selected,
                            onClick = { onSelect(color) },
                            enabled = enabled,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .testTag(LabelsTestTags.swatch(color)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteDialog(
    dialog: LabelDialog.Delete,
    onAction: (LabelsAction) -> Unit,
) {
    val touch = isTouchSize
    CardiganDialog(
        title = stringResource(Res.string.labels_delete_title, dialog.name),
        onDismissRequest = { onAction(LabelsAction.DismissDialog) },
        modifier = Modifier.testTag(LabelsTestTags.DELETE_DIALOG),
        description = stringResource(Res.string.labels_delete_body),
        actions = {
            val modifier = if (touch) Modifier.weight(1f) else Modifier
            CardiganButton(
                text = stringResource(Res.string.labels_dialog_cancel),
                onClick = { onAction(LabelsAction.DismissDialog) },
                modifier = modifier,
                style = ButtonStyle.Secondary,
                enabled = !dialog.isDeleting,
            )
            CardiganButton(
                text = stringResource(Res.string.labels_delete_confirm),
                onClick = { onAction(LabelsAction.ConfirmDeleteClick) },
                modifier = modifier,
                style = ButtonStyle.Danger,
                isLoading = dialog.isDeleting,
            )
        },
    )
}
