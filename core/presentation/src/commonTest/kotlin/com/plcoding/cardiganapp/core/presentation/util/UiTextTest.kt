package com.plcoding.cardiganapp.core.presentation.util

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class UiTextTest {
    @Test
    fun empty_dynamic_string_stays_empty() =
        runTest {
            assertThat(UiText.DynamicString("").asStringAsync()).isEqualTo("")
        }

    @Test
    fun emoji_and_combining_characters_pass_through_unchanged() =
        runTest {
            val value = "Fix 🐛 in café 👩‍💻 board"

            assertThat(UiText.DynamicString(value).asStringAsync()).isEqualTo(value)
        }

    @Test
    fun format_placeholders_are_not_interpreted() =
        runTest {
            val value = "%s moved %1\$d cards to %%"

            assertThat(UiText.DynamicString(value).asStringAsync()).isEqualTo(value)
        }
}
