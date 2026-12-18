package com.plcoding.cardiganapp.feature.auth.data

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.networking.constructRoute
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test

class KtorAuthRepositoryTest {
    private class Call(
        val route: String,
        val status: HttpStatusCode,
        val send: suspend AuthRepository.(email: String, password: String) -> EmptyResult<AuthError>,
    )

    private val login = Call("/auth/login", HttpStatusCode.OK) { email, password -> login(email, password) }
    private val register =
        Call("/auth/register", HttpStatusCode.Created) { email, password -> register(email, password) }

    private val authSessionDtoJson =
        buildJsonObject {
            put("accessToken", "AT1")
            put("accessTokenExpiresAt", "2026-12-16T12:15:00Z")
            put("refreshToken", "RT1")
            put(
                "user",
                buildJsonObject {
                    put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
                    put("email", "ann@example.com")
                    put("createdAt", "2026-11-04T09:15:30.123Z")
                },
            )
        }

    private fun engineAnswering(
        call: Call,
        body: JsonObject = authSessionDtoJson,
    ) = MockEngine {
        respond(
            content = body.toString(),
            status = call.status,
            headers =
                headersOf(
                    HttpHeaders.ContentType,
                    ContentType.Application.Json
                        .toString(),
                ),
        )
    }

    private fun repository(
        engine: MockEngine,
        sessionManager: FakeSessionManager,
    ) = KtorAuthRepository(HttpClientFactory.create(engine), sessionManager)

    private fun HttpRequestData.line() = "${method.value} $url"

    // tests.md: mob-auth-connect C32
    @Test
    fun login_and_register_send_the_fields_exactly_as_typed() =
        runTest {
            val email = "  Ann@Example.com "
            val password = " Sécret \"Pass\" 1😀 "

            listOf(login, register).forEach { call ->
                val engine = engineAnswering(call)

                repository(engine, FakeSessionManager()).(call.send)(email, password)

                assertThat(engine.requestHistory.map { it.line() })
                    .containsExactly("POST ${constructRoute(call.route)}")
                val body =
                    engine.requestHistory
                        .single()
                        .body
                        .toByteArray()
                        .decodeToString()
                assertThat(Json.parseToJsonElement(body), name = call.route).isEqualTo(
                    buildJsonObject {
                        put("email", email)
                        put("password", password)
                        put("refreshTokenTransport", "BODY")
                    },
                )
            }
        }

    // tests.md: mob-auth-connect C33
    @Test
    fun a_success_starts_the_session_with_the_returned_values() =
        runTest {
            listOf(login, register).forEach { call ->
                val session = FakeSessionManager()

                val result = repository(engineAnswering(call), session).(call.send)("ANN@example.com", "secret")

                assertThat(result, name = call.route).isEqualTo(Result.Success(Unit))
                assertThat(session.started, name = call.route)
                    .containsExactly(NewSession("AT1", "RT1", "ann@example.com"))
            }
        }

    // tests.md: mob-auth-connect C36
    @Test
    fun a_success_without_a_refresh_token_is_a_failure() =
        runTest {
            listOf(login, register).forEach { call ->
                val session = FakeSessionManager()
                val engine = engineAnswering(call, JsonObject(authSessionDtoJson - "refreshToken"))

                val result = repository(engine, session).(call.send)("ann@example.com", "secret")

                assertThat(result, name = call.route).isEqualTo(Result.Error(AuthError.Unavailable))
                assertThat(session.started, name = call.route).isEmpty()
            }
        }

    // tests.md: mob-auth-connect C37
    @Test
    fun a_session_that_could_not_start_is_a_failure() =
        runTest {
            val session = FakeSessionManager(Result.Error(SessionStorageError))
            val engine = engineAnswering(register)

            val result = repository(engine, session).register("ann@example.com", "secret")

            assertThat(result).isEqualTo(Result.Error(AuthError.Unavailable))
            assertThat(session.started).containsExactly(NewSession("AT1", "RT1", "ann@example.com"))
            assertThat(engine.requestHistory.map { it.line() })
                .containsExactly("POST ${constructRoute("/auth/register")}")
        }
}
