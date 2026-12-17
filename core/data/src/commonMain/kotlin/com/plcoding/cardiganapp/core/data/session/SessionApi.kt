package com.plcoding.cardiganapp.core.data.session

import com.plcoding.cardiganapp.core.data.generated.dto.AuthTokensDto
import com.plcoding.cardiganapp.core.data.generated.dto.LogoutRequest
import com.plcoding.cardiganapp.core.data.generated.dto.RefreshRequest
import com.plcoding.cardiganapp.core.data.networking.post
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient

/** The refresh and logout calls. [httpClient] is the public client, so a refresh can't wait for itself. */
internal class SessionApi(
    private val httpClient: HttpClient,
) {
    /** An answer without a refresh token breaks the contract and is a `SERIALIZATION` error. */
    suspend fun refresh(refreshToken: String): Result<RefreshedTokens, NetworkError> {
        val result =
            httpClient.post<RefreshRequest, AuthTokensDto>(
                route = "/auth/refresh",
                body = RefreshRequest(refreshToken = refreshToken, refreshTokenTransport = BODY_TRANSPORT),
            )
        return when (result) {
            is Result.Error -> result
            is Result.Success -> result.data.toRefreshedTokens()
        }
    }

    suspend fun logout(refreshToken: String): EmptyResult<NetworkError> =
        httpClient.post<LogoutRequest, Unit>(
            route = "/auth/logout",
            body = LogoutRequest(refreshToken = refreshToken, refreshTokenTransport = BODY_TRANSPORT),
        )

    private fun AuthTokensDto.toRefreshedTokens(): Result<RefreshedTokens, NetworkError> =
        when (val newRefreshToken = refreshToken) {
            null -> Result.Error(NetworkError(DataError.Network.SERIALIZATION))
            else -> Result.Success(RefreshedTokens(accessToken, newRefreshToken))
        }

    private companion object {
        const val BODY_TRANSPORT = "BODY"
    }
}

internal data class RefreshedTokens(
    val accessToken: String,
    val refreshToken: String,
)
