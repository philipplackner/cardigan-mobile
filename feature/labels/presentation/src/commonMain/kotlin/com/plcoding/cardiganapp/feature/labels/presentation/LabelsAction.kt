package com.plcoding.cardiganapp.feature.labels.presentation

import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

sealed interface LabelsAction {
    data object RetryClick : LabelsAction

    data object Refresh : LabelsAction

    data object NewLabelClick : LabelsAction

    data class EditClick(
        val id: Uuid,
    ) : LabelsAction

    data class DeleteClick(
        val id: Uuid,
    ) : LabelsAction

    data class NameChange(
        val name: String,
    ) : LabelsAction

    data class ColorSelect(
        val color: PaletteColor,
    ) : LabelsAction

    data object SubmitClick : LabelsAction

    data object ConfirmDeleteClick : LabelsAction

    data object DismissDialog : LabelsAction
}
