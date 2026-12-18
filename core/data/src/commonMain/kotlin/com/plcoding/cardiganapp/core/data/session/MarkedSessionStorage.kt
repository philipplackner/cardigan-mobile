package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Keeps the session as one encrypted value, next to an unencrypted marker that a session exists.
 * The marker tells a session that can't be decrypted any more from one that was never stored.
 */
internal class MarkedSessionStorage(
    private val store: SecureStore,
) : SessionStorage {
    override suspend fun read(): StoredSessionState {
        val value =
            try {
                store.readEncrypted(KEY_SESSION)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        return when {
            value != null -> decode(value)
            isMarked() -> StoredSessionState.Unreadable
            else -> StoredSessionState.None
        }
    }

    override suspend fun save(session: StoredSession): EmptyResult<SessionStorageError> =
        try {
            val value = Json.encodeToString(SessionJson(session.refreshToken, session.email))
            store.writeEncrypted(KEY_SESSION, value)
            store.writeFlag(KEY_MARKER, true)
            Result.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.Error(SessionStorageError)
        }

    override suspend fun clear() {
        try {
            store.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            deleteFile()
        }
    }

    private suspend fun deleteFile() {
        try {
            store.deleteFile()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nothing else can remove the session, and the user is signed out either way.
        }
    }

    private suspend fun isMarked(): Boolean =
        try {
            store.readFlag(KEY_MARKER)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    private fun decode(value: String): StoredSessionState =
        try {
            val json = Json.decodeFromString<SessionJson>(value)
            StoredSessionState.Found(StoredSession(json.refreshToken, json.email))
        } catch (_: SerializationException) {
            StoredSessionState.Unreadable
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
