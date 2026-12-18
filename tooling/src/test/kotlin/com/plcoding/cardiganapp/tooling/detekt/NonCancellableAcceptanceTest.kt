package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Issue
import dev.detekt.tooling.api.AnalysisMode
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test

/**
 * The two rules that `config/detekt/detekt.yml` switches on for `NonCancellable`, run through real detekt:
 * it is only for cleanup in `finally`, and suspend cleanup in `finally` must use it.
 */
class NonCancellableAcceptanceTest {
    @TempDir
    lateinit var tmp: Path

    private lateinit var project: DetektTestProject

    @BeforeEach
    fun setUp() {
        project = DetektTestProject(tmp)
        LibraryStubs.writeTo(project)
    }

    private fun issuesIn(file: String): List<Issue> = with(project) { run().inFile(file) }

    @Test
    fun `NonCancellable around business logic is reported`() {
        val file = project.write(SESSION_PATH, *SESSION)

        assertThat(issuesIn(file).ofRule(NON_CANCELLABLE_OUTSIDE_FINALLY).lines()).containsExactly(7)
    }

    @Test
    fun `NonCancellable is reported without type resolution, as on iOS-only source sets`() {
        val file = project.write(SESSION_PATH, *SESSION)

        val issues = with(project) { run(analysisMode = AnalysisMode.light).inFile(file) }

        assertThat(issues.ofRule(NON_CANCELLABLE_OUTSIDE_FINALLY).lines()).containsExactly(7)
    }

    @Test
    fun `a suspend call in finally without NonCancellable is reported`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/Upload.kt",
                "package com.example",
                "",
                "suspend fun send() = Unit",
                "suspend fun close() = Unit",
                "",
                "suspend fun upload() {",
                "    try {",
                "        send()",
                "    } finally {",
                "        close()",
                "    }",
                "}",
            )

        assertThat(issuesIn(file).ofRule(SUSPEND_FUN_IN_FINALLY).lines()).containsExactly(10)
    }

    @Test
    fun `suspend cleanup in finally inside NonCancellable is not reported by either rule`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/Upload.kt",
                "package com.example",
                "",
                "import kotlinx.coroutines.NonCancellable",
                "import kotlinx.coroutines.withContext",
                "",
                "suspend fun send() = Unit",
                "suspend fun close() = Unit",
                "",
                "suspend fun upload() {",
                "    try {",
                "        send()",
                "    } finally {",
                "        withContext(NonCancellable) { close() }",
                "    }",
                "}",
            )

        val issues = issuesIn(file)

        assertThat(issues.ofRule(NON_CANCELLABLE_OUTSIDE_FINALLY)).isEmpty()
        assertThat(issues.ofRule(SUSPEND_FUN_IN_FINALLY)).isEmpty()
    }

    private companion object {
        const val NON_CANCELLABLE_OUTSIDE_FINALLY = "NonCancellableOutsideFinally"
        const val SUSPEND_FUN_IN_FINALLY = "SuspendFunInFinallySection"
        const val SESSION_PATH = "x/src/commonMain/kotlin/com/example/Session.kt"
        val SESSION =
            arrayOf(
                "package com.example",
                "",
                "import kotlinx.coroutines.NonCancellable",
                "import kotlinx.coroutines.withContext",
                "",
                "suspend fun save() = Unit",
                "suspend fun logout() = withContext(NonCancellable) { save() }",
            )
    }
}
