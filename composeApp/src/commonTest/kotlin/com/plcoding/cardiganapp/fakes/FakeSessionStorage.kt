package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory storage, safe to use from several threads. */
class FakeSessionStorage(
    initial: StoredSessionState = StoredSessionState.None,
) : SessionStorage {
    val state = MutableStateFlow(initial)

    override suspend fun read(): StoredSessionState = state.value

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> {
        state.value = StoredSessionState.Found(session)
        return Result.Success(Unit)
    }

    override suspend fun clear() {
        state.value = StoredSessionState.None
    }
}
