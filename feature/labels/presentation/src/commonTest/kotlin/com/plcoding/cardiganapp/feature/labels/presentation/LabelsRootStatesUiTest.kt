package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.api
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.label
import kotlin.test.Test

/*
 * Break vectors: Root + the real ViewModel, for the states the spec scenarios don't pin down.
 * A count while loading, in the error state or on Desktop falling back to the phone
 * layout; New label hidden or blocked while loading; an empty-state button without a handler; a reduced
 * phone Edit dialog; fields or Cancel enabled while a write runs; controls without accessibility labels
 * or under 48 dp; isRefreshing not passed to the refresh box; a visible refresh button.
 */
@OptIn(ExperimentalTestApi::class)
class LabelsRootStatesUiTest {
    private val repository = FakeLabelRepository()
    private val toasts = FakeToastController()

    // tests.md: add-labels-ui C42
    @Test
    fun noCountWhileTheFirstLoadRuns() =
        runComposeUiTest {
            repository.gateLabels(api, bug)
            showLabels(repository, toasts, WindowClass.Tablet)
            awaitTag(LabelsTestTags.SKELETON)
            onAllNodes(labelCount, useUnmergedTree = true).assertCountEquals(0)
        }

    // tests.md: add-labels-ui C42
    @Test
    fun noCountInTheLoadErrorState() =
        runComposeUiTest {
            repository.failLabels()
            showLabels(repository, toasts, WindowClass.Tablet)
            awaitText("Couldn’t load your labels")
            onAllNodes(labelCount, useUnmergedTree = true).assertCountEquals(0)
        }

    // tests.md: add-labels-ui C42
    @Test
    fun desktopShowsTheCount() =
        runComposeUiTest {
            repository.returnLabels(api, bug)
            showLabels(repository, toasts, WindowClass.Desktop)
            awaitText("2 labels")
        }

    private fun ComposeUiTest.assertNewLabelWhileLoading(windowClass: WindowClass) {
        repository.gateLabels(api)
        showLabels(repository, toasts, windowClass)
        awaitTag(LabelsTestTags.SKELETON)

        tapNewLabel(windowClass)
        button("Create label").assertExists()
        typeName("bug")
        button("Create label").performClick()

        awaitUntil { repository.createCalls.isNotEmpty() }
        assertThat(repository.createCalls).containsExactly(FakeLabelRepository.Write(null, "bug", LabelColor.Red))
    }

    // tests.md: add-labels-ui C43
    @Test
    fun phonePlusWorksDuringTheFirstLoad() = runComposeUiTest { assertNewLabelWhileLoading(WindowClass.Phone) }

    // tests.md: add-labels-ui C43
    @Test
    fun tabletButtonWorksDuringTheFirstLoad() = runComposeUiTest { assertNewLabelWhileLoading(WindowClass.Tablet) }

    // tests.md: add-labels-ui C44
    @Test
    fun emptyStateButtonOpensTheDialog() =
        runComposeUiTest {
            repository.returnLabels()
            showLabels(repository, toasts, WindowClass.Phone)
            awaitText("No labels yet")

            button("New label").performClick()

            awaitTag(LabelsTestTags.EDITOR_DIALOG)
        }

    // tests.md: add-labels-ui C45
    @Test
    fun phoneEditUsesTheFullDialog() =
        runComposeUiTest {
            repository.returnLabels(bug)
            showLabels(repository, toasts, WindowClass.Phone)
            awaitRow(bug)

            onNodeWithContentDescription("Edit “bug”").performClick()
            awaitTag(LabelsTestTags.EDITOR_DIALOG)

            nameField().assert(hasText("bug"))
            onAllNodes(anySwatch).assertCountEquals(20)
            swatch("Red").assertIsSelected()
            val inDialog = hasAnyAncestor(hasTestTag(LabelsTestTags.EDITOR_DIALOG))
            val colorNames = onAllNodes(hasText("Red") and inDialog, useUnmergedTree = true).fetchSemanticsNodes()
            assertThat(colorNames.isNotEmpty(), "color name shows").isTrue()
            onAllNodes(hasText("bug") and inDialog, useUnmergedTree = true).assertCountEquals(3)
        }

    // tests.md: add-labels-ui C46
    @Test
    fun runningCreateDisablesTheDialog() =
        runComposeUiTest {
            repository.returnLabels(bug)
            repository.gateCreate(Result.Success(label("deploy")))
            showLabels(repository, toasts, WindowClass.Phone)
            awaitRow(bug)
            tapNewLabel(WindowClass.Phone)
            typeName("deploy")

            button("Create label").performClick()
            awaitNode(hasText("Create label") and hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))

            nameField().assertIsNotEnabled()
            onAllNodes(anySwatch).assertCountEquals(20)
            onAllNodes(anySwatch).assertAll(!isEnabled())
            button("Cancel").assertIsNotEnabled()
            button("Create label").assertIsNotEnabled()
        }

    // tests.md: add-labels-ui C46
    @Test
    fun runningDeleteDisablesTheDialog() =
        runComposeUiTest {
            repository.returnLabels(bug)
            repository.gateDelete()
            showLabels(repository, toasts, WindowClass.Phone)
            awaitRow(bug)
            onNodeWithContentDescription("Delete “bug”").performClick()
            awaitTag(LabelsTestTags.DELETE_DIALOG)

            button("Delete label").performClick()
            awaitUntil { repository.deleteCalls.isNotEmpty() }
            waitForIdle()

            button("Cancel").assertIsNotEnabled()
            button("Delete label").assertIsNotEnabled()
        }

    // tests.md: add-labels-ui C47
    @Test
    fun pageControlsHaveLabelsAnd48DpTargets() =
        runComposeUiTest {
            repository.returnLabels(bug)
            showLabels(repository, toasts, WindowClass.Phone)
            awaitRow(bug)

            listOf("Back", "New label", "Edit “bug”", "Delete “bug”").forEach { description ->
                onAllNodes(hasContentDescription(description)).assertCountEquals(1)
                assertTouchTarget(onNodeWithContentDescription(description))
            }
        }

    // tests.md: add-labels-ui C47
    @Test
    fun swatchesHave48DpTargets() =
        runComposeUiTest {
            repository.returnLabels(bug)
            showLabels(repository, toasts, WindowClass.Phone)
            awaitRow(bug)
            tapNewLabel(WindowClass.Phone)

            LabelColor.entries.forEach { color ->
                onAllNodes(hasTestTag("labels_swatch_${color.name}")).assertCountEquals(1)
                assertTouchTarget(swatch(color.name))
            }
        }

    // tests.md: add-labels-ui C48
    @Test
    fun refreshIndicatorShowsWhileRefreshingAndThereIsNoRefreshButton() =
        runComposeUiTest {
            val refreshButton = hasText("Refresh") or hasContentDescription("Refresh")
            repository.returnLabels(bug)
            val gate = repository.gateLabels(bug)
            showLabels(repository, toasts, WindowClass.Phone)
            awaitRow(bug)
            onAllNodes(refreshButton, useUnmergedTree = true).assertCountEquals(0)

            pullListToRefresh()
            awaitNode(refreshingIndicator, useUnmergedTree = true)
            onAllNodes(refreshButton, useUnmergedTree = true).assertCountEquals(0)

            gate.complete(Unit)
            awaitNoNode(refreshingIndicator, useUnmergedTree = true)
            onAllNodes(refreshButton, useUnmergedTree = true).assertCountEquals(0)
            onNodeWithTag(LabelsTestTags.LIST).assertExists()
        }
}
