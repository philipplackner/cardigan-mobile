package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import kotlin.test.Test

class NonCancellableOutsideFinallyTest {
    private fun lint(vararg lines: String): List<Finding> =
        NonCancellableOutsideFinally(TestConfig("active" to true)).lint(lines.joinToString("\n"))

    private fun List<Finding>.lines() = map { it.entity.location.source.line }

    @Test
    fun `withContext NonCancellable around a function body is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import kotlinx.coroutines.NonCancellable",
                "import kotlinx.coroutines.withContext",
                "",
                "suspend fun logout() =",
                "    withContext(NonCancellable) {",
                "        clear()",
                "    }",
            )

        assertThat(findings.lines()).containsExactly(7)
    }

    @Test
    fun `NonCancellable in a try or catch block is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "suspend fun save() {",
                "    try {",
                "        withContext(NonCancellable) { write() }",
                "    } catch (e: CancellationException) {",
                "        withContext(NonCancellable) { rollback() }",
                "        throw e",
                "    }",
                "}",
            )

        assertThat(findings.lines()).containsExactly(5, 7)
    }

    @Test
    fun `a fully qualified, combined or stored NonCancellable is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "class Sync(private val scope: CoroutineScope) {",
                "    private val context = NonCancellable",
                "    fun start() = scope.launch(kotlinx.coroutines.NonCancellable + Dispatchers.Default) { }",
                "}",
            )

        assertThat(findings.lines()).containsExactly(4, 5)
    }

    @Test
    fun `NonCancellable in a finally block is not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import kotlinx.coroutines.NonCancellable",
                "",
                "suspend fun upload() {",
                "    try {",
                "        send()",
                "    } finally {",
                "        withContext(NonCancellable) { socket.close() }",
                "    }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `NonCancellable in a lambda inside a finally block is not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "suspend fun upload() {",
                "    try {",
                "        send()",
                "    } finally {",
                "        files.forEach { withContext(NonCancellable) { it.delete() } }",
                "    }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a local function declared in a finally block is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "suspend fun upload() {",
                "    try {",
                "        send()",
                "    } finally {",
                "        suspend fun later() = withContext(NonCancellable) { sync() }",
                "    }",
                "}",
            )

        assertThat(findings.lines()).containsExactly(7)
    }

    @Test
    fun `the import alone and other names are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import kotlinx.coroutines.NonCancellable",
                "",
                "val nonCancellable = 1",
                "fun isNonCancellable() = true",
            )

        assertThat(findings).isEmpty()
    }
}
