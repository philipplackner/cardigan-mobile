package com.plcoding.cardiganapp.core.data.networking

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The longest `Retry-After` delay taken from a response; longer values count as missing. */
internal val MAX_RETRY_AFTER: Duration = 86_400.seconds

/** `Retry-After` value → delay; null unless it is a positive whole number of seconds. */
@Suppress("UnusedParameter")
internal fun parseRetryAfter(value: String?): Duration? = TODO()
