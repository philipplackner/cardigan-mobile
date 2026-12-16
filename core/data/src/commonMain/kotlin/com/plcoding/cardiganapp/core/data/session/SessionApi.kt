package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient

/** The session's own calls. [httpClient] is the public client, so a refresh can't wait for itself. */
@Suppress("UnusedPrivateProperty")
internal class SessionApi(
    private val httpClient: HttpClient,
) {
    @Suppress("RedundantSuspendModifier", "UnusedParameter")
    suspend fun refresh(refreshToken: String): Result<RefreshedTokens, NetworkError> = TODO()

    @Suppress("RedundantSuspendModifier", "UnusedParameter")
    suspend fun logout(refreshToken: String): EmptyResult<NetworkError> = TODO()
}

internal data class RefreshedTokens(
    val accessToken: String,
    val refreshToken: String,
)
