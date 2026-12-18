package com.plcoding.cardiganapp.feature.auth.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.networking.constructRoute
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test

/** Login and register while saving the session takes time. */
class SlowSessionStartTest {
    // adversary: mob-auth-connect AuthRepository KDoc (SignedIn before the call returns), design.md §6, session-tokens > A login that can't be saved fails
    @Test
    fun login_and_register_return_only_once_the_session_start_is_decided() =
        runTest {
            val calls =
                listOf<Pair<String, suspend AuthRepository.() -> EmptyResult<AuthError>>>(
                    "login" to { login("ann@example.com", "secret") },
                    "register" to { register("ann@example.com", "secret") },
                )
            val endings =
                listOf<Pair<EmptyResult<SessionStorageError>, EmptyResult<AuthError>>>(
                    Result.Success(Unit) to Result.Success(Unit),
                    Result.Error(SessionStorageError) to Result.Error(AuthError.Unavailable),
                )

            calls.forEach { (name, send) ->
                endings.forEach { (started, expected) ->
                    val decision = CompletableDeferred<EmptyResult<SessionStorageError>>()
                    val starter = WaitingSessionStarter(decision)
                    val repository = KtorAuthRepository(HttpClientFactory.create(answeringEngine()), starter)

                    val result = async { repository.send() }
                    starter.reached.await()
                    testScheduler.runCurrent()
                    assertThat(result.isCompleted, "$name, $started").isFalse()

                    decision.complete(started)
                    assertThat(result.await(), "$name, $started").isEqualTo(expected)
                }
            }
        }

    private class WaitingSessionStarter(
        private val decision: Deferred<EmptyResult<SessionStorageError>>,
    ) : SessionStarter {
        val reached = CompletableDeferred<Unit>()

        override suspend fun start(session: NewSession): EmptyResult<SessionStorageError> {
            reached.complete(Unit)
            return decision.await()
        }
    }

    private fun answeringEngine(): MockEngine =
        MockEngine { request ->
            val status =
                if (request.url.toString() == constructRoute("/auth/register")) {
                    HttpStatusCode.Created
                } else {
                    HttpStatusCode.OK
                }
            respond(
                content = authSessionJson.toString(),
                status = status,
                headers =
                    headersOf(
                        HttpHeaders.ContentType,
                        ContentType.Application.Json
                            .toString(),
                    ),
            )
        }

    private val authSessionJson =
        buildJsonObject {
            put("accessToken", "AT1")
            put("accessTokenExpiresAt", "2026-12-17T10:15:30Z")
            put("refreshToken", "RT1")
            putJsonObject("user") {
                put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
                put("email", "ann@example.com")
                put("createdAt", "2026-11-04T09:15:30.123Z")
            }
        }
}
