package com.plcoding.cardiganapp.toast

import com.plcoding.cardiganapp.core.domain.session.SessionScopedStore
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** Delivers toasts from every feature to the one [ToastHost][com.plcoding.cardiganapp.core.designsystem.components.feedback.ToastHost] in `App()`. */
class AppToastController :
    ToastController,
    SessionScopedStore {
    private val _clears = MutableStateFlow(0)

    /** Goes up with every [clear]. The host then removes the toast on screen and the one it is preparing. */
    val clears: StateFlow<Int> = _clears.asStateFlow()

    // Conflated: a toast sent before the host collects is replaced by a newer one, like on screen.
    private val channel = Channel<Sent>(Channel.CONFLATED)

    // Checked on receiving: a suspended collector already owns its message when clear() empties the channel.
    val messages: Flow<ToastMessage> =
        channel
            .receiveAsFlow()
            .filter { it.clears == clears.value }
            .map { it.message }

    override fun show(message: ToastMessage) {
        channel.trySend(Sent(message, clears.value))
    }

    override fun clear() {
        _clears.update { it + 1 }
        channel.tryReceive()
    }

    private class Sent(
        val message: ToastMessage,
        val clears: Int,
    )
}
