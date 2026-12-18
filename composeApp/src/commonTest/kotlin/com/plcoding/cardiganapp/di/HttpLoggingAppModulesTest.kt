package com.plcoding.cardiganapp.di

import assertk.assertThat
import assertk.assertions.any
import assertk.assertions.contains
import assertk.assertions.doesNotContain
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.plcoding.cardiganapp.core.data.networking.constructRoute
import com.plcoding.cardiganapp.core.data.networking.post
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.fakes.FakeSessionStorage
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.pluginOrNull
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** HTTP logging through the Koin `HttpClient` of [appModules], switched by the build type. */
@OptIn(ExperimentalAtomicApi::class)
class HttpLoggingAppModulesTest {
    @Serializable
    private data class LabelFixture(
        val name: String,
        val color: String,
    )

    @Serializable
    private data class LabelResponseFixture(
        val id: String,
        val name: String,
        val color: String,
    )

    private data class Entry(
        val tag: String,
        val message: String,
    )

    private val recorded = AtomicReference(emptyList<Entry>())
    private var savedWriters: List<LogWriter> = emptyList()
    private val apps = mutableListOf<KoinApplication>()

    private val capturingWriter =
        object : LogWriter() {
            override fun log(
                severity: Severity,
                message: String,
                tag: String,
                throwable: Throwable?,
            ) {
                val entry = Entry(tag, message)
                while (true) {
                    val current = recorded.load()
                    if (recorded.compareAndSet(current, current + entry)) return
                }
            }
        }

    private val entries get() = recorded.load()
    private val messages get() = entries.map { it.message }
    private val lines get() = messages.flatMap { it.lines() }

    private val responseId = "5d7f9b1c-3e2a-4c6d-8f0a-1b3c5d7e9f2a"

    private val engine =
        MockEngine {
            respond(
                content = """{"id":"$responseId","name":"Bug","color":"AMBER"}""",
                status = HttpStatusCode.Created,
                headers =
                    headersOf(
                        HttpHeaders.ContentType to
                            listOf(
                                ContentType.Application.Json
                                    .toString(),
                            ),
                        "X-Request-Id" to listOf("req-7f3a"),
                    ),
            )
        }

    @BeforeTest
    fun setUp() {
        savedWriters = Logger.config.logWriterList
        Logger.setLogWriters(capturingWriter)
    }

    @AfterTest
    fun tearDown() {
        apps.forEach { it.close() }
        Logger.setLogWriters(savedWriters)
    }

    private fun httpClient(isDebug: Boolean): HttpClient =
        koinApplication {
            modules(
                appModules(isDebug = isDebug) +
                    module {
                        single<HttpClientEngine> { engine }
                        single<SessionStorage> { FakeSessionStorage() }
                    },
            )
        }.also { apps += it }
            .koin
            .get()

    private suspend fun HttpClient.postLabel() =
        post<LabelFixture, LabelResponseFixture>("/labels", LabelFixture(name = "Bug", color = "AMBER"))

    // Ktor may write the response part of the log after the call has returned, so wait in real time.
    private suspend fun awaitLogged(vararg parts: String) {
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(5.seconds) {
                while (!parts.all { part -> messages.any { part in it } }) delay(10.milliseconds)
            }
        }
    }

    private suspend fun awaitQuiet() {
        withContext(Dispatchers.Default) {
            var count = -1
            withTimeoutOrNull(2.seconds) {
                while (entries.size != count) {
                    count = entries.size
                    delay(200.milliseconds)
                }
            }
        }
    }

    // tests.md: mob-api-client A18
    @Test
    fun a_debug_build_logs_request_and_response() =
        runTest {
            val client = httpClient(isDebug = true)

            client.postLabel()
            awaitLogged("req-7f3a", responseId)

            val text = messages.joinToString("\n")
            assertThat(text).contains("POST")
            assertThat(text).contains(constructRoute("/labels"))
            assertThat(lines).any {
                it.contains(HttpHeaders.ContentType)
                it.contains("application/json")
            }
            assertThat(text).contains("\"color\":\"AMBER\"")
            assertThat(text).contains("201")
            assertThat(lines).any {
                it.contains("X-Request-Id")
                it.contains("req-7f3a")
            }
            assertThat(text).contains(responseId)
            assertThat(client.pluginOrNull(Logging)).isNotNull()
        }

    // tests.md: mob-api-client A19
    @Test
    fun a_release_build_logs_nothing_about_http() =
        runTest {
            val client = httpClient(isDebug = false)

            client.postLabel()
            awaitQuiet()

            messages.forEach { message ->
                assertThat(message).doesNotContain("/labels")
                assertThat(message).doesNotContain("AMBER")
                assertThat(message).doesNotContain("req-7f3a")
                assertThat(message).doesNotContain(responseId)
            }
            assertThat(entries.map { it.tag }).doesNotContain("HTTP")
            assertThat(client.pluginOrNull(Logging)).isNull()
        }
}
