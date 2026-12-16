package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns the one session of the app, so restore, refresh, login and logout always agree on which
 * session is current. Refreshes run in [scope], so a caller that leaves doesn't cancel them.
 */
@Suppress("UnusedPrivateProperty")
internal class DefaultSessionManager(
    private val storage: SessionStorage,
    private val api: SessionApi,
    private val scope: CoroutineScope,
) : SessionManager,
    SessionStarter,
    AccessTokens {
    override val state: StateFlow<SessionState> get() = TODO()
    override val sessionId: Long? get() = TODO()
    override val accessToken: String? get() = TODO()

    override suspend fun restore(): Unit = TODO()

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> = TODO()

    override suspend fun logout(): Unit = TODO()

    override suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome = TODO()

    override suspend fun onRetryRejected(sessionId: Long?): Unit = TODO()
}
