package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.session.FakeAccessTokens
import com.plcoding.cardiganapp.core.data.session.FakeBackend
import com.plcoding.cardiganapp.core.data.session.ME
import com.plcoding.cardiganapp.core.data.session.checkingToken
import com.plcoding.cardiganapp.core.data.session.refreshToAt2
import com.plcoding.cardiganapp.core.data.session.respondUser
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class SessionLoggingAdversaryTest {
    private val logs = CapturingLogWriter()

    @BeforeTest
    fun setUp() {
        logs.install()
    }

    @AfterTest
    fun tearDown() {
        logs.restore()
    }

    // adversary: mob-auth-connect main spec api-client > HTTP traffic is logged only in debug builds
    @Test
    fun debug_logging_shows_the_rejected_request_and_its_retry_with_their_tokens() =
        runTest {
            val backend = FakeBackend()
            backend.on(ME) { request, _ -> checkingToken(request, "AT2") { respondUser() } }
            val client =
                HttpClientFactory.create(
                    backend.engine,
                    logHttp = true,
                    accessTokens = FakeAccessTokens(refreshToAt2),
                )

            val result = client.get<CurrentUserDto>(ME)
            val parts = arrayOf("Bearer AT1", "UNAUTHENTICATED", "Bearer AT2", "ann@example.com")
            logs.awaitText(*parts)

            assertThat(result).isInstanceOf<Result.Success<CurrentUserDto>>()
            parts.forEach { assertThat(logs.text).contains(it) }
        }
}
