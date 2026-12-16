package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.Volatile

/**
 * In-memory [SessionStorage], safe to use from several threads. Every call goes into [events]: a
 * read when it starts, a save and a clear once they are done. A save that fails still leaves the
 * session stored, like a write that stopped halfway.
 */
internal class FakeSessionStorage(
    start: StoredSessionState = StoredSessionState.None,
    private val events: EventLog = EventLog(),
) : SessionStorage {
    private val stored = MutableStateFlow(start)
    val state: StoredSessionState get() = stored.value

    @Volatile
    var saveResult: EmptyResult<SessionStorageError> = Result.Success(Unit)

    /** While a gate is set and not completed, its call waits. The wait can be cancelled. */
    @Volatile
    var readGate: CompletableDeferred<Unit>? = null

    @Volatile
    var saveGate: CompletableDeferred<Unit>? = null

    @Volatile
    var clearGate: CompletableDeferred<Unit>? = null

    override suspend fun read(): StoredSessionState {
        events += TestEvent.Read
        readGate?.await()
        return stored.value
    }

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> {
        saveGate?.await()
        stored.value = StoredSessionState.Found(session)
        events += TestEvent.Save(session)
        return saveResult
    }

    override suspend fun clear() {
        clearGate?.await()
        stored.value = StoredSessionState.None
        events += TestEvent.Clear
    }
}
