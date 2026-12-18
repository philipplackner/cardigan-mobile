package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.data.networking.apiJson
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * Keeps the session encrypted in [store], next to an unencrypted marker that says a session exists.
 * The marker tells a session that can't be read any more apart from one that was never stored.
 */
internal class MarkedSessionStorage(
    private val store: SecureStore,
) : SessionStorage {
    override suspend fun read(): StoredSessionState {
        val value = orNullOnFailure { store.readEncrypted(KEY_SESSION) }
        if (value != null) return decode(value)
        val sessionExists = orNullOnFailure { store.readFlag(KEY_MARKER) } ?: false
        return if (sessionExists) StoredSessionState.Unreadable else StoredSessionState.None
    }

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> {
        val value = apiJson.encodeToString(SessionJson(session.refreshToken, session.email))
        val saved =
            orNullOnFailure {
                store.writeEncrypted(KEY_SESSION, value)
                store.writeFlag(KEY_MARKER, true)
            }
        return if (saved == null) Result.Error(SessionStorageError) else Result.Success(Unit)
    }

    override suspend fun clear() {
        orNullOnFailure { store.clear() } ?: orNullOnFailure { store.deleteFile() }
    }

    private fun decode(value: String): StoredSessionState =
        try {
            val session = apiJson.decodeFromString<SessionJson>(value)
            StoredSessionState.Found(StoredSession(session.refreshToken, session.email))
        } catch (_: SerializationException) {
            StoredSessionState.Unreadable
        }

    private suspend fun <T> orNullOnFailure(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    @Serializable
    private data class SessionJson(
        val refreshToken: String,
        val email: String,
    )

    companion object {
        const val KEY_SESSION = "session"
        const val KEY_MARKER = "session_exists"
    }
}
