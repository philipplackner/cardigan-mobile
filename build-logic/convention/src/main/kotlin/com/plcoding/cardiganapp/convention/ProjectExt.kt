package com.plcoding.cardiganapp.convention

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.library(alias: String): Provider<MinimalExternalModuleDependency> = findLibrary(alias).get()

internal fun VersionCatalog.versionString(alias: String): String = findVersion(alias).get().requiredVersion

internal fun VersionCatalog.versionInt(alias: String): Int = versionString(alias).toInt()

/**
 * The subprojects that apply [pluginId], sorted by path, narrowed to [requested] when it isn't null.
 * Fails with [unknownModulesMessage] and the valid paths when [requested] names a module that isn't opted in.
 */
internal fun Project.selectOptedInModules(
    pluginId: String,
    requested: List<String>?,
    unknownModulesMessage: String,
): List<Project> {
    val optedIn = subprojects.filter { it.pluginManager.hasPlugin(pluginId) }.sortedBy { it.path }
    if (requested == null) return optedIn
    val byPath = optedIn.associateBy { it.path }
    val unknown = requested.filterNot { it in byPath }
    if (unknown.isNotEmpty()) {
        throw GradleException(
            "$unknownModulesMessage: ${unknown.joinToString()}.\n" +
                "Valid modules:\n" + optedIn.joinToString("\n") { "  ${it.path}" },
        )
    }
    return requested.map { byPath.getValue(it) }
}
