package com.plcoding.cardiganapp.feature.cards.presentation.util

import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_1
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_10
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_11
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_12
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_2
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_3
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_4
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_5
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_6
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_7
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_8
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_9
import cardiganapp.feature.cards.presentation.generated.resources.card_time_today
import cardiganapp.feature.cards.presentation.generated.resources.card_time_yesterday
import com.plcoding.cardiganapp.core.presentation.util.UiText
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Instant

/**
 * A card timestamp in [timeZone] with a 24-hour clock: "today, HH:mm" or "yesterday, HH:mm" when
 * the date matches relative to [now], otherwise "MMM d, yyyy, HH:mm" (future dates included).
 */
fun formatCardTime(
    instant: Instant,
    now: Instant,
    timeZone: TimeZone,
): UiText {
    val today = now.toLocalDateTime(timeZone).date
    val dateTime = instant.toLocalDateTime(timeZone)
    val date = dateTime.date
    val time = "${dateTime.hour.toString().padStart(2, '0')}:${dateTime.minute.toString().padStart(2, '0')}"
    return when (date) {
        today -> UiText.Resource(Res.string.card_time_today, arrayOf(time))
        today.minus(DatePeriod(days = 1)) -> UiText.Resource(Res.string.card_time_yesterday, arrayOf(time))
        else -> UiText.Resource(monthDates[date.month.number - 1], arrayOf(date.day, date.year, time))
    }
}

private val monthDates: List<StringResource> =
    listOf(
        Res.string.card_time_date_1,
        Res.string.card_time_date_2,
        Res.string.card_time_date_3,
        Res.string.card_time_date_4,
        Res.string.card_time_date_5,
        Res.string.card_time_date_6,
        Res.string.card_time_date_7,
        Res.string.card_time_date_8,
        Res.string.card_time_date_9,
        Res.string.card_time_date_10,
        Res.string.card_time_date_11,
        Res.string.card_time_date_12,
    )
