package com.plcoding.cardiganapp.feature.boards.presentation.detail

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry

@OptIn(ExperimentalTestApi::class)
actual fun ComposeUiTest.tapBesidePopup(
    tag: String,
    position: Offset,
) {
    val point = onNodeWithTag(tag).fetchSemanticsNode().positionOnScreen + position
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val downTime = SystemClock.uptimeMillis()
    listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, point.x, point.y, 0)
        instrumentation.sendPointerSync(event)
        event.recycle()
    }
}
