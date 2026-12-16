package com.plcoding.cardiganapp.feature.boards.presentation.detail

import com.plcoding.cardiganapp.core.domain.board.BoardContent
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
    val isActive: Boolean get() = TODO()
}

/** Matches cards against one filter. Keeps each card's folded text, so typing doesn't fold long descriptions again. */
@Suppress("ClassCouldBeObject")
class CardMatcher {
    /** The IDs of the matching cards, or null without an active filter. */
    @Suppress("UnusedParameter")
    fun matchingIds(
        content: BoardContent,
        filter: BoardFilter,
    ): Set<Uuid>? = TODO()
}
