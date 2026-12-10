package com.plcoding.cardiganapp.core.data.networking

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The longest `Retry-After` delay taken from a response; longer values count as missing. */
internal val MAX_RETRY_AFTER: Duration = 86_400.seconds

/** `Retry-After` value → delay; null unless it is a positive whole number of seconds. */
internal fun parseRetryAfter(value: String?): Duration? {
    if (value.isNullOrEmpty() || !value.all { it in '0'..'9' }) return null
    val digits = value.trimStart('0')
    if (digits.isEmpty() || digits.length > MAX_RETRY_AFTER_DIGITS) return null
    val delay = digits.toLong().seconds
    return delay.takeIf { it <= MAX_RETRY_AFTER }
}

private val MAX_RETRY_AFTER_DIGITS =
    MAX_RETRY_AFTER.inWholeSeconds
        .toString()
        .length
