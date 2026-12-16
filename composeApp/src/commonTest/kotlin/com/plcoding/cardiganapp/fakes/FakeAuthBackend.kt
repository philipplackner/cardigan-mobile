package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.data.networking.constructRoute
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** [path] has no base URL. [refreshToken] is the one in the body, if any. */
data class SentRequest(
    val path: String,
    val authorization: String?,
    val refreshToken: String?,
)

typealias BackendAnswer = suspend MockRequestHandleScope.(SentRequest) -> HttpResponseData

/**
 * The auth endpoints and `/users/me`, answered by the functions in [answers]. An unexpected path is
 * kept in [unexpected], which the test has to check, because the client hides a throwing handler.
 */
class FakeAuthBackend(
    vararg answers: Pair<String, BackendAnswer>,
) {
    private val answers = answers.toMap()
    private val sent = MutableStateFlow(emptyList<SentRequest>())
    val requests: List<SentRequest> get() = sent.value
    val paths: List<String> get() = requests.map { it.path }
    val unexpected: List<String> get() = paths.filter { it !in answers }

    val engine =
        MockEngine { data ->
            val text =
                data.body
                    .toByteArray()
                    .decodeToString()
            val body = if (text.isEmpty()) null else Json.parseToJsonElement(text) as? JsonObject
            val request =
                SentRequest(
                    path =
                        data.url
                            .toString()
                            .removePrefix(constructRoute("/").trimEnd('/')),
                    authorization = data.headers[HttpHeaders.Authorization],
                    refreshToken = (body?.get("refreshToken") as? JsonPrimitive)?.contentOrNull,
                )
            sent.update { it + request }
            val answer = this@FakeAuthBackend.answers[request.path] ?: error("Unexpected request: $request")
            answer(request)
        }

    fun requestsTo(path: String): List<SentRequest> = requests.filter { it.path == path }

    companion object {
        const val LOGIN = "/auth/login"
        const val REGISTER = "/auth/register"
        const val REFRESH = "/auth/refresh"
        const val LOGOUT = "/auth/logout"
        const val ME = "/users/me"
    }
}

private fun MockRequestHandleScope.json(
    status: HttpStatusCode,
    body: JsonObject,
    contentType: String = "application/json",
): HttpResponseData = respond(body.toString(), status, headersOf(HttpHeaders.ContentType, contentType))

/** An `AuthSessionDto` for `ann@example.com` with `AT1` and `RT1`. */
fun MockRequestHandleScope.newSession(status: HttpStatusCode): HttpResponseData =
    json(
        status,
        buildJsonObject {
            put("accessToken", "AT1")
            put("accessTokenExpiresAt", "2026-12-16T12:15:00Z")
            put("refreshToken", "RT1")
            putJsonObject("user") {
                put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
                put("email", "ann@example.com")
                put("createdAt", "2026-11-04T09:15:30.123Z")
            }
        },
    )

/** An `AuthTokensDto` with `AT2` and `RT2`. */
fun MockRequestHandleScope.refreshedTokens(): HttpResponseData =
    json(
        HttpStatusCode.OK,
        buildJsonObject {
            put("accessToken", "AT2")
            put("accessTokenExpiresAt", "2026-12-16T12:30:00Z")
            put("refreshToken", "RT2")
        },
    )

fun MockRequestHandleScope.noContent(): HttpResponseData = respond("", HttpStatusCode.NoContent)

/** A `Problem`, with one field error when [field] is set. */
fun MockRequestHandleScope.problem(
    status: HttpStatusCode,
    code: String,
    field: Pair<String, String>? = null,
): HttpResponseData =
    json(
        status,
        buildJsonObject {
            put("type", "about:blank")
            put("title", "Request failed")
            put("status", status.value)
            put("detail", "The request could not be completed.")
            put("code", code)
            putJsonArray("fieldErrors") {
                field?.let { (name, error) ->
                    addJsonObject {
                        put("field", name)
                        put("code", error)
                    }
                }
            }
        },
        contentType = "application/problem+json",
    )
