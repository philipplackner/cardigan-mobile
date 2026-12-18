package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.lifecycle.SavedStateHandle
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.feature.cards.domain.CardDetail
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeCardRepository
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeClock
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeLabelSource
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.plusTwo
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCard
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId
import com.plcoding.cardiganapp.feature.cards.presentation.util.EnglishCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.uuid.Uuid

@OptIn(ExperimentalCoroutinesApi::class)
abstract class CardDetailViewModelTestBase {
    protected val repository = FakeCardRepository()
    protected val labelSource = FakeLabelSource()
    protected val toasts = FakeToastController()
    protected val clock = FakeClock()

    @BeforeTest
    fun setUpMain() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDownMain() {
        Dispatchers.resetMain()
    }

    protected fun handle(cardId: Uuid = sampleCardId) = SavedStateHandle(mapOf("cardId" to cardId.toString()))

    /** A new handle with every key and value of [handle], as the system restores it after process death. */
    protected fun copyOf(handle: SavedStateHandle) =
        SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })

    protected fun viewModel(handle: SavedStateHandle = handle()) =
        CardDetailViewModel(repository, labelSource, toasts, clock, plusTwo, handle)

    /** A view model whose card has loaded. */
    protected fun loaded(card: CardDetail = sampleCard()): CardDetailViewModel {
        repository.card = card
        return viewModel()
    }

    protected val CardDetailViewModel.now: CardDetailState get() = state.value

    protected val CardDetailViewModel.labelNames: List<String> get() =
        state.value.labels
            .map { it.name }

    protected val CardDetailViewModel.optionNames: List<String>
        get() =
            state.value.picker
                ?.options
                .orEmpty()
                .map { it.label.name }

    protected val CardDetailViewModel.optionChecks: List<Boolean>
        get() =
            state.value.picker
                ?.options
                .orEmpty()
                .map { it.isChecked }

    protected fun CardDetailViewModel.act(vararg actions: CardDetailAction) = actions.forEach(::onAction)

    protected val toastTexts: List<String> get() = toasts.messages.map { EnglishCopy.resolve(it.text) }

    protected val UiText?.text: String? get() = this?.let(EnglishCopy::resolve)

    /** Collects the events of [viewModel] for the rest of the test. */
    protected fun TestScope.events(viewModel: CardDetailViewModel): List<CardDetailEvent> {
        val events = mutableListOf<CardDetailEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        return events
    }

    /** Records every state of [viewModel] from now on. */
    protected fun TestScope.states(viewModel: CardDetailViewModel): List<CardDetailState> {
        val states = mutableListOf<CardDetailState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect { states += it } }
        return states
    }
}
