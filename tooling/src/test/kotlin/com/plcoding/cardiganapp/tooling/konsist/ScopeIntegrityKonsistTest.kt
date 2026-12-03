package com.plcoding.cardiganapp.tooling.konsist

import java.io.File
import kotlin.test.Test
import kotlin.test.fail

class ScopeIntegrityKonsistTest {
    private val sourceSetsInUse =
        listOf(
            "commonMain",
            "androidMain",
            "iosMain",
            "commonTest",
            "androidHostTest",
            "iosTest",
            "androidDeviceTest",
        )

    private val requiredSourceFolders = listOf("commonMain", "commonTest")

    private fun projectDir(): File {
        val path =
            System.getProperty(PROJECT_DIR_PROPERTY)
                ?: fail("System property $PROJECT_DIR_PROPERTY is not set. Run the checks with ./gradlew konsist.")
        return File(path).also { if (!it.isDirectory) fail("$PROJECT_DIR_PROPERTY is not a directory: $path") }
    }

    private fun kmpModules(root: File): List<File> {
        val candidates =
            listOf(root.resolve("composeApp")) +
                root.resolve("core").subdirectories() +
                root
                    .resolve("feature")
                    .subdirectories()
                    .flatMap { it.subdirectories() }
        return candidates.filter { it.resolve("build.gradle.kts").isFile }
    }

    private fun File.subdirectories(): List<File> =
        listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name }
            .orEmpty()

    @Test
    fun `the project scope covers every source set in use`() {
        val sourceSetsInScope =
            projectScope.files
                .mapNotNull { it.sourceSet }
                .toSet()

        val missing = sourceSetsInUse.filterNot { it in sourceSetsInScope }

        if (missing.isNotEmpty()) {
            fail("The Konsist project scope has no Kotlin file from these source sets: ${missing.joinToString()}")
        }
    }

    @Test
    fun `every KMP module has commonMain and commonTest folders`() {
        val root = projectDir()
        val modules = requireMatches("KMP module folders", kmpModules(root))

        val missing =
            modules.flatMap { module ->
                requiredSourceFolders
                    .filterNot { module.resolve("src/$it").isDirectory }
                    .map { "${module.relativeTo(root).path}/src/$it" }
            }

        if (missing.isNotEmpty()) {
            fail("These KMP module source folders are missing:\n${missing.joinToString("\n")}")
        }
    }

    private companion object {
        const val PROJECT_DIR_PROPERTY = "cardigan.project.dir"
    }
}
