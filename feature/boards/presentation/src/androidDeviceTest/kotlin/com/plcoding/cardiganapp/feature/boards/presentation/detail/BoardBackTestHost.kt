package com.plcoding.cardiganapp.feature.boards.presentation.detail

import android.view.KeyEvent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.Serializable

@Serializable
private data object BeforeBoardRoute

@Serializable
private data object BoardUnderTestRoute

const val SCREEN_BEFORE_THE_BOARD = "Screen before the board"

/** The board on top of another screen, so a back press that nothing handles leaves it. */
val onTopOfAnotherScreen =
    BoardSurroundings(
        host = { board ->
            // An open keyboard would take the first back press.
            WithoutKeyboard {
                val controller = rememberNavController()
                NavHost(controller, startDestination = BeforeBoardRoute) {
                    composable<BeforeBoardRoute> { Text(SCREEN_BEFORE_THE_BOARD) }
                    composable<BoardUnderTestRoute> { board() }
                }
                LaunchedEffect(controller) { controller.navigate(BoardUnderTestRoute) }
            }
        },
    )

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WithoutKeyboard(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }, content = content)
}

fun pressBack() {
    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
}
