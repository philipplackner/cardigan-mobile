package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.CloseClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DescriptionChange
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.EditLabelsClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.PickerToggle
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.SaveClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.TitleChange
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.SAMPLE_TITLE
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bugUpper
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.frontend
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCard
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vectors:
 * - the draft held only in memory, or applied before the load and overwritten by it
 * - only label IDs saved, so a restored chip has no name until the picker loads
 * - the whole state saved, so dialogs, the picker and error visibility come back
 * - a draft written while changed but never cleared after a revert
 * - a draft for another card applied without checking its card ID
 */
class CardDetailViewModelRestoreTest : CardDetailViewModelTestBase() {
    private fun recreate(handle: SavedStateHandle): CardDetailViewModel = viewModel(copyOf(handle))

    // tests.md: mob-card-detail-ui C42
    @Test
    fun draftIsRestoredOverTheReloadedCard() =
        runTest {
            labelSource.labels = listOf(api, bugUpper, frontend, bug)
            val first = handle()
            val before = viewModel(first)
            before.act(TitleChange("New title"), DescriptionChange("Draft"), EditLabelsClick, PickerToggle(bug.id))
            val labelCalls = labelSource.calls
            val loadCalls = repository.loadCalls.size

            val gate = repository.gateLoad(call = loadCalls + 1)
            val after = recreate(first)
            gate.complete(Unit)

            assertThat(repository.loadCalls.size).isEqualTo(loadCalls + 1)
            assertThat(after.now.title).isEqualTo("New title")
            assertThat(after.now.description).isEqualTo("Draft")
            assertThat(after.now.labels).contains(LabelUi(bug.id, bug.name, bug.color))
            assertThat(after.now.isChanged).isTrue()
            assertThat(labelSource.calls).isEqualTo(labelCalls)
        }

    // tests.md: mob-card-detail-ui C43
    @Test
    fun dialogAndErrorVisibilityAreNotRestored() =
        runTest {
            val first = handle()
            val before = viewModel(first)
            before.act(TitleChange(""), SaveClick, CloseClick)
            assertThat(before.now.dialog).isEqualTo(CardDialog.Discard)

            val after = recreate(first)

            assertThat(after.now.dialog).isNull()
            assertThat(after.now.picker).isNull()
            assertThat(after.now.titleError).isNull()
            assertThat(after.now.title).isEqualTo("")
        }

    // tests.md: mob-card-detail-ui C43
    @Test
    fun pickerIsNotRestored() =
        runTest {
            val first = handle()
            val before = viewModel(first)
            before.onAction(EditLabelsClick)

            val after = recreate(first)

            assertThat(after.now.picker).isNull()
            assertThat(after.now.dialog).isNull()
        }

    // tests.md: mob-card-detail-ui C44
    @Test
    fun aRevertedFormRestoresTheServerValues() =
        runTest {
            val first = handle()
            val before = viewModel(first)
            before.act(TitleChange("New title"), TitleChange(SAMPLE_TITLE))

            repository.card = sampleCard(title = "Renamed elsewhere")
            val after = recreate(first)

            assertThat(after.now.title).isEqualTo("Renamed elsewhere")
            assertThat(after.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C54
    @Test
    fun aDraftForAnotherCardIsIgnoredAndRemoved() =
        runTest {
            val cardA = Uuid.parse("aaaaaaaa-0000-4000-8000-00000000000a")
            val cardB = Uuid.parse("bbbbbbbb-0000-4000-8000-00000000000b")
            repository.card = sampleCard(id = cardB, title = "B title")
            val handle =
                SavedStateHandle(
                    mapOf(
                        "cardId" to cardB.toString(),
                        "draftCardId" to cardA.toString(),
                        "draftTitle" to "A's title",
                    ),
                )

            val viewModel = viewModel(handle)

            assertThat(repository.loadCalls).containsExactly(cardB)
            assertThat(viewModel.now.title).isEqualTo("B title")
            assertThat(viewModel.now.isChanged).isFalse()
            assertThat(handle.contains("draftCardId")).isFalse()
            assertThat(handle.contains("draftTitle")).isFalse()
        }
}
