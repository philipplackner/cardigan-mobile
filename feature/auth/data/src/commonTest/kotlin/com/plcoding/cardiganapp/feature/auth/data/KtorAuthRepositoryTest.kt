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
import com.plcoding.cardiganapp.feature.auth.data.fakes.FakeSessionStarter
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test

/** Login and register through the real HTTP client, with a fake engine and a fake session. */
class KtorAuthRepositoryTest {
    private class Call(
        val route: String,
        val successStatus: HttpStatusCode,
        val send: suspend AuthRepository.(email: String, password: String) -> EmptyResult<AuthError>,
    )

    private val login = Call("/auth/login", HttpStatusCode.OK) { email, password -> login(email, password) }
    private val register =
        Call("/auth/register", HttpStatusCode.Created) { email, password -> register(email, password) }
    private val calls = listOf(login, register)

    private fun authSessionJson(refreshToken: String? = "RT1"): JsonObject =
        buildJsonObject {
            put("accessToken", "AT1")
            put("accessTokenExpiresAt", "2026-12-17T10:15:30Z")
            if (refreshToken != null) put("refreshToken", refreshToken)
            putJsonObject("user") {
                put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
                put("email", "ann@example.com")
                put("createdAt", "2026-11-04T09:15:30.123Z")
            }
        }

    private fun engineAnswering(
        call: Call,
        body: JsonObject = authSessionJson(),
    ): MockEngine =
        MockEngine {
            respond(
                content = body.toString(),
                status = call.successStatus,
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
        starter: FakeSessionStarter,
    ): AuthRepository = KtorAuthRepository(HttpClientFactory.create(engine), starter)

    // tests.md: mob-auth-connect C32
    @Test
    fun login_and_register_send_the_fields_exactly_as_typed() =
        runTest {
            val email = "  Ann@Example.com "
            val password = " Sécret \"Pass\" 1😀 "

            calls.forEach { call ->
                val engine = engineAnswering(call)

                call.send(repository(engine, FakeSessionStarter(Result.Success(Unit))), email, password)

                val requests = engine.requestHistory
                assertThat(requests.map { it.method to it.url.toString() }, call.route)
                    .containsExactly(HttpMethod.Post to constructRoute(call.route))
                val sent =
                    requests
                        .single()
                        .body
                        .toByteArray()
                assertThat(Json.parseToJsonElement(sent.decodeToString()), "body, ${call.route}").isEqualTo(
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
            calls.forEach { call ->
                val starter = FakeSessionStarter(Result.Success(Unit))

                val result = call.send(repository(engineAnswering(call), starter), "ANN@example.com", "secret")

                assertThat(result, call.route).isEqualTo(Result.Success(Unit))
                assertThat(starter.started, "started, ${call.route}")
                    .containsExactly(NewSession("AT1", "RT1", "ann@example.com"))
            }
        }

    // tests.md: mob-auth-connect C36
    @Test
    fun a_success_without_a_refresh_token_is_a_failure() =
        runTest {
            calls.forEach { call ->
                val starter = FakeSessionStarter(Result.Success(Unit))
                val engine = engineAnswering(call, authSessionJson(refreshToken = null))

                val result = call.send(repository(engine, starter), "ann@example.com", "secret")

                assertThat(result, call.route).isEqualTo(Result.Error(AuthError.Unavailable))
                assertThat(starter.started, "started, ${call.route}").isEmpty()
            }
        }

    // tests.md: mob-auth-connect C37
    @Test
    fun a_session_that_could_not_start_is_a_failure() =
        runTest {
            val starter = FakeSessionStarter(Result.Error(SessionStorageError))
            val engine = engineAnswering(register)

            val result = repository(engine, starter).register("ann@example.com", "Correct horse 7")

            assertThat(result).isEqualTo(Result.Error(AuthError.Unavailable))
            assertThat(starter.started).containsExactly(NewSession("AT1", "RT1", "ann@example.com"))
            assertThat(engine.requestHistory.map { it.url.toString() })
                .containsExactly(constructRoute("/auth/register"))
        }
}
