package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class HttpTimeoutTest {
    @Serializable
    private data class NameFixture(
        val name: String,
    )

    private data class Timeouts(
        val connectMillis: Long?,
        val requestMillis: Long?,
        val socketMillis: Long?,
    )

    // tests.md: mob-api-client C20
    @Test
    fun every_request_carries_the_shared_timeouts_and_a_per_call_limit_applies_to_that_call_only() =
        runTest {
            val recorded = mutableListOf<Timeouts>()
            val client =
                HttpClientFactory.create(
                    MockEngine { request ->
                        val timeout = request.getCapabilityOrNull(HttpTimeoutCapability)
                        recorded +=
                            Timeouts(
                                connectMillis = timeout?.connectTimeoutMillis,
                                requestMillis = timeout?.requestTimeoutMillis,
                                socketMillis = timeout?.socketTimeoutMillis,
                            )
                        respond(content = "", status = HttpStatusCode.NoContent)
                    },
                )
            val longer = 120.seconds

            client.get<Unit>("/a")
            client.get<Unit>("/a", requestTimeout = longer)
            client.post<NameFixture, Unit>("/a", NameFixture("x"), requestTimeout = longer)
            client.patch<NameFixture, Unit>("/a", NameFixture("x"), requestTimeout = longer)
            client.delete<Unit>("/a", requestTimeout = longer)
            client.get<Unit>("/a")

            assertThat(HttpClientFactory.CONNECT_TIMEOUT).isEqualTo(15.seconds)
            assertThat(HttpClientFactory.REQUEST_TIMEOUT).isEqualTo(30.seconds)
            val shared = Timeouts(connectMillis = 15_000, requestMillis = 30_000, socketMillis = 30_000)
            val overridden = Timeouts(connectMillis = 15_000, requestMillis = 120_000, socketMillis = 120_000)
            assertThat(recorded).containsExactly(shared, overridden, overridden, overridden, overridden, shared)
        }
}
