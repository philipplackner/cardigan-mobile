package com.plcoding.cardiganapp.feature.labels.domain

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.text.caseFold
import kotlin.uuid.Uuid

/** Limits for label names from cardigan-shared-specs `text-length`. */
object LabelNameRules {
    const val MAX_LENGTH = 30
}

/** The loaded label in [labels], other than [exceptId], whose folded name equals [name]'s, or null. */
fun findNameClash(
    labels: List<Label>,
    name: String,
    exceptId: Uuid? = null,
): Label? {
    val folded = caseFold(name)
    return labels.firstOrNull { it.id != exceptId && caseFold(it.name) == folded }
}
