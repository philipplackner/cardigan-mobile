package com.plcoding.cardiganapp.feature.boards.domain.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vectors: a card removed before its target is checked, a second move of a card leaving a copy, an
 * answer that only brings the moved card, a card from another device showing in two columns.
 */
class BoardContentMovesTest {
    private val a = card("A")
    private val b = card("B")
    private val c = card("C")
    private val todo = column("To do", a, b)

    private fun move(
        card: Card,
        columnId: Uuid,
        after: Card?,
        index: Int,
    ) = CardMove(
        id = Uuid.random(),
        boardId = Uuid.random(),
        cardId = card.id,
        displayId = "CRD-${card.number}",
        fromColumnId = todo.id,
        fromColumnName = todo.name,
        placement = CardPlacement(columnId, after?.id, null, index),
    )

    private fun assertEveryCardOnce(board: BoardContent) {
        assertThat(
            board.columns
                .flatMap { it.cards }
                .map { it.title },
        ).containsExactlyInAnyOrder("A", "B", "C")
    }

    // tests.md: mob-card-dnd-search-filter C08
    @Test
    fun movesApplyInOrderAndImpossibleOnesAreSkipped() {
        val done = column("Done", c)
        val board = board(todo, done)
        val moves =
            listOf(
                move(a, done.id, after = c, index = 1),
                move(card("Unknown"), done.id, after = c, index = 1),
                move(b, Uuid.random(), after = null, index = 0),
                move(b, done.id, after = a, index = 2),
                move(a, todo.id, after = null, index = 0),
            )

        val afterFour = board.withMoves(moves.take(4))
        assertThat(afterFour.titles(done)).containsExactly("C", "A", "B")
        assertThat(afterFour.titles(todo)).isEmpty()
        assertEveryCardOnce(afterFour)

        val afterFive = board.withMoves(moves)
        assertThat(afterFive.titles(todo)).containsExactly("A")
        assertThat(afterFive.titles(done)).containsExactly("C", "B")
        assertEveryCardOnce(afterFive)

        assertThat(board.withMoves(emptyList())).isEqualTo(board)
    }

    // tests.md: mob-card-dnd-search-filter C08
    @Test
    fun aMoveToAnUnknownColumnLeavesTheCardInPlace() {
        val board = board(todo, column("Done", c))

        assertThat(board.withMoves(listOf(move(b, Uuid.random(), after = null, index = 0)))).isEqualTo(board)
    }

    // tests.md: mob-card-dnd-search-filter C09
    @Test
    fun theAnswerReplacesTheAffectedColumns() {
        val d = card("D")
        val review = column("Review", d)
        val done: Column = column("Done", c)
        val new = card("N")

        val answered =
            board(todo, review, done)
                .withMovedCards(MovedCards(mapOf(todo.id to listOf(b), done.id to listOf(c, a, new, d))))
        assertThat(answered.titles(todo)).containsExactly("B")
        assertThat(answered.titles(review)).isEmpty()
        assertThat(answered.titles(done)).containsExactly("C", "A", "N", "D")

        val emptied = answered.withMovedCards(MovedCards(mapOf(done.id to emptyList())))
        assertThat(emptied.titles(todo)).containsExactly("B")
        assertThat(emptied.titles(review)).isEmpty()
        assertThat(emptied.titles(done)).isEmpty()
    }
}
