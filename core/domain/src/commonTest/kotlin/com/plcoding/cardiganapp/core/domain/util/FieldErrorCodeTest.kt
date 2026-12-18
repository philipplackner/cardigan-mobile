package com.plcoding.cardiganapp.core.domain.util

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEqualTo
import kotlin.test.Test

class FieldErrorCodeTest {
    // tests.md: mob-api-client C03
    @Test
    fun every_listed_wire_code_maps_to_its_constant() {
        val expected =
            listOf(
                "REQUIRED" to FieldErrorCode.REQUIRED,
                "TOO_SHORT" to FieldErrorCode.TOO_SHORT,
                "TOO_LONG" to FieldErrorCode.TOO_LONG,
                "INVALID_CHARACTER" to FieldErrorCode.INVALID_CHARACTER,
                "INVALID_FORMAT" to FieldErrorCode.INVALID_FORMAT,
                "INVALID_VALUE" to FieldErrorCode.INVALID_VALUE,
                "PASSWORD_TOO_WEAK" to FieldErrorCode.PASSWORD_TOO_WEAK,
                "ALREADY_USED" to FieldErrorCode.ALREADY_USED,
                "OUT_OF_RANGE" to FieldErrorCode.OUT_OF_RANGE,
            )

        expected.forEach { (wire, code) ->
            assertThat(FieldErrorCode.fromWire(wire), name = wire).isEqualTo(code)
        }
        assertThat(FieldErrorCode.entries)
            .containsExactlyInAnyOrder(*(expected.map { it.second } + FieldErrorCode.UNKNOWN).toTypedArray())
    }

    // tests.md: mob-api-client C04
    @Test
    fun codes_it_does_not_list_are_unknown() {
        val inputs = listOf("", "   ", "NO_EMOJI", "VALIDATION_FAILED", "RE QUIRED", "REQUIRED_", "😀")

        inputs.forEach { input ->
            assertThat(FieldErrorCode.fromWire(input), name = "fromWire(\"$input\")").isEqualTo(FieldErrorCode.UNKNOWN)
        }
    }

    // tests.md: mob-api-client C24
    @Test
    fun codes_are_trimmed_and_matched_ignoring_case() {
        val expected =
            listOf(
                "required" to FieldErrorCode.REQUIRED,
                "Too_Long" to FieldErrorCode.TOO_LONG,
                " REQUIRED " to FieldErrorCode.REQUIRED,
                "\tout_of_range\n" to FieldErrorCode.OUT_OF_RANGE,
                "  already_used" to FieldErrorCode.ALREADY_USED,
            )

        expected.forEach { (wire, code) ->
            assertThat(FieldErrorCode.fromWire(wire), name = "fromWire(\"$wire\")").isEqualTo(code)
        }
    }
}
