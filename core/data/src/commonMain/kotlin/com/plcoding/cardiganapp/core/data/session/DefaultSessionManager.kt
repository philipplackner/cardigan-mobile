package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Restores, starts and ends the session in [store]. These run in [scope], so a caller that leaves
 * doesn't cancel them halfway.
 */
internal class DefaultSessionManager(
    private val store: SessionStore,
    private val tokens: TokenRefresher,
    private val api: SessionApi,
    private val scope: CoroutineScope,
) : SessionManager {
    override val state: StateFlow<SessionState> = store.state

    private val restoration = scope.launch(start = CoroutineStart.LAZY) { restoreStoredSession() }

    override suspend fun restore() = restoration.join()

    override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> =
        scope.outlivingCaller {
            store.withLock {
                val saved = save(session.refreshToken, session.email)
                if (saved is Result.Error) {
                    clearStorage()
                    sendLogout(session.refreshToken)
                } else {
                    activate(session.email, session.refreshToken, session.accessToken)
                    sessionState = SessionState.SignedIn(session.email)
                }
                saved
            }
        }

    override suspend fun logout() =
        scope.outlivingCaller {
            store.withLock {
                active?.let { session ->
                    end(SignOutReason.LoggedOut)
                    sendLogout(session.refreshToken)
                }
                Unit
            }
        }

    private suspend fun restoreStoredSession() {
        val session =
            store.withLock {
                if (sessionState != SessionState.Restoring) return
                when (val stored = read()) {
                    StoredSessionState.None -> {
                        sessionState = SessionState.SignedOut(SignOutReason.NoSession)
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
        tokens.refresh(session.id, rejectedToken = null)
        store.withLock {
            if (active?.id == session.id) sessionState = SessionState.SignedIn(session.email)
        }
    }

    private fun sendLogout(refreshToken: String) {
        scope.launch { api.logout(refreshToken) }
    }
}
