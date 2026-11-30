package com.plcoding.cardiganapp.feature.labels.presentation

import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

object LabelsTestTags {
    const val SKELETON = "labels_skeleton"
    const val LIST = "labels_list"
    const val EDITOR_DIALOG = "labels_editor_dialog"
    const val DELETE_DIALOG = "labels_delete_dialog"

    fun row(id: Uuid): String = "labels_row_$id"

    fun swatch(color: PaletteColor): String = "labels_swatch_${color.name}"
}
