package com.plcoding.cardiganapp.core.data.di

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.data.BuildKonfig
import com.plcoding.cardiganapp.core.data.networking.CapturingLogWriter
import com.plcoding.cardiganapp.core.data.networking.get
import com.plcoding.cardiganapp.core.data.session.FakeSessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.pluginOrNull
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class CoreDataModuleIntegrationTest {
    private data class Timeouts(
        val connectMillis: Long?,
        val requestMillis: Long?,
        val socketMillis: Long?,
    )

    private val logs = CapturingLogWriter()

    @BeforeTest
    fun setUp() {
        logs.install()
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
        logs.restore()
    }

    @Test
    fun http_client_from_koin_sends_requests_through_the_provided_engine_to_the_base_url() =
        runTest {
            val engine = MockEngine { respond(content = "", status = HttpStatusCode.NoContent) }
            val koin =
                startKoin {
                    modules(
                        coreDataModule(logHttp = false),
                        module {
                            single<HttpClientEngine> { engine }
                            single<SessionStorage> { FakeSessionStorage() }
                        },
                    )
                }.koin

            val result = koin.get<HttpClient>().get<Unit>("/ping")

            assertThat(result).isEqualTo(Result.Success(Unit))
            assertThat(engine.requestHistory.map { it.url.toString() })
                .containsExactly("${BuildKonfig.BASE_URL}/ping")
        }

    // tests.md: mob-auth-connect C40
    @Test
    fun the_public_client_has_the_same_configuration_as_the_signed_in_one() =
        runTest {
            listOf(true, false).forEach { logHttp ->
                val recorded = MutableStateFlow(emptyList<Pair<String, Timeouts>>())
                val engine =
                    MockEngine { request ->
                        val timeout = request.getCapabilityOrNull(HttpTimeoutCapability)
                        val timeouts =
                            Timeouts(
                                connectMillis = timeout?.connectTimeoutMillis,
                                requestMillis = timeout?.requestTimeoutMillis,
                                socketMillis = timeout?.socketTimeoutMillis,
                            )
                        recorded.update { it + (request.url.toString() to timeouts) }
                        respond(content = "", status = HttpStatusCode.NoContent)
                    }
                val koin =
                    startKoin {
                        modules(
                            coreDataModule(logHttp = logHttp),
                            module {
                                single<HttpClientEngine> { engine }
                                single<SessionStorage> { FakeSessionStorage() }
                            },
                        )
                    }.koin

                val client = koin.get<HttpClient>(PublicHttpClient)
                client.get<Unit>("/ping")

                assertThat(recorded.value, name = "logHttp $logHttp").containsExactly(
                    "${BuildKonfig.BASE_URL}/ping" to
                        Timeouts(connectMillis = 15_000, requestMillis = 30_000, socketMillis = 30_000),
                )
                assertThat(client.pluginOrNull(Logging) != null, name = "Logging installed").isEqualTo(logHttp)
                stopKoin()
            }
        }
}
