package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/** Lets the host ask the card detail before it leaves, and report taps outside the side panel. */
@Stable
class CardDetailLeaveHandle {
    internal var onRequestLeave: ((onLeave: () -> Unit) -> Unit)? = null
    internal var onOutsideClick: (() -> Unit)? = null

    /**
     * Runs [onLeave] now when nothing is unsaved, or after the user confirms "Discard". Dropped
     * while a save or delete runs. Runs at once when no card detail is shown.
     */
    fun requestLeave(onLeave: () -> Unit) {
        val request = onRequestLeave
        if (request == null) onLeave() else request(onLeave)
    }

    /** Reports a tap outside the side panel; behaves like the close button. */
    fun outsideClick() {
        onOutsideClick?.invoke()
    }
}

@Composable
fun rememberCardDetailLeaveHandle(): CardDetailLeaveHandle = remember { CardDetailLeaveHandle() }
