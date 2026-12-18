package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test

/** With the repo config, names with spaces are reported only in the source sets of the device test APK. */
class NoSpacesInDeviceTestNamesAcceptanceTest {
    @TempDir
    lateinit var tmp: Path

    private lateinit var project: DetektTestProject

    @BeforeEach
    fun setUp() {
        project = DetektTestProject(tmp.resolve("project"))
    }

    @Test
    fun spaces_are_reported_in_common_and_device_tests_only() {
        val content = arrayOf("package com.example", "", "class BoardTest {", "    fun `loads the board`() = Unit", "}")
        val reported =
            listOf(
                "core/data/src/commonTest/kotlin/com/example/BoardTest.kt",
                "feature/boards/presentation/src/androidDeviceTest/kotlin/com/example/BoardTest.kt",
            ).map { project.write(it, *content) }
        val notReported =
            listOf(
                "core/data/src/androidHostTest/kotlin/com/example/BoardTest.kt",
                "core/data/src/iosTest/kotlin/com/example/BoardTest.kt",
                "core/data/src/iosSimulatorArm64Test/kotlin/com/example/BoardTest.kt",
                "tooling/src/test/kotlin/com/example/BoardTest.kt",
                "core/data/src/commonMain/kotlin/com/example/BoardTest.kt",
            ).map { project.write(it, *content) }

        val issues = project.run().ofRule("NoSpacesInDeviceTestNames")

        with(project) {
            reported.forEach { assertThat(issues.inFile(it).lines(), name = it).containsExactly(4) }
            notReported.forEach { assertThat(issues.inFile(it), name = it).isEmpty() }
        }
    }
}
