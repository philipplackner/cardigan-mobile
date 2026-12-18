package com.plcoding.cardiganapp.feature.boards.domain.detail

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import kotlin.test.Test

/*
 * Break vector: a card dropped above the first visible card, while the hidden card above that one leaves the
 * column before the move is sent. The visible card is then the first one, so its position is 0.
 */
class CardPlacementFallbackTest {
    // adversary: mob-card-dnd-search-filter design 2 > Rules (positionIn), card-moves > Dropping while filtered
    @Test
    fun theCardBelowIsStillFoundWhenItHasBecomeTheFirst() {
        val hidden = card("Hidden")
        val visible = card("Visible")
        val below = card("Below")
        val x = card("X")
        val source = column("To do", x)
        val target = column("Review", hidden, visible, below)

        val placement = board(source, target).placementFor(x.id, target.id, 0, setOf(x.id, visible.id))

        assertThat(placement).isNotNull()
        assertThat(placement!!.positionIn(listOf(visible.id, below.id))).isEqualTo(0)
    }
}
