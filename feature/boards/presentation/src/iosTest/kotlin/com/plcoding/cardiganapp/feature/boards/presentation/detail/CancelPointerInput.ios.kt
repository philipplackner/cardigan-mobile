package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput

@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
actual fun ComposeUiTest.cancelPointerInput(tag: String) {
    (this as SkikoComposeUiTest).scene.cancelPointerInput()
    // Only resets the injected touch, so the test can start a new one.
    onNodeWithTag(tag).performTouchInput { cancel() }
}
