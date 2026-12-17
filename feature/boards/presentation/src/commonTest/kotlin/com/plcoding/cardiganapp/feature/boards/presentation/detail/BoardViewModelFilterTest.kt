package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import kotlin.test.BeforeTest
import kotlin.test.Test

/*
 * Break vectors: a failed load counted as "no labels", one deleted label clearing the whole filter, matches
 * computed only when the filter changes, saved labels dropped because none are known before the load, the
 * search icon flipping a flag that isn't what the user sees, a layout change closing a restored open field.
 */
class BoardViewModelFilterTest : BoardViewModelTestBase() {
    private val fixture = FilterFixture

    @BeforeTest
    fun setUpFixture() {
        repository.server = fixture.board
        labels.labels = fixture.labels
    }

    private val BoardViewModel.filter get() = state.value.filter

    private fun BoardViewModel.search(text: String) = onAction(BoardAction.SearchTextChange(text))

    private fun BoardViewModel.toggle(label: Label) = onAction(BoardAction.LabelFilterToggle(label.id))

    private fun BoardViewModel.refresh() = onAction(BoardAction.Refresh(fixture.todo.id))

    private fun BoardViewModel.visibleNumbers() =
        board.columns.flatMap { column ->
            state.value
                .visibleCards(column)
                .map { it.number }
        }

    private fun filtered(): BoardViewModel =
        viewModel().apply {
            toggle(fixture.api)
            toggle(fixture.web)
            search("token")
        }

    private fun deleteOnServer(label: Label) {
        labels.labels = fixture.labels - label
    }

    // tests.md: mob-card-dnd-search-filter C23
    @Test
    fun aLabelDeletedElsewhereLeavesTheSelectionAfterARefresh() {
        val viewModel = filtered()
        assertThat(viewModel.filter.labelIds).isEqualTo(setOf(fixture.api.id, fixture.web.id))
        deleteOnServer(fixture.api)
        repository.server = fixture.boardWithoutApi

        viewModel.refresh()

        assertThat(viewModel.filter.labelIds).isEqualTo(setOf(fixture.web.id))
        assertThat(viewModel.filter.query).isEqualTo("token")
        assertThat(viewModel.visibleNumbers()).containsExactly(109L)
    }

    // tests.md: mob-card-dnd-search-filter C23
    @Test
    fun aFailedRefreshKeepsTheSelection() {
        val failures: List<() -> Unit> =
            listOf(
                { labels.results += Result.Error(DataError.Network.NO_INTERNET) },
                { repository.loadResults += Result.Error(BoardLoadError.Failed) },
            )
        for (fail in failures) {
            val viewModel = filtered()
            fail()
            viewModel.refresh()

            assertThat(viewModel.filter.labelIds).isEqualTo(setOf(fixture.api.id, fixture.web.id))
            assertThat(viewModel.filter.query).isEqualTo("token")
        }
    }

    // tests.md: mob-card-dnd-search-filter C23
    @Test
    fun aLabelDeletedWhileTheAppWasGoneIsNotRestored() {
        val handle = handle()
        viewModel(handle).apply {
            toggle(fixture.api)
            toggle(fixture.web)
            search("token")
        }
        deleteOnServer(fixture.web)

        val restored = viewModel(handle)

        assertThat(restored.filter.labelIds).isEqualTo(setOf(fixture.api.id))
        assertThat(restored.filter.query).isEqualTo("token")
    }

    // tests.md: mob-card-dnd-search-filter C24
    @Test
    fun newCardsOfARefreshGoThroughTheFilter() {
        val viewModel = viewModel().apply { search("token") }
        assertThat(viewModel.state.value.matchCount).isEqualTo(3)
        val added: List<Card> = listOf(card(130, "Token bucket"), card(131, "Other"))
        repository.server =
            fixture.board.copy(
                columns =
                    fixture.board.columns.map {
                        if (it.id == fixture.review.id) it.copy(cards = it.cards + added) else it
                    },
            )

        viewModel.refresh()

        val review: Column =
            viewModel.board.columns
                .single { it.id == fixture.review.id }
        assertThat(review.cards.map { it.number }).containsExactly(118L, 120L, 130L, 131L)
        assertThat(
            viewModel.state.value
                .visibleCards(review)
                .map { it.number },
        ).containsExactly(130L)
        assertThat(viewModel.state.value.matchCount).isEqualTo(4)
    }

    // tests.md: mob-card-dnd-search-filter C27
    @Test
    fun theFilterIsRestoredBeforeTheLoadAndAppliedAfterARetry() {
        val handle = handle()
        viewModel(handle).apply {
            search("token")
            toggle(fixture.api)
        }
        repository.loadResults += Result.Error(BoardLoadError.Failed)

        val restored = viewModel(handle)
        assertThat(restored.state.value.content).isEqualTo(BoardLoadState.Error)
        assertThat(restored.filter.query).isEqualTo("token")
        assertThat(restored.filter.labelIds).isEqualTo(setOf(fixture.api.id))

        restored.onAction(BoardAction.Retry)
        assertThat(restored.visibleNumbers()).containsExactly(101L, 112L)
        assertThat(restored.state.value.matchCount).isEqualTo(2)
    }

    // tests.md: mob-card-dnd-search-filter C27
    @Test
    fun anOpenEmptySearchFieldIsRestored() {
        val handle = handle()
        viewModel(handle).onAction(BoardAction.SearchClick)

        assertThat(viewModel(handle).filter.isSearchOpen).isTrue()
    }

    // A ViewModel with `api` selected, the search text [text], and the field's own flag set to [isOpen].
    private fun searchState(
        isOpen: Boolean,
        text: String,
    ): BoardViewModel =
        viewModel().apply {
            toggle(fixture.api)
            if (isOpen) onAction(BoardAction.SearchClick)
            if (text.isNotEmpty()) search(text)
            assertThat(filter.isSearchOpen, "arranged flag").isEqualTo(isOpen)
            assertThat(filter.query, "arranged text").isEqualTo(text)
        }

    // tests.md: mob-card-dnd-search-filter C35
    @Test
    fun theSearchIconActsOnWhatTheUserSees() {
        val closed = searchState(isOpen = false, text = "")
        closed.onAction(BoardAction.SearchClick)
        assertThat(closed.filter.isSearchOpen, "closed field opens").isTrue()
        assertThat(closed.filter.query).isEmpty()
        assertThat(closed.filter.labelIds).isEqualTo(setOf(fixture.api.id))

        for ((isOpen, text) in listOf(true to "", true to "token", false to "token")) {
            val viewModel = searchState(isOpen, text)
            viewModel.onAction(BoardAction.SearchClick)
            assertThat(viewModel.filter.isSearchOpen, "open: $isOpen, text: $text").isFalse()
            assertThat(viewModel.filter.query, "open: $isOpen, text: $text").isEmpty()
            assertThat(viewModel.filter.labelIds).isEqualTo(setOf(fixture.api.id))
        }
    }

    // tests.md: mob-card-dnd-search-filter C36
    @Test
    fun theFieldStaysOpenHoweverItsTextGoesAway() {
        val ways =
            listOf(
                BoardAction.SearchTextClear,
                BoardAction.ClearFilters,
                BoardAction.SearchTextChange(""),
            )
        for (way in ways) {
            val viewModel = viewModel()
            viewModel.onAction(BoardAction.LayoutChange(isPhone = false))
            viewModel.search("token")
            viewModel.onAction(BoardAction.LayoutChange(isPhone = true))

            viewModel.onAction(way)

            assertThat(viewModel.filter.query, "$way").isEmpty()
            assertThat(viewModel.filter.isSearchOpen, "$way").isTrue()
        }
    }

    // tests.md: mob-card-dnd-search-filter C59
    @Test
    fun thePhoneLayoutOpensTheFieldOnlyForAText() {
        for ((isOpen, text) in listOf(true to "", false to "", true to "token", false to "token")) {
            val viewModel = searchState(isOpen, text)
            viewModel.onAction(BoardAction.LayoutChange(isPhone = true))
            assertThat(viewModel.filter.isSearchOpen, "open: $isOpen, text: $text")
                .isEqualTo(isOpen || text.isNotEmpty())
            assertThat(viewModel.filter.query).isEqualTo(text)
        }
    }

    // tests.md: mob-card-dnd-search-filter C59
    @Test
    fun theWideLayoutAlwaysClosesTheField() {
        for ((isOpen, text) in listOf(true to "", false to "", true to "token", false to "token")) {
            val viewModel = searchState(isOpen, text)
            viewModel.onAction(BoardAction.LayoutChange(isPhone = false))
            assertThat(viewModel.filter.isSearchOpen, "open: $isOpen, text: $text").isFalse()
            assertThat(viewModel.filter.query).isEqualTo(text)
        }
    }

    // tests.md: mob-card-dnd-search-filter C59
    @Test
    fun clearingTheTextOnAPhoneKeepsTheFieldOpen() {
        val viewModel = searchState(isOpen = false, text = "token")
        viewModel.onAction(BoardAction.LayoutChange(isPhone = true))

        viewModel.onAction(BoardAction.SearchTextClear)

        assertThat(viewModel.filter.isSearchOpen).isTrue()
        assertThat(viewModel.filter.query).isEmpty()
    }
}
