package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The stored session of the device, in memory and safe to use from several threads. With [failSaves]
 * a save reports an error but still leaves the session stored, like a write that stopped halfway.
 */
class FakeSessionStorage(
    start: StoredSessionState = StoredSessionState.None,
) : SessionStorage {
    private val stored = MutableStateFlow(start)
    private val saves = MutableStateFlow(emptyList<StoredSession>())
    private val clears = MutableStateFlow(0)
    private val failing = MutableStateFlow(false)

    val state: StoredSessionState get() = stored.value
    val savedSessions: List<StoredSession> get() = saves.value
    val clearCalls: Int get() = clears.value

    fun failSaves() {
        failing.value = true
    }

    override suspend fun read(): StoredSessionState = state

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> {
        saves.update { it + session }
        stored.value = StoredSessionState.Found(session)
        return if (failing.value) Result.Error(SessionStorageError) else Result.Success(Unit)
    }

    override suspend fun clear() {
        stored.value = StoredSessionState.None
        clears.update { it + 1 }
    }
}
