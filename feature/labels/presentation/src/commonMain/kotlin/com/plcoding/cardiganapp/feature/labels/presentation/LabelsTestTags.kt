package com.plcoding.cardiganapp.feature.labels.presentation

import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

object LabelsTestTags {
    const val SKELETON = "labels_skeleton"
    const val LIST = "labels_list"
    const val EDITOR_DIALOG = "labels_editor_dialog"
    const val DELETE_DIALOG = "labels_delete_dialog"
    private const val ROW_PREFIX = "labels_row_"
    private const val SWATCH_PREFIX = "labels_swatch_"

    fun row(id: Uuid): String = "$ROW_PREFIX$id"

    fun swatch(color: PaletteColor): String = "$SWATCH_PREFIX${color.name}"
}
