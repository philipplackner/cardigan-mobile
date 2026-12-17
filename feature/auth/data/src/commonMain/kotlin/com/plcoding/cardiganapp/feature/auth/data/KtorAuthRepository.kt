package com.plcoding.cardiganapp.feature.auth.data

import com.plcoding.cardiganapp.core.data.generated.dto.AuthSessionDto
import com.plcoding.cardiganapp.core.data.generated.dto.LoginRequest
import com.plcoding.cardiganapp.core.data.generated.dto.RegisterRequest
import com.plcoding.cardiganapp.core.data.networking.post
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import io.ktor.client.HttpClient

/** Logs in and registers against the backend. [httpClient] is the public client, which sends no access token. */
class KtorAuthRepository(
    private val httpClient: HttpClient,
    private val sessionStarter: SessionStarter,
) : AuthRepository {
    override suspend fun login(
        email: String,
        password: String,
    ): EmptyResult<AuthError> =
        startSession(
            httpClient.post<LoginRequest, AuthSessionDto>(
                route = "/auth/login",
                body = LoginRequest(email = email, password = password, refreshTokenTransport = BODY_TRANSPORT),
            ),
        )

    override suspend fun register(
        email: String,
        password: String,
    ): EmptyResult<AuthError> =
        startSession(
            httpClient.post<RegisterRequest, AuthSessionDto>(
                route = "/auth/register",
                body = RegisterRequest(email = email, password = password, refreshTokenTransport = BODY_TRANSPORT),
            ),
        )

    private suspend fun startSession(answer: Result<AuthSessionDto, NetworkError>): EmptyResult<AuthError> =
        when (answer) {
            is Result.Error -> Result.Error(answer.error.toAuthError())
            is Result.Success -> startSession(answer.data)
        }

    private suspend fun startSession(dto: AuthSessionDto): EmptyResult<AuthError> {
        val refreshToken = dto.refreshToken ?: return Result.Error(AuthError.Unavailable)
        val started = sessionStarter.start(NewSession(dto.accessToken, refreshToken, dto.user.email))
        return when (started) {
            is Result.Error -> Result.Error(AuthError.Unavailable)
            is Result.Success -> started
        }
    }

    private companion object {
        const val BODY_TRANSPORT = "BODY"
    }
}
