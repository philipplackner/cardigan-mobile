package com.plcoding.cardiganapp.feature.cards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.EditLabelsClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.PickerClose
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.PickerQueryChange
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.PickerRetry
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.PickerToggle
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bugUpper
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.docs
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.frontend
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCard
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.zeta
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors:
 * - options in source order, checked flags ignoring the draft
 * - the cache dropped on close, reused without a reload, the query surviving a close
 * - a retry that doesn't call the source, failures changing the draft
 * - a failed reload treated as an empty list that drops labels
 * - a late result discarded because the picker closed
 * - toggles appended unsorted, Done reverting the draft
 * - the view model filtering the options, a hidden selection dropped by a search
 */
class CardDetailViewModelPickerTest : CardDetailViewModelTestBase() {
    private val failure = Result.Error(DataError.Network.NO_INTERNET)

    private fun Label.ui() = LabelUi(id, name, color)

    // tests.md: mob-card-detail-ui C34
    @Test
    fun firstOpenLoadsTheLabels() =
        runTest {
            labelSource.labels = listOf(frontend, zeta, bugUpper, api)
            val gate = labelSource.gate()
            val viewModel = loaded()

            viewModel.onAction(EditLabelsClick)
            val loading = viewModel.now.picker!!
            assertThat(loading.status).isEqualTo(PickerStatus.Loading)
            assertThat(loading.options).isEmpty()
            assertThat(loading.query).isEqualTo("")

            gate.complete(Unit)

            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Ready)
            assertThat(viewModel.optionNames).containsExactly("api", "Bug", "frontend", "zeta")
            assertThat(viewModel.optionChecks).containsExactly(true, true, true, false)
            assertThat(labelSource.calls).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui C35
    @Test
    fun reopenShowsTheCacheReloadsAndResetsTheQuery() =
        runTest {
            labelSource.labels = listOf(api, bug)
            labelSource.gate(call = 2)
            val viewModel = loaded()

            viewModel.act(EditLabelsClick, PickerQueryChange("a"), PickerClose, EditLabelsClick)

            val picker = viewModel.now.picker!!
            assertThat(picker.status).isEqualTo(PickerStatus.Ready)
            assertThat(viewModel.optionNames).containsExactly("api", "bug")
            assertThat(picker.query).isEqualTo("")
            assertThat(labelSource.calls).isEqualTo(2)
        }

    // tests.md: mob-card-detail-ui C36
    @Test
    fun firstLoadFailureAndRetry() =
        runTest {
            labelSource.results += failure
            labelSource.results += failure
            labelSource.results += Result.Success(listOf(api))
            val secondCall = labelSource.gate(call = 2)
            val thirdCall = labelSource.gate(call = 3)
            val viewModel = loaded()

            viewModel.onAction(EditLabelsClick)
            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Failed)

            viewModel.onAction(PickerRetry)
            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Loading)
            secondCall.complete(Unit)
            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Failed)
            assertThat(viewModel.labelNames).containsExactly("api", "Bug", "frontend")

            viewModel.onAction(PickerRetry)
            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Loading)
            thirdCall.complete(Unit)
            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Ready)
            assertThat(viewModel.optionNames).containsExactly("api")
            assertThat(labelSource.calls).isEqualTo(3)
        }

    // tests.md: mob-card-detail-ui C37
    @Test
    fun reloadFailureKeepsTheCacheAndDropsNothing() =
        runTest {
            labelSource.labels = listOf(api, docs)
            labelSource.results += Result.Success(listOf(api, docs))
            labelSource.results += failure
            val viewModel = loaded(sampleCard(labels = listOf(docs, api)))

            viewModel.act(EditLabelsClick, PickerClose, EditLabelsClick)

            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Ready)
            assertThat(viewModel.optionNames).containsExactly("api", "docs")
            assertThat(viewModel.labelNames).containsExactly("api", "docs")
            assertThat(viewModel.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C38
    @Test
    fun aLateLoadStillDropsMissingDraftLabels() =
        runTest {
            labelSource.labels = listOf(api)
            val gate = labelSource.gate()
            labelSource.gate(call = 2)
            val viewModel = loaded(sampleCard(labels = listOf(api, docs)))

            viewModel.act(EditLabelsClick, PickerClose)
            gate.complete(Unit)

            assertThat(viewModel.labelNames).containsExactly("api")
            assertThat(viewModel.now.isChanged).isTrue()

            viewModel.onAction(EditLabelsClick)
            assertThat(
                viewModel.now.picker!!
                    .status,
            ).isEqualTo(PickerStatus.Ready)
            assertThat(viewModel.optionNames).containsExactly("api")
        }

    // tests.md: mob-card-detail-ui C39
    @Test
    fun togglesChangeTheDraftAndDoneKeepsIt() =
        runTest {
            labelSource.labels = listOf(api, bugUpper, zeta)
            val viewModel = loaded(sampleCard(labels = listOf(bugUpper)))
            viewModel.onAction(EditLabelsClick)

            viewModel.onAction(PickerToggle(api.id))
            assertThat(viewModel.now.labels).containsExactly(api.ui(), bugUpper.ui())
            assertThat(viewModel.optionChecks).containsExactly(true, true, false)

            viewModel.onAction(PickerToggle(zeta.id))
            assertThat(viewModel.now.labels).containsExactly(api.ui(), bugUpper.ui(), zeta.ui())
            assertThat(viewModel.optionChecks).containsExactly(true, true, true)

            viewModel.onAction(PickerToggle(bugUpper.id))
            assertThat(viewModel.now.labels).containsExactly(api.ui(), zeta.ui())
            assertThat(viewModel.optionChecks).containsExactly(true, false, true)

            viewModel.onAction(PickerClose)
            assertThat(viewModel.now.labels).containsExactly(api.ui(), zeta.ui())
            assertThat(repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui C40
    @Test
    fun theQueryIsStoredRawAndTheOptionsStayUnfiltered() =
        runTest {
            labelSource.labels = listOf(frontend, bugUpper, api)
            val viewModel = loaded()
            viewModel.onAction(EditLabelsClick)

            for (query in listOf("", "   ", " api ", "API", "zzz")) {
                viewModel.onAction(PickerQueryChange(query))

                val picker = viewModel.now.picker!!
                assertThat(picker.query, "query \"$query\"").isEqualTo(query)
                assertThat(viewModel.optionNames, "query \"$query\"").containsExactly("api", "Bug", "frontend")
                assertThat(picker.status, "query \"$query\"").isEqualTo(PickerStatus.Ready)
            }
        }

    // tests.md: mob-card-detail-ui C41
    @Test
    fun filteredOutLabelsStayInTheDraft() =
        runTest {
            labelSource.labels = listOf(api, bugUpper)
            val viewModel = loaded(sampleCard(labels = listOf(bugUpper)))
            viewModel.onAction(EditLabelsClick)

            viewModel.act(PickerQueryChange("api"), PickerToggle(api.id), PickerQueryChange(""))

            assertThat(viewModel.labelNames).containsExactly("api", "Bug")
            assertThat(viewModel.optionChecks).containsExactly(true, true)
        }
}
