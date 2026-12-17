package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.data.networking.constructRoute
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** A request as it arrived. [route] is the method and the path without the base URL, e.g. `POST /auth/login`. */
data class ReceivedRequest(
    val route: String,
    val authorization: String?,
    val refreshToken: String?,
)

/**
 * The backend behind a [MockEngine], safe to use from several threads. It records every request and answers the routes
 * set with [answer]. A request to any other route fails and ends up in [unexpected].
 */
class FakeAuthBackend {
    private val answers = MutableStateFlow(emptyMap<String, MockRequestHandler>())
    private val received = MutableStateFlow(emptyList<ReceivedRequest>())
    private val unanswered = MutableStateFlow(emptyList<String>())

    val requests: List<ReceivedRequest> get() = received.value
    val routes: List<String> get() = requests.map { it.route }
    val unexpected: List<String> get() = unanswered.value

    val engine: MockEngine =
        MockEngine { request ->
            val path =
                request.url
                    .toString()
                    .removePrefix(constructRoute("").trimEnd('/'))
            val route = "${request.method.value} $path"
            val refreshToken = request.refreshToken()
            received.update { it + ReceivedRequest(route, request.headers[HttpHeaders.Authorization], refreshToken) }
            val answer = answers.value[route]
            if (answer == null) {
                unanswered.update { it + route }
                error("Unexpected request: $route")
            }
            answer(this, request)
        }

    fun answer(
        route: String,
        answer: MockRequestHandler,
    ) {
        answers.update { it + (route to answer) }
    }

    private suspend fun HttpRequestData.refreshToken(): String? {
        val text = body.toByteArray().decodeToString()
        if (text.isEmpty()) return null
        return Json
            .parseToJsonElement(text)
            .jsonObject["refreshToken"]
            ?.jsonPrimitive
            ?.content
    }
}

/** Holds back an answer until the test calls [open]. */
class Gate(
    private val opened: CompletableDeferred<Unit> = CompletableDeferred(),
) {
    suspend fun pass() = opened.await()

    fun open() {
        opened.complete(Unit)
    }
}

/** Gives this answer only once [gate] is open. */
fun MockRequestHandler.behind(gate: Gate): MockRequestHandler {
    val answer = this
    return { request ->
        gate.pass()
        answer(this, request)
    }
}

val noContent: MockRequestHandler = { respond(content = "", status = HttpStatusCode.NoContent) }

/** An `AuthSessionDto` as in `api/openapi.json`, as login (200) and register (201) return it. */
fun authSession(
    accessToken: String,
    refreshToken: String,
    email: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): MockRequestHandler =
    json(status) {
        put("accessToken", accessToken)
        put("accessTokenExpiresAt", EXPIRES_AT)
        put("refreshToken", refreshToken)
        putJsonObject("user") { putUser(email) }
    }

/** An `AuthTokensDto` as in `api/openapi.json`. */
fun authTokens(
    accessToken: String,
    refreshToken: String,
): MockRequestHandler =
    json(HttpStatusCode.OK) {
        put("accessToken", accessToken)
        put("accessTokenExpiresAt", EXPIRES_AT)
        put("refreshToken", refreshToken)
    }

/** A `CurrentUserDto` for requests that carry [validToken], and a 401 for all others. */
fun currentUserFor(validToken: String): MockRequestHandler {
    val user = json(HttpStatusCode.OK) { putUser("ann@example.com") }
    val unauthenticated = problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED")
    return { request ->
        val answer = if (request.headers[HttpHeaders.Authorization] == "Bearer $validToken") user else unauthenticated
        answer(this, request)
    }
}

/** A `Problem` as in `api/openapi.json`. [fieldErrors] are pairs of field and code. */
fun problem(
    status: HttpStatusCode,
    code: String,
    vararg fieldErrors: Pair<String, String>,
): MockRequestHandler =
    json(status, contentType = "application/problem+json") {
        put("type", "about:blank")
        put("title", "Request failed")
        put("status", status.value)
        put("detail", "The request could not be completed.")
        put("code", code)
        put("fieldErrors", JsonArray(fieldErrors.map { (field, fieldCode) -> fieldError(field, fieldCode) }))
    }

private const val EXPIRES_AT = "2026-12-17T10:15:30Z"

private fun fieldError(
    field: String,
    code: String,
): JsonObject =
    buildJsonObject {
        put("field", field)
        put("code", code)
    }

private fun JsonObjectBuilder.putUser(email: String) {
    put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
    put("email", email)
    put("createdAt", "2026-11-04T09:15:30.123Z")
}

private fun json(
    status: HttpStatusCode,
    contentType: String =
        ContentType.Application.Json
            .toString(),
    body: JsonObjectBuilder.() -> Unit,
): MockRequestHandler {
    val content = buildJsonObject(body).toString()
    return { respond(content, status, headersOf(HttpHeaders.ContentType, contentType)) }
}
