package com.plcoding.cardiganapp.tooling.konsist

import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import kotlin.test.Test

class ScreenContractKonsistTest {
    private val mutableTypes = setOf("MutableList", "MutableMap", "MutableSet", "MutableStateFlow", "Array")

    private val composableAnnotations = listOf("Composable", "androidx.compose.runtime.Composable")

    private val viewModelCall = Regex("\\b(koinViewModel|viewModel)\\s*[<(]")

    private fun KoClassDeclaration.isPresentation(): Boolean = packagee?.name?.contains(".presentation") == true

    private fun screenStates(): List<KoClassDeclaration> {
        val classes = projectScope.classes()
        val viewModels =
            classes
                .filter { it.isPresentation() && it.name.endsWith("ViewModel") }
                .map { it.packagee?.name to it.name.removeSuffix("ViewModel") }
                .toSet()
        return classes.filter { declaration ->
            declaration.isPresentation() &&
                declaration.name.endsWith("State") &&
                (declaration.packagee?.name to declaration.name.removeSuffix("State")) in viewModels
        }
    }

    private fun stateViolations(state: KoClassDeclaration): List<String> {
        val bodyProperties =
            state.properties(includeNested = false).map { Triple(it.name, it.isVar, it.type?.text) }
        val constructorProperties =
            state.primaryConstructor
                ?.parameters
                .orEmpty()
                .filter { it.isVal || it.isVar }
                .map { Triple(it.name, it.isVar, it.type.text) }
        val properties = (constructorProperties + bodyProperties).distinctBy { it.first }

        return buildList {
            if (!state.hasDataModifier) add("${state.name} is not a data class (${state.location})")
            properties.forEach { (name, isVar, typeText) ->
                if (isVar) add("${state.name}.$name is a var (${state.location})")
                if (typeText != null && outerTypeName(typeText) in mutableTypes) {
                    add("${state.name}.$name has mutable type $typeText (${state.location})")
                }
            }
        }
    }

    @Test
    fun `screen states are immutable data classes`() {
        val states = requireMatches("Screen states paired with a ViewModel", screenStates())

        assertNoViolations("Screen states are immutable data classes", states.flatMap(::stateViolations))
    }

    @Test
    fun `screen composables do not take or obtain a ViewModel`() {
        val screens =
            requireMatches(
                "@Composable *Screen functions",
                projectScope.functions().filter {
                    it.name.endsWith("Screen") && it.hasAnnotationWithName(composableAnnotations)
                },
            )

        val violations =
            screens.flatMap { screen ->
                val parameters =
                    screen.parameters
                        .filter { outerTypeName(it.type.text).endsWith("ViewModel") }
                        .map { "${screen.name} takes ${it.name}: ${it.type.text} (${screen.location})" }
                val calls =
                    viewModelCall
                        .findAll(screen.text)
                        .map { "${screen.name} calls ${it.groupValues[1]} (${screen.location})" }
                        .toList()
                parameters + calls
            }

        assertNoViolations("Screen composables do not take or obtain a ViewModel", violations)
    }
}
