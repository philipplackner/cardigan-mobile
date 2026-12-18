package com.plcoding.cardiganapp.core.data.networking

import com.plcoding.cardiganapp.core.data.generated.dto.FieldError
import com.plcoding.cardiganapp.core.data.generated.dto.Problem
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.FieldErrorCode
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Body text → problem; null when the text isn't a readable `Problem`. */
internal fun parseProblem(body: String): ApiProblem? {
    val tree =
        try {
            apiJson.parseToJsonElement(body)
        } catch (_: SerializationException) {
            return null
        }
    if (tree !is JsonObject || !tree.hasProblemShape()) return null
    return try {
        apiJson.decodeFromJsonElement(Problem.serializer(), tree).toApiProblem()
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

// why: kotlinx.serialization accepts quoted numbers for Int/Long, so JSON types are checked on the tree first.
private fun JsonObject.hasProblemShape(): Boolean {
    val fieldErrors = this["fieldErrors"] as? JsonArray ?: return false
    return PROBLEM_STRING_FIELDS.all { this[it].isString() } &&
        this["status"].isInteger() &&
        fieldErrors.all { it is JsonObject && it.hasFieldErrorShape() }
}

private fun JsonObject.hasFieldErrorShape(): Boolean =
    this["field"].isString() &&
        this["code"].isString() &&
        this["min"].isAbsentOrInteger() &&
        this["max"].isAbsentOrInteger()

private fun JsonElement?.isString(): Boolean = this is JsonPrimitive && this !is JsonNull && isString

private fun JsonElement?.isInteger(): Boolean =
    this is JsonPrimitive && this !is JsonNull && !isString && longOrNull != null

private fun JsonElement?.isAbsentOrInteger(): Boolean = this == null || this is JsonNull || isInteger()

private fun Problem.toApiProblem(): ApiProblem =
    ApiProblem(
        code = ApiErrorCode.fromWire(code),
        fieldErrors = fieldErrors.map { it.toApiFieldError() },
    )

private fun FieldError.toApiFieldError(): ApiFieldError =
    ApiFieldError(
        field = field,
        code = FieldErrorCode.fromWire(code),
        min = min,
        max = max,
    )

private val PROBLEM_STRING_FIELDS = listOf("type", "title", "detail", "code")
