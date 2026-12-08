import com.plcoding.cardiganapp.convention.COVERAGE_NEEDS_INSTRUMENTATION
import com.plcoding.cardiganapp.convention.CoverageDiffTask
import com.plcoding.cardiganapp.convention.CoverageSummaryTask
import com.plcoding.cardiganapp.convention.KOVER_CONVENTION_PLUGIN_ID
import com.plcoding.cardiganapp.convention.applyCoverageExclusions
import com.plcoding.cardiganapp.convention.isCoverageRequested
import com.plcoding.cardiganapp.convention.isCoverageTaskName
import com.plcoding.cardiganapp.convention.isPercent
import com.plcoding.cardiganapp.convention.libs
import com.plcoding.cardiganapp.convention.selectOptedInModules
import com.plcoding.cardiganapp.convention.versionString
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register

/**
 * Root plugin for `coverageReport` and `coverageDiff`. Merges the Kover data of the modules
 * selected with `coverage.modules` (default: every module with the kover convention plugin).
 */
class CoverageConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            check(this == rootProject) { "$KOVER_COVERAGE_PLUGIN must be applied to the root project" }

            // Kover is always applied here so abbreviated Kover task names resolve and hit the guard below.
            pluginManager.apply("org.jetbrains.kotlinx.kover")

            val coverageRequested = isCoverageRequested
            val requestedModules = parseModules(providers.gradleProperty("coverage.modules").orNull)
            val minLine = if (coverageRequested) parseThreshold("coverage.minLine") else null
            val minBranch = if (coverageRequested) parseThreshold("coverage.minBranch") else null
            val compareBranch =
                providers
                    .gradleProperty("coverage.compareBranch")
                    .orNull
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: DEFAULT_COMPARE_BRANCH

            configureKoverReports()

            val selection = CoverageSelection()
            if (coverageRequested) {
                gradle.projectsEvaluated { selectModules(requestedModules, selection) }
            }

            registerCoverageReport(selection, minLine, minBranch)
            registerCoverageDiff(selection, compareBranch)

            if (!coverageRequested) failOnCoverageTasks()
        }
    }

    private fun Project.failOnCoverageTasks() {
        gradle.taskGraph.whenReady {
            if (allTasks.any { isCoverageTaskName(it.name) }) {
                throw GradleException(COVERAGE_NEEDS_INSTRUMENTATION)
            }
        }
    }

    private class CoverageSelection {
        val modulePaths = mutableListOf<String>()
        val sourceRoots = mutableListOf<String>()
    }

    private fun Project.configureKoverReports() {
        extensions.configure<KoverProjectExtension> {
            reports {
                filters {
                    applyCoverageExclusions()
                }
                total {
                    verify {
                        onCheck.set(false)
                    }
                }
            }
        }
    }

    private fun Project.selectModules(
        requestedModules: List<String>,
        selection: CoverageSelection,
    ) {
        val selected =
            selectOptedInModules(
                pluginId = KOVER_CONVENTION_PLUGIN_ID,
                requested = requestedModules.takeIf { it.isNotEmpty() },
                unknownModulesMessage = "coverage.modules contains modules that can't be reported",
            )
        selected.forEach { module ->
            selection.modulePaths += module.path
            selection.sourceRoots +=
                SOURCE_SETS
                    .map { module.file("src/$it/kotlin") }
                    .filter { it.isDirectory }
                    .map { it.relativeTo(rootDir).path }
            dependencies.add("kover", dependencies.project(mapOf("path" to module.path)))
        }
    }

    private fun Project.registerCoverageReport(
        selection: CoverageSelection,
        minLine: Double?,
        minBranch: Double?,
    ) {
        val reportsDir = layout.buildDirectory.dir(REPORTS_DIR)
        val htmlIndex = reportsDir.map { it.file("html/index.html") }
        tasks.register<CoverageSummaryTask>("coverageReport") {
            group = COVERAGE_GROUP
            description = "Runs the host tests of the selected modules and writes a merged coverage report."
            dependsOn("koverXmlReport", "koverHtmlReport")
            xmlReport.set(reportsDir.map { it.file("report.xml") })
            moduleCount.set(provider { selection.modulePaths.size })
            htmlReportPath.set(
                htmlIndex.map {
                    it.asFile
                        .relativeTo(rootDir)
                        .path
                },
            )
            minLine?.let { this.minLine.set(it) }
            minBranch?.let { this.minBranch.set(it) }
        }
    }

    private fun Project.registerCoverageDiff(
        selection: CoverageSelection,
        compareBranch: String,
    ) {
        val reportsDir = layout.buildDirectory.dir(REPORTS_DIR)
        tasks.register<CoverageDiffTask>("coverageDiff") {
            group = COVERAGE_GROUP
            description = "Shows coverage of the lines changed against coverage.compareBranch."
            dependsOn("koverXmlReport")
            xmlReport.set(reportsDir.map { it.file("report.xml") })
            diffCoverVersion.set(libs.versionString("diffCover"))
            excludeNewer.set(libs.versionString("diffCoverExcludeNewer"))
            this.compareBranch.set(compareBranch)
            sourceRoots.set(provider { selection.sourceRoots.toList() })
            repositoryDir.set(layout.projectDirectory)
            htmlReport.set(layout.buildDirectory.file("reports/diff-coverage/index.html"))
        }
    }

    private fun parseModules(value: String?): List<String> =
        value
            .orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun Project.parseThreshold(property: String): Double? {
        val raw =
            providers
                .gradleProperty(property)
                .orNull
                ?.trim() ?: return null
        val value = raw.toDoubleOrNull()
        if (!value.isPercent()) {
            throw GradleException("$property must be a number from 0 to 100, got '$raw'.")
        }
        return value
    }

    private companion object {
        const val KOVER_COVERAGE_PLUGIN = "com.plcoding.cardiganapp.convention.coverage"
        const val COVERAGE_GROUP = "verification"
        const val DEFAULT_COMPARE_BRANCH = "origin/master"
        const val REPORTS_DIR = "reports/kover"
        val SOURCE_SETS = listOf("commonMain", "androidMain")
    }
}
