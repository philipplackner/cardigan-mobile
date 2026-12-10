package com.plcoding.cardiganapp.core.data.networking

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headers
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Content type the backend serves problem details with. */
internal const val PROBLEM_JSON = "application/problem+json"

/** A `Problem` as in `api/openapi.json`, with all six required fields. */
internal fun problemJson(
    status: Int,
    code: String,
    fieldErrors: List<JsonElement> = emptyList(),
    type: String = "about:blank",
    title: String = "Request failed",
    detail: String = "The request could not be completed.",
): JsonObject =
    buildJsonObject {
        put("type", type)
        put("title", title)
        put("status", status)
        put("detail", detail)
        put("code", code)
        put("fieldErrors", JsonArray(fieldErrors))
    }

/** A `FieldError` as in `api/openapi.json`; [min] and [max] are left out when null. */
internal fun fieldErrorJson(
    field: String,
    code: String,
    min: Long? = null,
    max: Long? = null,
): JsonObject =
    buildJsonObject {
        put("field", field)
        put("code", code)
        if (min != null) put("min", min)
        if (max != null) put("max", max)
    }

internal fun JsonObject.without(key: String): JsonObject = JsonObject(this - key)

internal fun JsonObject.with(
    key: String,
    value: JsonElement,
): JsonObject = JsonObject(this + (key to value))

internal fun JsonObject.with(
    key: String,
    value: Number,
): JsonObject = with(key, JsonPrimitive(value))

internal fun MockRequestHandleScope.respondProblem(
    status: HttpStatusCode,
    body: JsonObject,
    extraHeaders: Headers = Headers.Empty,
): HttpResponseData =
    respond(
        content = body.toString(),
        status = status,
        headers =
            headers {
                append(HttpHeaders.ContentType, PROBLEM_JSON)
                appendAll(extraHeaders)
            },
    )
