package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import kotlin.test.Test

/*
 * Break vectors: a layout that follows the device instead of the window class, "Clear" that also closes, a
 * list that changes its own selection, a label search the phone layout applies without showing it.
 */
@OptIn(ExperimentalTestApi::class)
class LabelFilterContentUiTest {
    private var windowClass by mutableStateOf(WindowClass.Phone)
    private val log = mutableListOf<String>()
    private val options = listOf(apiOption, bugOption, webOption)

    private fun ComposeUiTest.show(
        windowClass: WindowClass,
        query: String = "",
    ) {
        this@LabelFilterContentUiTest.windowClass = windowClass
        setContent {
            val current = this@LabelFilterContentUiTest.windowClass
            val (width, height) =
                when (current) {
                    WindowClass.Phone -> 390.dp to 844.dp
                    WindowClass.Tablet -> 834.dp to 1112.dp
                    WindowClass.Desktop -> 1440.dp to 900.dp
                }
            AppTheme(darkTheme = false, windowClass = current) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width, height)) {
                    LabelFilterContent(
                        options = options,
                        selectedIds = setOf(apiOption.id),
                        onToggle = { log += "toggle:$it" },
                        query = query,
                        onQueryChange = { log += "query:$it" },
                        matchCount = 2,
                        onClear = { log += "clear" },
                        onClose = { log += "close" },
                    )
                }
            }
        }
    }

    private fun ComposeUiTest.assertShown(
        matcher: SemanticsMatcher,
        shown: Boolean = true,
    ) {
        onAllNodes(matcher, useUnmergedTree = true).assertCountEquals(if (shown) 1 else 0)
    }

    private fun ComposeUiTest.assertRowsChecked() {
        onNodeWithTag(LabelPickerTestTags.row(apiOption.id)).assertIsOn()
        onNodeWithTag(LabelPickerTestTags.row(bugOption.id)).assertIsOff()
        onNodeWithTag(LabelPickerTestTags.row(webOption.id)).assertIsOff()
    }

    private fun ComposeUiTest.tap(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.tapBug() {
        onNodeWithTag(LabelPickerTestTags.row(bugOption.id)).performClick()
        waitForIdle()
    }

    // tests.md: mob-card-dnd-search-filter C47
    @Test
    fun phoneLayout() =
        runComposeUiTest {
            show(WindowClass.Phone)

            assertShown(hasText("Filter by label"))
            assertRowsChecked()
            assertShown(hasText("Any selected label"))
            assertShown(hasText("Shows cards with any selected label"), shown = false)
            assertShown(hasSetTextAction(), shown = false)

            tapBug()
            tap("Clear")
            tap("Show 2 cards")
            assertThat(log).containsExactly("toggle:bug-id", "clear", "close")
            assertRowsChecked()
        }

    private fun ComposeUiTest.assertWideLayout(windowClass: WindowClass) {
        show(windowClass)

        assertShown(hasText("Filter by label"))
        assertRowsChecked()
        assertShown(hasText("Shows cards with any selected label"))
        assertShown(hasText("Any selected label"), shown = false)
        assertShown(hasSetTextAction())
        assertShown(hasContentDescription("Find a label") and hasSetTextAction())
        assertShown(hasText("Show 2 cards"), shown = false)

        tapBug()
        tap("Clear")
        assertThat(log).containsExactly("toggle:bug-id", "clear")
        assertRowsChecked()
    }

    // tests.md: mob-card-dnd-search-filter C47
    @Test
    fun tabletLayout() = runComposeUiTest { assertWideLayout(WindowClass.Tablet) }

    // tests.md: mob-card-dnd-search-filter C47
    @Test
    fun desktopLayout() = runComposeUiTest { assertWideLayout(WindowClass.Desktop) }

    // tests.md: mob-card-dnd-search-filter C47
    @Test
    fun typingOnlyReportsTheLabelSearch() =
        runComposeUiTest {
            show(WindowClass.Tablet)
            onNode(hasSetTextAction(), useUnmergedTree = true).performTextReplacement("b")
            waitForIdle()
            // Android's text field reports the old text again when the new one isn't kept.
            assertThat(log - "query:").containsExactly("query:b")
            assertRowsChecked()
        }

    // tests.md: mob-card-dnd-search-filter C48
    @Test
    fun aLeftoverLabelSearchHidesNothingOnAPhone() =
        runComposeUiTest {
            show(WindowClass.Tablet, query = "zzz")
            assertShown(hasText("No labels match “zzz”."))

            runOnUiThread { this@LabelFilterContentUiTest.windowClass = WindowClass.Phone }
            waitForIdle()

            assertRowsChecked()
            assertShown(hasText("No labels match", substring = true), shown = false)
        }
}
