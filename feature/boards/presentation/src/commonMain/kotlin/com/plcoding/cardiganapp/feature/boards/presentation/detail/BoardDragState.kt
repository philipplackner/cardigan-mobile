package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.plcoding.cardiganapp.core.domain.board.Card

/** The running card drag, in strip coordinates. Not saved: a recreated strip starts without a drag. */
@Stable
internal class BoardDragState {
    /** The lifted card, or null when no drag is running. */
    var card: Card? by mutableStateOf(null)

    var pointer: Offset by mutableStateOf(Offset.Zero)

    /** Where the pointer holds the card, from the card's top left corner. */
    var grabOffset: Offset by mutableStateOf(Offset.Zero)

    /** Where the card lands if it is dropped now, or null if it would go back. */
    var target: DropTarget? by mutableStateOf(null)
}
