package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.feature.cards.domain.CardRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * One card's detail: load, edit, validate, save, delete, the label picker's data and the leave
 * flow. The card ID comes from `savedStateHandle["cardId"]`; one instance serves one card.
 */
@Suppress("UnusedPrivateProperty")
class CardDetailViewModel(
    private val cardRepository: CardRepository,
    private val labelSource: LabelSource,
    private val toastController: ToastController,
    private val clock: Clock,
    private val timeZone: TimeZone,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(CardDetailState())
    val state: StateFlow<CardDetailState> = _state.asStateFlow()

    private val _events = Channel<CardDetailEvent>(Channel.BUFFERED)
    val events: Flow<CardDetailEvent> = _events.receiveAsFlow()

    fun onAction(action: CardDetailAction): Unit = TODO()
}
