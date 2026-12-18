package com.plcoding.cardiganapp.core.data.networking

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal data class LogEntry(
    val severity: Severity,
    val tag: String,
    val message: String,
)

/** Records every Kermit entry; [install] replaces the global writers until [restore]. */
@OptIn(ExperimentalAtomicApi::class)
internal class CapturingLogWriter : LogWriter() {
    private val recorded = AtomicReference(emptyList<LogEntry>())
    private var saved: List<LogWriter> = emptyList()

    val entries: List<LogEntry> get() = recorded.load()

    /** All messages split into lines, so a header line can be checked on its own. */
    val lines: List<String> get() = entries.flatMap { it.message.lines() }

    val text: String get() = entries.joinToString("\n") { it.message }

    override fun log(
        severity: Severity,
        message: String,
        tag: String,
        throwable: Throwable?,
    ) {
        val entry = LogEntry(severity, tag, message)
        while (true) {
            val current = recorded.load()
            if (recorded.compareAndSet(current, current + entry)) return
        }
    }

    fun install() {
        saved = Logger.config.logWriterList
        Logger.setLogWriters(this)
    }

    fun restore() {
        Logger.setLogWriters(saved)
    }

    // Ktor may write the response part of the log after the call has returned, so wait in real time.
    suspend fun awaitText(vararg parts: String) {
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(5.seconds) {
                while (!parts.all { it in text }) delay(10.milliseconds)
            }
        }
    }

    suspend fun awaitQuiet() {
        withContext(Dispatchers.Default) {
            var count = -1
            withTimeoutOrNull(2.seconds) {
                while (entries.size != count) {
                    count = entries.size
                    delay(200.milliseconds)
                }
            }
        }
    }
}
