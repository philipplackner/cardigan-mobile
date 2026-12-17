package com.plcoding.cardiganapp.feature.auth.data.fakes

import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult

/** Records every session it is asked to start and answers with [result]. */
internal class FakeSessionStarter(
    private val result: EmptyResult<SessionStorageError>,
) : SessionStarter {
    val started = mutableListOf<NewSession>()

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> {
        started += session
        return result
    }
}
