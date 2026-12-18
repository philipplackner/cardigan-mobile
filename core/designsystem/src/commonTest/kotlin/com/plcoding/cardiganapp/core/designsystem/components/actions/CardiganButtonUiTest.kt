package com.plcoding.cardiganapp.core.designsystem.components.actions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import kotlin.test.Test

// Break vectors: a spinner drawn without semantics, progress semantics that stay after loading ends.
@OptIn(ExperimentalTestApi::class)
class CardiganButtonUiTest {
    // tests.md: add-labels-ui C64
    @Test
    fun reportsIndeterminateProgressOnlyWhileLoading() =
        runComposeUiTest {
            var isLoading by mutableStateOf(false)
            setContent {
                AppTheme(darkTheme = false, windowClass = WindowClass.Phone) {
                    CardiganButton(text = "Save", onClick = {}, isLoading = isLoading)
                }
            }
            val progress = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)
            onAllNodes(hasText("Save")).assertCountEquals(1)
            onAllNodes(progress, useUnmergedTree = true).assertCountEquals(0)

            isLoading = true
            waitForIdle()
            onAllNodes(progress).assertCountEquals(1)
            onAllNodes(hasText("Save") and progress).assertCountEquals(1)

            isLoading = false
            waitForIdle()
            onAllNodes(progress, useUnmergedTree = true).assertCountEquals(0)
        }
}
