package com.plcoding.cardiganapp.core.domain.session

import com.plcoding.cardiganapp.core.domain.util.EmptyResult

/** A session the backend has just issued. */
data class NewSession(
    val accessToken: String,
    val refreshToken: String,
    val email: String,
)

/** Starts a session after a login or register. Only for `:feature:auth:data`. */
interface SessionStarter {
    /**
     * Saves [session] and then sets `SignedIn`. On an error nothing is kept, the state stays
     * signed out, and the server is asked to end the session.
     */
    suspend fun start(session: NewSession): EmptyResult<SessionStorageError>
}
