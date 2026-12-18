package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.isEmpty
import com.plcoding.cardiganapp.core.data.BuildKonfig
import com.plcoding.cardiganapp.core.data.networking.problemJson
import com.plcoding.cardiganapp.core.data.networking.respondProblem
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal const val ANN_EMAIL = "ann@example.com"
internal const val REFRESH = "/auth/refresh"
internal const val LOGOUT = "/auth/logout"
internal const val ME = "/users/me"

/** Answers one path. The number counts the requests to that path, starting with 1. */
internal typealias Answer = suspend MockRequestHandleScope.(TestEvent.Request, Int) -> HttpResponseData

/**
 * A [MockEngine] with one [Answer] per path. Logs each request into [events] when it arrives.
 * Call [assertNoUnexpectedRequests] at the end: an exception in a handler would only reach the client.
 */
internal class FakeBackend(
    private val events: EventLog = EventLog(),
    engineDispatcher: CoroutineDispatcher? = null,
) {
    private val answers = MutableStateFlow(emptyMap<String, Answer>())
    private val answered = MutableStateFlow(emptyList<String>())

    val engine =
        MockEngine(
            MockEngineConfig().apply {
                engineDispatcher?.let { dispatcher = it }
                addHandler { data -> handle(data) }
            },
        )

    fun on(
        path: String,
        answer: Answer,
    ) {
        answers.update { it + (path to answer) }
    }

    fun requests(path: String): List<TestEvent.Request> = events.requests(path)

    fun answeredCount(path: String): Int = answered.value.count { it == path }

    /** The refresh tokens sent to [path], in order. */
    fun sentRefreshTokens(path: String): List<String?> =
        requests(path).map {
            it.body
                ?.jsonObject
                ?.get("refreshToken")
                ?.jsonPrimitive
                ?.content
        }

    fun assertNoUnexpectedRequests() {
        assertThat(events.requests().filter { it.path !in answers.value }, name = "unexpected requests").isEmpty()
    }

    private suspend fun MockRequestHandleScope.handle(data: HttpRequestData): HttpResponseData {
        val request = data.toEvent()
        val number = events.count(request)
        val answer = answers.value[request.path] ?: error("Unexpected request: $request")
        val response = answer(request, number)
        answered.update { it + request.path }
        return response
    }

    private suspend fun HttpRequestData.toEvent(): TestEvent.Request {
        val text = body.toByteArray().decodeToString()
        return TestEvent.Request(
            method = method.value,
            path = url.toString().removePrefix(BuildKonfig.BASE_URL),
            authorization = headers.getAll(HttpHeaders.Authorization)?.joinToString(" | "),
            body = if (text.isEmpty()) null else Json.parseToJsonElement(text),
        )
    }
}

/** The body of a refresh or logout request, as in `RefreshRequest` and `LogoutRequest`. */
internal fun refreshTokenBody(refreshToken: String): JsonElement =
    buildJsonObject {
        put("refreshToken", refreshToken)
        put("refreshTokenTransport", "BODY")
    }

/** An `AuthTokensDto`; a null [refreshToken] is left out. */
internal fun tokensJson(
    accessToken: String,
    refreshToken: String?,
    expiresAt: String = "2026-12-16T12:15:00Z",
): JsonObject =
    buildJsonObject {
        put("accessToken", accessToken)
        put("accessTokenExpiresAt", expiresAt)
        if (refreshToken != null) put("refreshToken", JsonPrimitive(refreshToken))
    }

internal fun MockRequestHandleScope.respondJson(
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData =
    respond(
        content = body,
        status = status,
        headers =
            headersOf(
                HttpHeaders.ContentType,
                ContentType.Application.Json
                    .toString(),
            ),
    )

internal fun MockRequestHandleScope.respondTokens(
    accessToken: String,
    refreshToken: String?,
): HttpResponseData = respondJson(tokensJson(accessToken, refreshToken).toString())

/** A `CurrentUserDto`. */
internal fun MockRequestHandleScope.respondUser(): HttpResponseData =
    respondJson(
        buildJsonObject {
            put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
            put("email", ANN_EMAIL)
            put("createdAt", "2026-11-04T09:15:30.123Z")
        }.toString(),
    )

internal fun MockRequestHandleScope.respondNoContent(): HttpResponseData =
    respond(content = "", status = HttpStatusCode.NoContent)

internal fun MockRequestHandleScope.respondProblemCode(
    status: HttpStatusCode,
    code: String,
): HttpResponseData = respondProblem(status, problemJson(status = status.value, code = code))

internal fun MockRequestHandleScope.respondUnauthenticated(): HttpResponseData =
    respondProblemCode(HttpStatusCode.Unauthorized, "UNAUTHENTICATED")

/** Runs [success] only when the request carries [validToken]; otherwise answers 401 `UNAUTHENTICATED`. */
internal fun MockRequestHandleScope.checkingToken(
    request: TestEvent.Request,
    validToken: String?,
    success: MockRequestHandleScope.() -> HttpResponseData,
): HttpResponseData =
    if (validToken != null && request.authorization == "Bearer $validToken") success() else respondUnauthenticated()
