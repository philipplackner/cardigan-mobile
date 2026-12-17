package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.session.DefaultSessionManager
import com.plcoding.cardiganapp.core.data.session.FakeAccessTokens
import com.plcoding.cardiganapp.core.data.session.FakeAuthBackend
import com.plcoding.cardiganapp.core.data.session.FakeSessionStorage
import com.plcoding.cardiganapp.core.data.session.Gate
import com.plcoding.cardiganapp.core.data.session.RefreshOutcome
import com.plcoding.cardiganapp.core.data.session.SessionApi
import com.plcoding.cardiganapp.core.data.session.behind
import com.plcoding.cardiganapp.core.data.session.problem
import com.plcoding.cardiganapp.core.data.session.testTimeEngine
import com.plcoding.cardiganapp.core.data.session.tokens
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.engine.mock.MockEngine
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/** The signed-in client with a session that ends or changes while a request waits. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionChangeDuringRequestTest {
    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind > Next user logs in
    @Test
    fun a_request_waiting_for_a_refresh_is_not_retried_for_the_next_user() =
        runTest {
            withAnnSignedIn {
                val gate = Gate()
                backend.refreshAnswers = listOf(tokens("AT2", "RT2").behind(gate))
                val annsCall = async { client.get<CurrentUserDto>("/users/me") }
                runCurrent()
                assertThat(gate.isReached).isTrue()

                manager.logout()
                assertThat(manager.start(NewSession("BT1", "BR1", "bob@example.com"))).isEqualTo(Result.Success(Unit))
                gate.open()
                advanceUntilIdle()

                assertThat(annsCall.await()).isEqualTo(unauthenticatedError)
                assertThat(engine.authorizations()).containsExactly("Bearer AT1")
                assertThat(manager.state.value).isEqualTo(SessionState.SignedIn("bob@example.com"))
                assertThat(manager.accessToken).isEqualTo("BT1")
                assertThat(storage.state)
                    .isEqualTo(StoredSessionState.Found(StoredSession("BR1", "bob@example.com")))
            }
        }

    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind > Next user logs in
    @Test
    fun a_request_is_not_retried_when_the_next_user_logs_in_right_after_the_refresh() =
        runTest {
            val engine = testTimeEngine(testScheduler, unauthenticated)
            val accessTokens = FakeAccessTokens(sessionId = 7, accessToken = "AT1")
            accessTokens.onRefresh = {
                if (sessionId == 7L) {
                    sessionId = 8
                    accessToken = "BT1"
                    RefreshOutcome.Ready
                } else {
                    RefreshOutcome.SessionEnded
                }
            }

            val result =
                HttpClientFactory.create(engine, accessTokens = accessTokens).get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(unauthenticatedError)
            assertThat(engine.authorizations()).containsExactly("Bearer AT1")
            assertThat(accessTokens.rejectedRetries).isEmpty()
        }

    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind > Screen left while the session ends
    @Test
    fun a_second_401_clears_the_session_whether_the_caller_stays_or_leaves() =
        runTest {
            listOf(false, true).forEach { leaves ->
                withAnnSignedIn {
                    backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                    val clearGate = Gate()
                    storage.clearGate = clearGate
                    val call = async { client.get<CurrentUserDto>("/users/me") }
                    runCurrent()
                    assertThat(clearGate.isReached, "leaves = $leaves").isTrue()

                    if (leaves) call.cancel()
                    clearGate.open()
                    advanceUntilIdle()

                    if (!leaves) assertThat(call.await()).isEqualTo(unauthenticatedError)
                    assertThat(manager.state.value, "leaves = $leaves")
                        .isEqualTo(SessionState.SignedOut(SignOutReason.Expired))
                    assertThat(storage.state, "leaves = $leaves").isEqualTo(StoredSessionState.None)
                    assertThat(engine.authorizations(), "leaves = $leaves")
                        .containsExactly("Bearer AT1", "Bearer AT2")
                    assertThat(backend.refreshes.size, "leaves = $leaves").isEqualTo(1)
                }
            }
        }

    private val unauthenticated = problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED")
    private val unauthenticatedError =
        Result.Error(
            NetworkError(DataError.Network.UNAUTHORIZED, ApiProblem(ApiErrorCode.UNAUTHENTICATED, emptyList())),
        )

    private fun MockEngine.authorizations(): List<String?> =
        requestHistory.map { request -> request.headers[HttpHeaders.Authorization] }

    /** Every protected request of [client] gets a 401. */
    private inner class Setup(
        testScope: TestScope,
    ) {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScope.testScheduler))
        val storage = FakeSessionStorage()
        val backend = FakeAuthBackend(testScope.testScheduler)
        val manager = DefaultSessionManager(storage, SessionApi(HttpClientFactory.create(backend.engine)), scope)
        val engine = testTimeEngine(testScope.testScheduler, unauthenticated)
        val client = HttpClientFactory.create(engine, accessTokens = manager)
    }

    private suspend fun TestScope.withAnnSignedIn(block: suspend Setup.() -> Unit) {
        val setup = Setup(this)
        try {
            assertThat(setup.manager.start(NewSession("AT1", "RT1", "ann@example.com")))
                .isEqualTo(Result.Success(Unit))
            setup.block()
            assertThat(setup.backend.unexpected, "unexpected requests").isEmpty()
        } finally {
            setup.scope.cancel()
        }
    }
}
