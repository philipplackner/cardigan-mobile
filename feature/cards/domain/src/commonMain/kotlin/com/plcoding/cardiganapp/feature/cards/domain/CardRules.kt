package com.plcoding.cardiganapp.feature.cards.domain

import com.plcoding.cardiganapp.core.domain.text.MultiLineTextError
import com.plcoding.cardiganapp.core.domain.text.NameError

/** Card field limits from cardigan-shared-specs `domain-card`. */
object CardRules {
    const val TITLE_MAX = 200
    const val DESCRIPTION_MAX = 10_000
}

/** Normalizes [raw] as a single-line title and returns the first broken rule, or null. */
fun validateCardTitle(raw: String): NameError? = TODO()

/** Normalizes [raw] as multi-line text and returns the first broken rule, or null. */
fun validateCardDescription(raw: String): MultiLineTextError? = TODO()
