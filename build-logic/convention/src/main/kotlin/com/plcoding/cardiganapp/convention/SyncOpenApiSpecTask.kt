package com.plcoding.cardiganapp.convention

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Copies the backend's OpenAPI snapshot byte for byte to [specCopy]. */
@DisableCachingByDefault(because = "Copies a file from outside the build; must always run")
abstract class SyncOpenApiSpecTask : DefaultTask() {
    @get:Internal
    abstract val backendDir: Property<String>

    @get:Internal
    abstract val specCopy: RegularFileProperty

    @TaskAction
    fun sync() {
        val dir =
            backendDir.orNull
                ?: throw GradleException("Missing $BACKEND_DIR_PROPERTY in local.properties")
        val snapshot = backendSnapshot(dir)
        if (!snapshot.isFile) {
            throw GradleException("No OpenAPI snapshot at ${snapshot.path}")
        }
        val target = specCopy.get().asFile
        target.parentFile.mkdirs()
        target.writeBytes(snapshot.readBytes())
        logger.lifecycle("Copied ${snapshot.path} to ${target.path}")
    }
}
