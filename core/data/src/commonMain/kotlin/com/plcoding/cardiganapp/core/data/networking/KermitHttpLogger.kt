package com.plcoding.cardiganapp.core.data.networking

import io.ktor.client.plugins.logging.Logger

/** Writes Ktor's HTTP log messages to Kermit with tag `HTTP` at debug severity. */
internal class KermitHttpLogger : Logger {
    override fun log(message: String): Unit = TODO()
}
