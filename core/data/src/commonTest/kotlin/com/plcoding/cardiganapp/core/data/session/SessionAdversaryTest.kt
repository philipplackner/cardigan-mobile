package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.each
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.networking.get
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** The real session manager behind the real signed-in client, for cases the test plan left out. */
class SessionAdversaryTest {
    private val signedInAnn = SessionState.SignedIn(ANN_EMAIL)
    private val timeout = Result.Error(NetworkError(DataError.Network.REQUEST_TIMEOUT))

    private fun SessionHarness.signedInClient(): HttpClient =
        HttpClientFactory.create(backend.engine, accessTokens = tokens)

    private fun SessionHarness.authorizations(): List<String?> = backend.requests(ME).map { it.authorization }

    private fun errorType(result: Result<*, NetworkError>): DataError.Network? =
        (result as? Result.Error<NetworkError>)?.error?.type

    // adversary: mob-auth-connect specs/session-tokens > Waiting requests share one refresh; api-auth-tokens > Rejected refresh
    @Test
    fun waiting_requests_share_a_rejected_refresh() =
        sessionTest {
            val gate = CompletableDeferred<Unit>()
            backend.on(ME) { _, _ -> respondUnauthenticated() }
            backend.on(REFRESH) { _, _ ->
                gate.await()
                respondProblemCode(HttpStatusCode.Unauthorized, "INVALID_REFRESH_TOKEN")
            }
            signInAnn()
            val client = signedInClient()

            val calls = List(3) { async { client.get<CurrentUserDto>(ME) } }
            runCurrent()
            assertThat(backend.answeredCount(ME)).isEqualTo(3)
            gate.complete(Unit)
            val results = calls.awaitAll()
            advanceUntilIdle()

            assertThat(results.map(::errorType)).containsExactly(*Array(3) { DataError.Network.UNAUTHORIZED })
            assertThat(authorizations()).containsExactly("Bearer AT1", "Bearer AT1", "Bearer AT1")
            assertThat(backend.requests(REFRESH)).hasSize(1)
            assertThat(backend.requests(LOGOUT)).isEmpty()
            assertThat(state).isEqualTo(SessionState.SignedOut(SignOutReason.Expired))
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
        }

    // adversary: mob-auth-connect specs/session-tokens > An ended session leaves nothing behind
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun a_request_is_not_retried_for_the_user_who_logs_in_as_its_refresh_finishes() =
        sessionTest {
            backend.on(ME) { request, _ -> checkingToken(request, "BT1") { respondUser() } }
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            backend.on(LOGOUT) { _, _ -> respondNoContent() }
            signInAnn()
            val client = signedInClient()
            val gate = CompletableDeferred<Unit>()
            storage.saveGate = gate

            val annsCall = async { client.get<CurrentUserDto>(ME) }
            runCurrent()
            assertThat(backend.answeredCount(REFRESH)).isEqualTo(1)
            // Unconfined, so both finish before Ann's waiting request resumes.
            launch(UnconfinedTestDispatcher(coroutineContext[TestCoroutineScheduler])) {
                manager.logout()
                manager.start(bobSession)
            }
            gate.complete(Unit)
            advanceUntilIdle()

            assertThat(errorType(annsCall.await())).isEqualTo(DataError.Network.UNAUTHORIZED)
            assertThat(authorizations()).containsExactly("Bearer AT1")
            assertThat(state).isEqualTo(SessionState.SignedIn("bob@example.com"))
            assertThat(tokens.accessToken).isEqualTo("BT1")
            assertThat(storage.state).isEqualTo(bobStored)
        }

    // adversary: mob-auth-connect design.md §5 (one 30-second limit)
    @Test
    fun one_30_second_limit_covers_the_first_try_the_refresh_and_the_retry() =
        sessionTest {
            backend.on(ME) { _, number ->
                if (number == 1) {
                    delay(10.seconds)
                    respondUnauthenticated()
                } else {
                    delay(15.seconds)
                    respondUser()
                }
            }
            backend.on(REFRESH) { _, _ ->
                delay(10.seconds)
                respondTokens("AT2", "RT2")
            }
            signInAnn()
            val before = currentTime

            val result = signedInClient().get<CurrentUserDto>(ME)

            assertThat(result).isEqualTo(timeout)
            assertThat(currentTime - before).isEqualTo(30.seconds.inWholeMilliseconds)
            assertThat(authorizations()).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(state).isEqualTo(signedInAnn)
        }

    // adversary: mob-auth-connect design.md §5 (limit passes during the wait)
    @Test
    fun a_refresh_that_outlives_its_request_still_renews_the_session() =
        sessionTest {
            backend.on(ME) { request, number ->
                if (number == 1) delay(5.seconds)
                checkingToken(request, "AT2") { respondUser() }
            }
            backend.on(REFRESH) { _, _ ->
                delay(27.seconds)
                respondTokens("AT2", "RT2")
            }
            signInAnn()
            val client = signedInClient()

            assertThat(client.get<CurrentUserDto>(ME)).isEqualTo(timeout)
            advanceUntilIdle()
            assertThat(state).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStoredWith("RT2"))

            assertThat(client.get<CurrentUserDto>(ME)).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(authorizations()).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // adversary: mob-auth-connect main spec api-client > Longer limit for one call; design.md §5
    @Test
    fun a_longer_limit_for_one_call_also_applies_to_its_retry() =
        sessionTest {
            backend.on(ME) { request, number ->
                if (number == 2) delay(45.seconds)
                checkingToken(request, "AT2") { respondUser() }
            }
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            signInAnn()

            val result = signedInClient().get<CurrentUserDto>(ME, requestTimeout = 120.seconds)

            assertThat(result).isInstanceOf<Result.Success<CurrentUserDto>>()
        }

    // adversary: mob-auth-connect specs/session-tokens > The server is told about a logout once > Device first
    @Test
    fun a_logout_after_an_offline_start_clears_the_device_and_tells_the_server() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, _ -> throw noConnectionException() }
            backend.on(LOGOUT) { _, _ -> respondNoContent() }
            manager.restore()
            assertThat(state).isEqualTo(signedInAnn)

            manager.logout()
            advanceUntilIdle()

            assertThat(state).isEqualTo(SessionState.SignedOut(SignOutReason.LoggedOut))
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.sentRefreshTokens(LOGOUT)).containsExactly("RT1")
        }

    // adversary: mob-auth-connect specs/session-tokens > Waiting requests share one refresh and its result
    @Test
    fun many_parallel_requests_cause_one_refresh() =
        runTest {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val backend = FakeBackend()
            val storage = FakeSessionStorage()
            backend.on(ME) { request, _ -> checkingToken(request, "AT2") { respondUser() } }
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            val session = SessionParts(storage, SessionApi(HttpClientFactory.create(backend.engine)), scope)
            val manager = session.manager
            val client = HttpClientFactory.create(backend.engine, accessTokens = session.tokens)
            manager.start(annSession)

            val results =
                withContext(Dispatchers.Default) {
                    List(50) { async { client.get<CurrentUserDto>(ME) } }.awaitAll()
                }
            scope.cancel()

            assertThat(results).each { it.isInstanceOf<Result.Success<CurrentUserDto>>() }
            assertThat(backend.sentRefreshTokens(REFRESH)).containsExactly("RT1")
            assertThat(manager.state.value).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStoredWith("RT2"))
        }
}
