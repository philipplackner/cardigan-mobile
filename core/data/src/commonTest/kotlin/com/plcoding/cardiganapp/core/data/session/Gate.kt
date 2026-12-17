package com.plcoding.cardiganapp.core.data.session

import kotlinx.coroutines.CompletableDeferred
import kotlin.concurrent.Volatile

/** Holds back a fake until the test calls [open]. The wait ends with a cancellation of the waiting coroutine. */
internal class Gate {
    private val opened = CompletableDeferred<Unit>()

    @Volatile
    var isReached = false
        private set

    suspend fun pass() {
        isReached = true
        opened.await()
    }

    fun open() {
        opened.complete(Unit)
    }
}
