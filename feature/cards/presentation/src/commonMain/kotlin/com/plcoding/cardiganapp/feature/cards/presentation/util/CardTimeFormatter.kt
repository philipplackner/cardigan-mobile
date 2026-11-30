package com.plcoding.cardiganapp.feature.cards.presentation.util

import com.plcoding.cardiganapp.core.presentation.util.UiText
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/**
 * A card timestamp in [timeZone] with a 24-hour clock: "today, HH:mm" or "yesterday, HH:mm" when
 * the date matches relative to [now], otherwise "MMM d, yyyy, HH:mm" (future dates included).
 */
fun formatCardTime(
    instant: Instant,
    now: Instant,
    timeZone: TimeZone,
): UiText = TODO()
