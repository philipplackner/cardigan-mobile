import com.plcoding.cardiganapp.convention.OPENAPI_GROUP
import com.plcoding.cardiganapp.convention.OPENAPI_SPEC_COPY
import com.plcoding.cardiganapp.convention.PrepareOpenApiSpecTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

/**
 * Generates kotlinx.serialization DTOs (models only) from the root `api/openapi.json` into the
 * module's `commonMain`. Every enum becomes `String` (see [PrepareOpenApiSpecTask]).
 * Needs the Kotlin Multiplatform plugin.
 */
class OpenApiConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            val prepare =
                tasks.register<PrepareOpenApiSpecTask>(PREPARE_TASK) {
                    group = OPENAPI_GROUP
                    description = "Copies $OPENAPI_SPEC_COPY without enum keywords for the DTO generator."
                    spec.set(
                        rootProject.layout.projectDirectory
                            .file(OPENAPI_SPEC_COPY),
                    )
                    preparedSpec.set(layout.buildDirectory.file("openapi/openapi-strings.json"))
                }

            val generate =
                tasks.register<GenerateTask>(GENERATE_TASK) {
                    group = OPENAPI_GROUP
                    description = "Generates the DTOs from $OPENAPI_SPEC_COPY."
                    generatorName.set("kotlin")
                    library.set("multiplatform")
                    inputSpec.set(prepare.flatMap { it.preparedSpec })
                    outputDir.set(layout.buildDirectory.dir("generated/openapi"))
                    packageName.set(GENERATED_PACKAGE)
                    modelPackage.set("$GENERATED_PACKAGE.dto")
                    // The multiplatform library always uses kotlinx.serialization; setting serializationLibrary
                    // as well makes the generator emit @Serializable twice.
                    configOptions.put("dateLibrary", "string")
                    typeMappings.putAll(mapOf("UUID" to "kotlin.String", "uuid" to "kotlin.String"))
                    globalProperties.putAll(
                        mapOf(
                            "models" to "",
                            "modelDocs" to "false",
                            "modelTests" to "false",
                        ),
                    )
                    generateModelTests.set(false)
                    generateModelDocumentation.set(false)
                    generateApiTests.set(false)
                    generateApiDocumentation.set(false)
                    cleanupOutput.set(true)
                }

            extensions.configure<KotlinMultiplatformExtension> {
                sourceSets.named("commonMain") {
                    kotlin.srcDir(generate.flatMap { task -> task.outputDir.dir("src/commonMain/kotlin") })
                }
            }
        }
    }

    private companion object {
        const val PREPARE_TASK = "prepareOpenApiSpec"
        const val GENERATE_TASK = "generateOpenApiDtos"
        const val GENERATED_PACKAGE = "com.plcoding.cardiganapp.core.data.generated"
    }
}
