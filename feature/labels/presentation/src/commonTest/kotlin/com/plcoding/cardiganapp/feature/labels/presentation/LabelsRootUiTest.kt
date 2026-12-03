package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.feature.labels.domain.LabelNameFieldError
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.CREATE_FAILED
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.ENTER_A_NAME
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.INVALID_CHARACTER
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.REFRESH_FAILED
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.api
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.frontend
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.label
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.nameTaken
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.noLongerExists
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.saveFailed
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.tooLong
import kotlin.test.Test
import kotlin.uuid.Uuid

/** Acceptance tests of the Labels page: Root + the real ViewModel, fakes below the ViewModel. */
@OptIn(ExperimentalTestApi::class)
class LabelsRootUiTest {
    private val repository = FakeLabelRepository()
    private val toasts = FakeToastController()
    private val inEditor = hasAnyAncestor(hasTestTag(LabelsTestTags.EDITOR_DIALOG))
    private val inDeleteDialog = hasAnyAncestor(hasTestTag(LabelsTestTags.DELETE_DIALOG))
    private val sevenLabels = (1..7).map { Label(Uuid.random(), "label $it", LabelColor.Blue) }

    private fun ComposeUiTest.show(
        vararg labels: Label,
        windowClass: WindowClass = WindowClass.Phone,
    ) {
        repository.returnLabels(*labels)
        showLabels(repository, toasts, windowClass)
        labels.firstOrNull()?.let { awaitRow(it) }
    }

    private fun ComposeUiTest.openNewLabel(windowClass: WindowClass = WindowClass.Phone) = tapNewLabel(windowClass)

    private fun ComposeUiTest.submitNew(name: String) {
        openNewLabel()
        typeName(name)
        button("Create label").performClick()
    }

    private fun ComposeUiTest.openEdit(label: Label) {
        onNodeWithContentDescription("Edit “${label.name}”").performClick()
        awaitTag(LabelsTestTags.EDITOR_DIALOG)
    }

    private fun ComposeUiTest.openDelete(label: Label) {
        onNodeWithContentDescription("Delete “${label.name}”").performClick()
        awaitTag(LabelsTestTags.DELETE_DIALOG)
    }

    private fun ComposeUiTest.awaitEditorClosed() = awaitNoTag(LabelsTestTags.EDITOR_DIALOG)

    private fun ComposeUiTest.awaitDeleteClosed() = awaitNoTag(LabelsTestTags.DELETE_DIALOG)

    private fun ComposeUiTest.assertNoText(text: String) =
        onAllNodes(hasText(text), useUnmergedTree = true).assertCountEquals(0)

    private fun ComposeUiTest.assertTextInEditor(text: String) =
        onAllNodes(hasText(text) and inEditor, useUnmergedTree = true).onFirst().assertExists()

    private suspend fun toastTexts(): List<String> = toasts.messages.map { it.text.asStringAsync() }

    private val emptyText = SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))

    private val alreadyUsed = Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed))

    // tests.md: add-labels-ui A03
    @Test
    fun phoneShowsTheAppBarAndNoCount() =
        runComposeUiTest {
            show(*sevenLabels.toTypedArray(), windowClass = WindowClass.Phone)

            onNodeWithContentDescription("Back").assertExists()
            onNodeWithText("Labels").assertExists()
            onNodeWithContentDescription("New label").assertExists()
            onNodeWithText("Labels are shared across all your boards.").assertExists()
            assertNoText("7 labels")
        }

    // tests.md: add-labels-ui A04
    @Test
    fun tabletShowsTheHeaderWithTheCount() =
        runComposeUiTest {
            show(*sevenLabels.toTypedArray(), windowClass = WindowClass.Tablet)

            onNodeWithText("Labels").assertExists()
            awaitText("7 labels")
            button("New label").assertExists()
            onNodeWithText("Labels are shared across all your boards.").assertExists()
            onAllNodes(hasContentDescription("Back")).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A05
    @Test
    fun oneLabelIsSingular() =
        runComposeUiTest {
            show(bug, windowClass = WindowClass.Tablet)

            awaitText("1 label")
            assertNoText("1 labels")
        }

    // tests.md: add-labels-ui A06
    @Test
    fun noCountWithoutLabels() =
        runComposeUiTest {
            show(windowClass = WindowClass.Tablet)

            awaitText("No labels yet")
            assertNoText("0 labels")
        }

    // tests.md: add-labels-ui A07
    @Test
    fun rowsKeepTheServerOrder() =
        runComposeUiTest {
            val bugUpper = Label(Uuid.random(), "Bug", LabelColor.Red)
            show(api, bugUpper, frontend)
            awaitRow(bugUpper)
            awaitRow(frontend)

            assertThat(rowTop(api)).isLessThan(rowTop(bugUpper))
            assertThat(rowTop(bugUpper)).isLessThan(rowTop(frontend))
        }

    // tests.md: add-labels-ui A08
    @Test
    fun createdLabelIsPlacedWithCaseFolding() =
        runComposeUiTest {
            val strasse2 = Label(Uuid.random(), "STRASSE2", LabelColor.Blue)
            val strasse1 = Label(Uuid.random(), "straße1", LabelColor.Red)
            repository.returnCreate(Result.Success(strasse1))
            show(strasse2)

            submitNew("straße1")

            awaitEditorClosed()
            awaitRow(strasse1)
            assertThat(rowTop(strasse1)).isLessThan(rowTop(strasse2))
        }

    // tests.md: add-labels-ui A09
    @Test
    fun renamedLabelMovesToItsPlace() =
        runComposeUiTest {
            repository.returnUpdate(Result.Success(Label(api.id, "zeta", LabelColor.Blue)))
            show(api, bug, frontend)

            openEdit(api)
            typeName("zeta")
            button("Save").performClick()

            awaitEditorClosed()
            awaitNode(hasText("zeta") and inTag(LabelsTestTags.row(api.id)), useUnmergedTree = true)
            assertThat(rowTop(api)).isGreaterThan(rowTop(frontend))
            onAllNodes(
                hasText("api") and inTag(LabelsTestTags.row(api.id)),
                useUnmergedTree = true,
            ).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A10
    @Test
    fun skeletonShowsDuringTheFirstLoad() =
        runComposeUiTest {
            val gate = repository.gateLabels(bug)
            showLabels(repository, toasts)

            awaitTag(LabelsTestTags.SKELETON)
            onAllNodes(hasTestTag(LabelsTestTags.row(bug.id)), useUnmergedTree = true).assertCountEquals(0)

            gate.complete(Unit)
            awaitRow(bug)
            awaitNoTag(LabelsTestTags.SKELETON)
        }

    // tests.md: add-labels-ui A11
    @Test
    fun emptyState() =
        runComposeUiTest {
            show(windowClass = WindowClass.Phone)

            awaitText("No labels yet")
            onNodeWithText("Labels work across all your boards. Create one, then add it to cards from the card detail.")
                .assertExists()
            button("New label").assertExists()
        }

    // tests.md: add-labels-ui A12
    @Test
    fun loadErrorState() =
        runComposeUiTest {
            repository.failLabels(DataError.Network.NO_INTERNET)
            showLabels(repository, toasts)

            awaitText("Couldn’t load your labels")
            onNodeWithText("Check your connection and try again.").assertExists()
            button("Try again").assertExists()
            onAllNodes(hasTestTag(LabelsTestTags.SKELETON), useUnmergedTree = true).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A13
    @Test
    fun tryAgainShowsTheSkeletonAndLoadsAgain() =
        runComposeUiTest {
            repository.failLabels()
            val gate = repository.gateLabels(bug)
            showLabels(repository, toasts)
            awaitText("Couldn’t load your labels")

            button("Try again").performClick()

            awaitTag(LabelsTestTags.SKELETON)
            awaitGone("Couldn’t load your labels")
            gate.complete(Unit)
            awaitRow(bug)
            assertThat(repository.labelsCalls).isEqualTo(2)
        }

    // tests.md: add-labels-ui A14
    @Test
    fun pullToRefreshShowsALabelCreatedElsewhere() =
        runComposeUiTest {
            show(api, frontend)
            repository.returnLabels(api, bug, frontend)

            pullListToRefresh()

            awaitRow(bug)
            assertThat(rowTop(api)).isLessThan(rowTop(bug))
            assertThat(rowTop(bug)).isLessThan(rowTop(frontend))
            assertThat(repository.labelsCalls).isEqualTo(2)
            waitForIdle()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui A15
    @Test
    fun pullToRefreshFromTheErrorState() =
        runComposeUiTest {
            repository.failLabels()
            repository.returnLabels(bug)
            showLabels(repository, toasts)
            awaitText("Couldn’t load your labels")

            pullToRefresh(onNodeWithText("Couldn’t load your labels"))

            awaitRow(bug)
            awaitGone("Couldn’t load your labels")
        }

    // tests.md: add-labels-ui A16
    @Test
    fun failedRefreshKeepsTheListAndToasts() =
        runComposeUiTest {
            show(*sevenLabels.toTypedArray())
            repository.failLabels(DataError.Network.NO_INTERNET)

            pullListToRefresh()

            awaitUntil { toasts.messages.isNotEmpty() }
            waitForIdle()
            sevenLabels.forEach { awaitRow(it) }
            assertThat(toasts.messages).hasSize(1)
            assertThat(
                toasts.messages
                    .single()
                    .type,
            ).isEqualTo(ToastType.Error)
            assertThat(toastTexts()).containsExactly(REFRESH_FAILED)
        }

    // tests.md: add-labels-ui A17
    @Test
    fun newLabelOpensAnEmptyDialogWithRed() =
        runComposeUiTest {
            show(api, bug, windowClass = WindowClass.Tablet)

            openNewLabel(WindowClass.Tablet)

            assertTextInEditor("New label")
            nameField().assert(emptyText)
            swatch("Red").assert(hasContentDescription("Red")).assertIsSelected()
            assertTextInEditor("Red")
            button("Cancel").assertExists()
            button("Create label").assertIsEnabled()
        }

    // tests.md: add-labels-ui A18
    @Test
    fun previewFollowsTheNameAndColor() =
        runComposeUiTest {
            show(api)
            openNewLabel()

            typeName("backend")
            swatch("Violet").performClick()

            awaitNode(hasText("Violet") and inEditor, useUnmergedTree = true)
            onAllNodes(hasText("backend") and inEditor, useUnmergedTree = true).assertCountEquals(3)
            onAllNodes(hasText("Red") and inEditor, useUnmergedTree = true).assertCountEquals(0)
            swatch("Violet").assertIsSelected()
        }

    // tests.md: add-labels-ui A19
    @Test
    fun editOpensPrefilled() =
        runComposeUiTest {
            show(api, bug, windowClass = WindowClass.Phone)

            openEdit(bug)

            assertTextInEditor("Edit label")
            nameField().assert(hasText("bug"))
            swatch("Red").assertIsSelected()
            button("Save").assertExists()
            button("Cancel").assertExists()
            onAllNodes(hasText("Create label")).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A20
    @Test
    fun trailingSpaceOnlySendsNothing() =
        runComposeUiTest {
            show(api, bug)

            openEdit(bug)
            typeName("bug ")
            button("Save").performClick()

            awaitEditorClosed()
            assertThat(repository.updateCalls).isEmpty()
            rowText(bug).assertExists()
        }

    // tests.md: add-labels-ui A21
    @Test
    fun emptyNameShowsEnterAName() =
        runComposeUiTest {
            show(api)
            openNewLabel()

            button("Create label").performClick()

            awaitText(ENTER_A_NAME)
            assertThat(repository.createCalls).isEmpty()
            button("Create label").assertIsNotEnabled()
        }

    // tests.md: add-labels-ui A22
    @Test
    fun errorClearsWhileTyping() =
        runComposeUiTest {
            show(api)
            openNewLabel()
            button("Create label").performClick()
            awaitText(ENTER_A_NAME)

            typeName("a")

            awaitGone(ENTER_A_NAME)
            button("Create label").assertIsEnabled()
            assertThat(repository.createCalls).isEmpty()
        }

    // tests.md: add-labels-ui A23
    @Test
    fun thirtyOneCodePointsAreTooLong() =
        runComposeUiTest {
            show(api)

            submitNew("a".repeat(31))

            awaitText(tooLong(30))
            assertThat(repository.createCalls).isEmpty()
        }

    // tests.md: add-labels-ui A24
    @Test
    fun unknownServerCodeShowsTheInvalidCharacterText() =
        runComposeUiTest {
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.Invalid)))
            show(api)

            submitNew("release")

            awaitNode(hasText(INVALID_CHARACTER) and inEditor, useUnmergedTree = true)
            nameField().assert(hasText("release"))
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui A25
    @Test
    fun differentCaseClashesWithoutARequest() =
        runComposeUiTest {
            show(Label(Uuid.random(), "Bug", LabelColor.Red))

            submitNew(" bug ")

            awaitText(nameTaken("bug"))
            assertThat(repository.createCalls).isEmpty()
        }

    // tests.md: add-labels-ui A26
    @Test
    fun strasseClashesWithStrasse() =
        runComposeUiTest {
            show(Label(Uuid.random(), "Straße", LabelColor.Red))

            submitNew("STRASSE")

            awaitText(nameTaken("STRASSE"))
            assertThat(repository.createCalls).isEmpty()
        }

    // tests.md: add-labels-ui A27
    @Test
    fun recasingTheEditedLabelIsNoClash() =
        runComposeUiTest {
            repository.returnUpdate(Result.Success(Label(bug.id, "Bug", LabelColor.Red)))
            show(api, bug)

            openEdit(bug)
            typeName("Bug")
            button("Save").performClick()

            awaitEditorClosed()
            assertNoText(nameTaken("Bug"))
            assertThat(repository.updateCalls).containsExactly(FakeLabelRepository.Write(bug.id, "Bug", LabelColor.Red))
            awaitNode(hasText("Bug") and inTag(LabelsTestTags.row(bug.id)), useUnmergedTree = true)
        }

    // tests.md: add-labels-ui A28
    @Test
    fun createInTheErrorStateGoesToTheServer() =
        runComposeUiTest {
            repository.failLabels()
            repository.returnCreate(Result.Success(bug))
            showLabels(repository, toasts, WindowClass.Tablet)
            awaitText("Couldn’t load your labels")

            openNewLabel(WindowClass.Tablet)
            typeName("bug")
            button("Create label").performClick()

            awaitEditorClosed()
            assertThat(repository.createCalls).containsExactly(FakeLabelRepository.Write(null, "bug", LabelColor.Red))
        }

    // tests.md: add-labels-ui A29
    @Test
    fun serverClashShowsTheClashMessage() =
        runComposeUiTest {
            repository.returnCreate(alreadyUsed)
            show(api)

            submitNew("deploy")

            awaitNode(hasText(nameTaken("deploy")) and inEditor, useUnmergedTree = true)
            onNodeWithTag(LabelsTestTags.EDITOR_DIALOG).assertExists()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui A30
    @Test
    fun afterAServerClashTheListReloadsBehindTheDialog() =
        runComposeUiTest {
            val deploy = label("deploy")
            repository.returnCreate(alreadyUsed)
            show(api)
            repository.returnLabels(api, deploy)

            submitNew("deploy")

            awaitText(nameTaken("deploy"))
            awaitUntil { repository.labelsCalls == 2 }
            waitForIdle()
            onAllNodes(hasTestTag(LabelsTestTags.SKELETON), useUnmergedTree = true).assertCountEquals(0)
            onNodeWithTag(LabelsTestTags.EDITOR_DIALOG).assertExists()

            button("Cancel").performClick()

            awaitEditorClosed()
            awaitRow(deploy)
        }

    // tests.md: add-labels-ui A31
    @Test
    fun createdLabelAppearsInItsPlace() =
        runComposeUiTest {
            val backend = Label(Uuid.random(), "backend", LabelColor.Violet)
            repository.returnCreate(Result.Success(backend))
            show(api, bug)

            openNewLabel()
            typeName("backend")
            swatch("Violet").performClick()
            button("Create label").performClick()

            awaitEditorClosed()
            awaitRow(backend)
            assertThat(rowTop(api)).isLessThan(rowTop(backend))
            assertThat(rowTop(backend)).isLessThan(rowTop(bug))
            assertThat(toasts.messages).isEmpty()
            assertThat(
                repository.createCalls,
            ).containsExactly(FakeLabelRepository.Write(null, "backend", LabelColor.Violet))
        }

    // tests.md: add-labels-ui A32
    @Test
    fun recoloredLabelKeepsItsRow() =
        runComposeUiTest {
            repository.returnUpdate(Result.Success(bug.copy(color = LabelColor.Orange)))
            show(api, bug)

            openEdit(bug)
            swatch("Orange").performClick()
            button("Save").performClick()

            awaitEditorClosed()
            assertThat(
                repository.updateCalls,
            ).containsExactly(FakeLabelRepository.Write(bug.id, "bug", LabelColor.Orange))
            rowText(bug).assertExists()
            assertThat(rowTop(api)).isLessThan(rowTop(bug))
            assertThat(toasts.messages).isEmpty()

            openEdit(bug)
            swatch("Orange").assertIsSelected()
        }

    // tests.md: add-labels-ui A33
    @Test
    fun deleteAsksForConfirmation() =
        runComposeUiTest {
            show(api, bug)

            openDelete(bug)

            onNode(hasText("Delete label “bug”?") and inDeleteDialog, useUnmergedTree = true).assertExists()
            onNode(
                hasText("It will be removed from every card that uses it, on all boards. This can’t be undone.") and
                    inDeleteDialog,
                useUnmergedTree = true,
            ).assertExists()
            button("Cancel").assertExists()
            button("Delete label").assertExists()
            assertThat(repository.deleteCalls).isEmpty()
        }

    // tests.md: add-labels-ui A34
    @Test
    fun confirmedDeleteRemovesTheRow() =
        runComposeUiTest {
            show(api, bug)

            openDelete(bug)
            button("Delete label").performClick()

            awaitDeleteClosed()
            awaitNoRow(bug)
            awaitRow(api)
            assertThat(toasts.messages).isEmpty()
            assertThat(repository.deleteCalls).containsExactly(bug.id)
        }

    // tests.md: add-labels-ui A35
    @Test
    fun deletingTheOnlyLabelShowsTheEmptyState() =
        runComposeUiTest {
            show(bug)

            openDelete(bug)
            button("Delete label").performClick()

            awaitText("No labels yet")
        }

    // tests.md: add-labels-ui A36
    @Test
    fun tapOutsideWhileSavingKeepsTheDialog() =
        runComposeUiTest {
            val deploy = label("deploy")
            val gate = repository.gateCreate(Result.Success(deploy))
            show(api, windowClass = WindowClass.Phone)

            submitNew("deploy")
            awaitUntil { repository.createCalls.isNotEmpty() }
            onAllNodes(isRoot()).onFirst().performTouchInput { click(Offset(centerX, 2f)) }
            waitForIdle()

            onNodeWithTag(LabelsTestTags.EDITOR_DIALOG).assertExists()
            button("Create label").assertIsNotEnabled()

            gate.complete(Unit)
            awaitEditorClosed()
            awaitRow(deploy)
            assertThat(repository.createCalls).hasSize(1)
        }

    // tests.md: add-labels-ui A37
    @Test
    fun failedEditKeepsTheInputAndToastsTheCurrentName() =
        runComposeUiTest {
            repository.returnUpdate(Result.Error(LabelSaveError.Network(DataError.Network.NO_INTERNET)))
            show(bug)

            openEdit(bug)
            typeName("defect")
            button("Save").performClick()

            awaitUntil { toasts.messages.isNotEmpty() }
            waitForIdle()
            nameField().assert(hasText("defect"))
            assertThat(toastTexts()).containsExactly(saveFailed("bug"))
            assertThat(repository.updateCalls).hasSize(1)
            rowText(bug).assertExists()
        }

    // tests.md: add-labels-ui A38
    @Test
    fun afterALostCreateTheReloadedListBlocksADuplicate() =
        runComposeUiTest {
            val deploy = label("deploy")
            repository.returnCreate(Result.Error(LabelSaveError.Network(DataError.Network.REQUEST_TIMEOUT)))
            show(api)
            val reload = repository.gateLabels(api, deploy)

            submitNew("deploy")

            awaitUntil { toasts.messages.isNotEmpty() && repository.labelsCalls == 2 }
            waitForIdle()
            button("Create label").assertIsNotEnabled()
            assertThat(toastTexts()).containsExactly(CREATE_FAILED)

            reload.complete(Unit)
            awaitNode(hasText("Create label") and isEnabledButton)
            button("Create label").performClick()

            awaitText(nameTaken("deploy"))
            assertThat(repository.createCalls).hasSize(1)
        }

    // tests.md: add-labels-ui A39
    @Test
    fun afterALostCreateThatDidNotLandTheRetryIsSent() =
        runComposeUiTest {
            val deploy = label("deploy")
            repository.returnCreate(Result.Error(LabelSaveError.Network(DataError.Network.NO_INTERNET)))
            repository.returnCreate(Result.Success(deploy))
            show(api)
            repository.returnLabels(api)

            submitNew("deploy")
            awaitUntil { toasts.messages.isNotEmpty() }
            awaitNode(hasText("Create label") and isEnabledButton)
            button("Create label").performClick()

            awaitEditorClosed()
            awaitRow(deploy)
            assertThat(repository.createCalls).hasSize(2)
        }

    // tests.md: add-labels-ui A40
    @Test
    fun editingALabelDeletedElsewhereRemovesIt() =
        runComposeUiTest {
            repository.returnUpdate(Result.Error(LabelSaveError.NotFound))
            show(api, bug)

            openEdit(bug)
            typeName("defect")
            button("Save").performClick()

            awaitEditorClosed()
            awaitNoRow(bug)
            assertThat(toasts.messages).hasSize(1)
            assertThat(
                toasts.messages
                    .single()
                    .type,
            ).isEqualTo(ToastType.Error)
            assertThat(toastTexts()).containsExactly(noLongerExists("bug"))
        }

    // tests.md: add-labels-ui A41
    @Test
    fun deletingALabelDeletedElsewhereCountsAsSuccess() =
        runComposeUiTest {
            repository.returnDelete(Result.Error(LabelSaveError.NotFound))
            show(api, bug)

            openDelete(bug)
            button("Delete label").performClick()

            awaitDeleteClosed()
            awaitNoRow(bug)
            waitForIdle()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui A42
    @Test
    fun editButtonReadsEditAndTheName() =
        runComposeUiTest {
            show(api, bug)

            onAllNodes(hasContentDescription("Edit “bug”")).assertCountEquals(1)
            onNodeWithContentDescription("Edit “bug”").assertHasClickAction()
            onAllNodes(
                hasContentDescription("Edit “bug”") and hasAnyAncestor(hasTestTag(LabelsTestTags.row(bug.id))),
            ).assertCountEquals(1)
            onAllNodes(
                hasContentDescription("Edit “bug”") and hasAnyAncestor(hasTestTag(LabelsTestTags.row(api.id))),
            ).assertCountEquals(0)
        }

    // tests.md: add-labels-ui A43
    @Test
    fun selectedSwatchReadsItsNameAndState() =
        runComposeUiTest {
            show(api)
            openNewLabel()

            swatch("Violet").performClick()

            swatch("Violet").assert(hasContentDescription("Violet")).assertIsSelected()
            swatch("Red").assertIsNotSelected()
        }

    // tests.md: add-labels-ui A62
    @Test
    fun pullingAgainDuringARefreshStartsNoSecondLoad() =
        runComposeUiTest {
            show(api)
            val gate = repository.gateLabels(api, bug)

            pullListToRefresh()
            awaitUntil { repository.labelsCalls == 2 }
            pullListToRefresh()
            waitForIdle()
            gate.complete(Unit)

            awaitRow(bug)
            assertThat(repository.labelsCalls).isEqualTo(2)
        }

    // tests.md: add-labels-ui A63
    @Test
    fun pullDuringABackgroundReloadStartsARefresh() =
        runComposeUiTest {
            repository.returnCreate(alreadyUsed)
            show(api)
            repository.gateLabels(api, label("deploy"))
            repository.gateLabels(api)

            submitNew("deploy")
            awaitText(nameTaken("deploy"))
            button("Cancel").performClick()
            awaitEditorClosed()
            pullListToRefresh()

            awaitUntil { repository.labelsCalls == 3 }
            awaitNode(refreshingIndicator, useUnmergedTree = true)
        }

    // tests.md: add-labels-ui A64
    @Test
    fun serverNameErrorDisappearsWhenTheNameChanges() =
        runComposeUiTest {
            repository.returnCreate(alreadyUsed)
            show(api)
            repository.returnLabels(api)

            submitNew("deploy")
            awaitText(nameTaken("deploy"))
            typeName("deploys")

            awaitGone(nameTaken("deploy"))
            listOf(nameTaken("deploys"), ENTER_A_NAME, INVALID_CHARACTER, tooLong(30)).forEach { assertNoText(it) }
            button("Create label").assertIsEnabled()
        }

    // tests.md: add-labels-ui A65
    @Test
    fun createSendsTheNormalizedName() =
        runComposeUiTest {
            repository.returnCreate(Result.Success(Label(Uuid.random(), "backend", LabelColor.Red)))
            show(api)

            submitNew("  backend ")

            awaitUntil { repository.createCalls.isNotEmpty() }
            assertThat(
                repository.createCalls,
            ).containsExactly(FakeLabelRepository.Write(null, "backend", LabelColor.Red))
        }

    // tests.md: add-labels-ui A66
    @Test
    fun busyDeleteButtonReportsIndeterminateProgress() =
        runComposeUiTest {
            val gate = repository.gateDelete()
            show(bug)

            openDelete(bug)
            button("Delete label").performClick()

            awaitNode(hasText("Delete label") and hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            gate.complete(Unit)
            awaitDeleteClosed()
        }

    // tests.md: add-labels-ui A67
    @Test
    fun tappingCreateTwiceSendsOneRequest() =
        runComposeUiTest {
            val deploy = label("deploy")
            val gate = repository.gateCreate(Result.Success(deploy))
            show(api)

            submitNew("deploy")
            awaitUntil { repository.createCalls.isNotEmpty() }
            button("Create label").performClick()
            waitForIdle()
            gate.complete(Unit)

            awaitEditorClosed()
            awaitRow(deploy)
            onAllNodes(hasTestTag(LabelsTestTags.row(deploy.id)), useUnmergedTree = true).assertCountEquals(1)
            assertThat(repository.createCalls).hasSize(1)
        }

    private val isEnabledButton = SemanticsMatcher.keyNotDefined(SemanticsProperties.Disabled)
}
