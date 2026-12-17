package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput

@OptIn(ExperimentalTestApi::class)
actual fun ComposeUiTest.tapBesidePopup(
    tag: String,
    position: Offset,
) {
    onNodeWithTag(tag).performTouchInput { click(position) }
}
