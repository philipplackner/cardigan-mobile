package com.plcoding.cardiganapp.core.data.session

/**
 * Records the calls of the HTTP client. As the contract asks, a [refresh] for the running session finds a newer token
 * without starting another refresh; every other one runs [onRefresh].
 */
internal class FakeAccessTokens(
    override var sessionId: Long? = null,
    override var accessToken: String? = null,
) : AccessTokens {
    data class Call(
        val sessionId: Long?,
        val rejectedToken: String?,
    )

    val refreshCalls = mutableListOf<Call>()
    val rejectedRetries = mutableListOf<Call>()

    var onRefresh: suspend FakeAccessTokens.() -> RefreshOutcome = { error("Unexpected refresh") }

    override suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome {
        refreshCalls += Call(sessionId, rejectedToken)
        val hasNewerToken = accessToken != null && accessToken != rejectedToken
        return if (sessionId == this.sessionId && hasNewerToken) RefreshOutcome.Ready else onRefresh()
    }

    override suspend fun onRetryRejected(
        sessionId: Long?,
        rejectedToken: String?,
    ) {
        rejectedRetries += Call(sessionId, rejectedToken)
    }
}
