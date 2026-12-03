package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import dev.detekt.api.Severity
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test

/** The repo config turns on the documentation and comment rules for production and test code. */
class CommentRulesConfigAcceptanceTest {
    @TempDir
    lateinit var tmp: Path

    private lateinit var project: DetektTestProject

    @BeforeEach
    fun setUp() {
        project = DetektTestProject(tmp.resolve("project"))
    }

    @Test
    fun `kdoc on private functions and properties is reported in production and test code`() {
        val content =
            arrayOf(
                "package com.example",
                "",
                "class Loader {",
                "    /** Number of tries. */",
                "    private val tries = 3",
                "",
                "    /** Loads the data. */",
                "    private fun load() = tries",
                "",
                "    // why: a line comment over a private member stays allowed.",
                "    private fun reload() = load()",
                "",
                "    /** Public members keep their KDoc. */",
                "    fun start() = reload()",
                "}",
            )
        val files =
            listOf(
                "feature/x/data/src/commonMain/kotlin/com/example/Loader.kt",
                "feature/x/data/src/commonTest/kotlin/com/example/Loader.kt",
            ).map { project.write(it, *content) }

        val issues = project.run()

        with(project) {
            files.forEach { file ->
                assertThat(
                    issues
                        .inFile(file)
                        .ofRule("DocumentationOverPrivateProperty")
                        .lines(),
                    name = file,
                ).containsExactly(5)
                assertThat(
                    issues
                        .inFile(file)
                        .ofRule("DocumentationOverPrivateFunction")
                        .lines(),
                    name = file,
                ).containsExactly(8)
            }
        }
    }

    @Test
    fun `kdoc on public and internal members is not reported`() {
        val file =
            project.write(
                "feature/x/data/src/commonMain/kotlin/com/example/Api.kt",
                "package com.example",
                "",
                "/** Visible to the module. */",
                "internal val limit = 3",
                "",
                "/** Visible to everyone. */",
                "fun call() = limit",
            )

        val issues = with(project) { run().inFile(file) }

        assertThat(issues.ofRule("DocumentationOverPrivateProperty")).isEmpty()
        assertThat(issues.ofRule("DocumentationOverPrivateFunction")).isEmpty()
    }

    @Test
    fun `kdoc params that no longer match the signature are reported`() {
        val content =
            arrayOf(
                "package com.example",
                "",
                "/**",
                " * @param oldName the renamed parameter.",
                " */",
                "fun renamed(newName: String) = newName",
                "",
                "/**",
                " * @param first the first value.",
                " */",
                "fun added(first: Int, second: Int) = first + second",
                "",
                "/**",
                " * @param first the first value.",
                " * @param second the second value.",
                " */",
                "fun inSync(first: Int, second: Int) = first + second",
            )
        val files =
            listOf(
                "feature/x/domain/src/commonMain/kotlin/com/example/Docs.kt",
                "feature/x/domain/src/commonTest/kotlin/com/example/Docs.kt",
            ).map { project.write(it, *content) }

        val issues = project.run().ofRule("OutdatedDocumentation")

        with(project) {
            files.forEach { assertThat(issues.inFile(it).lines(), name = it).containsExactly(6, 11) }
        }
    }

    @Test
    fun `long comments are warnings in production and test code`() {
        val content =
            arrayOf(
                "package com.example",
                "",
                "fun load(): Int {",
                "    // one",
                "    // two",
                "    // three",
                "    return 1",
                "}",
            )
        val files =
            listOf(
                "feature/x/data/src/commonMain/kotlin/com/example/Load.kt",
                "feature/x/data/src/iosMain/kotlin/com/example/Load.kt",
                "feature/x/data/src/commonTest/kotlin/com/example/Load.kt",
            ).map { project.write(it, *content) }

        val issues = project.run().ofRule("LongComment")

        with(project) {
            files.forEach { file ->
                assertThat(issues.inFile(file).lines(), name = file).containsExactly(4)
                assertThat(
                    issues
                        .inFile(file)
                        .single()
                        .severity,
                    name = file,
                ).isEqualTo(Severity.Warning)
            }
        }
    }
}
