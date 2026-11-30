package com.plcoding.cardiganapp.feature.labels.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelNameFieldError
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.api
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.label
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

/*
 * Break vectors: a write that moves the load generation backwards so an older background result
 * matches again, and typing or picking a color while a create runs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LabelsViewModelAdversaryTest {
    private lateinit var repository: FakeLabelRepository
    private lateinit var toasts: FakeToastController

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        repository = FakeLabelRepository()
        toasts = FakeToastController()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.loaded(vararg labels: Label): LabelsViewModel {
        repository.returnLabels(*labels)
        return LabelsViewModel(repository, toasts).also { advanceUntilIdle() }
    }

    private fun TestScope.act(
        viewModel: LabelsViewModel,
        vararg actions: LabelsAction,
    ) {
        actions.forEach {
            viewModel.onAction(it)
            advanceUntilIdle()
        }
    }

    private val LabelsViewModel.editor: LabelDialog.Editor
        get() = state.value.dialog as LabelDialog.Editor

    private val alreadyUsed = Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed))

    // adversary: add-labels-ui specs/labels/spec.md > Stale loads don't undo writes; design.md §4 (load generation counter)
    @Test
    fun backgroundReloadOlderThanACreateAndADeleteIsDropped() =
        runTest {
            val deploys = label("deploys")
            val viewModel = loaded(api, bug)
            repository.returnCreate(alreadyUsed)
            repository.returnCreate(Result.Success(deploys))
            val background = repository.gateLabels(api, bug)

            act(viewModel, LabelsAction.NewLabelClick, LabelsAction.NameChange("deploy"), LabelsAction.SubmitClick)
            act(viewModel, LabelsAction.NameChange("deploys"), LabelsAction.SubmitClick)
            act(viewModel, LabelsAction.DeleteClick(bug.id), LabelsAction.ConfirmDeleteClick)
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, deploys).ui())
            assertThat(viewModel.state.value.dialog).isNull()
        }

    // adversary: add-labels-ui specs/labels/spec.md > Dialogs while saving ("the fields ... SHALL be disabled"); Failed writes keep the dialog open ("with its input")
    @Test
    fun typingWhileACreateRunsChangesNothing() =
        runTest {
            val viewModel = loaded(api)
            val gate = repository.gateCreate(Result.Error(LabelSaveError.Network(DataError.Network.BAD_REQUEST)))

            act(viewModel, LabelsAction.NewLabelClick, LabelsAction.NameChange("deploy"), LabelsAction.SubmitClick)
            act(viewModel, LabelsAction.NameChange(""))

            assertThat(viewModel.editor.name).isEqualTo("deploy")
            assertThat(viewModel.editor.nameError).isNull()
            assertThat(viewModel.editor.isSaving).isTrue()

            gate.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.editor.name).isEqualTo("deploy")
            assertThat(viewModel.editor.canSubmit).isTrue()
        }

    // adversary: add-labels-ui specs/labels/spec.md > Dialogs while saving ("the fields, swatches ... SHALL be disabled"); Failed writes keep the dialog open ("with its input")
    @Test
    fun pickingAColorWhileACreateRunsChangesNothing() =
        runTest {
            val viewModel = loaded(api)
            val gate = repository.gateCreate(Result.Error(LabelSaveError.Network(DataError.Network.BAD_REQUEST)))

            act(viewModel, LabelsAction.NewLabelClick, LabelsAction.NameChange("deploy"), LabelsAction.SubmitClick)
            act(viewModel, LabelsAction.ColorSelect(PaletteColor.Violet))

            assertThat(viewModel.editor.color).isEqualTo(PaletteColor.Red)

            gate.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.editor.color).isEqualTo(PaletteColor.Red)
            assertThat(repository.createCalls).containsExactly(FakeLabelRepository.Write(null, "deploy", LabelColor.Red))
        }

    // adversary: add-labels-ui specs/labels/spec.md > Dialogs while saving ("the fields ... SHALL be disabled")
    @Test
    fun typingWhileAnEditRunsChangesNothing() =
        runTest {
            val viewModel = loaded(bug)
            repository.gateUpdate(Result.Success(Label(bug.id, "defect", LabelColor.Red)))

            act(viewModel, LabelsAction.EditClick(bug.id), LabelsAction.NameChange("defect"), LabelsAction.SubmitClick)
            act(viewModel, LabelsAction.NameChange("other"), LabelsAction.ColorSelect(PaletteColor.Violet))

            assertThat(viewModel.editor.name).isEqualTo("defect")
            assertThat(viewModel.editor.color).isEqualTo(PaletteColor.Red)
            assertThat(viewModel.editor.isSaving).isTrue()
            assertThat(viewModel.editor.editingId).isEqualTo<Uuid?>(bug.id)
        }
}
