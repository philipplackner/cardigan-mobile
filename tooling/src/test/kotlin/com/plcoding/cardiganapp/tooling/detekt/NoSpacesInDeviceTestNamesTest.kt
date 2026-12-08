package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import kotlin.test.Test

class NoSpacesInDeviceTestNamesTest {
    private fun lint(code: String): List<Finding> = NoSpacesInDeviceTestNames(TestConfig("active" to true)).lint(code)

    private fun lines(vararg lines: String) = lines.joinToString("\n")

    private fun List<Finding>.lines() = map { it.entity.location.source.line }

    @Test
    fun every_kind_of_declaration_with_a_space_in_its_name_is_reported() {
        val code =
            lines(
                "package com.example",
                "",
                "class `Board test` {",
                "    @Test",
                "    fun `loads the board`() {",
                "        fun `local helper`() = Unit",
                "        val `local value` = 1",
                "    }",
                "",
                "    private fun `helper without test annotation`() = Unit",
                "",
                "    val `a property` = 1",
                "",
                "    object `an object`",
                "}",
                "",
                "fun `top level`(`a parameter`: Int) = Unit",
            )

        assertThat(lint(code).lines()).containsExactlyInAnyOrder(3, 5, 6, 7, 10, 12, 14, 17, 17)
    }

    @Test
    fun whitespace_other_than_a_plain_space_is_reported() {
        val code = lines("package com.example", "", "fun `tab\tname`() = Unit", "fun `nbsp name`() = Unit")

        assertThat(lint(code).lines()).containsExactly(3, 4)
    }

    @Test
    fun names_without_whitespace_are_not_reported() {
        val code =
            lines(
                "package com.example",
                "",
                "class BoardTest {",
                "    fun loads_the_board() = Unit",
                "    fun loadsTheBoard() = Unit",
                "    fun `is`() = Unit",
                "    fun `with-dash`() = Unit",
                "    val text = \"a string with spaces\"",
                "    // a comment with spaces",
                "}",
            )

        assertThat(lint(code)).isEmpty()
    }

    @Test
    fun the_message_names_the_declaration_and_suggests_snake_case() {
        val code = lines("package com.example", "", "fun `loads  the board `() = Unit")

        assertThat(lint(code).map { it.message }).containsExactly(
            "'loads  the board ' contains spaces, which the device test build can't dex below API 30. " +
                "Use snake_case, e.g. 'loads_the_board'.",
        )
    }
}
