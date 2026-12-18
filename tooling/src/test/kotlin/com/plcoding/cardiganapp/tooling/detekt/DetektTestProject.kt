package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.isNull
import dev.detekt.api.Issue
import dev.detekt.api.suppressed
import dev.detekt.tooling.api.AnalysisMode
import dev.detekt.tooling.api.DetektProvider
import dev.detekt.tooling.api.spec.ProcessingSpec
import dev.detekt.tooling.api.spec.RulesSpec
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.toPath
import kotlin.io.path.writeText
import kotlin.test.assertNotNull

/**
 * A temporary source tree that real detekt runs over, with the repo config by default.
 * Full analysis resolves library calls against stub sources written into the tree and the Kotlin stdlib.
 */
internal class DetektTestProject(
    private val root: Path,
) {
    fun write(
        relativePath: String,
        vararg lines: String,
    ): String {
        val file = root.resolve(relativePath)
        file.parent.createDirectories()
        file.writeText(lines.joinToString("\n"))
        return relativePath
    }

    fun run(
        config: Path = repoConfig(),
        analysisMode: AnalysisMode = AnalysisMode.full,
    ): List<Issue> {
        val output = StringBuilder()
        val spec =
            ProcessingSpec {
                project {
                    basePath = root
                    inputPaths = listOf(root)
                    this.analysisMode = analysisMode
                }
                compiler {
                    classpath =
                        listOf(
                            Unit::class.java.protectionDomain.codeSource.location
                                .toURI()
                                .toPath(),
                        )
                    jvmTarget = "17"
                }
                config {
                    configPaths = listOf(config)
                    useDefaultConfig = true
                }
                rules {
                    failurePolicy = RulesSpec.FailurePolicy.NeverFail
                }
                extensions {
                    fromClassloader { DetektTestProject::class.java.classLoader }
                }
                logging {
                    outputChannel = output
                    errorChannel = output
                }
            }
        val result =
            DetektProvider
                .load()
                .get(spec)
                .run()
        assertThat(result.error, name = "detekt error, log:\n$output").isNull()
        val container = assertNotNull(result.container, "detekt produced no result, log:\n$output")
        return container.issues.filterNot { it.suppressed }
    }

    fun List<Issue>.inFile(relativePath: String): List<Issue> {
        val file = root.resolve(relativePath).normalize()
        return filter { root.resolve(it.location.path).normalize() == file }
    }

    companion object {
        private const val CONFIG_PROPERTY = "cardigan.detekt.config"

        fun repoConfig(): Path {
            val path = System.getProperty(CONFIG_PROPERTY)
            assertNotNull(
                path,
                "System property $CONFIG_PROPERTY is not set. Run the tests through ./gradlew :tooling:test.",
            )
            return Path(path)
        }
    }
}

internal fun List<Issue>.ofRule(id: String): List<Issue> = filter { it.ruleInstance.id == id }

internal fun List<Issue>.lines(): List<Int> = map { it.location.source.line }
