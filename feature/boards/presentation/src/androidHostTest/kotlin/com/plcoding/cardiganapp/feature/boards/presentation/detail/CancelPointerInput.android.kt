package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput

@OptIn(ExperimentalTestApi::class)
actual fun ComposeUiTest.cancelPointerInput(tag: String) {
    onNodeWithTag(tag).performTouchInput { cancel() }
}
