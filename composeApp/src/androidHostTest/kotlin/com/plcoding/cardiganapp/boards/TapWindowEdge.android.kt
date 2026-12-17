package com.plcoding.cardiganapp.boards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput

@OptIn(ExperimentalTestApi::class)
actual fun ComposeUiTest.tapWindowEdge() {
    onAllNodes(isRoot()).onFirst().performTouchInput { click(Offset(20f, 600f)) }
}
