package com.plcoding.cardiganapp.labels

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.navigation.NavDestination.Companion.hasRoute
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardListRoute
import com.plcoding.cardiganapp.feature.labels.presentation.navigation.LabelsRoute
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.uuid.Uuid

// Break vectors: navigateToLabels pushing a second copy, Back not wired to popBackStack.
@OptIn(ExperimentalTestApi::class)
class LabelsNavigationUiTest {
    private val host = LabelsAppTestHost(listOf(Label(Uuid.random(), "api", LabelColor.Blue)))

    @AfterTest
    fun tearDown() {
        host.close()
    }

    // tests.md: add-labels-ui C49
    @Test
    fun openingLabelsTwiceKeepsOneEntry() =
        runComposeUiTest {
            host.show(this, WindowClass.Tablet)
            waitUntil(timeoutMillis = 5_000) {
                host
                    .screens(this)
                    .lastOrNull()
                    ?.hasRoute<BoardListRoute>() == true
            }
            val sidebarLabels = hasText("Labels") and hasClickAction()

            onNode(sidebarLabels).performClick()
            waitUntil(timeoutMillis = 5_000) {
                host
                    .screens(this)
                    .lastOrNull()
                    ?.hasRoute<LabelsRoute>() == true
            }
            onNode(sidebarLabels).performClick()
            waitForIdle()

            assertThat(host.screens(this).count { it.hasRoute<LabelsRoute>() }).isEqualTo(1)
        }

    // tests.md: add-labels-ui C49
    @Test
    fun backReturnsToTheBoardList() =
        runComposeUiTest {
            host.show(this, WindowClass.Phone)
            host.awaitBoardList(this)

            onNodeWithContentDescription("Menu").performClick()
            onNodeWithText("Labels").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithContentDescription("Back").performClick()

            host.awaitBoardList(this)
            waitUntil(
                timeoutMillis = 5_000,
            ) { onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().isEmpty() }
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Labels")).fetchSemanticsNodes().isEmpty() }
            assertThat(
                host
                    .screens(this)
                    .lastOrNull()
                    ?.hasRoute<BoardListRoute>(),
            ).isEqualTo(true)
        }
}
