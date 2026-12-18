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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

/**
 * Owns the one session of the app, so restore, refresh, login and logout agree on which session is current.
 * The session, the state and the storage change only under [mutex]. Network calls run outside it, in [scope].
 */
internal class DefaultSessionManager(
    private val storage: SessionStorage,
    private val api: SessionApi,
    private val scope: CoroutineScope,
) : SessionManager,
    SessionStarter,
    AccessTokens {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Restoring)
    private val restoration = scope.launch(start = CoroutineStart.LAZY) { restoreStoredSession() }
    private var lastSessionId = 0L

    @Volatile
    private var active: ActiveSession? = null

    override val state: StateFlow<SessionState> = mutableState.asStateFlow()

    override val sessionId: Long?
        get() = active?.id

    override val accessToken: String?
        get() = active?.accessToken

    override suspend fun restore() = restoration.join()

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> =
        withContext(NonCancellable) {
            mutex.withLock {
                val saved = storage.save(StoredSession(session.refreshToken, session.email))
                when (saved) {
                    is Result.Success -> {
                        active = newActiveSession(session.email, session.refreshToken, session.accessToken)
                        mutableState.value = SessionState.SignedIn(session.email)
                    }

                    is Result.Error -> {
                        storage.clear()
                        sendLogout(session.refreshToken)
                    }
                }
                saved
            }
        }

    override suspend fun logout() =
        withContext(NonCancellable) {
            mutex.withLock {
                active?.let { session ->
                    endSession(SignOutReason.LoggedOut)
                    sendLogout(session.refreshToken)
                }
            }
            Unit
        }

    override suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome =
        mutex
            .withLock {
                val session = active
                when {
                    session == null || session.id != sessionId -> {
                        CompletableDeferred(RefreshOutcome.SessionEnded)
                    }

                    // Joined before the tokens are compared: the current token is the one being replaced.
                    session.refresh != null -> {
                        session.refresh
                    }

                    session.accessToken != null && session.accessToken != rejectedToken -> {
                        CompletableDeferred(RefreshOutcome.Ready)
                    }

                    else -> {
                        startRefresh(session)
                    }
                }
            }.await()

    override suspend fun onRetryRejected(
        sessionId: Long?,
        rejectedToken: String?,
    ) = withContext(NonCancellable) {
        mutex.withLock {
            val session = active
            val isCurrent =
                session != null &&
                    session.id == sessionId &&
                    session.refresh == null &&
                    session.accessToken == rejectedToken
            if (isCurrent) endSession(SignOutReason.Expired)
        }
    }

    private suspend fun restoreStoredSession() {
        val session = mutex.withLock { activateStoredSession() } ?: return
        if (session.refresh?.await() == RefreshOutcome.SessionEnded) return
        mutex.withLock {
            if (active?.id == session.id) mutableState.value = SessionState.SignedIn(session.email)
        }
    }

    private suspend fun activateStoredSession(): ActiveSession? =
        when (val stored = storage.read()) {
            StoredSessionState.None -> {
                mutableState.value = SessionState.SignedOut(SignOutReason.NoSession)
                null
            }

            StoredSessionState.Unreadable -> {
                endSession(SignOutReason.Expired)
                null
            }

            is StoredSessionState.Found -> {
                startRefresh(newActiveSession(stored.session.email, stored.session.refreshToken, accessToken = null))
                active
            }
        }

    private fun newActiveSession(
        email: String,
        refreshToken: String,
        accessToken: String?,
    ) = ActiveSession(++lastSessionId, email, refreshToken, accessToken)

    private fun startRefresh(session: ActiveSession): Deferred<RefreshOutcome> {
        val refresh =
            scope.async {
                val answer = api.refresh(session.refreshToken)
                mutex.withLock { applyRefresh(session.id, answer) }
            }
        // The refresh can't finish before this, because it needs the mutex the caller holds.
        active = session.copy(refresh = refresh)
        return refresh
    }

    private suspend fun applyRefresh(
        sessionId: Long,
        answer: Result<RefreshedTokens, NetworkError>,
    ): RefreshOutcome {
        val session = active?.takeIf { it.id == sessionId } ?: return RefreshOutcome.SessionEnded
        return when (answer) {
            is Result.Success -> saveRefreshedTokens(session, answer.data)
            is Result.Error -> handleFailedRefresh(session, answer.error)
        }
    }

    private suspend fun saveRefreshedTokens(
        session: ActiveSession,
        tokens: RefreshedTokens,
    ): RefreshOutcome =
        when (storage.save(StoredSession(tokens.refreshToken, session.email))) {
            is Result.Success -> {
                active =
                    session.copy(
                        refreshToken = tokens.refreshToken,
                        accessToken = tokens.accessToken,
                        refresh = null,
                    )
                RefreshOutcome.Ready
            }

            is Result.Error -> {
                endSession(SignOutReason.Expired)
                sendLogout(tokens.refreshToken)
                RefreshOutcome.SessionEnded
            }
        }

    private suspend fun handleFailedRefresh(
        session: ActiveSession,
        error: NetworkError,
    ): RefreshOutcome {
        val isRejected =
            error.type == DataError.Network.UNAUTHORIZED &&
                error.problem?.code == ApiErrorCode.INVALID_REFRESH_TOKEN
        if (isRejected) {
            endSession(SignOutReason.Expired)
            return RefreshOutcome.SessionEnded
        }
        active = session.copy(refresh = null)
        return RefreshOutcome.Failed(error.type)
    }

    private suspend fun endSession(reason: SignOutReason) {
        active = null
        storage.clear()
        mutableState.value = SessionState.SignedOut(reason)
    }

    private fun sendLogout(refreshToken: String) {
        scope.launch { api.logout(refreshToken) }
    }

    private data class ActiveSession(
        val id: Long,
        val email: String,
        val refreshToken: String,
        /** Null after a restore, until a refresh succeeds. */
        val accessToken: String?,
        /** The running refresh, if there is one. */
        val refresh: Deferred<RefreshOutcome>? = null,
    )
}
