package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile

/**
 * In-memory storage, safe to use from several threads. A failing [save] still leaves the session in the store, as a
 * partial write would.
 */
class FakeSessionStorage(
    initial: StoredSessionState = StoredSessionState.None,
) : SessionStorage {
    private val saves = MutableStateFlow(emptyList<StoredSession>())

    val state = MutableStateFlow(initial)

    /** Every session passed to [save], in order. */
    val savedSessions: List<StoredSession> get() = saves.value

    @Volatile
    var saveResult: EmptyResult<SessionStorageError> = Result.Success(Unit)

    override suspend fun read(): StoredSessionState = state.value

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> {
        saves.update { it + session }
        state.value = StoredSessionState.Found(session)
        return saveResult
    }

    override suspend fun clear() {
        state.value = StoredSessionState.None
    }
}
