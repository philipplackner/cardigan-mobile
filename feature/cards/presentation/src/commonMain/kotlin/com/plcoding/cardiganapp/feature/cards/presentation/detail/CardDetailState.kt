package com.plcoding.cardiganapp.feature.cards.presentation.detail

import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.presentation.util.UiText
import kotlin.uuid.Uuid

data class CardDetailState(
    val content: CardContent = CardContent.Loading,
    val displayId: String = "",
    val columnName: String = "",
    val boardName: String = "",
    val createdText: UiText? = null,
    val updatedText: UiText? = null,
    val title: String = "",
    val description: String = "",
    /** The draft's labels, sorted for display. */
    val labels: List<LabelUi> = emptyList(),
    val titleError: UiText? = null,
    val descriptionError: UiText? = null,
    /** True once the form differs from the loaded card: Save reads "Save changes". */
    val isChanged: Boolean = false,
    val isSaving: Boolean = false,
    val dialog: CardDialog? = null,
    /** Null while the label picker is closed. */
    val picker: LabelPickerState? = null,
)

sealed interface CardContent {
    data object Loading : CardContent

    data object LoadFailed : CardContent

    data object Loaded : CardContent
}

sealed interface CardDialog {
    data object Discard : CardDialog

    /** [title] is the loaded (saved) title, not the draft. */
    data class Delete(
        val title: String,
        val isDeleting: Boolean = false,
    ) : CardDialog
}

data class LabelUi(
    val id: Uuid,
    val name: String,
    val color: LabelColor,
)

/**
 * The picker's data. [options] are all cached labels, sorted and unfiltered; the picker filters
 * them by [query].
 */
data class LabelPickerState(
    val query: String,
    val status: PickerStatus,
    val options: List<LabelOptionUi>,
)

enum class PickerStatus {
    /** Loading with nothing cached. */
    Loading,

    /** The load failed with nothing cached. */
    Failed,
    Ready,
}

data class LabelOptionUi(
    val label: LabelUi,
    val isChecked: Boolean,
)
