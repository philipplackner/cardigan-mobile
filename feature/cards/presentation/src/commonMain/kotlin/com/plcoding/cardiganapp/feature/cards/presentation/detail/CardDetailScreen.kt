package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The card detail layout, chosen from the window class. While [CardDetailState.picker] is set,
 * it shows `LabelPickerContent` from `:core:designsystem` in a `BottomSheet`
 * ([CardDetailTestTags.PICKER_SHEET]) on Phone or a `Popover` ([CardDetailTestTags.PICKER_POPOVER])
 * on Tablet and Desktop.
 */
@Suppress("UnusedParameter")
@Composable
fun CardDetailScreen(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
    modifier: Modifier = Modifier,
) {
}
