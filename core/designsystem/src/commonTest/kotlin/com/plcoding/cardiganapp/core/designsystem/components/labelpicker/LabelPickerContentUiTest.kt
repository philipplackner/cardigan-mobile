package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import kotlin.test.Test

/*
 * Break vectors: null options with Idle (no branch shows nothing), an empty cached list under Loading or
 * Failed, links wired to the wrong callback, Done reporting more than a close, a local query state, a row
 * where only the checkbox is clickable or both checkbox and row report, a placeholder-only search label,
 * and controls under 48 dp.
 */
@OptIn(ExperimentalTestApi::class)
class LabelPickerContentUiTest {
    private fun ComposeUiTest.assertTag(
        tag: String,
        exists: Boolean,
    ) {
        onAllNodes(hasTestTag(tag), useUnmergedTree = true).assertCountEquals(if (exists) 1 else 0)
    }

    private fun ComposeUiTest.searchField() =
        onNode(hasSetTextAction() and inTag(LabelPickerTestTags.SEARCH), useUnmergedTree = true)

    private fun ComposeUiTest.clickable(text: String) = onNode(hasText(text) and hasClickAction())

    // tests.md: add-labels-ui C50
    @Test
    fun nullOptionsWhileIdleShowTheError() =
        runComposeUiTest {
            showPicker(PickerHost(options = null, loadState = LabelPickerLoadState.Idle))
            assertTag(LabelPickerTestTags.ERROR, exists = true)
            assertTag(LabelPickerTestTags.SKELETON, exists = false)
        }

    // tests.md: add-labels-ui C50
    @Test
    fun emptyListWhileLoadingShowsTheEmptyState() =
        runComposeUiTest {
            showPicker(PickerHost(options = emptyList(), loadState = LabelPickerLoadState.Loading))
            assertTag(LabelPickerTestTags.EMPTY, exists = true)
            assertTag(LabelPickerTestTags.SKELETON, exists = false)
        }

    // tests.md: add-labels-ui C50
    @Test
    fun emptyListAfterAFailedReloadShowsTheEmptyState() =
        runComposeUiTest {
            showPicker(PickerHost(options = emptyList(), loadState = LabelPickerLoadState.Failed))
            assertTag(LabelPickerTestTags.EMPTY, exists = true)
            assertTag(LabelPickerTestTags.ERROR, exists = false)
        }

    // tests.md: add-labels-ui C50
    @Test
    fun optionsWhileIdleShowSearchAndRows() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption), loadState = LabelPickerLoadState.Idle))
            assertTag(LabelPickerTestTags.SEARCH, exists = true)
            assertTag(LabelPickerTestTags.row(apiOption.id), exists = true)
            assertTag(LabelPickerTestTags.NO_MATCH, exists = false)
        }

    // tests.md: add-labels-ui C53
    @Test
    fun tryAgainIsReported() =
        runComposeUiTest {
            val host = PickerHost(options = null, loadState = LabelPickerLoadState.Failed)
            showPicker(host)
            clickable("Try again").performClick()
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.RETRY)
        }

    // tests.md: add-labels-ui C54
    @Test
    fun tapOnTheNameTogglesTheRow() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption))
            showPicker(host)
            onNode(hasText("api") and inTag(LabelPickerTestTags.row(apiOption.id)), useUnmergedTree = true)
                .performClick()
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.toggle(apiOption.id))
        }

    // tests.md: add-labels-ui C54
    @Test
    fun tapOnTheLeftEdgeTogglesTheRow() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption))
            showPicker(host)
            onNodeWithTag(LabelPickerTestTags.row(apiOption.id)).performTouchInput {
                click(Offset(left + 4f, centerY))
            }
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.toggle(apiOption.id))
        }

    // tests.md: add-labels-ui C54
    @Test
    fun tapOnTheRightEdgeTogglesTheRow() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption))
            showPicker(host)
            onNodeWithTag(LabelPickerTestTags.row(apiOption.id)).performTouchInput {
                click(Offset(right - 4f, centerY))
            }
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.toggle(apiOption.id))
        }

    // tests.md: add-labels-ui C55
    @Test
    fun goToLabelsIsReported() =
        runComposeUiTest {
            val host = PickerHost(options = emptyList())
            showPicker(host, WindowClass.Phone)
            clickable("Go to Labels").performClick()
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.GO_TO_LABELS)
        }

    // tests.md: add-labels-ui C55
    @Test
    fun footerManageLabelsIsReported() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption))
            showPicker(host, WindowClass.Tablet)
            clickable("Manage labels").performClick()
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.MANAGE_LABELS)
        }

    // tests.md: add-labels-ui C56
    @Test
    fun doneOnlyReportsAClose() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption), selectedIds = setOf(apiOption.id))
            showPicker(host, WindowClass.Phone)
            clickable("Done").performClick()
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.DISMISS)
            onNodeWithTag(LabelPickerTestTags.row(apiOption.id)).assertIsOn()
        }

    // tests.md: add-labels-ui C57
    @Test
    fun typingReportsTheQueryWithoutFilteringByIt() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption, bugOption), query = "")
            showPicker(host)
            searchField().performTextInput("b")
            waitForIdle()
            // Android's text field reports the old text again when the new one isn't kept.
            assertThat(host.log - PickerHost.query("")).containsExactly(PickerHost.query("b"))
            assertTag(LabelPickerTestTags.row(apiOption.id), exists = true)
            assertTag(LabelPickerTestTags.row(bugOption.id), exists = true)
            searchField().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        }

    // tests.md: add-labels-ui C58
    @Test
    fun emptySearchFieldHasItsNameAndPlaceholder() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption)))
            searchField().assert(hasContentDescription("Find a label"))
            val placeholders =
                onAllNodes(hasText("Find a label") and inTag(LabelPickerTestTags.SEARCH), useUnmergedTree = true)
                    .fetchSemanticsNodes()
            assertThat(placeholders.isNotEmpty(), "placeholder shows").isTrue()
        }

    // tests.md: add-labels-ui C58
    @Test
    fun phoneControlsHave48DpTargets() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption)), WindowClass.Phone)
            assertTouchTarget(searchField())
            assertTouchTarget(onNodeWithTag(LabelPickerTestTags.row(apiOption.id)))
            assertTouchTarget(clickable("Done"))
            assertTouchTarget(clickable("Manage labels"))
        }

    // tests.md: add-labels-ui C58
    @Test
    fun emptyStateLinkHas48DpTarget() =
        runComposeUiTest {
            showPicker(PickerHost(options = emptyList()), WindowClass.Phone)
            assertTouchTarget(clickable("Go to Labels"))
        }

    // tests.md: add-labels-ui C58
    @Test
    fun wideControlsHave48DpTargets() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption)), WindowClass.Tablet)
            assertTouchTarget(searchField())
            assertTouchTarget(onNodeWithTag(LabelPickerTestTags.row(apiOption.id)))
            assertTouchTarget(clickable("Manage labels"))
        }

    // tests.md: add-labels-ui C58
    @Test
    fun tryAgainHas48DpTarget() =
        runComposeUiTest {
            showPicker(PickerHost(options = null, loadState = LabelPickerLoadState.Failed))
            assertTouchTarget(clickable("Try again"))
        }
}
