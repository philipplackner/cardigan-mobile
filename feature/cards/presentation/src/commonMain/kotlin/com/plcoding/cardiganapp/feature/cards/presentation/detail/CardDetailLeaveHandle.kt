package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/** Lets the host ask the card detail before it leaves, and report taps outside the side panel. */
@Stable
class CardDetailLeaveHandle {
    /** Runs [onLeave] now when nothing is unsaved, or after the user confirms "Discard". */
    fun requestLeave(onLeave: () -> Unit): Unit = TODO()

    /** Reports a tap outside the side panel; behaves like the close button. */
    fun outsideClick(): Unit = TODO()
}

@Composable
fun rememberCardDetailLeaveHandle(): CardDetailLeaveHandle = remember { CardDetailLeaveHandle() }
