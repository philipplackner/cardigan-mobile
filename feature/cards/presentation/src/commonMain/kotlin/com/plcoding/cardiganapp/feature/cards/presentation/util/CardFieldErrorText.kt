package com.plcoding.cardiganapp.feature.cards.presentation.util

import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_description_invalid_character
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_description_too_long
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_title_required
import com.plcoding.cardiganapp.core.domain.text.MultiLineTextError
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.presentation.text.toUiText
import com.plcoding.cardiganapp.core.presentation.util.UiText

/** Card title copy: "Enter a title." instead of the shared "Enter a name.". */
fun NameError.toCardUiText(): UiText =
    when (this) {
        NameError.Required -> UiText.Resource(Res.string.card_detail_title_required)
        else -> toUiText()
    }

/** Card description copy. The max is grouped with commas, since the copy is English only. */
fun MultiLineTextError.toCardUiText(): UiText =
    when (this) {
        MultiLineTextError.InvalidCharacter -> {
            UiText.Resource(Res.string.card_detail_description_invalid_character)
        }

        is MultiLineTextError.TooLong -> {
            UiText.PluralResource(Res.plurals.card_detail_description_too_long, max, arrayOf(groupThousands(max)))
        }
    }

internal fun groupThousands(value: Int): String {
    val digits =
        kotlin.math
            .abs(value)
            .toString()
    val grouped =
        digits
            .reversed()
            .chunked(3)
            .joinToString(",")
            .reversed()
    return if (value < 0) "-$grouped" else grouped
}
