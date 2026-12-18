package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import assertk.assertions.isNull
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vectors: a card's edge deciding instead of its center, the dragged card counted as a slot, no target
 * below the last card, the nearest column taken beside all columns, a column reaching past the board's edge
 * taken there, a scroll speed with the wrong sign or without a limit beyond the edge.
 */
class DropTargetTest {
    private val dragged = Uuid.random()
    private val column = Uuid.random()

    private fun columnOf(
        vararg cards: CardBounds,
        id: Uuid = column,
        left: Float = 100f,
        right: Float = 376f,
    ) = ColumnBounds(id, left, right, cards.toList())

    private fun cardAt(
        top: Float,
        bottom: Float,
        id: Uuid = Uuid.random(),
    ) = CardBounds(id, top, bottom)

    private fun slotAt(
        y: Float,
        column: ColumnBounds,
    ): Int? {
        val target = dropTargetAt(200f, y, BoardBounds(800f, 1000f, listOf(column)), dragged)
        target?.let { assertThat(it.columnId).isEqualTo(column.columnId) }
        return target?.visibleSlot
    }

    // tests.md: mob-card-dnd-search-filter C37
    @Test
    fun theCentersOfTheCardsDecideTheSlot() {
        val cards = columnOf(cardAt(100f, 200f), cardAt(210f, 310f), cardAt(320f, 420f))

        mapOf(1f to 0, 149f to 0, 150f to 1, 151f to 1, 264f to 2, 999f to 3).forEach { (y, slot) ->
            assertThat(slotAt(y, cards), "y $y").isEqualTo(slot)
        }
    }

    // tests.md: mob-card-dnd-search-filter C37
    @Test
    fun theDraggedCardIsNoSlot() {
        val cards = columnOf(cardAt(100f, 200f), cardAt(210f, 310f, dragged), cardAt(320f, 420f))

        assertThat(slotAt(999f, cards)).isEqualTo(2)
        assertThat(slotAt(260f, cards)).isEqualTo(1)
    }

    // tests.md: mob-card-dnd-search-filter C37
    @Test
    fun anEmptyColumnHasOneSlotForEveryHeight() {
        listOf(1f, 500f, 999f).forEach { assertThat(slotAt(it, columnOf()), "y $it").isEqualTo(0) }
    }

    // tests.md: mob-card-dnd-search-filter C37
    @Test
    fun cardsScrolledOutAtTheTopStillCount() {
        assertThat(slotAt(20f, columnOf(cardAt(-300f, -200f), cardAt(50f, 150f)))).isEqualTo(1)
    }

    private val first = Uuid.random()
    private val second = Uuid.random()
    private val third = Uuid.random()
    private val board =
        BoardBounds(
            700f,
            800f,
            listOf(
                columnOf(id = first, left = -200f, right = 76f),
                columnOf(id = second, left = 88f, right = 364f),
                columnOf(id = third, left = 376f, right = 652f),
            ),
        )

    private fun columnAt(
        x: Float,
        y: Float,
    ): Uuid? = dropTargetAt(x, y, board, dragged)?.columnId

    // tests.md: mob-card-dnd-search-filter C38
    @Test
    fun onlyTheColumnUnderThePointerIsATarget() {
        listOf(
            10f to first,
            75f to first,
            77f to null,
            82f to null,
            87f to null,
            89f to second,
            363f to second,
            370f to null,
            377f to third,
            651f to third,
            660f to null,
        ).forEach { (x, expected) -> assertThat(columnAt(x, 400f), "x $x").isEqualTo(expected) }

        listOf(76f to first, 88f to second, 364f to second, 376f to third, 652f to third).forEach { (x, expected) ->
            assertThat(dropTargetAt(x, 400f, board, dragged), "edge x $x").isEqualTo(DropTarget(expected, 0))
        }
    }

    // tests.md: mob-card-dnd-search-filter C38
    @Test
    fun nothingOutsideTheBoardIsATarget() {
        assertThat(columnAt(-10f, 400f), "left of the board").isNull()
        assertThat(columnAt(710f, 400f), "right of the board").isNull()
        listOf(-1f to null, 1f to second, 799f to second, 801f to null).forEach { (y, expected) ->
            assertThat(columnAt(100f, y), "y $y").isEqualTo(expected)
        }

        val filled = BoardBounds(700f, 800f, listOf(columnOf(left = -20f, right = 720f)))
        listOf(0f to 400f, 700f to 400f, 100f to 0f, 100f to 800f).forEach { (x, y) ->
            assertThat(dropTargetAt(x, y, filled, dragged), "edge x $x, y $y").isEqualTo(DropTarget(column, 0))
        }
    }

    // tests.md: mob-card-dnd-search-filter C38
    @Test
    fun aBoardWithoutColumnsHasNoTarget() {
        assertThat(dropTargetAt(100f, 400f, BoardBounds(700f, 800f, emptyList()), dragged)).isNull()
    }

    private fun speedAt(position: Float) =
        autoScrollSpeed(position, viewportSize = 400f, edgeSize = 56f, maxSpeed = 900f)

    // tests.md: mob-card-dnd-search-filter C39
    @Test
    fun nothingScrollsOutsideTheEdgeZones() {
        listOf(56f, 57f, 200f, 343f, 344f).forEach {
            assertThat(speedAt(it), "position $it").isCloseTo(0f, 0f)
        }
    }

    // tests.md: mob-card-dnd-search-filter C39
    @Test
    fun theSpeedGrowsTowardsTheEdge() {
        val towardsTheStart = listOf(55f, 40f, 10f, 0f).map(::speedAt)
        val towardsTheEnd = listOf(345f, 360f, 390f, 400f).map(::speedAt)

        assertThat(towardsTheStart.first(), "at 55").isLessThan(0f)
        assertThat(towardsTheEnd.first(), "at 345").isGreaterThan(0f)
        towardsTheStart.zipWithNext { slower, faster -> assertThat(faster, "towards the start").isLessThan(slower) }
        towardsTheEnd.zipWithNext { slower, faster -> assertThat(faster, "towards the end").isGreaterThan(slower) }
        assertThat(speedAt(390f), "390 mirrors 10").isCloseTo(-speedAt(10f), 0.01f)
        assertThat(speedAt(360f), "360 mirrors 40").isCloseTo(-speedAt(40f), 0.01f)
    }

    // tests.md: mob-card-dnd-search-filter C39
    @Test
    fun theSpeedStaysAtItsMaximumBeyondTheEdge() {
        listOf(0f, -1f, -5000f).forEach { assertThat(speedAt(it), "position $it").isCloseTo(-900f, 0.01f) }
        listOf(400f, 401f, 5000f).forEach { assertThat(speedAt(it), "position $it").isCloseTo(900f, 0.01f) }
    }

    private fun speedWithCutoutAt(position: Float) =
        autoScrollSpeed(
            position = position,
            viewportSize = 400f,
            edgeSize = 56f,
            maxSpeed = 900f,
            startInset = 50f,
            endInset = 20f,
        )

    @Test
    fun theEdgeZonesStartInsideTheCutout() {
        assertThat(speedWithCutoutAt(106f), "start zone's inner end").isCloseTo(0f, 0f)
        assertThat(speedWithCutoutAt(78f), "middle of the start zone").isCloseTo(-450f, 0.01f)
        assertThat(speedWithCutoutAt(324f), "end zone's inner end").isCloseTo(0f, 0f)
        assertThat(speedWithCutoutAt(352f), "middle of the end zone").isCloseTo(450f, 0.01f)
    }

    @Test
    fun theSpeedIsHighestNextToTheCutoutAndUnderIt() {
        listOf(50f, 25f, 0f).forEach {
            assertThat(speedWithCutoutAt(it), "position $it").isCloseTo(-900f, 0f)
        }
        listOf(380f, 390f, 400f).forEach {
            assertThat(speedWithCutoutAt(it), "position $it").isCloseTo(900f, 0f)
        }
    }
}
