package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.FieldErrorCode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test

class ProblemParsingTest {
    // tests.md: mob-api-client C05
    @Test
    fun field_limits_pass_through_unchanged_as_int64() {
        val body =
            problemJson(
                status = 400,
                code = "VALIDATION_FAILED",
                fieldErrors =
                    listOf(
                        fieldErrorJson("position", "OUT_OF_RANGE", min = 0, max = 2),
                        fieldErrorJson("size", "TOO_LONG", max = 4_294_967_296),
                        fieldErrorJson("offset", "OUT_OF_RANGE", min = -1, max = Long.MAX_VALUE),
                        fieldErrorJson("name", "REQUIRED"),
                    ),
            ).toString()

        assertThat(parseProblem(body)).isEqualTo(
            ApiProblem(
                ApiErrorCode.VALIDATION_FAILED,
                listOf(
                    ApiFieldError("position", FieldErrorCode.OUT_OF_RANGE, 0, 2),
                    ApiFieldError("size", FieldErrorCode.TOO_LONG, null, 4_294_967_296),
                    ApiFieldError("offset", FieldErrorCode.OUT_OF_RANGE, -1, Long.MAX_VALUE),
                    ApiFieldError("name", FieldErrorCode.REQUIRED, null, null),
                ),
            ),
        )
    }

    // tests.md: mob-api-client C06
    @Test
    fun field_errors_are_kept_as_sent_in_order_including_duplicates() {
        val body =
            problemJson(
                status = 400,
                code = "VALIDATION_FAILED",
                fieldErrors =
                    listOf(
                        fieldErrorJson("labelIds[2]", "INVALID_FORMAT"),
                        fieldErrorJson("columns[0].name", "TOO_LONG", max = 100),
                        fieldErrorJson("name", "REQUIRED"),
                        fieldErrorJson("name", "INVALID_CHARACTER"),
                        fieldErrorJson("名前", "REQUIRED"),
                    ),
            ).toString()

        assertThat(parseProblem(body)).isEqualTo(
            ApiProblem(
                ApiErrorCode.VALIDATION_FAILED,
                listOf(
                    ApiFieldError("labelIds[2]", FieldErrorCode.INVALID_FORMAT),
                    ApiFieldError("columns[0].name", FieldErrorCode.TOO_LONG, max = 100),
                    ApiFieldError("name", FieldErrorCode.REQUIRED),
                    ApiFieldError("name", FieldErrorCode.INVALID_CHARACTER),
                    ApiFieldError("名前", FieldErrorCode.REQUIRED),
                ),
            ),
        )
    }

    // tests.md: mob-api-client C07
    @Test
    fun unknown_problem_fields_are_ignored() {
        val body =
            problemJson(
                status = 404,
                code = "NOT_FOUND",
                fieldErrors = listOf(fieldErrorJson("boardId", "INVALID_VALUE").with("hint", JsonPrimitive("x"))),
            ).with("instance", JsonPrimitive("/api/v1/boards/x"))
                .with("traceId", JsonPrimitive("abc"))
                .toString()

        assertThat(parseProblem(body)).isEqualTo(
            ApiProblem(ApiErrorCode.NOT_FOUND, listOf(ApiFieldError("boardId", FieldErrorCode.INVALID_VALUE))),
        )
    }

    // tests.md: mob-api-client C08
    @Test
    fun bodies_that_are_not_readable_problem_details_give_null() {
        val validFieldError = fieldErrorJson("name", "REQUIRED")
        val valid = problemJson(status = 400, code = "VALIDATION_FAILED", fieldErrors = listOf(validFieldError))
        val problemFields = listOf("type", "title", "status", "detail", "code", "fieldErrors")

        fun withFieldError(fieldError: JsonObject) = valid.with("fieldErrors", JsonArray(listOf(fieldError)))

        val rows =
            listOf(
                "empty" to "",
                "blank" to "   ",
                "json null" to "null",
                "json array" to "[]",
                "json string" to "\"text\"",
                "html" to "<html><body>Bad Gateway</body></html>",
                "truncated" to valid.toString().take(valid.toString().length / 2),
            ) +
                problemFields.map { "missing $it" to valid.without(it).toString() } +
                problemFields.map { "null $it" to valid.with(it, JsonNull).toString() } +
                listOf(
                    "numeric code" to valid.with("code", 409).toString(),
                    "object fieldErrors" to valid.with("fieldErrors", JsonObject(emptyMap())).toString(),
                    "field error without field" to withFieldError(validFieldError.without("field")).toString(),
                    "field error without code" to withFieldError(validFieldError.without("code")).toString(),
                    "string max" to withFieldError(validFieldError.with("max", JsonPrimitive("100"))).toString(),
                    "decimal max" to withFieldError(validFieldError.with("max", 1.5)).toString(),
                    "boolean min" to withFieldError(validFieldError.with("min", JsonPrimitive(true))).toString(),
                    "string status" to valid.with("status", JsonPrimitive("409")).toString(),
                    "null field error" to valid.with("fieldErrors", JsonArray(listOf(JsonNull))).toString(),
                    "null after a valid field error" to
                        valid.with("fieldErrors", JsonArray(listOf(validFieldError, JsonNull))).toString(),
                )

        rows.forEach { (name, body) ->
            assertThat(parseProblem(body), name = name).isNull()
        }
    }
}
