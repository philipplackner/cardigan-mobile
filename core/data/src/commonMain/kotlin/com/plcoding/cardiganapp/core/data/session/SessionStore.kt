package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * The one session of the app, shared by [DefaultSessionManager] and [TokenRefresher], so restore,
 * refresh, login and logout always agree on which session is current.
 *
 * The session, the state and the storage only change inside [withLock], and network calls run
 * outside it. So a save can't land after the clear of a logout.
 */
internal class SessionStore(
    private val storage: SessionStorage,
) {
    @PublishedApi
    internal val lock = Mutex()

    @PublishedApi
    internal val editor = Editor()

    @Volatile
    var active: ActiveSession? = null
        private set
    private var lastSessionId = 0L

    private val _state = MutableStateFlow<SessionState>(SessionState.Restoring)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    suspend inline fun <T> withLock(block: Editor.() -> T): T = lock.withLock { editor.block() }

    /** Changes the session. Only used inside [withLock]. */
    inner class Editor {
        val active: ActiveSession? get() = this@SessionStore.active
        var sessionState: SessionState
            get() = _state.value
            set(value) {
                _state.value = value
            }

        /** The active session if it is still the one with [sessionId]. */
        fun current(sessionId: Long?): ActiveSession? = active?.takeIf { it.id == sessionId }

        suspend fun read(): StoredSessionState = storage.read()

        suspend fun save(
            refreshToken: String,
            email: String,
        ): EmptyResult<SessionStorageError> = storage.save(StoredSession(refreshToken, email))

        suspend fun clearStorage() = storage.clear()

        fun activate(
            email: String,
            refreshToken: String,
            accessToken: String?,
        ): ActiveSession =
            ActiveSession(id = ++lastSessionId, email = email, refreshToken = refreshToken, accessToken = accessToken)
                .also { this@SessionStore.active = it }

        fun replace(session: ActiveSession) {
            this@SessionStore.active = session
        }

        suspend fun end(reason: SignOutReason) {
            this@SessionStore.active = null
            storage.clear()
            sessionState = SessionState.SignedOut(reason)
        }
    }
}

internal data class ActiveSession(
    val id: Long,
    val email: String,
    val refreshToken: String,
    val accessToken: String?,
    val refresh: Deferred<RefreshOutcome>? = null,
)

/** Runs [block] in this scope, so a caller that leaves doesn't cancel it halfway. */
internal suspend fun <T> CoroutineScope.outlivingCaller(block: suspend CoroutineScope.() -> T): T =
    async(block = block).await()
