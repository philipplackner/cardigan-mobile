package com.plcoding.cardiganapp.core.domain.session

import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import kotlinx.coroutines.flow.StateFlow

/** A session the backend has just issued. */
data class NewSession(
    val accessToken: String,
    val refreshToken: String,
    val email: String,
)

/** The app's session: whether a user is signed in, and the actions that start and end it. */
interface SessionManager {
    val state: StateFlow<SessionState>

    /**
     * Restores the stored session once per process. The restore keeps running when the caller is
     * cancelled, and a call while it runs waits for the same one. Calls after it has finished do
     * nothing.
     */
    suspend fun restore()

    /**
     * Saves [session] and then sets `SignedIn`. On an error nothing is kept, the state stays
     * signed out, and the server is asked to end the session.
     */
    suspend fun start(session: NewSession): EmptyResult<SessionStorageError>

    /**
     * Ends the session. Reads the refresh token, then clears the tokens and email from storage
     * and memory and sets `SignedOut(LoggedOut)` before sending the server logout. The server
     * call is best-effort, runs after the state change, and its result is ignored. Never fails.
     */
    suspend fun logout()
}
