package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient

/** The refresh and logout calls. [httpClient] is the public client, so a refresh can't wait for itself. */
internal class SessionApi(
    private val httpClient: HttpClient,
) {
    suspend fun refresh(refreshToken: String): Result<RefreshedTokens, NetworkError> = TODO()

    suspend fun logout(refreshToken: String): EmptyResult<NetworkError> = TODO()
}

internal data class RefreshedTokens(
    val accessToken: String,
    val refreshToken: String,
)
