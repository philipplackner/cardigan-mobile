package com.plcoding.cardiganapp.feature.cards.presentation.util

import com.plcoding.cardiganapp.core.presentation.util.UiText
import kotlin.test.fail

/**
 * Resolves a [UiText] to its English text without the Compose resource reader, which the Android
 * host tests can't use. The templates are the English copy from the change's spec and proposal,
 * keyed by resource name. Arguments that are [UiText] themselves are resolved too.
 */
object EnglishCopy {
    private val strings =
        mapOf(
            "card_time_today" to "today, %1\$s",
            "card_time_yesterday" to "yesterday, %1\$s",
            "card_time_date_1" to "Jan %1\$d, %2\$d, %3\$s",
            "card_time_date_2" to "Feb %1\$d, %2\$d, %3\$s",
            "card_time_date_3" to "Mar %1\$d, %2\$d, %3\$s",
            "card_time_date_4" to "Apr %1\$d, %2\$d, %3\$s",
            "card_time_date_5" to "May %1\$d, %2\$d, %3\$s",
            "card_time_date_6" to "Jun %1\$d, %2\$d, %3\$s",
            "card_time_date_7" to "Jul %1\$d, %2\$d, %3\$s",
            "card_time_date_8" to "Aug %1\$d, %2\$d, %3\$s",
            "card_time_date_9" to "Sep %1\$d, %2\$d, %3\$s",
            "card_time_date_10" to "Oct %1\$d, %2\$d, %3\$s",
            "card_time_date_11" to "Nov %1\$d, %2\$d, %3\$s",
            "card_time_date_12" to "Dec %1\$d, %2\$d, %3\$s",
            "card_detail_created" to "Created %1\$s",
            "card_detail_updated" to "Updated %1\$s",
            "card_detail_title_required" to "Enter a title.",
            "card_detail_description_invalid_character" to "Remove control characters.",
            "card_detail_save_failed" to "Couldn't save %1\$s. Check your connection and try again.",
            "card_detail_delete_failed" to "Couldn't delete %1\$s. Check your connection and try again.",
            "card_detail_missing" to "This card no longer exists.",
            "name_error_required" to "Enter a name.",
            "name_error_invalid_character" to "Use a single line without control characters.",
        )

    private val plurals =
        mapOf(
            "card_detail_description_too_long" to ("Use at most %1\$s character." to "Use at most %1\$s characters."),
            "name_error_too_long" to ("Use at most %1\$d character." to "Use at most %1\$d characters."),
        )

    private val placeholder = Regex("""%(\d+)\$[ds]""")

    fun resolve(text: UiText): String =
        when (text) {
            is UiText.DynamicString -> {
                text.value
            }

            is UiText.Resource -> {
                val template = strings[text.id.key] ?: fail("No English copy for string \"${text.id.key}\"")
                format(template, text.args)
            }

            is UiText.PluralResource -> {
                val (one, other) = plurals[text.id.key] ?: fail("No English copy for plural \"${text.id.key}\"")
                format(if (text.quantity == 1) one else other, text.args)
            }
        }

    private fun format(
        template: String,
        args: Array<Any>,
    ): String =
        placeholder.replace(template) { match ->
            val index = match.groupValues[1].toInt() - 1
            val arg = args.getOrNull(index) ?: fail("Missing argument ${index + 1} for \"$template\"")
            if (arg is UiText) resolve(arg) else arg.toString()
        }
}

/** The English text of this [UiText], or null when it is null. */
val UiText?.english: String? get() = this?.let(EnglishCopy::resolve)
