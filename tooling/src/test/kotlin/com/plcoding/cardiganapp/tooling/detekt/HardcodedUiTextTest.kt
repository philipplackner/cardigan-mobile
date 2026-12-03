package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lint
import dev.detekt.test.utils.compileContentForTest
import kotlin.test.Test

class HardcodedUiTextTest {
    private fun lintFile(
        fileName: String,
        vararg lines: String,
    ): List<Finding> =
        HardcodedUiText(TestConfig("active" to true))
            .lint(compileContentForTest((HEADER + lines).joinToString("\n"), fileName))

    private fun lint(vararg lines: String): List<Finding> = lintFile("Test.kt", *lines)

    private fun List<Finding>.lines() = map { it.entity.location.source.line - HEADER.size }

    private fun List<Finding>.messages() = map { it.message }

    @Test
    fun `text in a composable is reported`() {
        val findings =
            lint(
                "@Composable",
                "fun EmptyLabels() {",
                "    Text(\"No labels yet\")",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `a template with words is reported`() {
        val findings =
            lint(
                "class BoardViewModel {",
                "    fun title(count: Int) = \"\$count cards\"",
                "}",
            )

        assertThat(findings.lines()).containsExactly(2)
    }

    @Test
    fun `values and separators are not reported`() {
        val findings =
            lint(
                "fun parts(name: String, grouped: Int): List<String> =",
                "    listOf(\"\$name\", \"\", \":\", \"\\n\", \"-\$grouped\", \"\${name}\", \"\\t\$name\\u0020\", \"123 / 4\")",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `letters in any script and in raw strings are reported`() {
        val findings =
            lint(
                "val size = \"Größe\"",
                "val board = \"ボード\"",
                "val raw = \"\"\"Board\"\"\"",
                "val escaped = \"\\u0041\"",
            )

        assertThat(findings.lines()).containsExactly(1, 2, 3, 4)
    }

    @Test
    fun `a literal in a composable gets the stringResource message`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardHeader(onClick: () -> Unit) {",
                "    Text(\"Board\")",
                "    Button(onClick = { log(\"Clicked\") }) { }",
                "}",
            )

        assertThat(findings.messages()).containsExactly(COMPOSABLE_MESSAGE, COMPOSABLE_MESSAGE)
    }

    @Test
    fun `a literal outside a composable gets the UiText Resource message`() {
        val findings =
            lint(
                "class BoardViewModel {",
                "    fun error() = \"Something went wrong\"",
                "}",
                "",
                "val label = \"Board\"",
            )

        assertThat(findings.messages()).containsExactly(DEFAULT_MESSAGE, DEFAULT_MESSAGE)
    }

    @Test
    fun `a DynamicString literal gets exactly one finding with its own message`() {
        val findings =
            lint(
                "class BoardViewModel {",
                "    fun error() = UiText.DynamicString(\"Something went wrong\")",
                "    fun count(count: Int) = UiText.DynamicString(\"\$count cards\")",
                "}",
                "",
                "@Composable",
                "fun BoardHeader() {",
                "    val text = UiText.DynamicString(\"Board\")",
                "}",
            )

        assertThat(findings.lines()).containsExactly(2, 3, 8)
        assertThat(findings.messages()).containsExactly(
            DYNAMIC_STRING_MESSAGE,
            DYNAMIC_STRING_MESSAGE,
            DYNAMIC_STRING_MESSAGE,
        )
    }

    @Test
    fun `a DynamicString with a variable or a letterless template is not reported`() {
        val findings =
            lint(
                "fun name(board: Board) = UiText.DynamicString(board.name)",
                "fun count(count: Int) = UiText.DynamicString(\"\$count\")",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `DynamicString counts only when it resolves to the project's UiText`() {
        val imported =
            lintFile(
                "Imported.kt",
                "fun error() = DynamicString(\"Something went wrong\")",
            )
        val qualified =
            lintFile(
                "Qualified.kt",
                "fun error() = com.plcoding.cardiganapp.core.presentation.util.UiText.DynamicString(\"Oops\")",
            )
        val other =
            HardcodedUiText(TestConfig("active" to true)).lint(
                compileContentForTest(
                    listOf(
                        "package com.example",
                        "",
                        "import com.example.text.UiText",
                        "",
                        "fun error() = UiText.DynamicString(\"Oops\")",
                    ).joinToString("\n"),
                ),
            )

        assertThat(imported.messages(), name = "imported").containsExactly(DYNAMIC_STRING_MESSAGE)
        assertThat(qualified.messages(), name = "qualified").containsExactly(DYNAMIC_STRING_MESSAGE)
        assertThat(other.messages(), name = "other UiText").containsExactly(DEFAULT_MESSAGE)
    }

    @Test
    fun `constants and annotation arguments are not reported`() {
        val findings =
            lint(
                "const val KEY_NAME = \"new_board_name\"",
                "",
                "@Serializable",
                "sealed interface ImportPhase {",
                "    @SerialName(\"picking\")",
                "    data object Picking : ImportPhase",
                "}",
                "",
                "@Suppress(\"MagicNumber\")",
                "class Holder { companion object { const val MODE = \"wt\" } }",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `keys, content types and test tags are not reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardList() {",
                "    LazyColumn {",
                "        item(key = \"error\", contentType = \"message\") { }",
                "    }",
                "    Box(Modifier.testTag(\"board_strip\"))",
                "    BoardCard(testTag = \"board_card\")",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `developer messages are not reported`() {
        val findings =
            lint(
                "fun theme(): Theme = error(\"No AppTheme around this composable\")",
                "fun check(count: Int) {",
                "    require(count > 0) { \"Count must be positive, was \$count\" }",
                "    check(count < 10) {",
                "        val limit = 10",
                "        \"Count must stay below \$limit\"",
                "    }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `an animation label is not reported`() {
        val findings =
            lint(
                "@Composable",
                "fun Spinner() {",
                "    val transition = rememberInfiniteTransition(label = \"spinner\")",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a UI parameter named label is reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardToolbar() {",
                "    FilterButton(label = \"Labels\", onClick = { })",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `preview functions are skipped but components in the same file are not`() {
        val findings =
            lintFile(
                "Menu.kt",
                "@Composable",
                "fun BoardMenu() {",
                "    Text(\"Board\")",
                "}",
                "",
                "@Preview",
                "@Composable",
                "private fun MenuPreview() {",
                "    MenuItem(text = \"Rename\", onClick = { })",
                "    fun sample() = \"Nested sample\"",
                "}",
                "",
                "@androidx.compose.ui.tooling.preview.Preview",
                "@Composable",
                "private fun QualifiedMenuPreview() {",
                "    MenuItem(text = \"Delete\", onClick = { })",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `private helpers that only previews use are skipped, also through other helpers`() {
        val findings =
            lintFile(
                "Boards.kt",
                "private val LongDescription = List(3) { \"Sample description\" }.joinToString()",
                "",
                "@Composable",
                "private fun SampleMenuButton() {",
                "    MenuButton(contentDescription = \"Board menu\")",
                "}",
                "",
                "@Composable",
                "private fun BoardsSamples() {",
                "    BoardTile(name = \"Board name\", description = LongDescription, menuButton = { SampleMenuButton() })",
                "}",
                "",
                "@Preview",
                "@Composable",
                "private fun BoardsPreview() {",
                "    BoardsSamples()",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `helpers used outside previews, unused helpers and non-private helpers are reported`() {
        val findings =
            lintFile(
                "Boards.kt",
                "@Composable",
                "private fun SharedTitle() {",
                "    Text(\"Shared\")",
                "}",
                "",
                "@Composable",
                "private fun UnusedSample() {",
                "    Text(\"Unused\")",
                "}",
                "",
                "@Composable",
                "internal fun InternalSample() {",
                "    Text(\"Internal\")",
                "}",
                "",
                "@Composable",
                "fun BoardHeader() {",
                "    SharedTitle()",
                "}",
                "",
                "@Preview",
                "@Composable",
                "private fun BoardsPreview() {",
                "    SharedTitle()",
                "    InternalSample()",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3, 8, 13)
    }

    @Test
    fun `preview files are skipped`() {
        listOf("BoardListScreenPreviews.kt", "BoardCardPreview.kt").forEach { fileName ->
            val findings =
                lintFile(
                    fileName,
                    "@Composable",
                    "fun Sample() {",
                    "    val text = UiText.DynamicString(\"12 cards\")",
                    "    Text(\"Board\")",
                    "}",
                )

            assertThat(findings, name = fileName).isEmpty()
        }
    }

    @Test
    fun `suppression on the declaration, the expression or the file silences the rule`() {
        val onDeclaration =
            lint(
                "// Debug-only fixture, deleted with the fake auth.",
                "@Suppress(\"HardcodedUiText\")",
                "@Composable",
                "fun DebugSessionOverlay() {",
                "    TextButton(text = \"Expire session\", onClick = { })",
                "}",
            )
        val onExpression =
            lint(
                "@Composable",
                "fun DebugSessionOverlay() {",
                "    TextButton(text = @Suppress(\"HardcodedUiText\") \"Log out\", onClick = { })",
                "}",
            )
        val onFile =
            HardcodedUiText(TestConfig("active" to true)).lint(
                compileContentForTest(
                    listOf(
                        "@file:Suppress(\"HardcodedUiText\")",
                        "",
                        "package com.example",
                        "",
                        "val text = \"Log out\"",
                    ).joinToString("\n"),
                ),
            )

        assertThat(onDeclaration, name = "declaration").isEmpty()
        assertThat(onExpression, name = "expression").isEmpty()
        assertThat(onFile, name = "file").isEmpty()
    }

    private companion object {
        val HEADER =
            listOf(
                "package com.example",
                "",
                "import androidx.compose.animation.core.rememberInfiniteTransition",
                "import androidx.compose.runtime.Composable",
                "import androidx.compose.ui.tooling.preview.Preview",
                "import com.plcoding.cardiganapp.core.presentation.util.UiText",
                "import com.plcoding.cardiganapp.core.presentation.util.UiText.DynamicString",
                "import kotlinx.serialization.SerialName",
                "import kotlinx.serialization.Serializable",
                "",
            )

        const val SUPPRESS_HINT =
            "If the text can't be localized, add @Suppress(\"HardcodedUiText\") with a one-line comment saying why."
        const val COMPOSABLE_MESSAGE = "Hardcoded UI text. Use stringResource(Res.string.…). $SUPPRESS_HINT"
        const val DEFAULT_MESSAGE = "Hardcoded UI text. Use UiText.Resource. $SUPPRESS_HINT"
        const val DYNAMIC_STRING_MESSAGE =
            "Hardcoded text in UiText.DynamicString. Use UiText.Resource (or stringResource() in a composable). " +
                "If the text can't be localized, pass it as a plain String and add @Suppress(\"HardcodedUiText\") " +
                "with a one-line comment saying why."
    }
}
