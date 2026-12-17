package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi

/**
 * Taps the node tagged [tag] at [position] while a popup is open over it. On Android a popup is its own window
 * and only a real touch reaches it.
 */
@OptIn(ExperimentalTestApi::class)
expect fun ComposeUiTest.tapBesidePopup(
    tag: String,
    position: Offset,
)
