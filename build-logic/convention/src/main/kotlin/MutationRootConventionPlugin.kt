import com.plcoding.cardiganapp.convention.MUTATION_CONVENTION_PLUGIN_ID
import com.plcoding.cardiganapp.convention.MUTATION_GROUP
import com.plcoding.cardiganapp.convention.MUTATION_NEEDS_FULL_TASK_NAME
import com.plcoding.cardiganapp.convention.MUTATION_REPORT_RESET_TASK
import com.plcoding.cardiganapp.convention.MUTATION_REPORT_TASK
import com.plcoding.cardiganapp.convention.MutationReportTask
import com.plcoding.cardiganapp.convention.MutationSettings
import com.plcoding.cardiganapp.convention.PITEST_TASK
import com.plcoding.cardiganapp.convention.PitestTask
import com.plcoding.cardiganapp.convention.isMutationReportRequested
import com.plcoding.cardiganapp.convention.isMutationRequested
import com.plcoding.cardiganapp.convention.isMutationTaskName
import com.plcoding.cardiganapp.convention.library
import com.plcoding.cardiganapp.convention.libs
import com.plcoding.cardiganapp.convention.parseMutationModules
import com.plcoding.cardiganapp.convention.parseMutationSettings
import com.plcoding.cardiganapp.convention.selectOptedInModules
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register

/**
 * Root plugin for `mutationReport`. Runs PIT for the modules selected with `mutation.modules`
 * (default: every module with the mutation convention plugin) and merges their results.
 */
class MutationRootConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            check(this == rootProject) { "$MUTATION_ROOT_PLUGIN must be applied to the root project" }

            val mutationRequested = isMutationRequested
            val reportRequested = isMutationReportRequested
            val settings = if (mutationRequested) parseMutationSettings() else MutationSettings.DEFAULT
            val requestedModules = if (reportRequested) parseMutationModules() else null

            val reportDir = layout.buildDirectory.dir("reports/pitest")

            val reset =
                tasks.register<Delete>(MUTATION_REPORT_RESET_TASK) {
                    description = "Deletes the combined mutation report before PIT runs."
                    delete(reportDir)
                }

            val selection = MutationSelection()
            val report = registerMutationReport(reportDir, reset, selection, settings)

            if (reportRequested) {
                gradle.projectsEvaluated { selectModules(requestedModules, reset, report, selection) }
            }

            if (!mutationRequested) failOnMutationTasks()
        }
    }

    private class MutationSelection {
        val paths = mutableListOf<String>()
        val reportDirs = mutableListOf<String>()
    }

    private fun Project.registerMutationReport(
        reportDir: Provider<Directory>,
        reset: TaskProvider<Delete>,
        selection: MutationSelection,
        settings: MutationSettings,
    ): TaskProvider<MutationReportTask> =
        tasks.register<MutationReportTask>(MUTATION_REPORT_TASK) {
            group = MUTATION_GROUP
            description =
                "Runs PIT on the host tests of the selected modules and writes a combined HTML report."
            doNotTrackState("Every run analyzes all mutants.")
            dependsOn(reset)
            aggregatorClasspath.from(
                configurations.detachedConfiguration(
                    dependencies.create(libs.library("pitest-aggregator").get()),
                ),
            )
            modulePaths.set(provider { selection.paths.toList() })
            moduleReportDirs.set(provider { selection.reportDirs.toList() })
            outputDir.set(reportDir)
            htmlReportPath.set(
                reportDir.map {
                    it
                        .file("index.html")
                        .asFile
                        .relativeTo(rootDir)
                        .path
                },
            )
            settings.minScore?.let { minScore.set(it) }
        }

    private fun Project.selectModules(
        requestedModules: List<String>?,
        reset: TaskProvider<Delete>,
        report: TaskProvider<MutationReportTask>,
        selection: MutationSelection,
    ) {
        val selected =
            selectOptedInModules(
                pluginId = MUTATION_CONVENTION_PLUGIN_ID,
                requested = requestedModules,
                unknownModulesMessage = "mutation.modules contains modules that can't be mutation tested",
            )
        selected.forEach { module ->
            val pitest = module.tasks.named<PitestTask>(PITEST_TASK)
            pitest.configure { mustRunAfter(reset) }
            selection.paths += module.path
            selection.reportDirs +=
                module.layout.buildDirectory
                    .dir("reports/pitest")
                    .get()
                    .asFile.absolutePath
            report.configure {
                dependsOn(pitest)
                sourceDirs.from(pitest.map { task -> task.sourceDirs })
                compiledCodeDirs.from(pitest.map { task -> task.mutableCodePaths })
            }
        }
    }

    private fun Project.failOnMutationTasks() {
        gradle.taskGraph.whenReady {
            if (allTasks.any { isMutationTaskName(it.name) }) {
                throw GradleException(MUTATION_NEEDS_FULL_TASK_NAME)
            }
        }
    }

    private companion object {
        const val MUTATION_ROOT_PLUGIN = "com.plcoding.cardiganapp.convention.mutation.root"
    }
}
