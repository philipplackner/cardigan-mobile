package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Issue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test

/** Whether the utility rules run depends only on the detekt config. */
class UtilityRulesConfigAcceptanceTest {
    @TempDir
    lateinit var tmp: Path

    private lateinit var project: DetektTestProject

    @BeforeEach
    fun setUp() {
        project = DetektTestProject(tmp.resolve("project"))
        LibraryStubs.writeTo(project)
    }

    private fun List<Issue>.ofUtilityRules() = filter { it.ruleInstance.id in UTILITY_RULES }

    @Test
    fun `without configuration the utility rules report nothing`() {
        val file =
            project.write(
                "feature/x/presentation/src/commonMain/kotlin/com/example/Parse.kt",
                "package com.example",
                "",
                "fun parse(): Result<Int> = Result.success(1)",
            )
        val ownConfig = tmp.resolve("detekt.yml")
        ownConfig.writeText("style:\n  MaxLineLength:\n    active: false\n")

        with(project) {
            assertThat(run(ownConfig).inFile(file).ofUtilityRules(), name = "config without cardigan").isEmpty()
            assertThat(
                run()
                    .inFile(file)
                    .ofRule("NoKotlinResult")
                    .lines(),
                name = "repo config",
            ).containsExactly(3, 3)
        }
    }

    @Test
    fun `string resource IDs in state are reported in production code only`() {
        val content =
            arrayOf(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "data class LabelsState(val error: StringResource? = null)",
            )
        val production =
            project.write(
                "feature/x/presentation/src/commonMain/kotlin/com/example/LabelsState.kt",
                *content,
            )
        val tests =
            listOf(
                "commonTest",
                "androidHostTest",
                "androidDeviceTest",
                "iosTest",
                "iosArm64Test",
                "iosSimulatorArm64Test",
            ).map { project.write("feature/x/presentation/src/$it/kotlin/com/example/LabelsState.kt", *content) } +
                project.write("tooling/src/test/kotlin/com/example/LabelsState.kt", *content)

        val issues = project.run().ofRule("NoStringResourceInUiState")

        with(project) {
            assertThat(issues.inFile(production).lines(), name = production).containsExactly(5)
            tests.forEach { assertThat(issues.inFile(it), name = it).isEmpty() }
        }
    }

    @Test
    fun `hardcoded text is reported in presentation production code only`() {
        val content = arrayOf("package com.example", "", "val title = \"Boards\"")
        val reported =
            listOf(
                "feature/boards/presentation/src/commonMain/kotlin/com/example/Title.kt",
                "feature/boards/presentation/src/androidMain/kotlin/com/example/Title.kt",
                "feature/boards/presentation/src/iosMain/kotlin/com/example/Title.kt",
                "core/presentation/src/commonMain/kotlin/com/example/Title.kt",
                "core/designsystem/src/commonMain/kotlin/com/example/Title.kt",
                "composeApp/src/commonMain/kotlin/com/example/Title.kt",
            ).map { project.write(it, *content) }
        val notReported =
            listOf(
                "feature/boards/presentation/src/commonTest/kotlin/com/example/Title.kt",
                "feature/boards/presentation/src/androidHostTest/kotlin/com/example/Title.kt",
                "feature/boards/presentation/src/iosTest/kotlin/com/example/Title.kt",
                "composeApp/src/androidDeviceTest/kotlin/com/example/Title.kt",
                "feature/boards/data/src/commonMain/kotlin/com/example/Title.kt",
                "feature/boards/domain/src/commonMain/kotlin/com/example/Title.kt",
                "core/data/src/commonMain/kotlin/com/example/Title.kt",
                "androidApp/src/main/kotlin/com/example/Title.kt",
            ).map { project.write(it, *content) }

        val issues = project.run().ofRule("HardcodedUiText")

        with(project) {
            reported.forEach { assertThat(issues.inFile(it).lines(), name = it).containsExactly(3) }
            notReported.forEach { assertThat(issues.inFile(it), name = it).isEmpty() }
        }
    }

    @Test
    fun `suppressed hardcoded text is not reported`() {
        val suppressed =
            project.write(
                "composeApp/src/commonMain/kotlin/com/example/DebugSessionOverlay.kt",
                "package com.example",
                "",
                "// Debug-only fixture, deleted with the fake auth.",
                "@Suppress(\"HardcodedUiText\")",
                "fun debugLabels() = listOf(\"Expire session\", \"Log out\")",
            )
        val control =
            project.write(
                "composeApp/src/commonMain/kotlin/com/example/Control.kt",
                "package com.example",
                "",
                "val title = \"Boards\"",
            )

        val issues = project.run().ofRule("HardcodedUiText")

        with(project) {
            assertThat(issues.inFile(suppressed), name = suppressed).isEmpty()
            assertThat(issues.inFile(control).lines(), name = control).containsExactly(3)
        }
    }

    private companion object {
        val UTILITY_RULES =
            listOf("NoKotlinResult", "ObserveEventsWithObserveAsEvents", "NoStringResourceInUiState", "HardcodedUiText")
    }
}
