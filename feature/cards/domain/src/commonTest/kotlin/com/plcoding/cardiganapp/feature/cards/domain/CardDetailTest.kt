package com.plcoding.cardiganapp.feature.cards.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlin.time.Instant
import kotlin.uuid.Uuid

// Break vectors: the first number, a three-digit number, Long.MAX_VALUE, zero padding, the separator.
class CardDetailTest {
    private fun card(number: Long) =
        CardDetail(
            id = Uuid.random(),
            number = number,
            boardKey = "CRD",
            boardName = "Cardigan v1",
            columnName = "In progress",
            title = "Title",
            description = "",
            labels = emptyList(),
            createdAt = Instant.parse("2026-10-12T12:03:00Z"),
            updatedAt = Instant.parse("2026-11-30T09:20:00Z"),
        )

    // tests.md: mob-card-detail-ui C08
    @Test
    fun keyAndNumberWithAHyphen() {
        assertThat(card(109).displayId).isEqualTo("CRD-109")
    }

    // tests.md: mob-card-detail-ui C08
    @Test
    fun firstNumberIsNotPadded() {
        assertThat(card(1).displayId).isEqualTo("CRD-1")
    }

    // tests.md: mob-card-detail-ui C08
    @Test
    fun largestNumber() {
        assertThat(card(Long.MAX_VALUE).displayId).isEqualTo("CRD-9223372036854775807")
    }
}
