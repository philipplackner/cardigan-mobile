package com.plcoding.cardiganapp.core.data.networking

import io.ktor.client.plugins.logging.Logger
import co.touchlab.kermit.Logger as KermitLogger

/** Writes Ktor's HTTP log messages to Kermit with tag `HTTP` at debug severity. */
internal class KermitHttpLogger : Logger {
    private val kermit = KermitLogger.withTag(TAG)

    override fun log(message: String) {
        kermit.d(message)
    }

    private companion object {
        const val TAG = "HTTP"
    }
}
