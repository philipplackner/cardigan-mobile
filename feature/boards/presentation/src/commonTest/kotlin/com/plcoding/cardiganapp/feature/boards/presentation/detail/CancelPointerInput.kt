package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi

/**
 * Cancels the running touch on the node tagged [tag], like the system does when it takes the touch over.
 * The common `cancel()` of a touch doesn't reach the content on iOS.
 */
@OptIn(ExperimentalTestApi::class)
expect fun ComposeUiTest.cancelPointerInput(tag: String)
