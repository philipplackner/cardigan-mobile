package com.plcoding.cardiganapp.convention

import org.gradle.api.Project
import org.gradle.api.provider.Provider
import java.io.File
import java.io.StringReader
import java.util.Properties

internal const val OPENAPI_GROUP = "openapi"
internal const val SYNC_OPENAPI_SPEC_TASK = "syncOpenApiSpec"
internal const val CHECK_OPENAPI_SPEC_TASK = "checkOpenApiSpec"
internal const val BACKEND_DIR_PROPERTY = "cardigan.backend.dir"

/** The committed copy of the backend's OpenAPI spec, relative to the root project. */
internal const val OPENAPI_SPEC_COPY = "api/openapi.json"

/** Where the backend repo keeps its committed OpenAPI snapshot, relative to its root. */
internal const val BACKEND_SNAPSHOT_PATH = "app/src/test/resources/openapi/openapi.json"

/**
 * The backend checkout's absolute path from [BACKEND_DIR_PROPERTY] in the root `local.properties`.
 * Relative paths resolve against the root project. Absent when the property is missing or blank.
 */
internal fun Project.backendDir(): Provider<String> {
    val rootDir = rootProject.layout.projectDirectory
    return providers
        .fileContents(rootDir.file("local.properties"))
        .asText
        .map { content ->
            val value =
                Properties()
                    .apply { load(StringReader(content)) }
                    .getProperty(BACKEND_DIR_PROPERTY)
                    ?.trim()
                    .orEmpty()
            if (value.isEmpty()) {
                ""
            } else {
                rootDir.asFile
                    .resolve(File(value))
                    .absolutePath
            }
        }.filter { it.isNotEmpty() }
}

internal fun backendSnapshot(backendDir: String): File = File(backendDir).resolve(BACKEND_SNAPSHOT_PATH)
