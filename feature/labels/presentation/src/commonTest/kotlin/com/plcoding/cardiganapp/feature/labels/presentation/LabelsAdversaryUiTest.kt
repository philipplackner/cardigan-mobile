package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeToastController
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vector: a first load that fails after a create succeeded while it ran is dropped without
 * recording the failure, so once the created label is gone the page falls back to the skeleton
 * although no load runs.
 */
@OptIn(ExperimentalTestApi::class)
class LabelsAdversaryUiTest {
    private val repository = FakeLabelRepository()
    private val toasts = FakeToastController()

    // adversary: add-labels-ui specs/labels/spec.md > Load error state ("When the first load fails, the page SHALL show “Couldn’t load your labels”"); Loading state ("While the first load runs")
    @Test
    fun failedFirstLoadShowsTheErrorStateOnceTheLabelCreatedDuringItIsDeleted() =
        runComposeUiTest {
            val backend = Label(Uuid.random(), "backend", LabelColor.Violet)
            val firstLoad = repository.gateLabelsFailure()
            repository.returnCreate(Result.Success(backend))
            showLabels(repository, toasts, WindowClass.Phone)
            awaitTag(LabelsTestTags.SKELETON)

            tapNewLabel(WindowClass.Phone)
            typeName("backend")
            button("Create label").performClick()
            awaitNoTag(LabelsTestTags.EDITOR_DIALOG)
            awaitRow(backend)

            firstLoad.complete(Unit)
            waitForIdle()

            onNodeWithContentDescription("Delete “backend”").performClick()
            awaitTag(LabelsTestTags.DELETE_DIALOG)
            button("Delete label").performClick()
            awaitNoTag(LabelsTestTags.DELETE_DIALOG)
            awaitNoRow(backend)

            awaitText("Couldn’t load your labels")
            onAllNodes(hasTestTag(LabelsTestTags.SKELETON), useUnmergedTree = true).assertCountEquals(0)
        }
}
