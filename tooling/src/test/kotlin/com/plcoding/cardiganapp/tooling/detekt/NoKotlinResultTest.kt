package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import kotlin.test.Test

class NoKotlinResultTest {
    private val environment = createEnvironment()

    private fun lint(vararg lines: String): List<Finding> =
        NoKotlinResult(TestConfig("active" to true))
            .lintWithContext(environment, lines.joinToString("\n"), PROJECT_RESULT)

    private fun List<Finding>.lines() = map { it.entity.location.source.line }

    @Test
    fun `a kotlin Result return type is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "fun parse(): Result<Int> = TODO()",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `kotlin Result as a type argument is reported once`() {
        val findings =
            lint(
                "package com.example",
                "",
                "fun parseAll(): List<Result<Int>> = TODO()",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `a companion call that resolves to kotlin Result is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "class ParseTest {",
                "    fun parses() {",
                "        val result = Result.success(1)",
                "        val failure = Result.failure<Int>(IllegalStateException())",
                "    }",
                "}",
            )

        assertThat(findings.lines()).containsExactly(5, 6)
    }

    @Test
    fun `member and extension calls on kotlin Result are reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "fun load(): Int = 1",
                "",
                "fun use() {",
                "    runCatching { load() }.getOrNull()",
                "    runCatching { load() }.onSuccess { }",
                "    runCatching { load() }.fold({ it }, { 0 })",
                "}",
            )

        assertThat(findings.lines()).containsExactly(6, 7, 8)
    }

    @Test
    fun `runCatching itself is left to the method-call ban`() {
        val findings =
            lint(
                "package com.example",
                "",
                "fun load(): Int = 1",
                "",
                "fun use() {",
                "    runCatching { load() }",
                "    \"x\".runCatching { length }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `the project's Result is not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import com.plcoding.cardiganapp.core.domain.util.DataError",
                "import com.plcoding.cardiganapp.core.domain.util.Result",
                "import com.plcoding.cardiganapp.core.domain.util.map",
                "",
                "class Board",
                "",
                "fun load(): Result<Board, DataError> = Result.Success(Board())",
                "fun loadAll(): List<Result<Board, DataError>> = listOf(load().map { it })",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `the finding message points to the project's Result`() {
        val findings =
            lint(
                "package com.example",
                "",
                "fun parse(): Result<Int> = TODO()",
            )

        assertThat(findings.map { it.message }).containsExactly(
            "kotlin.Result is not allowed. Use the project's Result from com.plcoding.cardiganapp.core.domain.util.",
        )
    }

    private companion object {
        val PROJECT_RESULT =
            """
            package com.plcoding.cardiganapp.core.domain.util

            interface Error
            interface DataError : Error

            sealed interface Result<out D, out E : Error> {
                data class Success<out D>(val data: D) : Result<D, Nothing>
                data class Failure<out E : Error>(val error: E) : Result<Nothing, E>
            }

            inline fun <T, E : Error, R> Result<T, E>.map(map: (T) -> R): Result<R, E> = TODO()
            """.trimIndent()
    }
}
