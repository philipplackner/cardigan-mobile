package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeCardRepository
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeClock
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeLabelSource
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.plusTwo
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId
import kotlin.test.Test

/*
 * Root + the real view model, for the parts the acceptance tests leave open.
 * Break vectors:
 * - saving: only the Save button disabled, the spinner missing, a window class left out
 * - leave handle: a continuation kept after "Keep editing", not replaced by a second request,
 *   run only once, or run after a save that ignored the request
 * - picker container: Tablet mapped to the phone bottom sheet
 * - accessibility: a generic "Close", chips announced only by name
 */
@OptIn(ExperimentalTestApi::class)
class CardDetailRootComponentUiTest {
    private val repository = FakeCardRepository()
    private val labelSource = FakeLabelSource(listOf(api, bug))
    private var closed = 0
    private val leaveHandle = CardDetailLeaveHandle()

    private val textField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)

    private fun ComposeUiTest.show(windowClass: WindowClass = WindowClass.Desktop) {
        val (width, height) =
            when (windowClass) {
                WindowClass.Phone -> 390.dp to 844.dp
                WindowClass.Tablet -> 834.dp to 1194.dp
                WindowClass.Desktop -> 1440.dp to 900.dp
            }
        setContent {
            AppTheme(darkTheme = false, windowClass = windowClass) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width, height)) {
                    val viewModel =
                        remember {
                            CardDetailViewModel(
                                repository,
                                labelSource,
                                FakeToastController(),
                                FakeClock(),
                                plusTwo,
                                SavedStateHandle(mapOf("cardId" to sampleCardId.toString())),
                            )
                        }
                    CardDetailRoot(
                        viewModel = viewModel,
                        onClose = { closed++ },
                        onCardDeleted = {},
                        onCardMissing = {},
                        onOpenLabels = {},
                        leaveHandle = leaveHandle,
                    )
                }
            }
        }
        awaitText("CRD-109")
    }

    private fun ComposeUiTest.awaitText(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.awaitGone(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    private fun ComposeUiTest.changeTitle(value: String = "New title") {
        onAllNodes(hasSetTextAction())[0].performTextReplacement(value)
        awaitText("Save changes")
    }

    private fun ComposeUiTest.startGatedSave() {
        repository.gateUpdate()
        changeTitle()
        onNodeWithText("Save changes").performClick()
        awaitText("Saving…")
    }

    private fun ComposeUiTest.assertSavingState(windowClass: WindowClass) {
        onNode(hasText("Saving…") and hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertExists()
        onNodeWithText("Saving…").assertIsNotEnabled()
        val fields = onAllNodes(textField)
        val count = fields.fetchSemanticsNodes().size
        assertThat(count, "title and description fields").isEqualTo(2)
        repeat(count) { fields[it].assertIsNotEnabled() }
        onNodeWithText("Delete").assertIsNotEnabled()
        if (windowClass != WindowClass.Phone) onNodeWithText("Cancel").assertIsNotEnabled()
        onNodeWithContentDescription("Close card").assertIsNotEnabled()
        onNodeWithText("Edit labels").assertIsNotEnabled()
    }

    // tests.md: mob-card-detail-ui C46
    @Test
    fun savingDisablesEveryControlOnPhone() =
        runComposeUiTest {
            show(WindowClass.Phone)
            startGatedSave()
            assertSavingState(WindowClass.Phone)
        }

    // tests.md: mob-card-detail-ui C46
    @Test
    fun savingDisablesEveryControlOnDesktop() =
        runComposeUiTest {
            show(WindowClass.Desktop)
            startGatedSave()
            assertSavingState(WindowClass.Desktop)
        }

    // tests.md: mob-card-detail-ui C47
    @Test
    fun keepEditingDropsTheContinuation() =
        runComposeUiTest {
            var a = 0
            show()
            changeTitle()

            runOnIdle { leaveHandle.requestLeave { a++ } }
            awaitText("Discard changes?")
            onNodeWithText("Keep editing").performClick()
            awaitGone("Discard changes?")

            onNodeWithContentDescription("Close card").performClick()
            awaitText("Discard changes?")
            onNodeWithText("Discard").performClick()
            waitUntil(timeoutMillis = 5_000) { closed > 0 }

            waitForIdle()
            assertThat(a).isEqualTo(0)
            assertThat(closed).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui C47
    @Test
    fun aSecondRequestReplacesTheFirst() =
        runComposeUiTest {
            var a = 0
            var b = 0
            show()
            changeTitle()

            runOnIdle {
                leaveHandle.requestLeave { a++ }
                leaveHandle.requestLeave { b++ }
            }
            awaitText("Discard changes?")
            onNodeWithText("Discard").performClick()
            waitUntil(timeoutMillis = 5_000) { b > 0 }

            waitForIdle()
            assertThat(a).isEqualTo(0)
            assertThat(b).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui C47
    @Test
    fun everyRequestOnAnUnchangedFormContinues() =
        runComposeUiTest {
            var a = 0
            show()

            runOnIdle { leaveHandle.requestLeave { a++ } }
            waitUntil(timeoutMillis = 5_000) { a == 1 }
            runOnIdle { leaveHandle.requestLeave { a++ } }
            waitUntil(timeoutMillis = 5_000) { a == 2 }

            waitForIdle()
            assertThat(a).isEqualTo(2)
        }

    // tests.md: mob-card-detail-ui C47
    @Test
    fun aRequestDuringASaveIsDropped() =
        runComposeUiTest {
            var a = 0
            show()
            val gate = repository.gateUpdate()
            changeTitle()
            onNodeWithText("Save changes").performClick()
            awaitText("Saving…")

            runOnIdle { leaveHandle.requestLeave { a++ } }
            waitForIdle()
            gate.complete(Unit)
            waitUntil(timeoutMillis = 5_000) { closed > 0 }

            waitForIdle()
            assertThat(a).isEqualTo(0)
            assertThat(closed).isEqualTo(1)
        }

    private fun ComposeUiTest.assertPopover() {
        onNodeWithText("Edit labels").performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasTestTag(CardDetailTestTags.PICKER_POPOVER), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertThat(
            onAllNodes(hasTestTag(CardDetailTestTags.PICKER_SHEET), useUnmergedTree = true).fetchSemanticsNodes(),
        ).isEmpty()
    }

    // tests.md: mob-card-detail-ui C48
    @Test
    fun pickerIsAPopoverOnTablet() =
        runComposeUiTest {
            show(WindowClass.Tablet)
            assertPopover()
        }

    // tests.md: mob-card-detail-ui C48
    @Test
    fun pickerIsAPopoverOnDesktop() =
        runComposeUiTest {
            show(WindowClass.Desktop)
            assertPopover()
        }

    private fun ComposeUiTest.assertAccessibilityLabels() {
        onNode(hasContentDescription("Close card") and hasClickAction()).assertExists()
        onNode(hasContentDescription("Edit labels") and hasClickAction()).assertExists()
        onNodeWithContentDescription("Label api").assertExists()
        onNodeWithContentDescription("Label Bug").assertExists()
        onNodeWithContentDescription("Label frontend").assertExists()
    }

    // tests.md: mob-card-detail-ui C49
    @Test
    fun accessibilityLabelsOnPhone() =
        runComposeUiTest {
            show(WindowClass.Phone)
            assertAccessibilityLabels()
        }

    // tests.md: mob-card-detail-ui C49
    @Test
    fun accessibilityLabelsOnDesktop() =
        runComposeUiTest {
            show(WindowClass.Desktop)
            assertAccessibilityLabels()
        }
}
