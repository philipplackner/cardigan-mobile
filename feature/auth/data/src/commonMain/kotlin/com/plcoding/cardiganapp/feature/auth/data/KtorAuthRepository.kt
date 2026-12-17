package com.plcoding.cardiganapp.feature.auth.data

import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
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
    ): EmptyResult<AuthError> = TODO()

    override suspend fun register(
        email: String,
        password: String,
    ): EmptyResult<AuthError> = TODO()
}
