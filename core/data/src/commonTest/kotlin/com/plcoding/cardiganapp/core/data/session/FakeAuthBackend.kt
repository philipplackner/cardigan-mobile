package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.data.networking.constructRoute
import com.plcoding.cardiganapp.core.data.networking.problemJson
import com.plcoding.cardiganapp.core.data.networking.respondProblem
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A request to an auth endpoint as it arrived. */
internal data class AuthRequest(
    val body: JsonObject,
    val authorization: String?,
)

/**
 * Answers `/auth/refresh` and `/auth/logout` on the test's virtual time and records the requests. Refreshes get
 * [refreshAnswers] in order. Any other request, and a refresh without an answer left, ends up in [unexpected].
 */
internal class FakeAuthBackend(
    scheduler: TestCoroutineScheduler,
) {
    var refreshAnswers: List<MockRequestHandler> = emptyList()
    var logoutAnswer: MockRequestHandler = { respond(content = "", status = HttpStatusCode.NoContent) }

    val refreshes = mutableListOf<AuthRequest>()
    val logouts = mutableListOf<AuthRequest>()
    val unexpected = mutableListOf<String>()

    val refreshTokensSent: List<String?> get() = refreshes.map { it.refreshToken() }
    val logoutTokensSent: List<String?> get() = logouts.map { it.refreshToken() }

    val engine: MockEngine =
        testTimeEngine(scheduler) { request ->
            val url = request.url.toString()
            when {
                request.method == HttpMethod.Post && url == constructRoute("/auth/refresh") -> {
                    refreshes += request.toAuthRequest()
                    val answer = refreshAnswers.getOrNull(refreshes.lastIndex) ?: fail(request)
                    answer(this, request)
                }

                request.method == HttpMethod.Post && url == constructRoute("/auth/logout") -> {
                    logouts += request.toAuthRequest()
                    logoutAnswer(this, request)
                }

                else -> {
                    fail(request)
                }
            }
        }

    private fun fail(request: HttpRequestData): Nothing {
        val description = "${request.method.value} ${request.url}"
        unexpected += description
        error("Unexpected request: $description")
    }

    private fun AuthRequest.refreshToken(): String? = body["refreshToken"]?.jsonPrimitive?.content

    private suspend fun HttpRequestData.toAuthRequest(): AuthRequest =
        AuthRequest(
            body = Json.parseToJsonElement(body.toByteArray().decodeToString()).jsonObject,
            authorization = headers[HttpHeaders.Authorization],
        )
}

/** A [MockEngine] that runs on [scheduler], so handler delays and the client's timeouts use virtual time. */
internal fun testTimeEngine(
    scheduler: TestCoroutineScheduler,
    handler: MockRequestHandler,
): MockEngine =
    MockEngine(
        MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(scheduler)
            addHandler(handler)
        },
    )

internal val jsonHeaders: Headers =
    headersOf(
        HttpHeaders.ContentType,
        ContentType.Application.Json
            .toString(),
    )

/** An `AuthTokensDto` as in `api/openapi.json`; [refreshToken] is left out when null. */
internal fun authTokensJson(
    accessToken: String,
    refreshToken: String?,
): JsonObject =
    buildJsonObject {
        put("accessToken", accessToken)
        put("accessTokenExpiresAt", "2026-12-17T10:15:30Z")
        if (refreshToken != null) put("refreshToken", refreshToken)
    }

internal fun tokens(
    accessToken: String,
    refreshToken: String?,
): MockRequestHandler =
    {
        respond(
            content = authTokensJson(accessToken, refreshToken).toString(),
            status = HttpStatusCode.OK,
            headers = jsonHeaders,
        )
    }

internal fun problem(
    status: HttpStatusCode,
    code: String,
): MockRequestHandler = { respondProblem(status, problemJson(status = status.value, code = code)) }

internal fun emptyAnswer(status: HttpStatusCode): MockRequestHandler = { respond(content = "", status = status) }

internal val rejectedRefresh: MockRequestHandler = problem(HttpStatusCode.Unauthorized, "INVALID_REFRESH_TOKEN")

internal val noAnswer: MockRequestHandler = { awaitCancellation() }

/** Gives this answer only once [gate] is open. */
internal fun MockRequestHandler.behind(gate: Gate): MockRequestHandler {
    val answer = this
    return { request ->
        gate.pass()
        answer(this, request)
    }
}
