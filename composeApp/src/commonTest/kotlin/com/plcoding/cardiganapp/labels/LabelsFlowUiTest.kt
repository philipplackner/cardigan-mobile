package com.plcoding.cardiganapp.labels

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid

/** Acceptance tests of the entries to the Labels page, through the real app. */
@OptIn(ExperimentalTestApi::class)
class LabelsFlowUiTest {
    private val host =
        LabelsAppTestHost(
            listOf(Label(Uuid.random(), "api", LabelColor.Blue), Label(Uuid.random(), "bug", LabelColor.Red)),
        )

    @AfterTest
    fun tearDown() {
        host.close()
    }

    // tests.md: add-labels-ui A01
    @Test
    fun phoneMenuOpensTheLabelsPage() =
        runComposeUiTest {
            host.show(this, WindowClass.Phone)
            host.awaitBoardList(this)

            onNodeWithContentDescription("Menu").performClick()
            onNodeWithText("Labels").performClick()

            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("api")).fetchSemanticsNodes().isNotEmpty() }
            waitForIdle()
            onNodeWithText("bug").assertExists()
            onNodeWithText("Labels").assertExists()
            onNodeWithContentDescription("Back").assertExists()
        }

    // tests.md: add-labels-ui A02
    @Test
    fun sidebarOpensTheLabelsPageWithOnlyLabelsSelected() =
        runComposeUiTest {
            host.show(this, WindowClass.Tablet)
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("All boards")).fetchSemanticsNodes().isNotEmpty() }

            onNode(hasText("Labels") and hasClickAction()).performClick()

            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasText("Labels are shared across all your boards.")).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("All boards").assertExists()
            onNode(hasText("Labels") and hasClickAction()).assertIsSelected()
            onNode(hasText("All boards") and hasClickAction()).assertIsNotSelected()
        }
}
