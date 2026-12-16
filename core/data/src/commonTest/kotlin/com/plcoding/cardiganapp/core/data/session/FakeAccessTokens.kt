package com.plcoding.cardiganapp.core.data.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile

/** Session 7 with `AT1`, unless set otherwise. [onRefresh] decides what a refresh does; every call is recorded. */
internal class FakeAccessTokens(
    private val onRefresh: suspend FakeAccessTokens.() -> RefreshOutcome = { RefreshOutcome.SessionEnded },
) : AccessTokens {
    data class RefreshCall(
        val sessionId: Long?,
        val rejectedToken: String?,
    )

    data class RejectedRetryCall(
        val sessionId: Long?,
        val rejectedToken: String?,
    )

    private val refreshes = MutableStateFlow(emptyList<RefreshCall>())
    private val rejectedRetries = MutableStateFlow(emptyList<RejectedRetryCall>())
    val refreshCalls: List<RefreshCall> get() = refreshes.value
    val rejectedRetryCalls: List<RejectedRetryCall> get() = rejectedRetries.value

    @Volatile
    override var sessionId: Long? = 7

    @Volatile
    override var accessToken: String? = "AT1"

    override suspend fun refresh(
        sessionId: Long?,
        rejectedToken: String?,
    ): RefreshOutcome {
        refreshes.update { it + RefreshCall(sessionId, rejectedToken) }
        return onRefresh()
    }

    override suspend fun onRetryRejected(
        sessionId: Long?,
        rejectedToken: String?,
    ) {
        rejectedRetries.update { it + RejectedRetryCall(sessionId, rejectedToken) }
    }
}

/** A refresh that makes `AT2` the current token. */
internal val refreshToAt2: suspend FakeAccessTokens.() -> RefreshOutcome = {
    accessToken = "AT2"
    RefreshOutcome.Ready
}
