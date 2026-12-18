package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import kotlin.test.Test

class LongCommentTest {
    private fun lint(
        vararg lines: String,
        config: TestConfig = TestConfig("active" to true),
    ): List<Finding> = LongComment(config).lint(lines.joinToString("\n"))

    private fun List<Finding>.lines() = map { it.entity.location.source.line }

    private fun text(length: Int) = "a".repeat(length)

    @Test
    fun `two line comments pass and three are reported once at the first line`() {
        val findings =
            lint(
                "fun load() {",
                "    // one",
                "    // two",
                "    val a = 1",
                "    // one",
                "    // two",
                "    // three",
                "    val b = 2",
                "}",
            )

        assertThat(findings.lines()).containsExactly(5)
    }

    @Test
    fun `149 characters pass and 150 are reported, counted without markers and indentation`() {
        val findings =
            lint(
                "fun load() {",
                "            //   ${text(149)}   ",
                "    val a = 1",
                "    // ${text(150)}",
                "}",
            )

        assertThat(findings.lines()).containsExactly(4)
    }

    @Test
    fun `the length of a run counts all its lines joined by one space`() {
        val findings =
            lint(
                "fun load() {",
                "    // ${text(74)}",
                "    // ${text(74)}",
                "    val a = 1",
                "    // ${text(74)}",
                "    // ${text(75)}",
                "}",
            )

        assertThat(findings.lines()).containsExactly(5)
    }

    @Test
    fun `a blank line or code splits line comments into separate comments`() {
        val findings =
            lint(
                "fun load() {",
                "    // one",
                "    // two",
                "",
                "    // three",
                "    val a = 1 // four",
                "    // five",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a comment after code stands alone and does not join the next line comments`() {
        val findings =
            lint(
                "fun load() {",
                "    val a = 1 // ${text(150)}",
                "    // one",
                "    // two",
                "}",
            )

        assertThat(findings.lines()).containsExactly(2)
    }

    @Test
    fun `block comments count their text lines without stars`() {
        val findings =
            lint(
                "/*",
                " * one",
                " * two",
                " */",
                "fun a() = 1",
                "",
                "/* one",
                " * two",
                " * three */",
                "fun b() = 2",
                "",
                "fun c() = /* ${text(150)} */ 3",
            )

        assertThat(findings.lines()).containsExactly(7, 12)
    }

    @Test
    fun `kdoc is never reported`() {
        val findings =
            lint(
                "/**",
                " * one",
                " * two",
                " * three ${text(150)}",
                " */",
                "fun load() = 1",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `comments starting with why or Break vectors are kept`() {
        val findings =
            lint(
                "// why: one",
                "// two",
                "// three",
                "fun a() = 1",
                "",
                "/* why: ${text(150)} */",
                "fun b() = 2",
                "",
                "// Break vectors: one",
                "// two",
                "// three",
                "fun c() = 3",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `markers are case-sensitive and must come first`() {
        val findings =
            lint(
                "// Why: one",
                "// two",
                "// three",
                "fun a() = 1",
                "",
                "// one why: two",
                "// three",
                "// four",
                "fun b() = 2",
                "",
                "// break vectors: one",
                "// two",
                "// three",
                "fun c() = 3",
            )

        assertThat(findings.lines()).containsExactly(1, 6, 11)
    }

    @Test
    fun `comment markers inside strings are not comments`() {
        val findings =
            lint(
                "val url = \"https://example.com/${text(150)}\"",
                "val raw = \"\"\"",
                "    // one",
                "    // two",
                "    // three",
                "\"\"\"",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `empty comment lines do not count`() {
        val findings =
            lint(
                "fun load() {",
                "    // one",
                "    //",
                "    // two",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `maxLines and maxLength come from the config`() {
        val config = TestConfig("active" to true, "maxLines" to 1, "maxLength" to 10)
        val findings =
            lint(
                "// one",
                "// two",
                "fun a() = 1",
                "",
                "// ${text(11)}",
                "fun b() = 2",
                "",
                "// ${text(10)}",
                "fun c() = 3",
                config = config,
            )

        assertThat(findings.lines()).containsExactly(1, 5)
    }
}
