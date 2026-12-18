package com.plcoding.cardiganapp.feature.cards.presentation.detail

sealed interface CardDetailEvent {
    data object Close : CardDetailEvent

    /** The host's leave request may continue. */
    data object LeaveAllowed : CardDetailEvent

    /** The card was deleted, or was already gone. No toast. */
    data class CardDeleted(
        val cardId: String,
    ) : CardDetailEvent

    /** The card no longer exists. The toast is already shown. */
    data class CardMissing(
        val cardId: String,
    ) : CardDetailEvent

    data object OpenLabels : CardDetailEvent
}
