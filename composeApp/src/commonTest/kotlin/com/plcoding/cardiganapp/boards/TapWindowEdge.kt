package com.plcoding.cardiganapp.boards

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi

/** Taps near the window's left edge, which closes an open popup. On Android only a real touch reaches a popup. */
@OptIn(ExperimentalTestApi::class)
expect fun ComposeUiTest.tapWindowEdge()
