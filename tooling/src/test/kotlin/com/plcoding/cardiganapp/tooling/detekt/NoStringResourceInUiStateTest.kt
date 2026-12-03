package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import kotlin.test.Test

class NoStringResourceInUiStateTest {
    private fun lint(vararg lines: String): List<Finding> =
        NoStringResourceInUiState(TestConfig("active" to true)).lint(lines.joinToString("\n"), compile = false)

    private fun List<Finding>.lines() = map { it.entity.location.source.line }

    private fun List<Finding>.messages() = map { it.message }

    @Test
    fun `a direct nullable property of a State class is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "data class LabelsState(",
                "    val isLoading: Boolean = false,",
                "    val error: StringResource? = null,",
                ")",
            )

        assertThat(findings.lines()).containsExactly(7)
        assertThat(findings.messages()).containsExactly(
            "'LabelsState.error' exposes a string resource ID. Use UiText instead.",
        )
    }

    @Test
    fun `a nested sealed event subtype is reported under its own name`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "sealed interface BoardEvent {",
                "    data class ShowError(val message: StringResource) : BoardEvent",
                "    data object Close : BoardEvent",
                "}",
            )

        assertThat(findings.lines()).containsExactly(6)
        assertThat(findings.messages()).containsExactly(
            "'ShowError.message' exposes a string resource ID. Use UiText instead.",
        )
    }

    @Test
    fun `a top-level sealed event subtype is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "sealed interface BoardEvent",
                "",
                "data class ShowError(val message: StringResource) : BoardEvent",
            )

        assertThat(findings.lines()).containsExactly(7)
    }

    @Test
    fun `a string resource as a type argument is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.PluralStringResource",
                "",
                "data class RegisterState(val rules: List<PluralStringResource> = emptyList())",
            )

        assertThat(findings.messages()).containsExactly(
            "'RegisterState.rules' exposes a string resource ID. Use UiText instead.",
        )
    }

    @Test
    fun `a body property of a State class is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "class LabelsState {",
                "    val title: StringResource? = null",
                "}",
            )

        assertThat(findings.lines()).containsExactly(6)
    }

    @Test
    fun `aliased, star and fully qualified references are reported`() {
        val aliased =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource as Text",
                "",
                "data class LabelsState(val error: Text?)",
            )
        val star =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.*",
                "",
                "data class LabelsState(val error: StringResource?)",
            )
        val qualified =
            lint(
                "package com.example",
                "",
                "data class LabelsState(val error: org.jetbrains.compose.resources.StringResource?)",
            )

        assertThat(aliased.lines(), name = "aliased").containsExactly(5)
        assertThat(star.lines(), name = "star").containsExactly(5)
        assertThat(qualified.lines(), name = "qualified").containsExactly(3)
    }

    @Test
    fun `UiText is not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import com.plcoding.cardiganapp.core.presentation.util.UiText",
                "",
                "data class LabelsState(val error: UiText? = null)",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a wrapping type that holds a string resource is not followed`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "enum class AuthFieldMessage(val text: StringResource)",
                "",
                "data class RegisterState(val emailServerError: AuthFieldMessage? = null)",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `classes that are not state or events are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import org.jetbrains.compose.resources.StringResource",
                "",
                "enum class LabelColor(val displayName: StringResource)",
                "class State(val title: StringResource)",
                "data class LabelUi(val name: StringResource)",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a StringResource from another package is not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import com.example.text.StringResource",
                "",
                "data class LabelsState(val error: StringResource?)",
            )

        assertThat(findings).isEmpty()
    }
}
