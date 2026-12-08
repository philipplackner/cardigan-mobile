package com.plcoding.cardiganapp.convention

internal const val FULL_PERCENT = 100.0

/** Whether this is a percentage from 0 to [FULL_PERCENT]. `null` and `NaN` are not. */
internal fun Double?.isPercent(): Boolean = this != null && this in 0.0..FULL_PERCENT
