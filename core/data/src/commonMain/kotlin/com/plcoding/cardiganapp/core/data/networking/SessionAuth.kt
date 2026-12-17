package com.plcoding.cardiganapp.core.data.networking

import com.plcoding.cardiganapp.core.data.session.AccessTokens
import com.plcoding.cardiganapp.core.data.session.RefreshOutcome
import com.plcoding.cardiganapp.core.domain.util.DataError
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.AuthCircuitBreaker
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.request.HttpRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.util.AttributeKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

/** The refresh a request waited for failed with [error], and the session is kept. */
internal class SessionRefreshException(
    val error: DataError.Network,
) : Exception("The session refresh failed: $error")

/**
 * Sends every request with the current access token. A 401 waits for the shared refresh of [accessTokens], and the
 * request is then retried once. Install it after `HttpTimeout`, so one limit covers the request, the wait and the retry.
 */
internal fun HttpClientConfig<*>.installSessionAuth(accessTokens: AccessTokens) {
    // Before Auth, so the session is read before its token: a request never carries a token older than its session.
    install(sessionTag(accessTokens))
    install(Auth) {
        // Not in refreshTokens: Ktor runs that behind a lock, so after a failure each waiting request would refresh again.
        reAuthorizeOnResponse { response -> shouldRetry(response, accessTokens) }
        bearer {
            cacheTokens = false
            loadTokens { accessTokens.currentTokens() }
            refreshTokens { accessTokens.currentTokens() }
        }
    }
}

private class RequestSession(
    val sessionId: Long?,
    val executionContext: Job,
)

private val RequestSessionKey = AttributeKey<RequestSession>("RequestSession")

private fun sessionTag(accessTokens: AccessTokens): ClientPlugin<Unit> =
    createClientPlugin("SessionTag") {
        onRequest { request, _ ->
            request.attributes.put(
                RequestSessionKey,
                RequestSession(accessTokens.sessionId, request.executionContext),
            )
        }
    }

private suspend fun shouldRetry(
    response: HttpResponse,
    accessTokens: AccessTokens,
): Boolean {
    if (response.status != HttpStatusCode.Unauthorized) return false
    val request = response.request
    val session = request.attributes[RequestSessionKey]
    if (AuthCircuitBreaker in request.attributes) {
        accessTokens.onRetryRejected(session.sessionId, request.bearerToken())
        return false
    }
    val outcome = accessTokens.refresh(session.sessionId, request.bearerToken())
    // Ktor cancels only this context when the request's time limit passes, not the wait for the refresh.
    session.executionContext.ensureActive()
    return when (outcome) {
        RefreshOutcome.Ready -> true
        RefreshOutcome.SessionEnded -> false
        is RefreshOutcome.Failed -> throw SessionRefreshException(outcome.error)
    }
}

// Ktor's oldTokens are the current tokens, not the ones this request was sent with.
private fun HttpRequest.bearerToken(): String? = headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")

private fun AccessTokens.currentTokens(): BearerTokens? = accessToken?.let { BearerTokens(it, refreshToken = null) }
