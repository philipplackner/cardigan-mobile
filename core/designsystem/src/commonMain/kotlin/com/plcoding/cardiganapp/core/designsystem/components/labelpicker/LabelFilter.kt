package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The label filter's content without a container: the phone layout in the Phone window class, the
 * wide layout otherwise. The host shows it in a `BottomSheet` (Phone) or `Popover` (Tablet, Desktop).
 * [options] is the full, unfiltered list. [matchCount] is the number of cards that match the filter.
 */
@Suppress("UnusedParameter", "EmptyFunctionBlock")
@Composable
fun LabelFilterContent(
    options: List<LabelPickerOption>,
    selectedIds: Set<String>,
    onToggle: (id: String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    matchCount: Int,
    onClear: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
}
