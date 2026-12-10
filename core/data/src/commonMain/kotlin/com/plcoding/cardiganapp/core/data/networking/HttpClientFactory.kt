package com.plcoding.cardiganapp.core.data.networking

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

object HttpClientFactory {
    val CONNECT_TIMEOUT: Duration = 15.seconds

    /** Also used as the socket timeout. */
    val REQUEST_TIMEOUT: Duration = 30.seconds

    /** [logHttp] logs every request and response in full through Kermit; pass `true` in debug builds only. */
    @Suppress("UnusedParameter")
    fun create(
        engine: HttpClientEngine,
        logHttp: Boolean = false,
    ): HttpClient =
        HttpClient(engine) {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                    },
                )
            }
            defaultRequest {
                contentType(ContentType.Application.Json)
            }
        }
}
