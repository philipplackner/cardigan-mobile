package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.each
import assertk.assertions.endsWith
import assertk.assertions.isEmpty
import dev.detekt.api.Issue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test

/** The built-in bans that `config/detekt/detekt.yml` switches on, run through real detekt. */
class BuiltInBansAcceptanceTest {
    @TempDir
    lateinit var tmp: Path

    private lateinit var project: DetektTestProject

    @BeforeEach
    fun setUp() {
        project = DetektTestProject(tmp)
        LibraryStubs.writeTo(project)
    }

    private fun issuesIn(file: String): List<Issue> = with(project) { run().inFile(file) }

    private fun List<Issue>.messages() = map { it.message }

    @Test
    fun `runBlocking in a test is reported with the suspend message`() {
        val file =
            project.write(
                "x/src/commonTest/kotlin/com/example/RepositoryTest.kt",
                "package com.example",
                "",
                "import kotlinx.coroutines.runBlocking",
                "",
                "class RepositoryTest {",
                "    suspend fun load() = Unit",
                "    fun loads() { runBlocking { load() } }",
                "}",
            )

        val issues = issuesIn(file).ofRule(FORBIDDEN_METHOD_CALL)

        assertThat(issues.lines()).containsExactly(7)
        assertThat(issues.messages()).each {
            it.endsWith("runBlocking blocks the thread. Use suspend functions, or runTest in tests.")
        }
    }

    @Test
    fun `GlobalScope launch and async in production code are reported`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/Sync.kt",
                "package com.example",
                "",
                "import kotlinx.coroutines.GlobalScope",
                "import kotlinx.coroutines.async",
                "import kotlinx.coroutines.launch",
                "",
                "fun sync() = Unit",
                "fun start() { GlobalScope.launch { sync() } }",
                "fun startAsync() = GlobalScope.async { sync() }",
            )

        val issues = issuesIn(file).ofRule("GlobalCoroutineUsage")

        assertThat(issues.lines()).containsExactly(8, 9)
    }

    @Test
    fun `structured coroutines are not reported`() {
        val viewModel =
            project.write(
                "x/src/commonMain/kotlin/com/example/BoardViewModel.kt",
                "package com.example",
                "",
                "import androidx.lifecycle.ViewModel",
                "import androidx.lifecycle.viewModelScope",
                "import kotlinx.coroutines.launch",
                "",
                "class BoardViewModel : ViewModel() {",
                "    suspend fun load() = Unit",
                "    fun start() { viewModelScope.launch { load() } }",
                "}",
            )
        val test =
            project.write(
                "x/src/commonTest/kotlin/com/example/BoardViewModelTest.kt",
                "package com.example",
                "",
                "import kotlinx.coroutines.test.runTest",
                "",
                "class BoardViewModelTest {",
                "    fun loads() = runTest { }",
                "}",
            )

        val issues = project.run()

        with(project) {
            assertThat(issues.inFile(viewModel).ofBans(), name = viewModel).isEmpty()
            assertThat(issues.inFile(test).ofBans(), name = test).isEmpty()
        }
    }

    @Test
    fun `a GlobalScope import is reported with the lifecycle scope message`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/Sharing.kt",
                "package com.example",
                "",
                "import kotlinx.coroutines.GlobalScope",
                "import kotlinx.coroutines.flow.Flow",
                "import kotlinx.coroutines.flow.SharingStarted",
                "import kotlinx.coroutines.flow.shareIn",
                "",
                "fun share(flow: Flow<Int>) = flow.shareIn(GlobalScope, SharingStarted.Eagerly)",
            )

        val issues = issuesIn(file).ofRule("ForbiddenImport")

        assertThat(issues.lines()).containsExactly(3)
        assertThat(issues.messages()).each {
            it.endsWith("GlobalScope is forbidden. Use a lifecycle-bound scope.")
        }
    }

    @Test
    fun `other coroutine imports are not reported`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/Scope.kt",
                "package com.example",
                "",
                "import kotlinx.coroutines.CoroutineScope",
                "import kotlinx.coroutines.launch",
                "",
                "fun CoroutineScope.start() { launch { } }",
            )

        assertThat(issuesIn(file).ofRule("ForbiddenImport")).isEmpty()
    }

    @Test
    fun `runCatching is reported in both forms with the CancellationException message`() {
        val production =
            project.write(
                "x/src/commonMain/kotlin/com/example/Parse.kt",
                "package com.example",
                "",
                "fun parse(text: String) = runCatching { text.toInt() }.getOrNull()",
            )
        val test =
            project.write(
                "x/src/commonTest/kotlin/com/example/DecodeTest.kt",
                "package com.example",
                "",
                "class Json { fun decode(text: String) = text.length }",
                "",
                "fun decode(json: Json, text: String) = json.runCatching { decode(text) }",
            )

        val issues = project.run()

        val reason =
            "runCatching catches CancellationException and breaks coroutine cancellation. " +
                "Use try/catch with the specific exception."
        with(project) {
            val productionIssues = issues.inFile(production).ofRule(FORBIDDEN_METHOD_CALL)
            assertThat(productionIssues.lines(), name = production).containsExactly(3)
            assertThat(productionIssues.messages()).each { it.endsWith(reason) }
            assertThat(
                issues
                    .inFile(test)
                    .ofRule(FORBIDDEN_METHOD_CALL)
                    .lines(),
                name = test,
            ).containsExactly(5)
        }
    }

    @Test
    fun `try catch around parsing is not reported`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/Parse.kt",
                "package com.example",
                "",
                "fun parse(text: String): Int? =",
                "    try {",
                "        text.toInt()",
                "    } catch (e: IllegalArgumentException) {",
                "        null",
                "    }",
            )

        assertThat(issuesIn(file).ofBans()).isEmpty()
    }

    @Test
    fun `collectAsState on a StateFlow and a Flow is reported with the lifecycle message`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/BoardRoot.kt",
                "package com.example",
                "",
                "import androidx.compose.runtime.Composable",
                "import androidx.compose.runtime.collectAsState",
                "import kotlinx.coroutines.flow.Flow",
                "import kotlinx.coroutines.flow.StateFlow",
                "",
                "@Composable",
                "fun BoardRoot(state: StateFlow<Int>, counts: Flow<Int>) {",
                "    val current = state.collectAsState()",
                "    val count = counts.collectAsState(0)",
                "}",
            )

        val issues = issuesIn(file).ofRule(FORBIDDEN_METHOD_CALL)

        assertThat(issues.lines()).containsExactly(10, 11)
        assertThat(issues.messages()).each {
            it.endsWith("Use collectAsStateWithLifecycle instead of collectAsState.")
        }
    }

    @Test
    fun `collectAsStateWithLifecycle is not reported`() {
        val file =
            project.write(
                "x/src/commonMain/kotlin/com/example/BoardRoot.kt",
                "package com.example",
                "",
                "import androidx.compose.runtime.Composable",
                "import androidx.lifecycle.compose.collectAsStateWithLifecycle",
                "import kotlinx.coroutines.flow.StateFlow",
                "",
                "@Composable",
                "fun BoardRoot(state: StateFlow<Int>) {",
                "    val current = state.collectAsStateWithLifecycle()",
                "}",
            )

        assertThat(issuesIn(file).ofBans()).isEmpty()
    }

    @Test
    fun `println and print are reported with the logger message`() {
        val file =
            project.write(
                "x/src/commonTest/kotlin/com/example/TimingTest.kt",
                "package com.example",
                "",
                "fun report(duration: Long) {",
                "    println(\"took \$duration\")",
                "    print(duration)",
                "}",
            )

        val issues = issuesIn(file).ofRule(FORBIDDEN_METHOD_CALL)

        assertThat(issues.lines()).containsExactly(4, 5)
        assertThat(issues.messages()).each {
            it.endsWith("Use a real logger (Kermit) instead of console output.")
        }
    }

    @Test
    fun `the Gradle logger is not reported`() {
        val file =
            project.write(
                "build-logic/convention/src/main/kotlin/ReportTask.kt",
                "import org.gradle.api.logging.Logger",
                "",
                "fun report(logger: Logger, path: String) {",
                "    logger.lifecycle(\"HTML: \$path\")",
                "}",
            )

        assertThat(issuesIn(file).ofBans()).isEmpty()
    }

    @Test
    fun `detekt's default method bans are not carried over`() {
        val file =
            project.write(
                "tooling/src/main/kotlin/com/example/Timing.kt",
                "package com.example",
                "",
                "import kotlin.system.measureTimeMillis",
                "",
                "fun run() = Unit",
                "fun time() = measureTimeMillis { run() }",
            )

        assertThat(issuesIn(file).ofRule(FORBIDDEN_METHOD_CALL)).isEmpty()
    }

    private fun List<Issue>.ofBans() =
        filter { it.ruleInstance.id in listOf(FORBIDDEN_METHOD_CALL, "ForbiddenImport", "GlobalCoroutineUsage") }

    private companion object {
        const val FORBIDDEN_METHOD_CALL = "ForbiddenMethodCall"
    }
}
