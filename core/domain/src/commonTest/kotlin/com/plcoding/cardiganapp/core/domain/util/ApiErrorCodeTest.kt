package com.plcoding.cardiganapp.core.domain.util

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEqualTo
import kotlin.test.Test

class ApiErrorCodeTest {
    // tests.md: mob-api-client C01
    @Test
    fun every_listed_wire_code_maps_to_its_constant() {
        val expected =
            listOf(
                "VALIDATION_FAILED" to ApiErrorCode.VALIDATION_FAILED,
                "MALFORMED_REQUEST" to ApiErrorCode.MALFORMED_REQUEST,
                "UNAUTHENTICATED" to ApiErrorCode.UNAUTHENTICATED,
                "INVALID_CREDENTIALS" to ApiErrorCode.INVALID_CREDENTIALS,
                "INVALID_REFRESH_TOKEN" to ApiErrorCode.INVALID_REFRESH_TOKEN,
                "NOT_FOUND" to ApiErrorCode.NOT_FOUND,
                "ROUTE_NOT_FOUND" to ApiErrorCode.ROUTE_NOT_FOUND,
                "CONFLICT" to ApiErrorCode.CONFLICT,
                "PAYLOAD_TOO_LARGE" to ApiErrorCode.PAYLOAD_TOO_LARGE,
                "UNSUPPORTED_MEDIA_TYPE" to ApiErrorCode.UNSUPPORTED_MEDIA_TYPE,
                "INVALID_EXPORT_FILE" to ApiErrorCode.INVALID_EXPORT_FILE,
                "RATE_LIMITED" to ApiErrorCode.RATE_LIMITED,
                "INTERNAL_ERROR" to ApiErrorCode.INTERNAL_ERROR,
            )

        expected.forEach { (wire, code) ->
            assertThat(ApiErrorCode.fromWire(wire), name = wire).isEqualTo(code)
        }
        assertThat(ApiErrorCode.entries)
            .containsExactlyInAnyOrder(*(expected.map { it.second } + ApiErrorCode.UNKNOWN).toTypedArray())
    }

    // tests.md: mob-api-client C02
    @Test
    fun anything_but_an_exact_match_is_unknown() {
        val inputs =
            listOf(
                "",
                "conflict",
                "Conflict",
                " CONFLICT",
                "CONFLICT ",
                "CONFLICT​",
                "СONFLICT",
                "NOT FOUND",
                "REQUIRED",
                "😀",
            )

        inputs.forEach { input ->
            assertThat(ApiErrorCode.fromWire(input), name = "fromWire(\"$input\")").isEqualTo(ApiErrorCode.UNKNOWN)
        }
    }
}
