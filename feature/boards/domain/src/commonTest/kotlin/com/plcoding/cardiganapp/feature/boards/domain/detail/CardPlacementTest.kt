package com.plcoding.cardiganapp.feature.boards.domain.detail

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vectors: the first, middle and last slot, an empty column, the dragged card counted in its own
 * column, hidden cards taken as neighbors, an empty set of visible cards read as "no filter", slots far
 * outside the range, unknown IDs, the stored index winning over the neighbors.
 */
class CardPlacementTest {
    private val a = card("A")
    private val b = card("B")
    private val c = card("C")
    private val d = card("D")
    private val x = card("X")

    private fun placement(
        column: Column,
        after: Card?,
        before: Card?,
        index: Int,
    ) = CardPlacement(column.id, after?.id, before?.id, index)

    private fun visible(vararg cards: Card): Set<Uuid> = cards.map { it.id }.toSet()

    // tests.md: mob-card-dnd-search-filter C01
    @Test
    fun slotsOfAnotherColumn() {
        val source = column("To do", x)
        val target = column("Review", a, b, c)
        val empty = column("Done")
        val board = board(source, target, empty)

        assertThat(board.placementFor(x.id, target.id, 0)).isEqualTo(placement(target, null, a, 0))
        assertThat(board.placementFor(x.id, target.id, 1)).isEqualTo(placement(target, a, b, 1))
        assertThat(board.placementFor(x.id, target.id, 3)).isEqualTo(placement(target, c, null, 3))
        assertThat(board.placementFor(x.id, empty.id, 0)).isEqualTo(placement(empty, null, null, 0))
    }

    // tests.md: mob-card-dnd-search-filter C02
    @Test
    fun slotsOfTheCardsOwnColumn() {
        val column = column("To do", a, b, c)
        val board = board(column)

        assertThat(board.placementFor(a.id, column.id, 1)).isEqualTo(placement(column, b, c, 1))
        assertThat(board.placementFor(a.id, column.id, 2)).isEqualTo(placement(column, c, null, 2))
        assertThat(board.placementFor(c.id, column.id, 0)).isEqualTo(placement(column, null, a, 0))
    }

    // tests.md: mob-card-dnd-search-filter C03
    @Test
    fun ownSlotWithoutAFilterIsNoPlacement() {
        val column = column("To do", a, b, c)
        val single = column("Done", d)
        val board = board(column, single)

        assertThat(board.placementFor(a.id, column.id, 0)).isNull()
        assertThat(board.placementFor(b.id, column.id, 1)).isNull()
        assertThat(board.placementFor(c.id, column.id, 2)).isNull()
        assertThat(board.placementFor(d.id, single.id, 0)).isNull()
    }

    // tests.md: mob-card-dnd-search-filter C03
    @Test
    fun ownVisibleSlotWithHiddenCardsBetweenIsNoPlacement() {
        val column = column("To do", a, b, c)
        val board = board(column)

        assertThat(board.placementFor(a.id, column.id, 0, visible(a, c))).isNull()
        assertThat(board.placementFor(c.id, column.id, 1, visible(a, c))).isNull()
        assertThat(board.placementFor(c.id, column.id, 0, visible(a, c))).isEqualTo(placement(column, null, a, 0))
    }

    // tests.md: mob-card-dnd-search-filter C03
    @Test
    fun theOnlyVisibleCardStaysBetweenHiddenOnes() {
        val column = column("To do", a, x, b)

        assertThat(board(column).placementFor(x.id, column.id, 0, visible(x))).isNull()
    }

    // tests.md: mob-card-dnd-search-filter C04
    @Test
    fun slotsWhileFiltered() {
        val source = column("To do", x)
        val ends = column("Ends visible", a, b, c, d)
        assertThat(board(source, ends).placementFor(x.id, ends.id, 1, visible(x, a, d)))
            .isEqualTo(placement(ends, a, b, 1))

        val middle = column("Middle visible", a, b, c)
        val middleBoard = board(source, middle)
        assertThat(middleBoard.placementFor(x.id, middle.id, 0, visible(x, b))).isEqualTo(placement(middle, null, b, 1))
        assertThat(middleBoard.placementFor(x.id, middle.id, 1, visible(x, b))).isEqualTo(placement(middle, b, c, 2))

        val hidden = column("None visible", a, b)
        val hiddenBoard = board(source, hidden)
        assertThat(hiddenBoard.placementFor(x.id, hidden.id, 0, visible(x))).isEqualTo(placement(hidden, b, null, 2))
        assertThat(hiddenBoard.placementFor(x.id, hidden.id, 0, emptySet())).isEqualTo(placement(hidden, b, null, 2))
    }

    // tests.md: mob-card-dnd-search-filter C05
    @Test
    fun slotsOutsideTheRangeArePulledIn() {
        val source = column("To do", x)
        val target = column("Review", a, b)
        val board = board(source, target)

        listOf(-1, Int.MIN_VALUE).forEach { slot ->
            assertThat(board.placementFor(x.id, target.id, slot), "slot $slot")
                .isEqualTo(placement(target, null, a, 0))
        }
        listOf(3, Int.MAX_VALUE).forEach { slot ->
            assertThat(board.placementFor(x.id, target.id, slot), "slot $slot")
                .isEqualTo(placement(target, b, null, 2))
        }
    }

    // tests.md: mob-card-dnd-search-filter C05
    @Test
    fun aSlotPulledInToTheOwnPlaceIsNoPlacement() {
        val column = column("To do", a, b, c)
        val board = board(column)

        assertThat(board.placementFor(c.id, column.id, 3)).isNull()
        assertThat(board.placementFor(c.id, column.id, Int.MAX_VALUE)).isNull()
        assertThat(board.placementFor(c.id, column.id, -1)).isEqualTo(placement(column, null, a, 0))
        assertThat(board.placementFor(c.id, column.id, Int.MIN_VALUE)).isEqualTo(placement(column, null, a, 0))
    }

    // tests.md: mob-card-dnd-search-filter C06
    @Test
    fun unknownIdsHaveNoPlacement() {
        val todo = column("To do", a, b, c)
        val board = board(todo, column("Done", d))

        assertThat(board.placementFor(x.id, todo.id, 0)).isNull()
        assertThat(board.placementFor(a.id, Uuid.random(), 0)).isNull()
        assertThat(board.placementAtEnd(x.id, todo.id)).isNull()
        assertThat(board.placementAtEnd(a.id, Uuid.random())).isNull()
    }

    // tests.md: mob-card-dnd-search-filter C06
    @Test
    fun endOfAColumn() {
        val todo = column("To do", a, b, c)
        val done = column("Done", d)
        val empty = column("Later")
        val board = board(todo, done, empty)

        assertThat(board.placementAtEnd(a.id, done.id)).isEqualTo(placement(done, d, null, 1))
        assertThat(board.placementAtEnd(a.id, empty.id)).isEqualTo(placement(empty, null, null, 0))
        assertThat(board.placementAtEnd(a.id, todo.id)).isEqualTo(placement(todo, c, null, 2))
        assertThat(board.placementAtEnd(c.id, todo.id)).isNull()
    }

    // tests.md: mob-card-dnd-search-filter C07
    @Test
    fun positionFallsBackFromAfterToBeforeToIndex() {
        val y = card("Y")
        val z = card("Z")
        val w = card("W")
        val placement = placement(column("Review"), after = a, before = b, index = 5)

        fun CardPlacement.among(vararg cards: Card) = positionIn(cards.map { it.id })

        assertThat(placement.among(a, b), "after A").isEqualTo(1)
        assertThat(placement.among(a, z, b), "after wins over before").isEqualTo(1)
        assertThat(placement.among(z, b), "before B").isEqualTo(1)
        assertThat(placement.among(b, z), "before B as the first card").isEqualTo(0)
        assertThat(placement.among(z, y), "index limited to the size").isEqualTo(2)
        assertThat(placement.among(), "empty list").isEqualTo(0)
        assertThat(placement.copy(index = 1).among(z, y, w), "index").isEqualTo(1)
    }

    private class Drop(
        val board: BoardContent,
        val card: Card,
        val target: Column,
        val slot: Int,
        val visibleIds: Set<Uuid>?,
    ) {
        val others = target.cards.filterNot { it.id == card.id }
        val visibleOthers = others.filter { visibleIds == null || it.id in visibleIds }
        private val ownSlot =
            target.cards
                .filter { visibleIds == null || it.id in visibleIds }
                .indexOfFirst { it.id == card.id }
        val changesNothing = ownSlot == slot
        val name = "${card.title} to ${target.name} slot $slot, visible ${
            board.columns.flatMap { it.cards }.filter { visibleIds == null || it.id in visibleIds }.map { it.title }
        }"
    }

    private fun check(drop: Drop) {
        val placement = drop.board.placementFor(drop.card.id, drop.target.id, drop.slot, drop.visibleIds)
        if (drop.changesNothing) {
            assertThat(placement, drop.name).isNull()
            return
        }
        assertThat(placement, drop.name).isNotNull()
        placement!!
        assertThat(placement.columnId, drop.name).isEqualTo(drop.target.id)
        assertThat(placement.positionIn(drop.others.map { it.id }), drop.name).isEqualTo(placement.index)

        val source =
            drop.board.columns
                .single { drop.card in it.cards }
        val move =
            CardMove(Uuid.random(), drop.board.board.id, drop.card.id, "CRD-1", source.id, source.name, placement)
        val result = drop.board.withMoves(listOf(move))
        result.columns.forEach { column ->
            val before =
                drop.board.columns
                    .single { it.id == column.id }
            assertThat(column.cards - drop.card, "${drop.name}: others in ${column.name}")
                .isEqualTo(before.cards - drop.card)
        }
        assertThat(
            result.columns
                .flatMap { it.cards }
                .count { it == drop.card },
            "${drop.name}: copies of the card",
        ).isEqualTo(1)
        val shown =
            result.columns
                .single { it.id == drop.target.id }
                .cards
                .filter { it == drop.card || it in drop.visibleOthers }
        assertThat(shown.indexOf(drop.card), "${drop.name}: visible slot").isEqualTo(drop.slot)
    }

    // tests.md: mob-card-dnd-search-filter C10
    @Test
    fun noDropLosesDoublesOrReordersOtherCards() {
        val first = column("First", a, b, c, d)
        val second = column("Second", card("E"), card("F"))
        val board = board(first, second)
        val cards = first.cards + second.cards
        val subsets = (0 until (1 shl cards.size)).map { bits -> cards.filterIndexed { i, _ -> bits shr i and 1 == 1 } }

        for (card in cards) {
            val filters = subsets.filter { card in it }.map { subset -> subset.map { it.id }.toSet() } + null
            for (target in board.columns) {
                filters
                    .flatMap { filter ->
                        val last = Drop(board, card, target, 0, filter).visibleOthers.size
                        (0..last).map { slot -> Drop(board, card, target, slot, filter) }
                    }.forEach(::check)
            }
        }
    }
}
