package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.label
import kotlin.test.Test

/** True if [text] finds a board's only card with [title] and [description]. */
internal fun matches(
    title: String,
    text: String,
    description: String = "",
): Boolean {
    val card = card(1, title, description = description)
    return card.id in CardMatcher().matchingIds(boardContent(column("To do", card)), BoardFilter(query = text))!!
}

/*
 * Break vectors: lowercase instead of case folding, only one side normalized, the text used as a pattern,
 * the fields joined, a cache keyed by the card ID alone, an open field counted as a filter, "no match" mixed
 * up with "no filter", an empty label selection that matches nothing.
 */
class CardMatcherTest {
    private fun assertMatch(
        title: String,
        text: String,
        expected: Boolean = true,
        description: String = "",
    ) = assertThat(matches(title, text, description), "“$text” in “$title” / “$description”").isEqualTo(expected)

    // tests.md: mob-card-dnd-search-filter C31
    @Test
    fun textIsFoldedAndNormalizedOnBothSides() {
        assertMatch("Straße", "STRASSE")
        assertMatch("Café", "CAFÉ")
        assertMatch("Sync", "CAFÉ", description = "Meet at the Café")
        assertMatch("Order ΟΔΟΣ", "οδος")
        assertMatch("ﬁx", "FIX")
        assertMatch("ISPARTA", "isparta")
        assertMatch("İstanbul", "istanbul", expected = false)
    }

    // tests.md: mob-card-dnd-search-filter C31
    @Test
    fun otherScriptsAndEmojiMatch() {
        assertMatch("Ship 🚀 now", "🚀")
        assertMatch("مرحبا بالعالم", "بالعالم")
        assertMatch("Tоken", "token", expected = false)
    }

    // tests.md: mob-card-dnd-search-filter C31
    @Test
    fun theTextIsTakenLiterally() {
        assertMatch("a.b", ".")
        assertMatch("ab", ".*", expected = false)
        assertMatch("a  b", "a b", expected = false)
    }

    // tests.md: mob-card-dnd-search-filter C31
    @Test
    fun aMatchCannotSpanTwoFields() {
        assertMatch("Fix token", "token refresh", expected = false, description = "refresh it")
    }

    // tests.md: mob-card-dnd-search-filter C31
    @Test
    fun unicodeSpacesAroundTheTextAreTrimmed() {
        assertMatch("Fix token", "\n\ttoken　")
        assertMatch("Fix login", "\n\ttoken　", expected = false)
    }

    // tests.md: mob-card-dnd-search-filter C32
    @Test
    fun everyCallUsesTheCurrentCard() {
        val matcher = CardMatcher()
        val api = label("api")
        var card = card(1, "Old title")

        fun finds(filter: BoardFilter) = card.id in matcher.matchingIds(boardContent(column("To do", card)), filter)!!

        assertThat(finds(BoardFilter("old")), "old title").isTrue()

        card = card.copy(title = "New title")
        assertThat(finds(BoardFilter("old")), "old title after the change").isFalse()
        assertThat(finds(BoardFilter("new")), "new title").isTrue()

        card = card.copy(description = "Uses a websocket")
        assertThat(finds(BoardFilter("websocket")), "new description").isTrue()

        assertThat(finds(BoardFilter("new", setOf(api.id))), "without the label").isFalse()
        card = card.copy(labelIds = listOf(api.id))
        assertThat(finds(BoardFilter("new", setOf(api.id))), "with the label").isTrue()
    }

    private val fixture = FilterFixture

    private fun state(filter: BoardFilter) =
        BoardState(
            content =
                BoardLoadState.Loaded(
                    content = fixture.board,
                    labelsById = fixture.labels.associateBy { it.id },
                    visibleCardIds = CardMatcher().matchingIds(fixture.board, filter),
                ),
            filter = filter,
        )

    // tests.md: mob-card-dnd-search-filter C33
    @Test
    fun withoutATextOrALabelNoFilterIsActive() {
        val inactive =
            listOf("", "   ", "　\n").map { BoardFilter(query = it) } +
                BoardFilter(isSearchOpen = true) +
                BoardFilter(isLabelListOpen = true) +
                BoardFilter(labelQuery = "a")
        for (filter in inactive) {
            assertThat(filter.isActive, "$filter").isFalse()
            assertThat(CardMatcher().matchingIds(fixture.board, filter), "$filter").isNull()
            val state = state(filter)
            fixture.board.columns
                .forEach { assertThat(state.visibleCards(it), "$filter").isEqualTo(it.cards) }
            assertThat(state.matchCount, "$filter").isEqualTo(12)
        }
    }

    // tests.md: mob-card-dnd-search-filter C33
    @Test
    fun aTextOrALabelActivatesTheFilter() {
        assertThat(BoardFilter(query = "a").isActive, "text").isTrue()
        assertThat(BoardFilter(labelIds = setOf(fixture.api.id)).isActive, "label").isTrue()
        assertThat(BoardFilter("a", setOf(fixture.api.id)).isActive, "both").isTrue()
        assertThat(BoardFilter("   ", setOf(fixture.api.id)).isActive, "spaces and a label").isTrue()
    }

    // tests.md: mob-card-dnd-search-filter C33
    @Test
    fun anActiveFilterWithoutAMatchIsEmptyAndNotNull() {
        val filter = BoardFilter(labelIds = setOf(fixture.docs.id))
        val ids = CardMatcher().matchingIds(fixture.board, filter)
        assertThat(ids).isEqualTo(emptySet())

        val state = state(filter)
        fixture.board.columns
            .forEach { assertThat(state.visibleCards(it)).isEmpty() }
        assertThat(state.matchCount).isEqualTo(0)
    }

    // tests.md: mob-card-dnd-search-filter C33
    @Test
    fun visibleCardsKeepTheirOrder() {
        val state = state(BoardFilter(query = "token"))
        assertThat(state.visibleCards(fixture.doing)).isEqualTo(
            fixture.doing.cards
                .take(2),
        )
        assertThat(state.matchCount).isEqualTo(3)
    }

    // tests.md: mob-card-dnd-search-filter C34
    @Test
    fun textAndLabelsDecideTogether() {
        val (api, bug, other) = listOf("api", "bug", "other").map { label(it) }
        val mixes =
            mapOf(
                "none" to emptyList(),
                "api" to listOf(api),
                "bug" to listOf(bug),
                "both" to listOf(api, bug),
                "other" to listOf(other),
            )

        fun cards(text: String): Map<String, Card> =
            mixes.entries.associate { (name, labels) -> "$text $name" to card(1, text, labels) }
        val cards = cards("token") + cards("login")
        val board = boardContent(column("To do", *cards.values.toTypedArray()))

        fun found(
            text: String,
            vararg labels: Label,
        ): List<String> {
            val ids = CardMatcher().matchingIds(board, BoardFilter(text, labels.map { it.id }.toSet()))!!
            return cards
                .filterValues { it.id in ids }
                .keys
                .toList()
        }

        assertThat(found("token"), "text only")
            .containsExactlyInAnyOrder("token none", "token api", "token bug", "token both", "token other")
        assertThat(found("token", api), "text and api").containsExactlyInAnyOrder("token api", "token both")
        assertThat(found("token", api, bug), "text, api and bug")
            .containsExactlyInAnyOrder("token api", "token bug", "token both")
        assertThat(found("", api), "api only")
            .containsExactlyInAnyOrder("token api", "token both", "login api", "login both")
        assertThat(found("", api, bug), "api and bug").containsExactlyInAnyOrder(
            "token api",
            "token bug",
            "token both",
            "login api",
            "login bug",
            "login both",
        )
    }
}
