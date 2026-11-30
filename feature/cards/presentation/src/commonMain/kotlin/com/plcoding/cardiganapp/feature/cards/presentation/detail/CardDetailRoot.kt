package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.plcoding.cardiganapp.core.presentation.util.ObserveAsEvents

/**
 * The card detail, full screen on Phone and a side panel on Tablet and Desktop. On a deleted or
 * missing card, and on "Manage labels", only [onCardDeleted], [onCardMissing] or [onOpenLabels]
 * run, never [onClose]; the host closes the detail in those callbacks. [modifier] goes on the
 * outermost container.
 */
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
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingLeave = remember(viewModel) { PendingLeave() }
    val currentOnClose by rememberUpdatedState(onClose)

    fun onAction(action: CardDetailAction) {
        val current = viewModel.state.value
        if (action == CardDetailAction.DiscardDismiss ||
            (action == CardDetailAction.CloseClick && current.dialog == CardDialog.Discard)
        ) {
            pendingLeave.continuation = null
        }
        viewModel.onAction(action)
    }

    DisposableEffect(leaveHandle, viewModel) {
        leaveHandle.onRequestLeave = { onLeave ->
            val current = viewModel.state.value
            val isDeleting = (current.dialog as? CardDialog.Delete)?.isDeleting == true
            if (current.isSaving || isDeleting) {
                pendingLeave.continuation = null
            } else {
                pendingLeave.continuation = onLeave
                viewModel.onAction(CardDetailAction.RequestLeave)
            }
        }
        leaveHandle.onOutsideClick = { viewModel.onAction(CardDetailAction.CloseClick) }
        onDispose {
            leaveHandle.onRequestLeave = null
            leaveHandle.onOutsideClick = null
        }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            CardDetailEvent.Close -> {
                pendingLeave.continuation = null
                currentOnClose()
            }

            CardDetailEvent.LeaveAllowed -> {
                val continuation = pendingLeave.continuation
                pendingLeave.continuation = null
                continuation?.invoke()
            }

            is CardDetailEvent.CardDeleted -> {
                onCardDeleted(event.cardId)
            }

            is CardDetailEvent.CardMissing -> {
                onCardMissing(event.cardId)
            }

            CardDetailEvent.OpenLabels -> {
                onOpenLabels()
            }
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = true,
        onBackCompleted = { onAction(CardDetailAction.CloseClick) },
    )

    CardDetailScreen(state = state, onAction = ::onAction, modifier = modifier)
}

private class PendingLeave {
    var continuation: (() -> Unit)? = null
}
