package com.plcoding.cardiganapp.feature.cards.presentation.detail

import kotlin.uuid.Uuid

sealed interface CardDetailAction {
    data class TitleChange(
        val value: String,
    ) : CardDetailAction

    data class DescriptionChange(
        val value: String,
    ) : CardDetailAction

    data object SaveClick : CardDetailAction

    /** ×, system back, swipe back, Cancel and a tap outside the panel. */
    data object CloseClick : CardDetailAction

    /** The host asks to leave through [CardDetailLeaveHandle.requestLeave]. */
    data object RequestLeave : CardDetailAction

    data object DiscardConfirm : CardDetailAction

    data object DiscardDismiss : CardDetailAction

    data object DeleteClick : CardDetailAction

    data object DeleteConfirm : CardDetailAction

    data object DeleteDismiss : CardDetailAction

    data object RetryLoad : CardDetailAction

    data object EditLabelsClick : CardDetailAction

    data class PickerQueryChange(
        val value: String,
    ) : CardDetailAction

    data class PickerToggle(
        val labelId: Uuid,
    ) : CardDetailAction

    data object PickerClose : CardDetailAction

    data object PickerRetry : CardDetailAction

    /** "Manage labels" and "Go to Labels" in the picker. */
    data object ManageLabelsClick : CardDetailAction
}
