import com.plcoding.cardiganapp.convention.CHECK_OPENAPI_SPEC_TASK
import com.plcoding.cardiganapp.convention.CheckOpenApiSpecTask
import com.plcoding.cardiganapp.convention.OPENAPI_GROUP
import com.plcoding.cardiganapp.convention.OPENAPI_SPEC_COPY
import com.plcoding.cardiganapp.convention.SYNC_OPENAPI_SPEC_TASK
import com.plcoding.cardiganapp.convention.SyncOpenApiSpecTask
import com.plcoding.cardiganapp.convention.backendDir
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register

/**
 * Root plugin for the contract hand-off: `syncOpenApiSpec` copies the backend's OpenAPI snapshot to
 * `api/openapi.json`, and `checkOpenApiSpec` fails when that copy has drifted from the snapshot.
 */
class OpenApiRootConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            check(this == rootProject) { "$OPENAPI_ROOT_PLUGIN must be applied to the root project" }

            val backendDir = backendDir()
            val specCopy = layout.projectDirectory.file(OPENAPI_SPEC_COPY)

            tasks.register<SyncOpenApiSpecTask>(SYNC_OPENAPI_SPEC_TASK) {
                group = OPENAPI_GROUP
                description = "Copies the OpenAPI snapshot from cardigan.backend.dir to $OPENAPI_SPEC_COPY."
                doNotTrackState("Reads a file outside the build and must always run.")
                this.backendDir.set(backendDir)
                this.specCopy.set(specCopy)
            }
            tasks.register<CheckOpenApiSpecTask>(CHECK_OPENAPI_SPEC_TASK) {
                group = OPENAPI_GROUP
                description = "Fails when $OPENAPI_SPEC_COPY differs from the backend's OpenAPI snapshot."
                doNotTrackState("Reads a file outside the build and must always run.")
                this.backendDir.set(backendDir)
                this.specCopy.set(specCopy)
            }
        }
    }

    private companion object {
        const val OPENAPI_ROOT_PLUGIN = "com.plcoding.cardiganapp.convention.openapi.root"
    }
}
