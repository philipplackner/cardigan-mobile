package com.plcoding.cardiganapp.feature.cards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.domain.CardLoadError
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.SAMPLE_TITLE
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Instant

/*
 * Break vectors:
 * - labels left in repository order, isChanged computed before the load
 * - a retry that never shows Loading, a load failure that is treated as a missing card
 * - CardMissing carrying the display ID instead of the UUID string
 * - Clock.System or the system time zone instead of the injected ones
 * - actions before the load: Save on the empty form, Delete, Edit labels, close and leave waiting for the load
 */
class CardDetailViewModelLoadTest : CardDetailViewModelTestBase() {
    private val networkFailure = Result.Error(CardLoadError.Failed(DataError.Network.NO_INTERNET))

    // tests.md: mob-card-detail-ui C12
    @Test
    fun loadFillsTheStateFromTheRepository() =
        runTest {
            val gate = repository.gateLoad()
            val viewModel = viewModel()
            assertThat(viewModel.now.content).isEqualTo(CardContent.Loading)

            gate.complete(Unit)

            val state = viewModel.now
            assertThat(state.content).isEqualTo(CardContent.Loaded)
            assertThat(state.displayId).isEqualTo("CRD-109")
            assertThat(state.columnName).isEqualTo("In progress")
            assertThat(state.boardName).isEqualTo("Cardigan v1")
            assertThat(state.title).isEqualTo(SAMPLE_TITLE)
            assertThat(state.description).isEqualTo("Rotate once.")
            assertThat(viewModel.labelNames).containsExactly("api", "Bug", "frontend")
            assertThat(state.isChanged).isFalse()
            assertThat(state.dialog).isNull()
            assertThat(state.picker).isNull()
            assertThat(state.titleError).isNull()
            assertThat(repository.loadCalls).containsExactly(sampleCardId)
        }

    // tests.md: mob-card-detail-ui C13
    @Test
    fun failureAndRetryTransitions() =
        runTest {
            repository.loadResults += networkFailure
            repository.loadResults += networkFailure
            val gate = repository.gateLoad(call = 3)
            val viewModel = viewModel()
            val events = events(viewModel)
            assertThat(viewModel.now.content).isEqualTo(CardContent.LoadFailed)

            viewModel.onAction(CardDetailAction.RetryLoad)
            assertThat(viewModel.now.content).isEqualTo(CardContent.LoadFailed)

            viewModel.onAction(CardDetailAction.RetryLoad)
            assertThat(viewModel.now.content).isEqualTo(CardContent.Loading)

            gate.complete(Unit)
            assertThat(viewModel.now.content).isEqualTo(CardContent.Loaded)
            assertThat(repository.loadCalls.size).isEqualTo(3)
            assertThat(toasts.messages).isEmpty()
            assertThat(events).isEmpty()
        }

    // tests.md: mob-card-detail-ui C14
    @Test
    fun notFoundEmitsCardMissingOnceWithAToast() =
        runTest {
            repository.loadResults += Result.Error(CardLoadError.NotFound)
            val viewModel = viewModel()
            val events = events(viewModel)

            assertThat(events).containsExactly(CardDetailEvent.CardMissing(sampleCardId.toString()))
            assertThat(toastTexts).containsExactly("This card no longer exists.")
            assertThat(viewModel.now.content).isNotEqualTo(CardContent.LoadFailed)
        }

    // tests.md: mob-card-detail-ui C15
    @Test
    fun timestampsUseTheInjectedClockAndZone() =
        runTest {
            clock.now = Instant.parse("2026-12-05T10:00:00Z")
            val viewModel = viewModel()

            assertThat(viewModel.now.updatedText.text).isEqualTo("Updated Nov 30, 2026, 11:20")
            assertThat(viewModel.now.createdText.text).isEqualTo("Created Oct 12, 2026, 14:03")
        }

    // tests.md: mob-card-detail-ui C15
    @Test
    fun updatedTodayUsesTheInjectedClock() =
        runTest {
            clock.now = Instant.parse("2026-11-30T10:00:00Z")
            val viewModel = viewModel()

            assertThat(viewModel.now.updatedText.text).isEqualTo("Updated today, 11:20")
            assertThat(viewModel.now.createdText.text).isEqualTo("Created Oct 12, 2026, 14:03")
        }

    private fun beforeLoad(failed: Boolean): CardDetailViewModel {
        if (failed) repository.loadResults += networkFailure else repository.gateLoad()
        return viewModel().also {
            val expected = if (failed) CardContent.LoadFailed else CardContent.Loading
            assertThat(it.now.content).isEqualTo(expected)
        }
    }

    private fun closeBeforeLoad(failed: Boolean) =
        runTest {
            val viewModel = beforeLoad(failed)
            val events = events(viewModel)

            viewModel.onAction(CardDetailAction.CloseClick)

            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(viewModel.now.dialog).isNull()
        }

    private fun leaveBeforeLoad(failed: Boolean) =
        runTest {
            val viewModel = beforeLoad(failed)
            val events = events(viewModel)

            viewModel.onAction(CardDetailAction.RequestLeave)

            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
            assertThat(viewModel.now.dialog).isNull()
        }

    private fun saveBeforeLoad(failed: Boolean) =
        runTest {
            val viewModel = beforeLoad(failed)
            val events = events(viewModel)

            viewModel.onAction(CardDetailAction.SaveClick)

            assertThat(repository.updateCalls).isEmpty()
            assertThat(events).isEmpty()
        }

    private fun deleteBeforeLoad(failed: Boolean) =
        runTest {
            val viewModel = beforeLoad(failed)

            viewModel.onAction(CardDetailAction.DeleteClick)

            assertThat(viewModel.now.dialog).isNull()
        }

    private fun editLabelsBeforeLoad(failed: Boolean) =
        runTest {
            val viewModel = beforeLoad(failed)

            viewModel.onAction(CardDetailAction.EditLabelsClick)

            assertThat(viewModel.now.picker).isNull()
            assertThat(labelSource.calls).isEqualTo(0)
        }

    // tests.md: mob-card-detail-ui C52
    @Test
    fun closeWhileLoadingClosesWithoutADialog() = closeBeforeLoad(failed = false)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun closeAfterALoadFailureClosesWithoutADialog() = closeBeforeLoad(failed = true)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun leaveWhileLoadingContinuesAtOnce() = leaveBeforeLoad(failed = false)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun leaveAfterALoadFailureContinuesAtOnce() = leaveBeforeLoad(failed = true)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun saveWhileLoadingSendsNothing() = saveBeforeLoad(failed = false)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun saveAfterALoadFailureSendsNothing() = saveBeforeLoad(failed = true)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun deleteWhileLoadingOpensNoDialog() = deleteBeforeLoad(failed = false)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun deleteAfterALoadFailureOpensNoDialog() = deleteBeforeLoad(failed = true)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun editLabelsWhileLoadingOpensNoPicker() = editLabelsBeforeLoad(failed = false)

    // tests.md: mob-card-detail-ui C52
    @Test
    fun editLabelsAfterALoadFailureOpensNoPicker() = editLabelsBeforeLoad(failed = true)
}
