package com.plcoding.cardiganapp.feature.auth.data

import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.flow.MutableStateFlow

/** Records every started session and answers with [result]. */
internal class FakeSessionManager(
    private val result: EmptyResult<SessionStorageError> = Result.Success(Unit),
) : SessionManager {
    override val state = MutableStateFlow<SessionState>(SessionState.Restoring)
    val started = mutableListOf<NewSession>()

    override suspend fun restore() = Unit

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> {
        started += session
        return result
    }

    override suspend fun logout() = Unit
}
