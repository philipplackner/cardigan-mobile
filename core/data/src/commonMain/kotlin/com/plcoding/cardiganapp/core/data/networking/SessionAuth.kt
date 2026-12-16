package com.plcoding.cardiganapp.core.data.networking

import com.plcoding.cardiganapp.core.data.session.AccessTokens
import com.plcoding.cardiganapp.core.data.session.RefreshOutcome
import com.plcoding.cardiganapp.core.domain.util.DataError
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.AuthCircuitBreaker
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.client.utils.unwrapCancellationException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The refresh a request waited for failed with [error], and the session is kept. */
internal class SessionRefreshException(
    val error: DataError.Network,
) : Exception("The session refresh failed: $error")

/** Sends the current access token with every request, and after a 401 refreshes it and retries once. */
internal fun HttpClientConfig<*>.installSessionAuth(accessTokens: AccessTokens) {
    // Before Auth, so the request is tagged before it gets its token.
    install(sessionTagPlugin(accessTokens))
    install(Auth) {
        bearer {
            cacheTokens = false
            loadTokens { accessTokens.currentTokens() }
            refreshTokens { accessTokens.currentTokens() }
        }
        // why: Ktor calls refreshTokens behind a lock, so after a failed refresh there each waiting
        // request would start its own.
        reAuthorizeOnResponse { response -> accessTokens.shouldRetry(response) }
    }
}

/** What a request remembers from when it was first sent. Ktor copies it to the retry. */
private class SessionTag(
    val sessionId: Long?,
    val executionContext: Job,
)

private val SessionTagKey = AttributeKey<SessionTag>("SessionTag")

private fun sessionTagPlugin(accessTokens: AccessTokens) =
    createClientPlugin("SessionTag") {
        onRequest { request, _ ->
            request.attributes.put(SessionTagKey, SessionTag(accessTokens.sessionId, request.executionContext))
        }
    }

private fun AccessTokens.currentTokens(): BearerTokens? = accessToken?.let { BearerTokens(it, refreshToken = null) }

private suspend fun AccessTokens.shouldRetry(response: HttpResponse): Boolean {
    if (response.status != HttpStatusCode.Unauthorized) return false
    val attributes = response.request.attributes
    val tag = attributes[SessionTagKey]
    if (AuthCircuitBreaker in attributes) {
        onRetryRejected(tag.sessionId, response.sentAccessToken())
        return false
    }
    val outcome = refresh(tag.sessionId, response.sentAccessToken())
    tag.executionContext.throwIfTimedOut()
    return when (outcome) {
        RefreshOutcome.Ready -> true
        RefreshOutcome.SessionEnded -> false
        is RefreshOutcome.Failed -> throw SessionRefreshException(outcome.error)
    }
}

private fun HttpResponse.sentAccessToken(): String? =
    request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")

private suspend fun Job.throwIfTimedOut() {
    try {
        ensureActive()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        // Ktor cancels the request's job at its time limit, with the timeout as the cause.
        throw e.unwrapCancellationException()
    }
}
