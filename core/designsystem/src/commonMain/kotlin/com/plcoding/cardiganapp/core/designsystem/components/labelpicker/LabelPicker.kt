package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor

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
}

/** The options whose name contains the trimmed, NFC-normalized [query], case-insensitively; all for a blank query. */
fun filterLabelOptions(
    options: List<LabelPickerOption>,
    query: String,
): List<LabelPickerOption> = TODO()

object LabelPickerTestTags {
    const val SKELETON = "label_picker_skeleton"
    const val SEARCH = "label_picker_search"
    const val ERROR = "label_picker_error"
    const val EMPTY = "label_picker_empty"
    const val NO_MATCH = "label_picker_no_match"

    fun row(id: String): String = "label_picker_row_$id"
}
