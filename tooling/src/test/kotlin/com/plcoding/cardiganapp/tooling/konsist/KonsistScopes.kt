package com.plcoding.cardiganapp.tooling.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.provider.KoPathProvider
import kotlin.test.fail

/** The whole project, parsed once and shared by every Konsist check. */
val projectScope: KoScope by lazy { Konsist.scopeFromProject() }

private const val SOURCE_ROOT = "/src/"

private val KoPathProvider.relativePath: String
    get() = projectPath.removePrefix("/")

/** The module folder of a file, e.g. `feature/labels/domain`, or null outside a `src` folder. */
val KoPathProvider.modulePath: String?
    get() = relativePath.substringBefore(SOURCE_ROOT, missingDelimiterValue = "").ifEmpty { null }

/** The source set folder of a file, e.g. `commonMain`, or null outside a `src` folder. */
val KoPathProvider.sourceSet: String?
    get() =
        relativePath
            .substringAfter(SOURCE_ROOT, missingDelimiterValue = "")
            .substringBefore('/')
            .ifEmpty { null }

private val domainModule = Regex("^(core/domain|feature/[^/]+/domain)$")

/** True for files of `:core:domain` and the feature domain modules, whatever their package line says. */
val KoPathProvider.isInDomainModule: Boolean
    get() = modulePath?.let { domainModule.matches(it) } == true

val KoPathProvider.isInMainSourceSet: Boolean
    get() = sourceSet?.let { it == "main" || it.endsWith("Main") } == true

val KoPathProvider.isInTestSourceSet: Boolean
    get() = sourceSet?.let { it == "test" || it.endsWith("Test") } == true

/** Fails with "<ruleName> matched nothing" when [items] is empty, so no check passes on an empty selection. */
fun <T> requireMatches(
    ruleName: String,
    items: List<T>,
): List<T> {
    if (items.isEmpty()) fail("$ruleName matched nothing")
    return items
}

/** Fails with one line per violation, so the message names each offending declaration. */
fun assertNoViolations(
    ruleName: String,
    violations: List<String>,
) {
    if (violations.isNotEmpty()) {
        fail("$ruleName was violated ${violations.size} time(s):\n${violations.joinToString("\n") { "- $it" }}")
    }
}

/** Drops nullability, type arguments and a package qualifier, e.g. `kotlin.Result<A, B>?` becomes `Result`. */
fun outerTypeName(typeText: String): String =
    typeText
        .trim()
        .removeSuffix("?")
        .substringBefore('<')
        .substringAfterLast('.')
        .trim()

/** The text between the outermost `<` and `>`, or null when the type has no type arguments. */
fun typeArgumentText(typeText: String): String? {
    val start = typeText.indexOf('<')
    val end = typeText.lastIndexOf('>')
    return if (start in 0 until end) typeText.substring(start + 1, end).trim() else null
}
