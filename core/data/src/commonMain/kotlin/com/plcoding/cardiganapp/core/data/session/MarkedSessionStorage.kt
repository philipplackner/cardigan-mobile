package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult

/**
 * Keeps the session encrypted in [store], next to an unencrypted marker that says a session exists.
 * The marker tells a session that can't be read any more apart from one that was never stored.
 */
@Suppress("UnusedPrivateProperty")
internal class MarkedSessionStorage(
    private val store: SecureStore,
) : SessionStorage {
    override suspend fun read(): StoredSessionState = TODO()

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> = TODO()

    override suspend fun clear(): Unit = TODO()

    companion object {
        const val KEY_SESSION = "session"
        const val KEY_MARKER = "session_exists"
    }
}
