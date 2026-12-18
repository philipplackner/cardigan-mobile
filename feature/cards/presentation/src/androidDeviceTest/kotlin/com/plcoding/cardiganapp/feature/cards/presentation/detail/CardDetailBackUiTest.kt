package com.plcoding.cardiganapp.feature.cards.presentation.detail

import android.view.KeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.platform.app.InstrumentationRegistry
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailRobot.Companion.PICKER_SHEET
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import kotlin.test.Test

/** Android system back on the card detail. iOS has no back press to test here. */
@OptIn(ExperimentalTestApi::class)
class CardDetailBackUiTest {
    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    }

    // tests.md: mob-card-detail-ui A15b
    @Test
    fun backWhileSavingKeepsTheDetailOpen() =
        runComposeUiTest {
            val robot = CardDetailRobot(this)
            robot.show()
            val gate = robot.repository.gateUpdate()
            robot.setTitle("New title")
            robot.saveChanges()
            robot.awaitText("Saving…")

            pressBack()
            waitForIdle()

            assertThat(robot.textExists("Saving…")).isTrue()
            assertThat(robot.closed).isEqualTo(0)
            assertThat(robot.textExists("Discard changes?")).isFalse()

            gate.complete(Unit)
            robot.await { robot.closed > 0 }
            waitForIdle()
            assertThat(robot.closed).isEqualTo(1)
            assertThat(robot.repository.updateCalls.size).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui A29b
    @Test
    fun backOnTheDiscardDialogKeepsEditing() =
        runComposeUiTest {
            val robot = CardDetailRobot(this)
            robot.show()
            robot.setTitle("New title")
            robot.tapClose()
            robot.awaitText("Discard changes?")

            pressBack()
            robot.awaitGone("Discard changes?")

            assertThat(robot.titleText()).isEqualTo("New title")
            assertThat(robot.closed).isEqualTo(0)
        }

    // tests.md: mob-card-detail-ui A36b
    @Test
    fun backWhileDeletingKeepsTheDialog() =
        runComposeUiTest {
            val robot = CardDetailRobot(this)
            robot.show()
            robot.repository.gateDelete()
            robot.tap("Delete")
            robot.awaitText("Delete card CRD-109?")
            robot.dialogButton("Delete card").performClick()
            waitForIdle()

            pressBack()
            waitForIdle()

            assertThat(robot.textExists("Delete card CRD-109?")).isTrue()
            assertThat(robot.closed).isEqualTo(0)
        }

    // tests.md: mob-card-detail-ui A46
    @Test
    fun backClosesThePickerBeforeAnythingElse() =
        runComposeUiTest {
            val robot = CardDetailRobot(this, WindowClass.Phone)
            robot.labelSource.labels = listOf(api)
            robot.show()
            robot.setTitle("New title")
            robot.openPicker()
            robot.awaitRow(api)

            pressBack()
            robot.awaitTagGone(PICKER_SHEET)
            waitForIdle()

            assertThat(robot.textExists("Discard changes?")).isFalse()
            assertThat(robot.closed).isEqualTo(0)
            assertThat(robot.titleText()).isEqualTo("New title")
        }
}
