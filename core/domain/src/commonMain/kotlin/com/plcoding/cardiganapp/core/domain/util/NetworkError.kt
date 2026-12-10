package com.plcoding.cardiganapp.core.domain.util

import kotlin.time.Duration

/**
 * A failed call: status category, plus problem details and retry delay when the response had them.
 * [retryAfter] is only set for `429` responses.
 */
data class NetworkError(
    val type: DataError.Network,
    val problem: ApiProblem? = null,
    val retryAfter: Duration? = null,
) : DataError
