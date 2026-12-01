package com.plcoding.cardiganapp.tooling.konsist

import kotlin.test.Test

class TypedResultKonsistTest {
    private val resultTypes = setOf("Result", "EmptyResult")

    private val flowTypes = setOf("Flow", "StateFlow", "SharedFlow")

    private fun isTypedResult(typeText: String?): Boolean {
        val outer = typeText?.let(::outerTypeName)
        val argument = typeText?.let(::typeArgumentText)
        return outer in resultTypes ||
            (outer in flowTypes && argument != null && outerTypeName(argument) in resultTypes)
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
                    .filterNot { isTypedResult(it.returnType?.text) }
                    .map { function ->
                        "${declaration.name}.${function.name} returns ${function.returnType?.text ?: "Unit"} " +
                            "(${function.location})"
                    }
            }

        assertNoViolations("Repository and data source functions return typed results", violations)
    }
}
