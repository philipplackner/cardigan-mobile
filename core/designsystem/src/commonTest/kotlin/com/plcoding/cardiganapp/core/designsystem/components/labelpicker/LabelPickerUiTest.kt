package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import kotlin.test.Test

/** Acceptance tests of the label picker through a host that holds its state, as card detail will. */
@OptIn(ExperimentalTestApi::class)
class LabelPickerUiTest {
    private val rowTagPrefix = "label_picker_row_"
    private val anyRow =
        SemanticsMatcher("is a picker row") { node ->
            node.config
                .getOrNull(SemanticsProperties.TestTag)
                ?.startsWith(rowTagPrefix) == true
        }

    private fun ComposeUiTest.row(option: LabelPickerOption) = onNodeWithTag(LabelPickerTestTags.row(option.id))

    private fun ComposeUiTest.assertRows(vararg options: LabelPickerOption) {
        onAllNodes(anyRow).assertCountEquals(options.size)
        options.forEach { onAllNodes(hasTestTag(LabelPickerTestTags.row(it.id))).assertCountEquals(1) }
    }

    private fun ComposeUiTest.assertTag(
        tag: String,
        exists: Boolean,
    ) {
        onAllNodes(hasTestTag(tag), useUnmergedTree = true).assertCountEquals(if (exists) 1 else 0)
    }

    private fun ComposeUiTest.assertText(
        text: String,
        exists: Boolean = true,
    ) {
        val count = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size
        if (exists) {
            assertThat(count, "nodes with \"$text\"").isGreaterThan(0)
        } else {
            assertThat(count, "nodes with \"$text\"").isEqualTo(0)
        }
    }

    private fun ComposeUiTest.rowText(
        option: LabelPickerOption,
        text: String = option.name,
    ) = onNode(hasText(text) and inTag(LabelPickerTestTags.row(option.id)), useUnmergedTree = true)

    private fun ComposeUiTest.searchField() =
        onNode(hasSetTextAction() and inTag(LabelPickerTestTags.SEARCH), useUnmergedTree = true)

    // tests.md: add-labels-ui A44
    @Test
    fun hostChangesTheSelection() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption, bugOption, webOption))
            showPicker(host, WindowClass.Phone)

            host.selectedIds = setOf(apiOption.id)
            waitForIdle()

            row(apiOption).assertIsOn()
            row(bugOption).assertIsOff()
            row(webOption).assertIsOff()
        }

    // tests.md: add-labels-ui A45
    @Test
    fun toggleIsReportedAndCheckedOnlyByTheHost() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption, bugOption, webOption))
            showPicker(host, WindowClass.Phone)

            row(webOption).performClick()
            waitForIdle()
            assertThat(host.log).containsExactly(PickerHost.toggle(webOption.id))
            row(webOption).assertIsOff()

            host.selectedIds = setOf(webOption.id)
            waitForIdle()
            row(webOption).assertIsOn()
        }

    // tests.md: add-labels-ui A46
    @Test
    fun phoneLayout() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption)), WindowClass.Phone)

            assertText("Labels")
            onNode(hasText("Manage labels") and hasClickAction()).assertExists()
            searchField().assert(hasContentDescription("Find a label"))
            assertRows(apiOption, bugOption)
            onNode(hasText("Done") and hasClickAction()).assertExists()
            assertText("Labels are shared across boards", exists = false)
        }

    // tests.md: add-labels-ui A47
    @Test
    fun tabletLayout() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption)), WindowClass.Tablet)

            searchField().assertExists()
            assertRows(apiOption, bugOption)
            assertText("Labels are shared across boards")
            onNode(hasText("Manage labels") and hasClickAction()).assertExists()
            assertText("Done", exists = false)
            assertText("Labels", exists = false)
        }

    // tests.md: add-labels-ui A48
    @Test
    fun rowsShowNameAndCheckedState() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption), selectedIds = setOf(apiOption.id)))

            rowText(apiOption).assertExists()
            row(apiOption).assertIsOn()
            rowText(bugOption).assertExists()
            row(bugOption).assertIsOff()
            val apiTop =
                row(apiOption)
                    .fetchSemanticsNode()
                    .boundsInRoot.top
            val bugTop =
                row(bugOption)
                    .fetchSemanticsNode()
                    .boundsInRoot.top
            assertThat(apiTop).isLessThan(bugTop)
        }

    // tests.md: add-labels-ui A49
    @Test
    fun closingAfterAToggleOnlyReportsTheClose() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption, webOption))
            showPicker(host, WindowClass.Phone)

            row(webOption).performClick()
            onNode(hasText("Done") and hasClickAction()).performClick()
            waitForIdle()

            assertThat(host.log).containsExactly(PickerHost.toggle(webOption.id), PickerHost.DISMISS)
        }

    // tests.md: add-labels-ui A50
    @Test
    fun searchMatchesContainsIgnoringCase() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, backendOption, bugOption), query = "END"))
            assertRows(backendOption)
        }

    // tests.md: add-labels-ui A51
    @Test
    fun surroundingSpacesAreTrimmed() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, backendOption, bugOption), query = "  bug "))
            assertRows(bugOption)
        }

    // tests.md: add-labels-ui A52
    @Test
    fun spacesOnlyShowAllLabels() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, backendOption, bugOption), query = "   "))
            assertRows(apiOption, backendOption, bugOption)
            assertTag(LabelPickerTestTags.NO_MATCH, exists = false)
        }

    // tests.md: add-labels-ui A53
    @Test
    fun filteringKeepsTheSelection() =
        runComposeUiTest {
            val host =
                PickerHost(options = listOf(apiOption, bugOption), selectedIds = setOf(apiOption.id), query = "bug")
            showPicker(host)

            host.query = ""
            waitForIdle()

            assertThat(host.log).isEmpty()
            row(apiOption).assertIsOn()
        }

    // tests.md: add-labels-ui A54
    @Test
    fun noMatchShowsTheTrimmedQuery() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption), query = " zzz "))

            onNode(hasText("No labels match “zzz”.") and inTag(LabelPickerTestTags.NO_MATCH), useUnmergedTree = true)
                .assertExists()
            onAllNodes(anyRow).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A55
    @Test
    fun firstOpenShowsTheSkeleton() =
        runComposeUiTest {
            showPicker(PickerHost(options = null, loadState = LabelPickerLoadState.Loading))

            assertTag(LabelPickerTestTags.SKELETON, exists = true)
            assertTag(LabelPickerTestTags.ERROR, exists = false)
            assertTag(LabelPickerTestTags.EMPTY, exists = false)
            onAllNodes(anyRow, useUnmergedTree = true).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A56
    @Test
    fun reopenWithACachedListShowsTheRows() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption), loadState = LabelPickerLoadState.Loading))

            assertRows(apiOption, bugOption)
            assertTag(LabelPickerTestTags.SKELETON, exists = false)
        }

    // tests.md: add-labels-ui A57
    @Test
    fun failedLoadWithoutACacheShowsTheError() =
        runComposeUiTest {
            showPicker(PickerHost(options = null, loadState = LabelPickerLoadState.Failed))

            onNode(hasText("Couldn't load your labels") and inTag(LabelPickerTestTags.ERROR), useUnmergedTree = true)
                .assertExists()
            onNode(hasText("Try again") and inTag(LabelPickerTestTags.ERROR), useUnmergedTree = true).assertExists()
            assertText("Couldn’t load your labels", exists = false)
        }

    // tests.md: add-labels-ui A58
    @Test
    fun failedReloadWithACacheShowsTheRows() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption), loadState = LabelPickerLoadState.Failed))

            assertRows(apiOption, bugOption)
            assertTag(LabelPickerTestTags.ERROR, exists = false)
            assertText("Couldn't load your labels", exists = false)
        }

    // tests.md: add-labels-ui A59
    @Test
    fun emptyListShowsTheEmptyStateOnAPhone() =
        runComposeUiTest {
            showPicker(PickerHost(options = emptyList(), loadState = LabelPickerLoadState.Idle), WindowClass.Phone)

            assertText("Labels")
            assertText("You don’t have any labels yet")
            assertText("Create labels on the Labels page, then come back to add them to this card.")
            onNode(hasText("Go to Labels") and hasClickAction()).assertExists()
            assertTag(LabelPickerTestTags.SEARCH, exists = false)
        }

    // tests.md: add-labels-ui A60
    @Test
    fun manageLabelsIsReported() =
        runComposeUiTest {
            val host = PickerHost(options = listOf(apiOption))
            showPicker(host, WindowClass.Phone)

            onNode(hasText("Manage labels") and hasClickAction()).performClick()
            waitForIdle()

            assertThat(host.log).containsExactly(PickerHost.MANAGE_LABELS)
        }

    // tests.md: add-labels-ui A61
    @Test
    fun checkedRowReadsItsNameAndState() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption), selectedIds = setOf(apiOption.id)))

            row(apiOption).assert(hasText("api")).assertIsOn()
        }

    // tests.md: add-labels-ui A68
    @Test
    fun decomposedQueryFindsTheComposedName() =
        runComposeUiTest {
            val cafe = LabelPickerOption("cafe-id", "Café", LabelColor.Amber)
            showPicker(PickerHost(options = listOf(cafe, apiOption), query = "café"))

            assertRows(cafe)
            assertTag(LabelPickerTestTags.NO_MATCH, exists = false)
        }

    // tests.md: add-labels-ui A69
    @Test
    fun searchFieldWithTextStillReadsFindALabel() =
        runComposeUiTest {
            showPicker(PickerHost(options = listOf(apiOption, bugOption), query = "bu"))

            searchField()
                .assert(hasContentDescription("Find a label"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("bu")))
        }
}
