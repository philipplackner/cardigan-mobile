package com.plcoding.cardiganapp.feature.cards.domain

import com.plcoding.cardiganapp.core.domain.label.Label
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * One card with everything the card detail shows. [labels] keep the repository's order; the
 * presentation layer sorts them for display.
 */
data class CardDetail(
    val id: Uuid,
    val number: Long,
    val boardKey: String,
    val boardName: String,
    val columnName: String,
    val title: String,
    val description: String,
    val labels: List<Label>,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** The card's display ID, such as `CRD-109`. Not its identity (cardigan-shared-specs `domain-card`). */
    val displayId: String get() = "$boardKey-$number"
}

/** The editable fields of a card, sent with normalized text. */
data class CardUpdate(
    val title: String,
    val description: String,
    val labelIds: Set<Uuid>,
)
