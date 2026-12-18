package com.plcoding.cardiganapp.tooling.konsist

import kotlin.test.Test

class TestPackageKonsistTest {
    private fun subjectName(testClassName: String): String? =
        when {
            testClassName.endsWith("UiTest") -> testClassName.removeSuffix("UiTest")
            testClassName.endsWith("Test") -> testClassName.removeSuffix("Test")
            else -> null
        }?.ifEmpty { null }

    @Test
    fun `tests sit in the package of the class they are named after`() {
        val productionPackages: Map<Pair<String?, String>, Set<String?>> =
            projectScope
                .classesAndInterfacesAndObjects()
                .filter { it.isInMainSourceSet }
                .groupBy({ it.modulePath to it.name }, { it.packagee?.name })
                .mapValues { it.value.toSet() }

        val testClasses =
            requireMatches(
                "Test classes",
                projectScope.classes().filter { it.isInTestSourceSet && subjectName(it.name) != null },
            )

        val violations =
            testClasses.mapNotNull { test ->
                val expected =
                    productionPackages[test.modulePath to subjectName(test.name)] ?: return@mapNotNull null
                val actual = test.packagee?.name
                if (actual in expected) {
                    null
                } else {
                    "${test.name} is in ${actual ?: "the default package"}, expected " +
                        "${expected.joinToString(" or ") { it ?: "the default package" }} (${test.location})"
                }
            }

        assertNoViolations("Tests sit in the package of the class they are named after", violations)
    }
}
