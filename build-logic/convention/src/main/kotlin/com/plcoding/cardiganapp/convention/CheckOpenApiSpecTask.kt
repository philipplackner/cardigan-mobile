package com.plcoding.cardiganapp.convention

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Fails when [specCopy] differs byte for byte from the backend's OpenAPI snapshot.
 * Passes with a note when no backend checkout is configured.
 */
@DisableCachingByDefault(because = "Compares against a file outside the build; must always run")
abstract class CheckOpenApiSpecTask : DefaultTask() {
    @get:Internal
    abstract val backendDir: Property<String>

    @get:Internal
    abstract val specCopy: RegularFileProperty

    @TaskAction
    fun check() {
        val dir = backendDir.orNull
        if (dir == null) {
            logger.quiet("$BACKEND_DIR_PROPERTY not set, skipping the OpenAPI drift check")
            return
        }
        val snapshot = backendSnapshot(dir)
        if (!snapshot.isFile) {
            throw GradleException("No OpenAPI snapshot at ${snapshot.path}")
        }
        val copy = specCopy.get().asFile
        if (!copy.isFile || !copy.readBytes().contentEquals(snapshot.readBytes())) {
            throw GradleException(
                "$OPENAPI_SPEC_COPY differs from ${snapshot.path}. Check that the backend checkout is on its " +
                    "up-to-date main branch, then run ./gradlew $SYNC_OPENAPI_SPEC_TASK.",
            )
        }
    }
}
