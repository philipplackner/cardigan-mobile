package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.StoredSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.json.JsonElement

/** What the fake storage and the fake backend saw. */
internal sealed interface TestEvent {
    /** [path] has no base URL. [authorization] joins repeated headers, so a second value can't hide. */
    data class Request(
        val method: String,
        val path: String,
        val authorization: String? = null,
        val body: JsonElement? = null,
    ) : TestEvent

    data object Read : TestEvent

    data class Save(
        val session: StoredSession,
    ) : TestEvent

    data object Clear : TestEvent
}

/** One ordered list for the storage and the backend, safe to use from several threads. */
internal class EventLog {
    private val recorded = MutableStateFlow(emptyList<TestEvent>())
    val all: List<TestEvent> get() = recorded.value
    val reads: Int get() = all.count { it == TestEvent.Read }

    operator fun plusAssign(event: TestEvent) {
        recorded.update { it + event }
    }

    /** Logs [request] and returns how many requests its path has had, this one included. */
    fun count(request: TestEvent.Request): Int =
        recorded.updateAndGet { it + request }.count { it is TestEvent.Request && it.path == request.path }

    fun requests(): List<TestEvent.Request> = all.filterIsInstance<TestEvent.Request>()

    fun requests(path: String): List<TestEvent.Request> = requests().filter { it.path == path }
}
