package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.each
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isNull
import assertk.assertions.prop
import co.touchlab.kermit.Severity
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class HttpLoggingTest {
    @Serializable
    private data class PasswordFixture(
        val password: String,
    )

    private val logs = CapturingLogWriter()

    @BeforeTest
    fun setUp() {
        logs.install()
    }

    @AfterTest
    fun tearDown() {
        logs.restore()
    }

    // tests.md: mob-api-client C21
    @Test
    fun debug_logging_is_not_redacted() =
        runTest {
            val client =
                HttpClientFactory.create(
                    MockEngine {
                        respond(
                            content = "",
                            status = HttpStatusCode.NoContent,
                            headers = headersOf(HttpHeaders.SetCookie, "rt=secret-rt"),
                        )
                    },
                    logHttp = true,
                )

            client.post(constructRoute("/auth/login")) {
                header(HttpHeaders.Authorization, "Bearer tok-123")
                setBody(PasswordFixture(password = "hunter2"))
            }
            logs.awaitText("Bearer tok-123", "hunter2", "secret-rt")

            assertThat(logs.text).contains("Bearer tok-123")
            assertThat(logs.text).contains("hunter2")
            assertThat(logs.text).contains("secret-rt")
        }

    // tests.md: mob-api-client C22
    @Test
    fun http_log_lines_go_to_kermit_with_tag_http_at_debug_severity() =
        runTest {
            val client =
                HttpClientFactory.create(
                    MockEngine { respond(content = "", status = HttpStatusCode.NoContent) },
                    logHttp = true,
                )

            client.get<Unit>("/ping")
            logs.awaitQuiet()

            assertThat(logs.entries).isNotEmpty()
            assertThat(logs.entries).each {
                it.prop(LogEntry::tag).isEqualTo("HTTP")
                it.prop(LogEntry::severity).isEqualTo(Severity.Debug)
            }
        }

    // tests.md: mob-api-client C23
    @Test
    fun the_factory_logs_nothing_by_default() =
        runTest {
            val client =
                HttpClientFactory.create(
                    MockEngine { respond(content = "", status = HttpStatusCode.NoContent) },
                )

            client.post<PasswordFixture, Unit>("/auth/login", PasswordFixture(password = "hunter2"))
            logs.awaitQuiet()

            assertThat(logs.entries).isEmpty()
            assertThat(client.pluginOrNull(Logging)).isNull()
        }
}
