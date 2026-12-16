package com.plcoding.cardiganapp.feature.auth.data

import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result

/** Records every started session and answers with [result]. */
internal class FakeSessionStarter(
    private val result: EmptyResult<SessionStorageError> = Result.Success(Unit),
) : SessionStarter {
    val started = mutableListOf<NewSession>()

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> {
        started += session
        return result
    }
}
