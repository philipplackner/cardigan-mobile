package com.plcoding.cardiganapp.tooling.konsist

import kotlin.test.Test

class PresentationLayerKonsistTest {
    private val presentationModulePath =
        Regex("^(core/presentation/src/|core/designsystem/src/|feature/[^/]+/presentation/src/)")

    private val presentationPackage = Regex("\\.(presentation|designsystem)(\\.|$)")

    private fun isForbidden(importName: String): Boolean =
        importName == "io.ktor" || importName.startsWith("io.ktor.") || "data" in importName.split('.')

    @Test
    fun `presentation code imports nothing from Ktor or the data layer`() {
        val presentationFiles =
            requireMatches(
                "Presentation files",
                projectScope.files.filter { file ->
                    presentationModulePath.containsMatchIn(file.projectPath.removePrefix("/")) &&
                        file.packagee?.name?.let { presentationPackage.containsMatchIn(it) } == true
                },
            )

        val violations =
            presentationFiles.flatMap { file ->
                file.imports.filter { isForbidden(it.name) }.map { "${file.projectPath} imports ${it.name}" }
            }

        assertNoViolations("Presentation code imports nothing from Ktor or the data layer", violations)
    }
}
