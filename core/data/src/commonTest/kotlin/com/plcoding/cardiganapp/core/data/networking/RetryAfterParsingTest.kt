package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class RetryAfterParsingTest {
    // tests.md: mob-api-client C09
    @Test
    fun positive_whole_seconds_up_to_24_hours_are_accepted() {
        val expected =
            listOf(
                "1" to 1.seconds,
                "30" to 30.seconds,
                "007" to 7.seconds,
                "86399" to 86_399.seconds,
                "86400" to 86_400.seconds,
            )

        expected.forEach { (value, delay) ->
            assertThat(parseRetryAfter(value), name = "\"$value\"").isEqualTo(delay)
        }
    }

    // tests.md: mob-api-client C10
    @Test
    fun anything_but_a_positive_ascii_whole_number_up_to_24_hours_gives_null() {
        val values =
            listOf(
                null,
                "",
                "0",
                "00",
                "-5",
                "+5",
                "1.5",
                "1e3",
                " 30",
                "30 ",
                "3 0",
                "٣٠",
                "３０",
                "Wed, 21 Oct 2026 07:28:00 GMT",
                "86401",
                "086401",
                "9223372036854775807",
                "9223372036854775808",
                "99999999999999999999",
            )

        values.forEach { value ->
            assertThat(parseRetryAfter(value), name = "\"$value\"").isNull()
        }
    }
}
