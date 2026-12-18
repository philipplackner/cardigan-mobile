package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * Owns the one session of the app, so restore, refresh, login and logout always agree on which
 * session is current. Refreshes, sign-in, logout and the end of an expired session run in [scope], so a
 * caller that leaves doesn't cancel them halfway.
 *
 * The session, the state and the storage only change while [lock] is held, and network calls run
 * outside it. So a save can't land after the clear of a logout.
 */
internal class DefaultSessionManager(
    private val storage: SessionStorage,
    private val api: SessionApi,
    private val scope: CoroutineScope,
) : SessionManager,
    SessionStarter,
    AccessTokens {
    private val lock = Mutex()

    @Volatile
    private var active: ActiveSession? = null
    private var lastSessionId = 0L

    private val _state = MutableStateFlow<SessionState>(SessionState.Restoring)
    override val state: StateFlow<SessionState> = _state.asStateFlow()
    override val sessionId: Long? get() = active?.id
    override val accessToken: String? get() = active?.accessToken

    private val restoration = scope.launch(start = CoroutineStart.LAZY) { restoreStoredSession() }

    override suspend fun restore() = restoration.join()

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> =
        outlivingCaller {
            lock.withLock {
                val saved = storage.save(StoredSession(session.refreshToken, session.email))
                if (saved is Result.Error) {
                    storage.clear()
                    sendLogout(session.refreshToken)
                } else {
                    activate(session.email, session.refreshToken, session.accessToken)
                    _state.value = SessionState.SignedIn(session.email)
                }
                saved
            }
        }

    override suspend fun logout() =
        outlivingCaller {
            lock.withLock {
                active?.let { session ->
                    end(SignOutReason.LoggedOut)
                    sendLogout(session.refreshToken)
                }
                Unit
            }
        }

    override suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome {
        val running =
            lock.withLock {
                val session = active?.takeIf { it.id == sessionId } ?: return RefreshOutcome.SessionEnded
                // Before the tokens are compared: the running refresh is replacing the current one.
                session.refresh ?: run {
                    val hasNewerToken = session.accessToken != null && session.accessToken != rejectedToken
                    if (hasNewerToken) return RefreshOutcome.Ready
                    startRefresh(session)
                }
            }
        return running.await()
    }

    override suspend fun onRetryRejected(
        sessionId: Long?,
        rejectedToken: String?,
    ) = outlivingCaller {
        lock.withLock {
            val session = active?.takeIf { it.id == sessionId } ?: return@withLock
            // A 401 about a token that is being or was replaced says nothing about the renewed session.
            val isCurrentToken = session.refresh == null && session.accessToken == rejectedToken
            if (isCurrentToken) end(SignOutReason.Expired)
        }
    }

    private suspend fun restoreStoredSession() {
        val session =
            lock.withLock {
                if (_state.value != SessionState.Restoring) return
                when (val stored = storage.read()) {
                    StoredSessionState.None -> {
                        _state.value = SessionState.SignedOut(SignOutReason.NoSession)
                        return
                    }

                    StoredSessionState.Unreadable -> {
                        end(SignOutReason.Expired)
                        return
                    }

                    is StoredSessionState.Found -> {
                        activate(stored.session.email, stored.session.refreshToken, accessToken = null)
                    }
                }
            }
        refresh(session.id, rejectedToken = null)
        lock.withLock {
            if (active?.id == session.id) _state.value = SessionState.SignedIn(session.email)
        }
    }

    private fun startRefresh(session: ActiveSession): Deferred<RefreshOutcome> {
        val refresh =
            scope.async {
                val result = api.refresh(session.refreshToken)
                lock.withLock { applyRefresh(session.id, result) }
            }
        active = session.copy(refresh = refresh)
        return refresh
    }

    private suspend fun applyRefresh(
        sessionId: Long,
        result: Result<RefreshedTokens, NetworkError>,
    ): RefreshOutcome {
        val session = active?.takeIf { it.id == sessionId } ?: return RefreshOutcome.SessionEnded
        return when (result) {
            is Result.Success -> {
                applyNewTokens(session, result.data)
            }

            is Result.Error -> {
                if (result.error.isRejectedRefreshToken()) {
                    end(SignOutReason.Expired)
                    RefreshOutcome.SessionEnded
                } else {
                    active = session.copy(refresh = null)
                    RefreshOutcome.Failed(result.error.type)
                }
            }
        }
    }

    private suspend fun applyNewTokens(
        session: ActiveSession,
        tokens: RefreshedTokens,
    ): RefreshOutcome {
        val saved = storage.save(StoredSession(tokens.refreshToken, session.email))
        if (saved is Result.Error) {
            end(SignOutReason.Expired)
            sendLogout(tokens.refreshToken)
            return RefreshOutcome.SessionEnded
        }
        active = session.copy(refreshToken = tokens.refreshToken, accessToken = tokens.accessToken, refresh = null)
        return RefreshOutcome.Ready
    }

    private fun activate(
        email: String,
        refreshToken: String,
        accessToken: String?,
    ): ActiveSession =
        ActiveSession(id = ++lastSessionId, email = email, refreshToken = refreshToken, accessToken = accessToken)
            .also { active = it }

    private suspend fun end(reason: SignOutReason) {
        active = null
        storage.clear()
        _state.value = SessionState.SignedOut(reason)
    }

    private suspend fun <T> outlivingCaller(block: suspend CoroutineScope.() -> T): T =
        scope.async(block = block).await()

    private fun sendLogout(refreshToken: String) {
        scope.launch { api.logout(refreshToken) }
    }

    private fun NetworkError.isRejectedRefreshToken(): Boolean =
        type == DataError.Network.UNAUTHORIZED && problem?.code == ApiErrorCode.INVALID_REFRESH_TOKEN

    private data class ActiveSession(
        val id: Long,
        val email: String,
        val refreshToken: String,
        val accessToken: String?,
        val refresh: Deferred<RefreshOutcome>? = null,
    )
}
