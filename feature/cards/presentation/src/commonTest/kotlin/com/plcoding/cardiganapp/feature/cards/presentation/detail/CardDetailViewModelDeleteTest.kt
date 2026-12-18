package com.plcoding.cardiganapp.feature.cards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.domain.CardDeleteError
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.CloseClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DeleteClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DeleteConfirm
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DeleteDismiss
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.SAMPLE_TITLE
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors:
 * - the dialog quoting the draft title
 * - Cancel, back and a second confirm honored while deleting
 * - NotFound treated as a failure or a missing card
 * - a failure leaving isDeleting on, so the user can neither retry nor cancel
 */
class CardDetailViewModelDeleteTest : CardDetailViewModelTestBase() {
    private val deleted = CardDetailEvent.CardDeleted(sampleCardId.toString())

    // tests.md: mob-card-detail-ui C31
    @Test
    fun deleteDialogTransitions() =
        runTest {
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(CardDetailAction.TitleChange("New title"), DeleteClick)
            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Delete(title = SAMPLE_TITLE, isDeleting = false))

            viewModel.onAction(DeleteDismiss)
            assertThat(viewModel.now.dialog).isNull()
            assertThat(repository.deleteCalls).isEmpty()

            val gate = repository.gateDelete()
            viewModel.act(DeleteClick, DeleteConfirm)
            val deleting = CardDialog.Delete(title = SAMPLE_TITLE, isDeleting = true)
            assertThat(viewModel.now.dialog).isEqualTo(deleting)

            viewModel.act(DeleteConfirm, DeleteDismiss, CloseClick)
            assertThat(viewModel.now.dialog).isEqualTo(deleting)
            assertThat(events).isEmpty()

            gate.complete(Unit)

            assertThat(repository.deleteCalls).containsExactly(sampleCardId)
            assertThat(events).containsExactly(deleted)
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui C32
    @Test
    fun successReportsTheDeletedCard() =
        runTest {
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(DeleteClick, DeleteConfirm)

            assertThat(events).containsExactly(deleted)
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui C32
    @Test
    fun notFoundIsTreatedAsSuccess() =
        runTest {
            repository.deleteResults += Result.Error(CardDeleteError.NotFound)
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(DeleteClick, DeleteConfirm)

            assertThat(events).containsExactly(deleted)
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui C32
    @Test
    fun failureKeepsTheDialogAndAllowsARetry() =
        runTest {
            repository.deleteResults += Result.Error(CardDeleteError.Failed(DataError.Network.NO_INTERNET))
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(DeleteClick, DeleteConfirm)

            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Delete(title = SAMPLE_TITLE, isDeleting = false))
            assertThat(toastTexts).containsExactly("Couldn't delete CRD-109. Check your connection and try again.")
            assertThat(events).isEmpty()

            viewModel.onAction(DeleteConfirm)
            assertThat(repository.deleteCalls.size).isEqualTo(2)
        }
}
