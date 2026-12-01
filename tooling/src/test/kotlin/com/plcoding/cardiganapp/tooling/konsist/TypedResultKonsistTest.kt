package com.plcoding.cardiganapp.tooling.konsist

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import kotlin.test.Test

class TypedResultKonsistTest {
    private val resultTypes =
        setOf(
            "com.plcoding.cardiganapp.core.domain.util.Result",
            "com.plcoding.cardiganapp.core.domain.util.EmptyResult",
        )

    private val flowTypes =
        setOf(
            "kotlinx.coroutines.flow.Flow",
            "kotlinx.coroutines.flow.StateFlow",
            "kotlinx.coroutines.flow.SharedFlow",
        )

    private val projectDeclarations: Set<String> by lazy {
        val classes = projectScope.classesAndInterfacesAndObjects().map { it.packagee?.name to it.name }
        val aliases = projectScope.typeAliases.map { it.packagee?.name to it.name }
        (classes + aliases).map { (pkg, name) -> if (pkg.isNullOrEmpty()) name else "$pkg.$name" }.toSet()
    }

    /**
     * The fully qualified name a type written in [file] refers to, following Kotlin's lookup order:
     * package prefix, explicit import or alias, same package, star import. Null when only a default
     * import (such as `kotlin.Result`) or an unknown declaration can match.
     */
    private fun resolve(
        typeText: String,
        file: KoFileDeclaration,
    ): String? {
        val written =
            typeText
                .trim()
                .removeSuffix("?")
                .substringBefore('<')
                .trim()
        val explicit =
            file.imports.firstOrNull { import ->
                !import.isWildcard &&
                    (import.alias?.name ?: import.name.substringAfterLast('.')) == written
            }
        val samePackage = file.packagee?.name?.let { "$it.$written" } ?: written
        return when {
            '.' in written -> {
                written
            }

            explicit != null -> {
                explicit.name
            }

            samePackage in projectDeclarations -> {
                samePackage
            }

            else -> {
                file.imports
                    .filter { it.isWildcard }
                    .map { "${it.name}.$written" }
                    .firstOrNull { it in projectDeclarations || it in flowTypes }
            }
        }
    }

    private fun isTypedResult(
        typeText: String?,
        file: KoFileDeclaration,
    ): Boolean {
        val outer = typeText?.let { resolve(it, file) }
        val argument = typeText?.let(::typeArgumentText)?.let { resolve(it, file) }
        return outer in resultTypes || (outer in flowTypes && argument in resultTypes)
    }

    @Test
    fun `repository and data source functions return typed results`() {
        val interfaces =
            requireMatches(
                "Domain *Repository and *DataSource interfaces",
                projectScope.interfaces().filter { declaration ->
                    (declaration.isInDomainModule || declaration.packagee?.name?.contains(".domain") == true) &&
                        (declaration.name.endsWith("Repository") || declaration.name.endsWith("DataSource"))
                },
            )

        val violations =
            interfaces.flatMap { declaration ->
                declaration
                    .functions(includeNested = false, includeLocal = false)
                    .filterNot { isTypedResult(it.returnType?.text, declaration.containingFile) }
                    .map { function ->
                        "${declaration.name}.${function.name} returns ${function.returnType?.text ?: "Unit"}, " +
                            "expected the project's Result or EmptyResult, or a Flow of one (${function.location})"
                    }
            }

        assertNoViolations("Repository and data source functions return typed results", violations)
    }
}
