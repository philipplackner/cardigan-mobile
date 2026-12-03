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
            assertThat(run().inFile(file).ofRule("NoKotlinResult").lines(), name = "repo config")
                .containsExactly(3, 3)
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
        val production = project.write("feature/x/presentation/src/commonMain/kotlin/com/example/LabelsState.kt", *content)
        val tests =
            listOf("commonTest", "androidHostTest", "androidDeviceTest", "iosTest", "iosArm64Test", "iosSimulatorArm64Test")
                .map { project.write("feature/x/presentation/src/$it/kotlin/com/example/LabelsState.kt", *content) } +
                project.write("tooling/src/test/kotlin/com/example/LabelsState.kt", *content)

        val issues = project.run().ofRule("NoStringResourceInUiState")

        with(project) {
            assertThat(issues.inFile(production).lines(), name = production).containsExactly(5)
            tests.forEach { assertThat(issues.inFile(it), name = it).isEmpty() }
        }
    }

    private companion object {
        val UTILITY_RULES =
            listOf("NoKotlinResult", "ObserveEventsWithObserveAsEvents", "NoStringResourceInUiState", "HardcodedUiText")
    }
}
