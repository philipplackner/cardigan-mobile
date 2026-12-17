package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** Ordered record of what the fakes did, safe to write from several threads. */
@OptIn(ExperimentalAtomicApi::class)
internal class CallLog {
    private val recorded = AtomicReference(emptyList<String>())

    val entries: List<String> get() = recorded.load()

    fun add(entry: String) {
        while (true) {
            val current = recorded.load()
            if (recorded.compareAndSet(current, current + entry)) return
        }
    }
}

/**
 * In-memory storage, safe to use from several threads. A failing [save] still leaves the session in the store, as a
 * partial write would. [log] gets `read` when a read starts, and `save <refresh token>` and `clear` when they are done.
 */
@OptIn(ExperimentalAtomicApi::class)
internal class FakeSessionStorage(
    initial: StoredSessionState = StoredSessionState.None,
    val log: CallLog = CallLog(),
) : SessionStorage {
    private val stored = AtomicReference(initial)

    val state: StoredSessionState get() = stored.load()
    val readCalls: Int get() = log.entries.count { it == "read" }

    @Volatile
    var saveResult: EmptyResult<SessionStorageError> = Result.Success(Unit)

    @Volatile
    var readGate: Gate? = null

    @Volatile
    var saveGate: Gate? = null

    @Volatile
    var clearGate: Gate? = null

    override suspend fun read(): StoredSessionState {
        log.add("read")
        readGate?.pass()
        return stored.load()
    }

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> {
        saveGate?.pass()
        stored.store(StoredSessionState.Found(session))
        log.add("save ${session.refreshToken}")
        return saveResult
    }

    override suspend fun clear() {
        clearGate?.pass()
        stored.store(StoredSessionState.None)
        log.add("clear")
    }
}
