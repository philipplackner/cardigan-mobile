package com.plcoding.cardiganapp.feature.cards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.CloseClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DeleteClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DeleteConfirm
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DiscardConfirm
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DiscardDismiss
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.EditLabelsClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.ManageLabelsClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.RequestLeave
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.SaveClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.TitleChange
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.SAMPLE_TITLE
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bugUpper
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.frontend
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors:
 * - close: Keep editing emitting Close, a second close after Keep editing closing without asking
 * - leave target: LeaveAllowed vs Close mixed up, a stale target kept after Keep editing
 * - picker open: back closing the whole detail on an unchanged form
 * - Manage labels going through the discard dialog
 * - leave while busy: queued until the save ends, cancelling a delete
 * - leave with an overlay open: the picker left open under the dialog, the delete dialog kept
 */
class CardDetailViewModelLeaveTest : CardDetailViewModelTestBase() {
    private fun TestScope.loadedWithEvents(changed: Boolean): Pair<CardDetailViewModel, List<CardDetailEvent>> {
        labelSource.labels = listOf(api, bugUpper, frontend)
        val viewModel = loaded()
        if (changed) viewModel.onAction(TitleChange("New title"))
        return viewModel to events(viewModel)
    }

    // tests.md: mob-card-detail-ui C26
    @Test
    fun closeWithoutChangesClosesAtOnce() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = false)

            viewModel.onAction(CloseClick)

            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(viewModel.now.dialog).isNull()
        }

    // tests.md: mob-card-detail-ui C26
    @Test
    fun closeWithChangesAsksAndKeepEditingKeepsTheForm() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = true)

            viewModel.onAction(CloseClick)
            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Discard)
            assertThat(events).isEmpty()

            viewModel.onAction(DiscardDismiss)
            assertThat(viewModel.now.dialog).isNull()
            assertThat(events).isEmpty()
            assertThat(viewModel.now.title).isEqualTo("New title")

            viewModel.onAction(CloseClick)
            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Discard)

            viewModel.onAction(DiscardConfirm)
            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui C27
    @Test
    fun leaveWithoutChangesIsAllowedAtOnce() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = false)

            viewModel.onAction(RequestLeave)

            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
        }

    // tests.md: mob-card-detail-ui C27
    @Test
    fun leaveWithChangesIsAllowedAfterDiscard() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = true)

            viewModel.onAction(RequestLeave)
            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Discard)
            assertThat(events).isEmpty()

            viewModel.onAction(DiscardConfirm)
            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
        }

    // tests.md: mob-card-detail-ui C27
    @Test
    fun aLeaveAfterADismissedCloseTargetsTheHost() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = true)

            viewModel.act(CloseClick, DiscardDismiss, RequestLeave, DiscardConfirm)

            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
        }

    // tests.md: mob-card-detail-ui C27
    @Test
    fun aCloseAfterADismissedLeaveTargetsTheClose() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = true)

            viewModel.act(RequestLeave, DiscardDismiss, CloseClick, DiscardConfirm)

            assertThat(events).containsExactly(CardDetailEvent.Close)
        }

    private fun closeWithThePickerOpen(changed: Boolean) =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed)
            viewModel.onAction(EditLabelsClick)

            viewModel.onAction(CloseClick)
            assertThat(viewModel.now.picker).isNull()
            assertThat(viewModel.now.dialog).isNull()
            assertThat(events).isEmpty()

            viewModel.onAction(CloseClick)
            if (changed) {
                assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Discard)
                assertThat(events).isEmpty()
            } else {
                assertThat(events).containsExactly(CardDetailEvent.Close)
            }
        }

    // tests.md: mob-card-detail-ui C28
    @Test
    fun closeWithThePickerOpenOverAChangedFormClosesOnlyThePicker() = closeWithThePickerOpen(changed = true)

    // tests.md: mob-card-detail-ui C28
    @Test
    fun closeWithThePickerOpenOverAnUnchangedFormClosesOnlyThePicker() = closeWithThePickerOpen(changed = false)

    // tests.md: mob-card-detail-ui C30
    @Test
    fun manageLabelsLeavesWithoutADialog() =
        runTest {
            for (changed in listOf(false, true)) {
                for (pickerOpen in listOf(false, true)) {
                    val (viewModel, events) = loadedWithEvents(changed)
                    if (pickerOpen) viewModel.onAction(EditLabelsClick)

                    viewModel.onAction(ManageLabelsClick)

                    val case = "changed=$changed, pickerOpen=$pickerOpen"
                    assertThat(events, case).containsExactly(CardDetailEvent.OpenLabels)
                    assertThat(viewModel.now.dialog, case).isNull()
                }
            }
            assertThat(repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui C53
    @Test
    fun leaveWhileSavingIsDropped() =
        runTest {
            val gate = repository.gateUpdate()
            val (viewModel, events) = loadedWithEvents(changed = true)
            val states = states(viewModel)

            viewModel.act(SaveClick, RequestLeave)
            assertThat(viewModel.now.dialog).isNull()

            gate.complete(Unit)

            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(states.map { it.dialog }.filterNotNull()).isEmpty()
        }

    // tests.md: mob-card-detail-ui C53
    @Test
    fun leaveWhileDeletingKeepsTheDeleteDialog() =
        runTest {
            repository.gateDelete()
            val (viewModel, events) = loadedWithEvents(changed = false)

            viewModel.act(DeleteClick, DeleteConfirm, RequestLeave)

            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Delete(title = SAMPLE_TITLE, isDeleting = true))
            assertThat(events).isEmpty()
        }

    // tests.md: mob-card-detail-ui C53
    @Test
    fun leaveWithThePickerOpenOverAChangedFormClosesThePickerAndAsks() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = true)
            viewModel.onAction(EditLabelsClick)

            viewModel.onAction(RequestLeave)
            assertThat(viewModel.now.picker).isNull()
            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Discard)

            viewModel.onAction(DiscardConfirm)
            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
        }

    // tests.md: mob-card-detail-ui C53
    @Test
    fun leaveWithThePickerOpenOverAnUnchangedFormIsAllowed() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = false)
            viewModel.onAction(EditLabelsClick)

            viewModel.onAction(RequestLeave)

            assertThat(viewModel.now.picker).isNull()
            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
        }

    // tests.md: mob-card-detail-ui C53
    @Test
    fun leaveWithTheDeleteDialogOverAChangedFormReplacesItWithDiscard() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = true)
            viewModel.onAction(DeleteClick)

            viewModel.onAction(RequestLeave)
            assertThat(viewModel.now.dialog).isEqualTo(CardDialog.Discard)

            viewModel.onAction(DiscardConfirm)
            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
            assertThat(repository.deleteCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui C53
    @Test
    fun leaveWithTheDeleteDialogOverAnUnchangedFormIsAllowed() =
        runTest {
            val (viewModel, events) = loadedWithEvents(changed = false)
            viewModel.onAction(DeleteClick)

            viewModel.onAction(RequestLeave)

            assertThat(events).containsExactly(CardDetailEvent.LeaveAllowed)
            assertThat(viewModel.now.dialog).isNull()
        }
}
