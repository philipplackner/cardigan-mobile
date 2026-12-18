package com.plcoding.cardiganapp.core.designsystem.preview

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties

/**
 * For previews only. The IDE renders previews outside touch mode, so Compose focuses the first
 * focusable element and its focus highlight shows up although nothing is focused on a device.
 * This blocks focus from entering [content].
 */
@Composable
fun NoInitialFocus(content: @Composable () -> Unit) {
    Box(
        modifier =
            Modifier
                .focusProperties { onEnter = { cancelFocusChange() } }
                .focusGroup(),
    ) {
        content()
    }
}
