package com.plcoding.cardiganapp.convention

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.attributes.Bundling
import org.gradle.api.tasks.JavaExec
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register

internal const val KTLINT_FILE_TASK = "ktlintFile"
private const val FILE_PROPERTY = "ktlint.file"
private const val FORMAT_PROPERTY = "ktlint.format"
private const val KTLINT_MAIN_CLASS = "com.pinterest.ktlint.Main"

/**
 * Registers `ktlintFile`, which runs the ktlint CLI of the catalog's ktlint version on one file:
 * `./gradlew ktlintFile -Pktlint.file=<path>` checks it, `-Pktlint.format=true` also formats it.
 * Uses the root `.editorconfig`, like `ktlintCheck` and `ktlintFormat`.
 */
internal fun Project.registerKtlintFileTask() {
    val cli =
        configurations
            .detachedConfiguration(
                dependencies.create("com.pinterest.ktlint:ktlint-cli:${libs.versionString("ktlint")}"),
            ).apply {
                attributes {
                    attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
                }
            }
    val file = providers.gradleProperty(FILE_PROPERTY)
    val format =
        providers
            .gradleProperty(FORMAT_PROPERTY)
            .map { it.toBoolean() }
            .orElse(false)
    val rootDir = layout.projectDirectory

    tasks.register<JavaExec>(KTLINT_FILE_TASK) {
        group = "formatting"
        description =
            "Checks one file with ktlint (-P$FILE_PROPERTY=<path>), and formats it with -P$FORMAT_PROPERTY=true."
        classpath = cli
        mainClass.set(KTLINT_MAIN_CLASS)
        workingDir = rootDir.asFile
        argumentProviders.add {
            val path = file.orNull ?: throw GradleException("ktlintFile needs -P$FILE_PROPERTY=<path>.")
            listOfNotNull("--relative", "--format".takeIf { format.get() }, path)
        }
    }
}
