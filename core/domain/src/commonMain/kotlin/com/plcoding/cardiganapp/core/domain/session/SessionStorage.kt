package com.plcoding.cardiganapp.core.domain.session

import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Error

/** What is kept on the device between app starts. */
data class StoredSession(
    val refreshToken: String,
    val email: String,
)

sealed interface StoredSessionState {
    data object None : StoredSessionState

    /** A session was stored but can't be read any more. */
    data object Unreadable : StoredSessionState

    data class Found(
        val session: StoredSession,
    ) : StoredSessionState
}

data object SessionStorageError : Error

/**
 * Encrypted storage for the one session of this device. Never throws, except on cancellation.
 * Only for `:core:data`; features use the `HttpClient` and don't inject this.
 */
interface SessionStorage {
    suspend fun read(): StoredSessionState

    suspend fun save(session: StoredSession): EmptyResult<SessionStorageError>

    suspend fun clear()
}
