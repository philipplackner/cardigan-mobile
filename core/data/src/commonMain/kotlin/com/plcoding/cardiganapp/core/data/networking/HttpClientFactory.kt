package com.plcoding.cardiganapp.core.data.networking

import com.plcoding.cardiganapp.core.data.session.AccessTokens
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

object HttpClientFactory {
    val CONNECT_TIMEOUT: Duration = 15.seconds

    /** Also used as the socket timeout. */
    val REQUEST_TIMEOUT: Duration = 30.seconds

    /** [logHttp] logs every request and response in full through Kermit; pass `true` in debug builds only. */
    fun create(
        engine: HttpClientEngine,
        logHttp: Boolean = false,
    ): HttpClient = create(engine, logHttp, accessTokens = null)

    /** With [accessTokens] the client sends the session's access token and refreshes it once after a 401. */
    internal fun create(
        engine: HttpClientEngine,
        logHttp: Boolean = false,
        accessTokens: AccessTokens?,
    ): HttpClient =
        HttpClient(engine) {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT.inWholeMilliseconds
                requestTimeoutMillis = REQUEST_TIMEOUT.inWholeMilliseconds
                socketTimeoutMillis = REQUEST_TIMEOUT.inWholeMilliseconds
            }
            install(ContentNegotiation) {
                json(apiJson)
            }
            if (logHttp) {
                install(Logging) {
                    level = LogLevel.ALL
                    logger = KermitHttpLogger
                }
            }
            if (accessTokens != null) installSessionAuth(accessTokens)
            defaultRequest {
                contentType(ContentType.Application.Json)
            }
        }
}
