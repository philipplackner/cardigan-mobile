package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.data.networking.constructRoute
import com.plcoding.cardiganapp.core.data.networking.problemJson
import com.plcoding.cardiganapp.core.data.networking.respondProblem
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.concurrent.Volatile

/** A request as it arrived. [route] is the method and the path without the base URL, e.g. `GET /users/me`. */
internal data class BackendRequest(
    val route: String,
    val authorization: String?,
    val body: JsonObject?,
)

/**
 * A backend in real time, safe to use from several threads. Protected routes accept only [validToken], unless [answer]
 * gives them other answers first. A request without an answer fails and ends up in [unexpected]. [log] gets the route
 * and the `Authorization` header of every request.
 */
internal class RealTimeBackend(
    log: CallLog,
) {
    private val answers = MutableStateFlow(emptyMap<String, List<MockRequestHandler>>())
    private val received = MutableStateFlow(emptyList<BackendRequest>())
    private val answered = MutableStateFlow(emptyList<String>())
    private val unanswered = MutableStateFlow(emptyList<String>())

    @Volatile
    var validToken: String? = null

    val requests: List<BackendRequest> get() = received.value
    val unexpected: List<String> get() = unanswered.value

    val engine: MockEngine =
        MockEngine { request ->
            val route = "${request.method.value} ${request.url.toString().removePrefix(
                constructRoute("").trimEnd('/'),
            )}"
            val arrived = request.toBackendRequest(route)
            val number = received.updateAndGet { it + arrived }.count { seen -> seen.route == route }
            log.add("$route ${arrived.authorization}")
            val answer = answers.value[route]?.getOrNull(number - 1) ?: protectedAnswers[route]
            if (answer == null) {
                unanswered.update { it + route }
                error("Unexpected request: $route")
            }
            val response = answer(this, request)
            answered.update { it + route }
            response
        }

    fun requestsTo(route: String): List<BackendRequest> = requests.filter { it.route == route }

    fun answeredCount(route: String): Int = answered.value.count { it == route }

    /** The first requests to [route] get [handlers] in order. */
    fun answer(
        route: String,
        vararg handlers: MockRequestHandler,
    ) {
        answers.update { it + (route to handlers.toList()) }
    }

    private val protectedAnswers: Map<String, MockRequestHandler> =
        mapOf(
            "GET /users/me" to
                tokenChecked(
                    buildJsonObject {
                        put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
                        put("email", "ann@example.com")
                        put("createdAt", "2026-11-04T09:15:30.123Z")
                    },
                ),
            "GET /labels" to tokenChecked(labelListJson),
        )

    private fun tokenChecked(body: JsonObject): MockRequestHandler =
        { request ->
            val token = validToken
            if (token != null && request.headers[HttpHeaders.Authorization] == "Bearer $token") {
                respond(body.toString(), HttpStatusCode.OK, jsonHeaders)
            } else {
                respondProblem(HttpStatusCode.Unauthorized, problemJson(status = 401, code = "UNAUTHENTICATED"))
            }
        }

    private suspend fun HttpRequestData.toBackendRequest(route: String): BackendRequest {
        val text = body.toByteArray().decodeToString()
        return BackendRequest(
            route = route,
            authorization = headers[HttpHeaders.Authorization],
            body = if (text.isEmpty()) null else Json.parseToJsonElement(text).jsonObject,
        )
    }
}

/** A `LabelListDto` as in `api/openapi.json`, without labels. */
internal val labelListJson: JsonObject = buildJsonObject { put("labels", JsonArray(emptyList())) }
