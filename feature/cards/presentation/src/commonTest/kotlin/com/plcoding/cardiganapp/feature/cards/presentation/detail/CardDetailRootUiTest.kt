package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasPerformImeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerTestTags
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.domain.CardDeleteError
import com.plcoding.cardiganapp.feature.cards.domain.CardLoadError
import com.plcoding.cardiganapp.feature.cards.domain.CardSaveError
import com.plcoding.cardiganapp.feature.cards.domain.CardUpdate
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailRobot.Companion.PICKER_POPOVER
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailRobot.Companion.PICKER_SHEET
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailRobot.Companion.ROOT_TAG
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.SAMPLE_TITLE
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bugUpper
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.docs
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.frontend
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCard
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId
import kotlin.test.Test

/** Acceptance tests of the card detail: the Root with the real view model and fakes below it. */
@OptIn(ExperimentalTestApi::class)
class CardDetailRootUiTest {
    private val saveFailed = "Couldn't save CRD-109. Check your connection and try again."
    private val deleteFailed = "Couldn't delete CRD-109. Check your connection and try again."
    private val missingToast = "This card no longer exists."
    private val deleteBody = "“$SAMPLE_TITLE” will be deleted. This can't be undone."
    private val errorCopies =
        listOf(
            "Enter a title.",
            "Use a single line without control characters.",
            "Use at most 200 characters.",
            "Use at most 150 characters.",
            "Use at most 10,000 characters.",
            "Remove control characters.",
        )

    private fun ComposeUiTest.robot(windowClass: WindowClass = WindowClass.Desktop) = CardDetailRobot(this, windowClass)

    private fun CardDetailRobot.assertNoErrorText() {
        errorCopies.forEach { assertThat(textExists(it), it).isFalse() }
    }

    private fun CardDetailRobot.assertButtonReads(text: String) {
        val other = if (text == "Save") "Save changes" else "Save"
        await { textExists(text) }
        assertThat(textExists(other), other).isFalse()
    }

    private fun ComposeUiTest.loaded(windowClass: WindowClass): CardDetailRobot {
        val robot = robot(windowClass)
        robot.show()
        return robot
    }

    private fun ComposeUiTest.loadedCardShowsEverything(windowClass: WindowClass) {
        val robot = loaded(windowClass)

        assertThat(robot.textExists("CRD-109")).isTrue()
        if (windowClass == WindowClass.Phone) {
            assertThat(robot.textExists("In progress · Cardigan v1")).isTrue()
        } else {
            assertThat(robot.textExists("in In progress")).isTrue()
        }
        assertThat(robot.titleText()).isEqualTo(SAMPLE_TITLE)
        assertThat(robot.descriptionText()).isEqualTo("Rotate once.")
        onNodeWithContentDescription("Label api").assertExists()
        onNodeWithContentDescription("Label Bug").assertExists()
        onNodeWithContentDescription("Label frontend").assertExists()
        assertThat(robot.textExists("Created Oct 12, 2026, 14:03")).isTrue()
        assertThat(robot.textExists("Updated today, 11:20")).isTrue()
        assertThat(robot.repository.loadCalls).containsExactly(sampleCardId)
    }

    // tests.md: mob-card-detail-ui A01
    @Test
    fun loadedCardOnPhone() = runComposeUiTest { loadedCardShowsEverything(WindowClass.Phone) }

    // tests.md: mob-card-detail-ui A01
    @Test
    fun loadedCardOnDesktop() = runComposeUiTest { loadedCardShowsEverything(WindowClass.Desktop) }

    // tests.md: mob-card-detail-ui A02
    @Test
    fun emptyDescriptionIsAnEditableField() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.card = sampleCard(description = "")
            robot.show()
            assertThat(robot.descriptionText()).isEqualTo("")

            robot.descriptionField().performTextInput("Notes")
            waitForIdle()

            assertThat(robot.descriptionText()).isEqualTo("Notes")
            robot.assertButtonReads("Save changes")
        }

    private fun ComposeUiTest.layout(
        windowClass: WindowClass,
        width: Int,
        cancel: Boolean,
    ) {
        val robot = loaded(windowClass)

        onNodeWithTag(ROOT_TAG).assertWidthIsEqualTo(width.dp)
        assertThat(robot.textExists("Delete")).isTrue()
        assertThat(robot.textExists("Save")).isTrue()
        assertThat(robot.textExists("Cancel")).isEqualTo(cancel)
        onNodeWithContentDescription("Close card").assertExists()
    }

    // tests.md: mob-card-detail-ui A03
    @Test
    fun phoneFillsTheWindowWithoutCancel() = runComposeUiTest { layout(WindowClass.Phone, width = 390, cancel = false) }

    // tests.md: mob-card-detail-ui A04
    @Test
    fun desktopIsA452Panel() = runComposeUiTest { layout(WindowClass.Desktop, width = 452, cancel = true) }

    // tests.md: mob-card-detail-ui A05
    @Test
    fun tabletIsA420Panel() = runComposeUiTest { layout(WindowClass.Tablet, width = 420, cancel = true) }

    // tests.md: mob-card-detail-ui A06
    @Test
    fun networkFailureOnLoadShowsTheLoadError() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.loadResults += Result.Error(CardLoadError.Failed(DataError.Network.NO_INTERNET))
            robot.show(awaitCard = false)
            robot.awaitText("Couldn't load this card")

            assertThat(robot.textExists("Check your connection and try again.")).isTrue()
            assertThat(robot.textExists("Try again")).isTrue()
            assertThat(robot.toasts.messages).isEmpty()
            assertThat(robot.missing).isEmpty()
        }

    // tests.md: mob-card-detail-ui A07
    @Test
    fun tryAgainLoadsTheCard() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.loadResults += Result.Error(CardLoadError.Failed(DataError.Network.NO_INTERNET))
            robot.show(awaitCard = false)
            robot.awaitText("Couldn't load this card")

            robot.tap("Try again")
            robot.awaitText("CRD-109")

            assertThat(robot.titleText()).isEqualTo(SAMPLE_TITLE)
            assertThat(robot.textExists("Couldn't load this card")).isFalse()
            assertThat(robot.repository.loadCalls.size).isEqualTo(2)
        }

    // tests.md: mob-card-detail-ui A08
    @Test
    fun missingCardOnOpenTellsTheHost() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.loadResults += Result.Error(CardLoadError.NotFound)
            robot.show(awaitCard = false)
            robot.await { robot.missing.isNotEmpty() }
            waitForIdle()

            assertThat(robot.missing).containsExactly(sampleCardId.toString())
            assertThat(robot.closed).isEqualTo(0)
            assertThat(robot.toastTexts()).containsExactly(missingToast)
            assertThat(robot.textExists("Couldn't load this card")).isFalse()
        }

    // tests.md: mob-card-detail-ui A09
    @Test
    fun missingCardOnSaveTellsTheHost() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.repository.updateResults += Result.Error(CardSaveError.NotFound)

            robot.setTitle("New title")
            robot.saveChanges()
            robot.await { robot.missing.isNotEmpty() }
            waitForIdle()

            assertThat(robot.missing).containsExactly(sampleCardId.toString())
            assertThat(robot.toastTexts()).containsExactly(missingToast)
            assertThat(robot.closed).isEqualTo(0)
        }

    // tests.md: mob-card-detail-ui A10
    @Test
    fun editThenRevertReadsSave() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.setTitle(SAMPLE_TITLE + "x")
            robot.assertButtonReads("Save changes")

            robot.setTitle(SAMPLE_TITLE)
            robot.assertButtonReads("Save")
        }

    // tests.md: mob-card-detail-ui A11
    @Test
    fun trailingSpacesCountAsUnchanged() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.setTitle("$SAMPLE_TITLE   ")
            robot.assertButtonReads("Save")

            robot.tapClose()
            robot.await { robot.closed > 0 }
            waitForIdle()
            assertThat(robot.closed).isEqualTo(1)
            assertThat(robot.textExists("Discard changes?")).isFalse()
        }

    // tests.md: mob-card-detail-ui A12
    @Test
    fun addingALabelMakesTheFormChanged() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.card = sampleCard(labels = emptyList())
            robot.labelSource.labels = listOf(bug)
            robot.show()

            robot.openPicker()
            robot.awaitRow(bug)
            robot.tapRow(bug)

            robot.assertButtonReads("Save changes")
        }

    // tests.md: mob-card-detail-ui A13
    @Test
    fun saveOnAnUnchangedFormClosesWithoutARequest() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.tap("Save")
            robot.await { robot.closed > 0 }
            waitForIdle()

            assertThat(robot.closed).isEqualTo(1)
            assertThat(robot.repository.updateCalls).isEmpty()
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui A14
    @Test
    fun changedDescriptionIsSavedAndTheDetailCloses() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.setDescription("Rotate once, then retry.")
            robot.saveChanges()
            robot.await { robot.closed > 0 }
            waitForIdle()

            assertThat(robot.repository.updateCalls).containsExactly(
                sampleCardId to
                    CardUpdate(
                        title = SAMPLE_TITLE,
                        description = "Rotate once, then retry.",
                        labelIds = setOf(api.id, bugUpper.id, frontend.id),
                    ),
            )
            assertThat(robot.closed).isEqualTo(1)
            assertThat(robot.toasts.messages).isEmpty()
        }

    private fun ComposeUiTest.closeDoesNothingWhileSaving(
        windowClass: WindowClass,
        close: CardDetailRobot.() -> Unit,
    ) {
        val robot = loaded(windowClass)
        val gate = robot.repository.gateUpdate()
        robot.setTitle("New title")
        robot.saveChanges()
        robot.awaitText("Saving…")

        robot.close()
        waitForIdle()

        assertThat(robot.textExists("Saving…")).isTrue()
        assertThat(robot.closed).isEqualTo(0)
        assertThat(robot.textExists("Discard changes?")).isFalse()

        gate.complete(Unit)
        robot.await { robot.closed > 0 }
        waitForIdle()
        assertThat(robot.closed).isEqualTo(1)
    }

    // tests.md: mob-card-detail-ui A15
    @Test
    fun closeButtonDoesNothingWhileSavingOnPhone() =
        runComposeUiTest { closeDoesNothingWhileSaving(WindowClass.Phone) { tapClose() } }

    // tests.md: mob-card-detail-ui A15
    @Test
    fun closeButtonDoesNothingWhileSavingOnDesktop() =
        runComposeUiTest { closeDoesNothingWhileSaving(WindowClass.Desktop) { tapClose() } }

    // tests.md: mob-card-detail-ui A15
    @Test
    fun cancelDoesNothingWhileSavingOnDesktop() =
        runComposeUiTest { closeDoesNothingWhileSaving(WindowClass.Desktop) { footerCancel().performClick() } }

    private suspend fun ComposeUiTest.networkFailureOnSave(windowClass: WindowClass) {
        val robot = loaded(windowClass)
        robot.repository.updateResults += Result.Error(CardSaveError.Failed(DataError.Network.NO_INTERNET))

        robot.setTitle("New title")
        robot.saveChanges()
        robot.await {
            robot.toasts.messages
                .isNotEmpty()
        }
        robot.assertButtonReads("Save changes")

        assertThat(robot.titleText()).isEqualTo("New title")
        assertThat(robot.textExists("Saving…")).isFalse()
        assertThat(robot.toastTexts()).containsExactly(saveFailed)
        assertThat(robot.closed).isEqualTo(0)
    }

    // tests.md: mob-card-detail-ui A16
    @Test
    fun networkFailureOnSaveOnPhone() = runComposeUiTest { networkFailureOnSave(WindowClass.Phone) }

    // tests.md: mob-card-detail-ui A16
    @Test
    fun networkFailureOnSaveOnDesktop() = runComposeUiTest { networkFailureOnSave(WindowClass.Desktop) }

    // tests.md: mob-card-detail-ui A17
    @Test
    fun serverTitleErrorShowsUnderTheTitleAndDisablesSave() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.repository.updateResults +=
                Result.Error(CardSaveError.InvalidFields(title = NameError.TooLong(150), description = null))

            robot.setTitle("New title")
            robot.saveChanges()
            robot.awaitText("Use at most 150 characters.")

            onNodeWithText("Save changes").assertIsNotEnabled()
            assertThat(robot.closed).isEqualTo(0)
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui A18
    @Test
    fun emptyTitleShowsTheTitleError() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.setTitle("")
            robot.saveChanges()
            robot.awaitText("Enter a title.")

            assertThat(robot.textExists("Enter a name.")).isFalse()
            assertThat(robot.repository.updateCalls).isEmpty()
            onNodeWithText("Save changes").assertIsNotEnabled()
        }

    // tests.md: mob-card-detail-ui A19
    @Test
    fun titleErrorClearsLive() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.setTitle("")
            robot.saveChanges()
            robot.awaitText("Enter a title.")

            robot.typeInTitle("a")
            robot.awaitGone("Enter a title.")

            onNodeWithText("Save changes").assertIsEnabled()
            assertThat(robot.repository.updateCalls).isEmpty()
        }

    private fun ComposeUiTest.saveShowsError(
        error: String,
        edit: CardDetailRobot.() -> Unit,
    ): CardDetailRobot {
        val robot = loaded(WindowClass.Desktop)
        robot.edit()
        robot.saveChanges()
        robot.awaitText(error)
        assertThat(robot.repository.updateCalls).isEmpty()
        return robot
    }

    // tests.md: mob-card-detail-ui A20
    @Test
    fun titleOfTwoHundredAndOneIsTooLong() =
        runComposeUiTest { saveShowsError("Use at most 200 characters.") { setTitle("a".repeat(201)) } }

    // tests.md: mob-card-detail-ui A21
    @Test
    fun pastedLineBreakInTheTitleStays() =
        runComposeUiTest {
            val robot = saveShowsError("Use a single line without control characters.") { setTitle("Fix\nlogin") }
            assertThat(robot.titleText()).isEqualTo("Fix\nlogin")
        }

    // tests.md: mob-card-detail-ui A22
    @Test
    fun descriptionOfTenThousandAndOneIsTooLong() =
        runComposeUiTest { saveShowsError("Use at most 10,000 characters.") { setDescription("a".repeat(10_001)) } }

    // tests.md: mob-card-detail-ui A23
    @Test
    fun nulInTheDescriptionIsAControlCharacter() =
        runComposeUiTest { saveShowsError("Remove control characters.") { setDescription("a\u0000b") } }

    // tests.md: mob-card-detail-ui A24
    @Test
    fun lineBreaksInTheDescriptionRaiseNoError() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.setDescription("Line 1\nLine 2\r\nLine 3")
            robot.saveChanges()
            robot.await {
                robot.repository.updateCalls
                    .isNotEmpty()
            }
            waitForIdle()

            robot.assertNoErrorText()
            assertThat(
                robot.repository.updateCalls
                    .map { it.second.description },
            ).containsExactly("Line 1\nLine 2\nLine 3")
        }

    // tests.md: mob-card-detail-ui A25
    @Test
    fun noErrorBeforeTheFirstSave() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            robot.setTitle("")

            assertThat(robot.textExists("Enter a title.")).isFalse()
            onNodeWithText("Save changes").assertIsEnabled()
        }

    private fun CardDetailRobot.assertEnterDidNothing() {
        assertThat(titleText()).isEqualTo(SAMPLE_TITLE)
        assertThat(repository.updateCalls).isEmpty()
        assertThat(closed).isEqualTo(0)
        assertNoErrorText()
    }

    // tests.md: mob-card-detail-ui A26
    @Test
    fun hardwareEnterInTheTitleDoesNothing() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.titleField().performClick()

            robot.titleField().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()

            robot.assertEnterDidNothing()
        }

    // tests.md: mob-card-detail-ui A26
    @Test
    fun softwareEnterInTheTitleDoesNothing() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.titleField().performClick()

            val title = robot.titleField()
            val actionable =
                hasPerformImeAction() and !hasImeAction(ImeAction.Default) and !hasImeAction(ImeAction.None)
            if (actionable.matches(title.fetchSemanticsNode())) {
                title.performImeAction()
                waitForIdle()
            } else {
                title.assert(!hasImeAction(ImeAction.Default))
            }

            robot.assertEnterDidNothing()
        }

    private fun ComposeUiTest.closeWithEditsAsks(
        windowClass: WindowClass,
        close: CardDetailRobot.() -> Unit,
    ) {
        val robot = loaded(windowClass)
        robot.setTitle("New title")

        robot.close()
        robot.awaitText("Discard changes?")

        assertThat(robot.textExists("Your changes to CRD-109 haven't been saved.")).isTrue()
        assertThat(robot.textExists("Keep editing")).isTrue()
        assertThat(robot.textExists("Discard")).isTrue()
        assertThat(robot.closed).isEqualTo(0)
    }

    // tests.md: mob-card-detail-ui A27
    @Test
    fun closeButtonWithEditsAsksOnPhone() = runComposeUiTest { closeWithEditsAsks(WindowClass.Phone) { tapClose() } }

    // tests.md: mob-card-detail-ui A27
    @Test
    fun closeButtonWithEditsAsksOnDesktop() =
        runComposeUiTest { closeWithEditsAsks(WindowClass.Desktop) { tapClose() } }

    // tests.md: mob-card-detail-ui A27
    @Test
    fun cancelWithEditsAsksOnDesktop() =
        runComposeUiTest { closeWithEditsAsks(WindowClass.Desktop) { footerCancel().performClick() } }

    // tests.md: mob-card-detail-ui A27
    @Test
    fun tapOutsideWithEditsAsksOnDesktop() =
        runComposeUiTest { closeWithEditsAsks(WindowClass.Desktop) { runOnIdle { leaveHandle.outsideClick() } } }

    private fun ComposeUiTest.discardDialog(): CardDetailRobot {
        val robot = loaded(WindowClass.Desktop)
        robot.setTitle("New title")
        robot.tapClose()
        robot.awaitText("Discard changes?")
        return robot
    }

    // tests.md: mob-card-detail-ui A28
    @Test
    fun discardClosesWithoutSaving() =
        runComposeUiTest {
            val robot = discardDialog()

            robot.dialogButton("Discard").performClick()
            robot.await { robot.closed > 0 }
            waitForIdle()

            assertThat(robot.closed).isEqualTo(1)
            assertThat(robot.repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui A29
    @Test
    fun keepEditingClosesOnlyTheDialog() =
        runComposeUiTest {
            val robot = discardDialog()

            robot.dialogButton("Keep editing").performClick()
            robot.awaitGone("Discard changes?")

            assertThat(robot.titleText()).isEqualTo("New title")
            assertThat(robot.closed).isEqualTo(0)
        }

    // tests.md: mob-card-detail-ui A30
    @Test
    fun tapOutsideWithoutEditsClosesDirectly() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            runOnIdle { robot.leaveHandle.outsideClick() }
            robot.await { robot.closed > 0 }
            waitForIdle()

            assertThat(robot.closed).isEqualTo(1)
            assertThat(robot.textExists("Discard changes?")).isFalse()
        }

    // tests.md: mob-card-detail-ui A31
    @Test
    fun hostLeaveWithEditsWaitsForDiscard() =
        runComposeUiTest {
            var continued = 0
            val robot = loaded(WindowClass.Desktop)
            robot.setTitle("New title")

            runOnIdle { robot.leaveHandle.requestLeave { continued++ } }
            robot.awaitText("Discard changes?")
            assertThat(continued).isEqualTo(0)

            robot.dialogButton("Discard").performClick()
            robot.await { continued > 0 }
            waitForIdle()

            assertThat(continued).isEqualTo(1)
            assertThat(robot.repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui A32
    @Test
    fun hostLeaveWithoutEditsContinuesAtOnce() =
        runComposeUiTest {
            var continued = 0
            val robot = loaded(WindowClass.Desktop)

            runOnIdle { robot.leaveHandle.requestLeave { continued++ } }
            robot.await { continued > 0 }
            waitForIdle()

            assertThat(continued).isEqualTo(1)
            assertThat(robot.textExists("Discard changes?")).isFalse()
        }

    private fun ComposeUiTest.deleteDialog(): CardDetailRobot {
        val robot = loaded(WindowClass.Desktop)
        robot.tap("Delete")
        robot.awaitText("Delete card CRD-109?")
        return robot
    }

    // tests.md: mob-card-detail-ui A33
    @Test
    fun deleteOpensTheConfirmDialog() =
        runComposeUiTest {
            val robot = deleteDialog()

            assertThat(robot.textExists(deleteBody)).isTrue()
            robot.dialogButton("Cancel").assertExists()
            robot.dialogButton("Delete card").assertExists()
            assertThat(robot.repository.deleteCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui A34
    @Test
    fun confirmedDeleteReportsTheCardId() =
        runComposeUiTest {
            val robot = deleteDialog()

            robot.dialogButton("Delete card").performClick()
            robot.await { robot.deleted.isNotEmpty() }
            waitForIdle()

            assertThat(robot.repository.deleteCalls).containsExactly(sampleCardId)
            assertThat(robot.deleted).containsExactly(sampleCardId.toString())
            assertThat(robot.closed).isEqualTo(0)
            assertThat(robot.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui A35
    @Test
    fun deleteOfAMissingCardClosesLikeASuccess() =
        runComposeUiTest {
            val robot = deleteDialog()
            robot.repository.deleteResults += Result.Error(CardDeleteError.NotFound)

            robot.dialogButton("Delete card").performClick()
            robot.await { robot.deleted.isNotEmpty() }
            waitForIdle()

            assertThat(robot.deleted).containsExactly(sampleCardId.toString())
            assertThat(robot.toasts.messages).isEmpty()
            assertThat(robot.missing).isEmpty()
            assertThat(robot.closed).isEqualTo(0)
        }

    // tests.md: mob-card-detail-ui A36
    @Test
    fun dialogCancelDoesNothingWhileDeleting() =
        runComposeUiTest {
            val robot = deleteDialog()
            val gate = robot.repository.gateDelete()

            robot.dialogButton("Delete card").performClick()
            waitForIdle()
            robot.dialogButton("Cancel").performClick()
            waitForIdle()

            assertThat(robot.textExists("Delete card CRD-109?")).isTrue()
            assertThat(robot.deleted).isEmpty()

            gate.complete(Unit)
            robot.await { robot.deleted.isNotEmpty() }
            waitForIdle()
            assertThat(robot.deleted.size).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui A37
    @Test
    fun failedDeleteKeepsTheDialogAndShowsTheToast() =
        runComposeUiTest {
            val robot = deleteDialog()
            robot.repository.deleteResults += Result.Error(CardDeleteError.Failed(DataError.Network.NO_INTERNET))

            robot.dialogButton("Delete card").performClick()
            robot.await {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()

            assertThat(robot.textExists("Delete card CRD-109?")).isTrue()
            robot.dialogButton("Delete card").assertIsEnabled()
            assertThat(robot.toastTexts()).containsExactly(deleteFailed)
            assertThat(robot.deleted).isEmpty()
        }

    // tests.md: mob-card-detail-ui A38
    @Test
    fun chipsAreSortedIgnoringCaseWithoutARemoveControl() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            assertThat(robot.chipDescriptions()).containsExactly("Label api", "Label Bug", "Label frontend")
            listOf("Label api", "Label Bug", "Label frontend").forEach { chip ->
                val inChip = hasContentDescription(chip) or hasAnyAncestor(hasContentDescription(chip))
                assertThat(robot.exists(inChip and hasClickAction(), unmerged = true), chip).isFalse()
            }
        }

    // tests.md: mob-card-detail-ui A39
    @Test
    fun noLabelsShowsNoLabels() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.card = sampleCard(labels = emptyList())
            robot.show()

            assertThat(robot.textExists("No labels")).isTrue()
            assertThat(robot.chipDescriptions()).isEmpty()
        }

    // tests.md: mob-card-detail-ui A40
    @Test
    fun editLabelsOnPhoneOpensABottomSheet() =
        runComposeUiTest {
            val robot = robot(WindowClass.Phone)
            robot.labelSource.labels = listOf(api, bug)
            robot.show()

            robot.openPicker()
            robot.awaitTag(PICKER_SHEET)
            robot.awaitRow(bug)

            assertThat(
                robot.exists(robot.row(bug) and hasAnyAncestor(hasTestTag(PICKER_SHEET)), unmerged = true),
            ).isTrue()
            assertThat(robot.tagExists(PICKER_POPOVER)).isFalse()
        }

    // tests.md: mob-card-detail-ui A41
    @Test
    fun firstOpenShowsSkeletonRows() =
        runComposeUiTest {
            val robot = robot()
            robot.labelSource.labels = listOf(api, bug)
            val gate = robot.labelSource.gate()
            robot.show()

            robot.openPicker()
            robot.awaitTag(LabelPickerTestTags.SKELETON)
            assertThat(robot.anyRowExists()).isFalse()

            gate.complete(Unit)
            robot.awaitRow(api)
            robot.awaitRow(bug)
        }

    private fun CardDetailRobot.openAndClosePicker() {
        openPicker()
        awaitRow(api)
        tap("Done")
        awaitTagGone(PICKER_SHEET)
    }

    // The phone picker has "Done"; the wide one has none, so the reopen tests run on Phone.
    // tests.md: mob-card-detail-ui A42
    @Test
    fun reopenShowsThePreviousListWhileReloading() =
        runComposeUiTest {
            val robot = robot(WindowClass.Phone)
            robot.labelSource.labels = listOf(api, bug)
            robot.labelSource.gate(call = 2)
            robot.show()
            robot.openAndClosePicker()

            robot.openPicker()
            robot.awaitTag(PICKER_SHEET)

            assertThat(robot.rowExists(api)).isTrue()
            assertThat(robot.rowExists(bug)).isTrue()
            assertThat(robot.tagExists(LabelPickerTestTags.SKELETON)).isFalse()
            assertThat(robot.labelSource.calls).isEqualTo(2)
        }

    // tests.md: mob-card-detail-ui A43
    @Test
    fun firstLoadFailureShowsTheErrorAndTryAgainReloads() =
        runComposeUiTest {
            val robot = robot()
            robot.labelSource.labels = listOf(api)
            robot.labelSource.results += Result.Error(DataError.Network.NO_INTERNET)
            robot.show()

            robot.openPicker()
            robot.awaitText("Couldn't load your labels")
            assertThat(robot.textExists("Try again")).isTrue()

            robot.tap("Try again")
            robot.awaitRow(api)
            assertThat(robot.labelSource.calls).isEqualTo(2)
        }

    // tests.md: mob-card-detail-ui A44
    @Test
    fun reloadFailureKeepsTheEarlierList() =
        runComposeUiTest {
            val robot = robot(WindowClass.Phone)
            robot.labelSource.results += Result.Success(listOf(api, bug))
            robot.labelSource.results += Result.Error(DataError.Network.NO_INTERNET)
            robot.show()
            robot.openAndClosePicker()

            robot.openPicker()
            robot.awaitTag(PICKER_SHEET)
            robot.await { robot.labelSource.calls == 2 }
            waitForIdle()

            assertThat(robot.rowExists(api)).isTrue()
            assertThat(robot.rowExists(bug)).isTrue()
            assertThat(robot.textExists("Couldn't load your labels")).isFalse()
        }

    // tests.md: mob-card-detail-ui A45
    @Test
    fun checkingALabelAddsItsChip() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.card = sampleCard(labels = emptyList())
            robot.labelSource.labels = listOf(bug)
            robot.show()

            robot.openPicker()
            robot.awaitRow(bug)
            robot.tapRow(bug)

            onNodeWithContentDescription("Label bug").assertExists()
            robot.assertButtonReads("Save changes")
            assertThat(robot.repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui A47
    @Test
    fun aLabelMissingFromTheLoadedListDropsFromTheForm() =
        runComposeUiTest {
            val robot = robot()
            robot.repository.card = sampleCard(labels = listOf(api, docs))
            robot.labelSource.labels = listOf(api)
            robot.show()
            onNodeWithContentDescription("Label docs").assertExists()

            robot.openPicker()
            robot.awaitRow(api)
            robot.await { !robot.chipDescriptions().contains("Label docs") }

            robot.assertButtonReads("Save changes")
        }

    private fun ComposeUiTest.search(query: String): CardDetailRobot {
        val robot = robot()
        robot.labelSource.labels = listOf(api, bug)
        robot.show()
        robot.openPicker()
        robot.awaitRow(api)
        robot.typeSearch(query)
        return robot
    }

    // tests.md: mob-card-detail-ui A48
    @Test
    fun searchMatchesIgnoringCase() =
        runComposeUiTest {
            val robot = search("API")

            assertThat(robot.rowExists(api)).isTrue()
            assertThat(robot.rowExists(bug)).isFalse()
        }

    private fun ComposeUiTest.noMatch(query: String) {
        val robot = search(query)

        robot.awaitText("No labels match “zzz”.")
        assertThat(robot.anyRowExists()).isFalse()
    }

    // tests.md: mob-card-detail-ui A49
    @Test
    fun searchWithNoMatchShowsTheMessage() = runComposeUiTest { noMatch("zzz") }

    // tests.md: mob-card-detail-ui A49
    @Test
    fun searchWithNoMatchQuotesTheTrimmedQuery() = runComposeUiTest { noMatch("  zzz ") }

    // tests.md: mob-card-detail-ui A50
    @Test
    fun manageLabelsWithEditsLeavesWithoutADialog() =
        runComposeUiTest {
            val robot = robot()
            robot.labelSource.labels = listOf(api)
            robot.show()
            robot.setTitle("New title")
            robot.openPicker()
            robot.awaitRow(api)

            robot.tap("Manage labels")
            robot.await { robot.openedLabels > 0 }
            waitForIdle()

            assertThat(robot.openedLabels).isEqualTo(1)
            assertThat(robot.textExists("Discard changes?")).isFalse()
            assertThat(robot.repository.updateCalls).isEmpty()
        }

    // tests.md: mob-card-detail-ui A51
    @Test
    fun createdAndUpdatedTodayInTheDeviceTimeZone() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)

            assertThat(robot.textExists("Created Oct 12, 2026, 14:03")).isTrue()
            assertThat(robot.textExists("Updated today, 11:20")).isTrue()
        }

    private fun ComposeUiTest.updatedAt(
        updated: String,
        expected: String,
    ): CardDetailRobot {
        val robot = robot()
        robot.repository.card = sampleCard(updated = updated)
        robot.show()
        assertThat(robot.textExists(expected), expected).isTrue()
        return robot
    }

    // tests.md: mob-card-detail-ui A51
    @Test
    fun updatedYesterdayInTheDeviceTimeZone() =
        runComposeUiTest { updatedAt("2026-11-29T07:05:00Z", "Updated yesterday, 09:05") }

    // tests.md: mob-card-detail-ui A51
    @Test
    fun dayBoundaryUsesTheDeviceTimeZone() =
        runComposeUiTest { updatedAt("2026-11-29T23:30:00Z", "Updated today, 01:30") }

    // tests.md: mob-card-detail-ui A52
    @Test
    fun editedDescriptionSurvivesProcessDeath() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.setDescription("Draft text")

            robot.recreateAfterProcessDeath()
            robot.await { robot.repository.loadCalls.size == 2 }
            robot.awaitText("CRD-109")
            waitForIdle()

            assertThat(robot.repository.loadCalls.size).isEqualTo(2)
            assertThat(robot.descriptionText()).isEqualTo("Draft text")
            robot.assertButtonReads("Save changes")
        }

    private fun ComposeUiTest.deleteAnnouncesTheDisplayId(windowClass: WindowClass) {
        val robot = loaded(windowClass)

        onNodeWithContentDescription("Delete card CRD-109").assertExists().assertHasClickAction()
        onNodeWithContentDescription("Delete card CRD-109").performClick()

        robot.awaitText("Delete card CRD-109?")
    }

    // tests.md: mob-card-detail-ui A53
    @Test
    fun deleteButtonAnnouncesTheDisplayIdOnPhone() = runComposeUiTest { deleteAnnouncesTheDisplayId(WindowClass.Phone) }

    // tests.md: mob-card-detail-ui A53
    @Test
    fun deleteButtonAnnouncesTheDisplayIdOnDesktop() =
        runComposeUiTest { deleteAnnouncesTheDisplayId(WindowClass.Desktop) }

    private fun ComposeUiTest.closeWhileLoading(
        windowClass: WindowClass,
        close: CardDetailRobot.() -> Unit,
    ) {
        val robot = robot(windowClass)
        robot.repository.gateLoad()
        robot.show(awaitCard = false)

        robot.close()
        robot.await { robot.closed > 0 }
        waitForIdle()

        assertThat(robot.closed).isEqualTo(1)
        assertThat(robot.textExists("Discard changes?")).isFalse()
    }

    // tests.md: mob-card-detail-ui A54
    @Test
    fun closeButtonWhileLoadingOnPhone() = runComposeUiTest { closeWhileLoading(WindowClass.Phone) { tapClose() } }

    // tests.md: mob-card-detail-ui A54
    @Test
    fun closeButtonWhileLoadingOnDesktop() = runComposeUiTest { closeWhileLoading(WindowClass.Desktop) { tapClose() } }

    // tests.md: mob-card-detail-ui A54
    @Test
    fun cancelWhileLoadingOnDesktop() =
        runComposeUiTest { closeWhileLoading(WindowClass.Desktop) { footerCancel().performClick() } }

    // tests.md: mob-card-detail-ui A54
    @Test
    fun tapOutsideWhileLoadingOnDesktop() =
        runComposeUiTest { closeWhileLoading(WindowClass.Desktop) { runOnIdle { leaveHandle.outsideClick() } } }

    private fun ComposeUiTest.actionsHiddenBeforeLoad(
        windowClass: WindowClass,
        failed: Boolean,
    ) {
        val robot = robot(windowClass)
        if (failed) {
            robot.repository.loadResults += Result.Error(CardLoadError.Failed(DataError.Network.NO_INTERNET))
        } else {
            robot.repository.gateLoad()
        }
        robot.show(awaitCard = false)
        if (failed) robot.awaitText("Couldn't load this card")

        listOf("Save", "Save changes", "Delete", "Edit labels").forEach {
            assertThat(robot.textExists(it), it).isFalse()
        }
        assertThat(robot.exists(hasContentDescription("Edit labels"))).isFalse()
        assertThat(robot.exists(hasContentDescription("Delete card", substring = true))).isFalse()
        onNodeWithContentDescription("Close card").assertExists()
    }

    // tests.md: mob-card-detail-ui A55
    @Test
    fun actionsHiddenWhileLoadingOnPhone() =
        runComposeUiTest { actionsHiddenBeforeLoad(WindowClass.Phone, failed = false) }

    // tests.md: mob-card-detail-ui A55
    @Test
    fun actionsHiddenWhileLoadingOnDesktop() =
        runComposeUiTest { actionsHiddenBeforeLoad(WindowClass.Desktop, failed = false) }

    // tests.md: mob-card-detail-ui A55
    @Test
    fun actionsHiddenAfterALoadFailureOnPhone() =
        runComposeUiTest { actionsHiddenBeforeLoad(WindowClass.Phone, failed = true) }

    // tests.md: mob-card-detail-ui A55
    @Test
    fun actionsHiddenAfterALoadFailureOnDesktop() =
        runComposeUiTest { actionsHiddenBeforeLoad(WindowClass.Desktop, failed = true) }

    // tests.md: mob-card-detail-ui A56
    @Test
    fun saveTappedTwiceSendsOneRequest() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            val gate = robot.repository.gateUpdate()
            robot.setTitle("New title")
            robot.saveChanges()
            robot.awaitText("Saving…")

            onNodeWithText("Saving…").performClick()
            waitForIdle()

            onNodeWithText("Saving…").assertIsNotEnabled()
            assertThat(robot.repository.updateCalls.size).isEqualTo(1)

            gate.complete(Unit)
            robot.await { robot.closed > 0 }
            waitForIdle()
            assertThat(robot.closed).isEqualTo(1)
        }

    private fun ComposeUiTest.editLabelsDisabledWhileSaving(windowClass: WindowClass) {
        val robot = loaded(windowClass)
        robot.labelSource.labels = listOf(api)
        robot.repository.gateUpdate()
        robot.setTitle("New title")
        robot.saveChanges()
        robot.awaitText("Saving…")

        robot.openPicker()

        onNodeWithText("Edit labels").assertIsNotEnabled()
        assertThat(robot.tagExists(PICKER_SHEET)).isFalse()
        assertThat(robot.tagExists(PICKER_POPOVER)).isFalse()
        assertThat(robot.labelSource.calls).isEqualTo(0)
    }

    // tests.md: mob-card-detail-ui A57
    @Test
    fun editLabelsIsDisabledWhileSavingOnPhone() = runComposeUiTest { editLabelsDisabledWhileSaving(WindowClass.Phone) }

    // tests.md: mob-card-detail-ui A57
    @Test
    fun editLabelsIsDisabledWhileSavingOnDesktop() =
        runComposeUiTest { editLabelsDisabledWhileSaving(WindowClass.Desktop) }

    // tests.md: mob-card-detail-ui A58
    @Test
    fun typingInTheTitleClearsTheServerError() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.repository.updateResults +=
                Result.Error(CardSaveError.InvalidFields(title = NameError.TooLong(150), description = null))
            robot.setTitle("New title")
            robot.saveChanges()
            robot.awaitText("Use at most 150 characters.")

            robot.typeInTitle("x")
            robot.awaitGone("Use at most 150 characters.")
            robot.assertNoErrorText()

            robot.setTitle("")
            robot.awaitText("Enter a title.")
        }

    // tests.md: mob-card-detail-ui A59
    @Test
    fun unknownServerRuleShowsTheSaveToast() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.repository.updateResults +=
                Result.Error(CardSaveError.InvalidFields(title = null, description = null, hasUnknownRule = true))

            robot.setTitle("New title")
            robot.saveChanges()
            robot.await {
                robot.toasts.messages
                    .isNotEmpty()
            }
            waitForIdle()

            assertThat(robot.titleText()).isEqualTo("New title")
            assertThat(robot.toastTexts()).containsExactly(saveFailed)
            assertThat(robot.closed).isEqualTo(0)
            robot.assertButtonReads("Save changes")
        }

    // tests.md: mob-card-detail-ui A60
    @Test
    fun deleteDialogQuotesTheLoadedTitle() =
        runComposeUiTest {
            val robot = loaded(WindowClass.Desktop)
            robot.setTitle("New title")

            robot.tap("Delete")
            robot.awaitText("Delete card CRD-109?")

            assertThat(robot.textExists(deleteBody)).isTrue()
            assertThat(robot.textExists("“New title”", substring = true)).isFalse()
        }

    // tests.md: mob-card-detail-ui A61
    @Test
    fun deleteCardTappedTwiceSendsOneRequest() =
        runComposeUiTest {
            val robot = deleteDialog()
            val gate = robot.repository.gateDelete()

            robot.dialogButton("Delete card").performClick()
            waitForIdle()
            robot.dialogButton("Delete card").assertIsNotEnabled()
            robot.dialogButton("Delete card").performClick()
            waitForIdle()

            assertThat(robot.repository.deleteCalls.size).isEqualTo(1)

            gate.complete(Unit)
            robot.await { robot.deleted.isNotEmpty() }
            waitForIdle()
            assertThat(robot.deleted.size).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui A62
    @Test
    fun searchTrimsSurroundingSpaces() =
        runComposeUiTest {
            val robot = search(" api ")

            assertThat(robot.rowExists(api)).isTrue()
            assertThat(robot.rowExists(bug)).isFalse()
            assertThat(robot.textExists("No labels match", substring = true)).isFalse()
        }

    // tests.md: mob-card-detail-ui A63
    @Test
    fun blankSearchShowsAllLabels() =
        runComposeUiTest {
            val robot = search("   ")

            assertThat(robot.rowExists(api)).isTrue()
            assertThat(robot.rowExists(bug)).isTrue()
            assertThat(robot.textExists("No labels match", substring = true)).isFalse()
        }

    // tests.md: mob-card-detail-ui A64
    @Test
    fun updatedTomorrowShowsTheFullDate() =
        runComposeUiTest {
            val robot = updatedAt("2026-12-01T08:00:00Z", "Updated Dec 1, 2026, 10:00")

            assertThat(robot.textExists("Updated today, 10:00")).isFalse()
            assertThat(robot.textExists("Updated yesterday, 10:00")).isFalse()
        }
}
