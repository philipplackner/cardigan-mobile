package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The card detail, full screen on Phone and a side panel on Tablet and Desktop. On a deleted or
 * missing card, and on "Manage labels", only [onCardDeleted], [onCardMissing] or [onOpenLabels]
 * run, never [onClose]; the host closes the detail in those callbacks. [modifier] goes on the
 * outermost container.
 */
@Suppress("UnusedParameter")
@Composable
fun CardDetailRoot(
    viewModel: CardDetailViewModel,
    onClose: () -> Unit,
    onCardDeleted: (cardId: String) -> Unit,
    onCardMissing: (cardId: String) -> Unit,
    onOpenLabels: () -> Unit,
    leaveHandle: CardDetailLeaveHandle = rememberCardDetailLeaveHandle(),
    modifier: Modifier = Modifier,
) {
}
