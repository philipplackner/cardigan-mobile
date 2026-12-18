package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.util.DataError

/** What the HTTP client needs to know about the session. Features use the `HttpClient` and don't inject this. */
internal interface AccessTokens {
    /** Identifies the running session, or null when signed out. A new login gets a new id. */
    val sessionId: Long?
    val accessToken: String?

    /**
     * Called for a 401 of a request sent in session [sessionId] with [rejectedToken] (null when it
     * carried none). Joins the running refresh or starts one.
     */
    suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome

    /**
     * Called when the request retried after a refresh got a 401 again. Ends that session, unless a
     * newer refresh runs or has replaced [rejectedToken].
     */
    suspend fun onRetryRejected(
        sessionId: Long?,
        rejectedToken: String?,
    )
}

internal sealed interface RefreshOutcome {
    /** There is a newer access token; retry. */
    data object Ready : RefreshOutcome

    /** The request's session is over; don't retry. */
    data object SessionEnded : RefreshOutcome

    /** The session is kept; the request fails with [error]. */
    data class Failed(
        val error: DataError.Network,
    ) : RefreshOutcome
}
