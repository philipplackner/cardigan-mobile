package com.plcoding.cardiganapp.feature.boards.presentation.detail

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.displayId
import com.plcoding.cardiganapp.core.domain.text.caseFold
import com.plcoding.cardiganapp.core.domain.text.normalizeText
import kotlin.uuid.Uuid

/** The open board's search text and selected labels. Cards match any selected label and the text (D7). */
data class BoardFilter(
    val query: String = "",
    val labelIds: Set<Uuid> = emptySet(),
    val isSearchOpen: Boolean = false,
    val isLabelListOpen: Boolean = false,
    val labelQuery: String = "",
) {
    /** True if the normalized query isn't empty or a label is selected. */
    val isActive: Boolean get() = hasText || labelIds.isNotEmpty()

    /** True if the search text is more than spaces. */
    val hasText: Boolean get() = normalizeText(query).isNotEmpty()

    /** True if phones show the search field. Wide windows always show it. */
    val showsPhoneSearch: Boolean get() = isSearchOpen || hasText
}

/** The filter after a filter action, or the same filter for any other action. */
internal fun BoardFilter.after(action: BoardAction): BoardFilter =
    when (action) {
        is BoardAction.LayoutChange -> {
            copy(isSearchOpen = action.isPhone && showsPhoneSearch)
        }

        BoardAction.SearchClick -> {
            if (showsPhoneSearch) copy(query = "", isSearchOpen = false) else copy(isSearchOpen = true)
        }

        is BoardAction.SearchTextChange -> {
            copy(query = action.text)
        }

        BoardAction.SearchTextClear -> {
            copy(query = "")
        }

        BoardAction.LabelFilterClick -> {
            copy(isLabelListOpen = true, labelQuery = "")
        }

        BoardAction.LabelFilterDismiss -> {
            copy(isLabelListOpen = false)
        }

        is BoardAction.LabelFilterToggle -> {
            val isSelected = action.labelId in labelIds
            copy(labelIds = if (isSelected) labelIds - action.labelId else labelIds + action.labelId)
        }

        BoardAction.LabelFilterClear -> {
            copy(labelIds = emptySet())
        }

        is BoardAction.LabelQueryChange -> {
            copy(labelQuery = action.text)
        }

        BoardAction.ClearFilters -> {
            copy(query = "", labelIds = emptySet())
        }

        else -> {
            this
        }
    }

/** Matches cards against one filter. Keeps each card's folded text, so typing doesn't fold long descriptions again. */
class CardMatcher {
    private var foldedCards: Map<Uuid, FoldedCard> = emptyMap()

    /** The IDs of the matching cards, or null without an active filter. */
    fun matchingIds(
        content: BoardContent,
        filter: BoardFilter,
    ): Set<Uuid>? {
        if (!filter.isActive) return null
        val cards = content.columns.flatMap { it.cards }
        val withLabels =
            cards.filter { card ->
                filter.labelIds.isEmpty() ||
                    card.labelIds.any(filter.labelIds::contains)
            }
        if (!filter.hasText) return withLabels.map { it.id }.toSet()

        val text = fold(filter.query)
        foldedCards = cards.associate { it.id to foldedCard(it) }
        return withLabels
            .filter { card ->
                foldedCards.getValue(card.id).contains(text) || fold(card.displayId(content.board.key)).contains(text)
            }.map { it.id }
            .toSet()
    }

    private fun foldedCard(card: Card): FoldedCard =
        foldedCards[card.id]?.takeIf { it.isOf(card) }
            ?: FoldedCard(card.title, card.description, fold(card.title), fold(card.description))

    private fun fold(text: String): String = caseFold(normalizeText(text))

    private class FoldedCard(
        private val title: String,
        private val description: String,
        private val foldedTitle: String,
        private val foldedDescription: String,
    ) {
        fun isOf(card: Card): Boolean = card.title == title && card.description == description

        fun contains(text: String): Boolean = text in foldedTitle || text in foldedDescription
    }
}
