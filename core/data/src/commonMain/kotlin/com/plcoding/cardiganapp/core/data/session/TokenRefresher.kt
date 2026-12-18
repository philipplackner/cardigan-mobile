package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * The session's access token for the HTTP client. All 401s of a session share one refresh, which
 * runs in [scope], so a request that is cancelled doesn't cancel it for the others.
 */
internal class TokenRefresher(
    private val store: SessionStore,
    private val api: SessionApi,
    private val scope: CoroutineScope,
) : AccessTokens {
    override val sessionId: Long? get() = store.active?.id
    override val accessToken: String? get() = store.active?.accessToken

    override suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome {
        val running =
            store.withLock {
                val session = current(sessionId) ?: return RefreshOutcome.SessionEnded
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
    ) = scope.outlivingCaller {
        store.withLock {
            val session = current(sessionId) ?: return@withLock
            // A 401 about a token that is being or was replaced says nothing about the renewed session.
            val isCurrentToken = session.refresh == null && session.accessToken == rejectedToken
            if (isCurrentToken) end(SignOutReason.Expired)
        }
    }

    private fun SessionStore.Editor.startRefresh(session: ActiveSession): Deferred<RefreshOutcome> {
        val refresh =
            scope.async {
                val result = api.refresh(session.refreshToken)
                store.withLock { applyRefresh(session.id, result) }
            }
        replace(session.copy(refresh = refresh))
        return refresh
    }

    private suspend fun SessionStore.Editor.applyRefresh(
        sessionId: Long,
        result: Result<RefreshedTokens, NetworkError>,
    ): RefreshOutcome {
        val session = current(sessionId) ?: return RefreshOutcome.SessionEnded
        return when (result) {
            is Result.Success -> {
                applyNewTokens(session, result.data)
            }

            is Result.Error -> {
                if (result.error.isRejectedRefreshToken()) {
                    end(SignOutReason.Expired)
                    RefreshOutcome.SessionEnded
                } else {
                    replace(session.copy(refresh = null))
                    RefreshOutcome.Failed(result.error.type)
                }
            }
        }
    }

    private suspend fun SessionStore.Editor.applyNewTokens(
        session: ActiveSession,
        tokens: RefreshedTokens,
    ): RefreshOutcome {
        val saved = save(tokens.refreshToken, session.email)
        if (saved is Result.Error) {
            end(SignOutReason.Expired)
            scope.launch { api.logout(tokens.refreshToken) }
            return RefreshOutcome.SessionEnded
        }
        replace(session.copy(refreshToken = tokens.refreshToken, accessToken = tokens.accessToken, refresh = null))
        return RefreshOutcome.Ready
    }

    private fun NetworkError.isRejectedRefreshToken(): Boolean =
        type == DataError.Network.UNAUTHORIZED && problem?.code == ApiErrorCode.INVALID_REFRESH_TOKEN
}
