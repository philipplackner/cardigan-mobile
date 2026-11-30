package com.plcoding.cardiganapp.feature.labels.presentation

import com.plcoding.cardiganapp.core.presentation.util.UiText
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

data class LabelsState(
    /** Null until the first successful load. */
    val labels: List<LabelUi>? = null,
    /** Labels created while [labels] is null, shown as the list until a load succeeds. */
    val createdWhileUnloaded: List<LabelUi> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isRefreshing: Boolean = false,
    val dialog: LabelDialog? = null,
)

data class LabelUi(
    val id: Uuid,
    val name: String,
    val color: PaletteColor,
)

sealed interface LabelDialog {
    data class Editor(
        /** Null for New label. */
        val editingId: Uuid?,
        val name: String,
        val color: PaletteColor,
        val nameError: UiText? = null,
        val isSaving: Boolean = false,
        /** True while the background reload after a lost create runs (D10). */
        val isWaitingForReload: Boolean = false,
    ) : LabelDialog {
        /** False while [nameError] shows, a save runs or the reload after a lost create runs. */
        val canSubmit: Boolean
            get() = nameError == null && !isSaving && !isWaitingForReload
    }

    data class Delete(
        val id: Uuid,
        val name: String,
        val isDeleting: Boolean = false,
    ) : LabelDialog
}
