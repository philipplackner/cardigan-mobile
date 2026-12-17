package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.di.coreDataModule
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.generated.dto.LabelListDto
import com.plcoding.cardiganapp.core.data.networking.get
import com.plcoding.cardiganapp.core.data.networking.noConnectionException
import com.plcoding.cardiganapp.core.data.networking.with
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.fail
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The session and the signed-in client from [coreDataModule], in real time with a fake backend and storage. */
class SessionClientIntegrationTest {
    private val annStored = StoredSessionState.Found(StoredSession("RT1", "ann@example.com"))
    private val annSignedIn = SessionState.SignedIn("ann@example.com")
    private val unauthenticated = problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED")
    private val noConnection: MockRequestHandler = { throw noConnectionException() }
    private val firstTokens = tokens("AT2", "RT2")
    private val secondTokens = tokens("AT3", "RT3")

    private val log = CallLog()
    private val backend = RealTimeBackend(log)
    private val apps = mutableListOf<KoinApplication>()

    private val refreshTokensSent: List<String?>
        get() =
            backend.requestsTo(REFRESH).map {
                it.body
                    ?.get("refreshToken")
                    ?.jsonPrimitive
                    ?.contentOrNull
            }

    private fun authorizations(route: String) = backend.requestsTo(route).map { it.authorization }

    @AfterTest
    fun tearDown() {
        apps.forEach { it.close() }
        assertThat(backend.unexpected).isEmpty()
    }

    private fun realTimeTest(body: suspend CoroutineScope.() -> Unit): TestResult =
        runTest { withContext(Dispatchers.Default, body) }

    private fun app(storage: SessionStorage): KoinApplication =
        koinApplication {
            modules(
                coreDataModule(logHttp = false),
                module {
                    single<HttpClientEngine> { backend.engine }
                    single<SessionStorage> { storage }
                },
            )
        }.also { apps += it }

    private suspend fun signedIn(storage: SessionStorage): Koin {
        val koin = app(storage).koin
        assertThat(koin.get<SessionStarter>().start(NewSession("AT1", "RT1", "ann@example.com")))
            .isEqualTo(Result.Success(Unit))
        return koin
    }

    private val Koin.session: SessionManager get() = get()

    private suspend fun Koin.loadUser(): Result<CurrentUserDto, NetworkError> =
        get<HttpClient>().get<CurrentUserDto>("/users/me")

    private suspend fun Koin.loadLabels(): Result<LabelListDto, NetworkError> =
        get<HttpClient>().get<LabelListDto>("/labels")

    private suspend fun awaitTrue(
        what: String,
        condition: () -> Boolean,
    ) {
        withTimeoutOrNull(5.seconds) {
            while (!condition()) delay(10.milliseconds)
            true
        } ?: fail("Timed out waiting for: $what")
    }

    private suspend fun awaitArrived(
        route: String,
        count: Int = 1,
    ) = awaitTrue("$count requests to $route") { backend.requestsTo(route).size >= count }

    private suspend fun awaitRequestsSettled() {
        do {
            val count = backend.requests.size
            delay(500.milliseconds)
        } while (backend.requests.size != count)
    }

    private fun assertSucceeded(result: Result<*, NetworkError>) = assertThat(result).isInstanceOf<Result.Success<*>>()

    private fun errorOf(result: Result<*, NetworkError>): NetworkError? = (result as? Result.Error)?.error

    private fun assertUnauthenticated(result: Result<*, NetworkError>) {
        assertThat(errorOf(result)?.type).isEqualTo(DataError.Network.UNAUTHORIZED)
        assertThat(errorOf(result)?.problem?.code).isEqualTo(ApiErrorCode.UNAUTHENTICATED)
    }

    // tests.md: mob-auth-connect A16
    @Test
    fun the_start_after_an_unreadable_session_is_a_plain_one() =
        realTimeTest {
            val storage = FakeSessionStorage(StoredSessionState.Unreadable)
            val firstApp = app(storage)
            val first = firstApp.koin.session
            first.restore()
            assertThat(first.state.value).isEqualTo(SessionState.SignedOut(SignOutReason.Expired))
            firstApp.close()

            val second = app(storage).koin.session
            second.restore()

            assertThat(second.state.value).isEqualTo(SessionState.SignedOut(SignOutReason.NoSession))
            awaitRequestsSettled()
            assertThat(backend.requests).isEmpty()
        }

    // tests.md: mob-auth-connect A17
    @Test
    fun a_refresh_saves_the_new_token_before_the_request_is_retried_with_it() =
        realTimeTest {
            val storage = FakeSessionStorage(log = log)
            val koin = signedIn(storage)
            val before = log.entries.size
            backend.validToken = "AT2"
            backend.answer(REFRESH, firstTokens)

            assertSucceeded(koin.loadUser())

            assertThat(log.entries.drop(before)).containsExactly(
                "$ME Bearer AT1",
                "$REFRESH null",
                "save RT2",
                "$ME Bearer AT2",
            )
            assertThat(storage.state)
                .isEqualTo(StoredSessionState.Found(StoredSession("RT2", "ann@example.com")))
            assertThat(backend.requestsTo(REFRESH).map { it.body }).containsExactly(
                buildJsonObject {
                    put("refreshToken", "RT1")
                    put("refreshTokenTransport", "BODY")
                },
            )
        }

    // tests.md: mob-auth-connect A18
    @Test
    fun a_passed_expiry_time_does_not_cause_a_refresh() =
        realTimeTest {
            val expired =
                authTokensJson("not-a-jwt", "RT2").with("accessTokenExpiresAt", JsonPrimitive("2020-01-01T00:00:00Z"))
            backend.answer(REFRESH, { respond(expired.toString(), HttpStatusCode.OK, jsonHeaders) })
            backend.validToken = "not-a-jwt"
            val koin = app(FakeSessionStorage(annStored)).koin

            koin.session.restore()
            assertSucceeded(koin.loadUser())
            assertSucceeded(koin.loadUser())

            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(1)
        }

    // tests.md: mob-auth-connect A19
    @Test
    fun the_first_401_after_an_offline_start_refreshes_and_retries() =
        realTimeTest {
            backend.answer(REFRESH, noConnection, firstTokens)
            backend.validToken = "AT2"
            val storage = FakeSessionStorage(annStored)
            val koin = app(storage).koin

            koin.session.restore()
            assertThat(koin.session.state.value).isEqualTo(annSignedIn)
            assertThat(storage.state).isEqualTo(annStored)

            assertSucceeded(koin.loadUser())
            assertThat(authorizations(ME)).containsExactly(null, "Bearer AT2")
            assertThat(refreshTokensSent).containsExactly("RT1", "RT1")
        }

    // tests.md: mob-auth-connect A20
    @Test
    fun two_requests_that_expire_together_share_one_refresh() =
        realTimeTest {
            val gate = Gate()
            backend.answer(REFRESH, firstTokens.behind(gate))
            backend.validToken = "AT2"
            val koin = signedIn(FakeSessionStorage())

            val calls = List(2) { async { koin.loadUser() } }
            awaitTrue("both 401s") { backend.answeredCount(ME) == 2 }
            gate.open()

            calls.awaitAll().forEach { assertSucceeded(it) }
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(1)
            assertThat(authorizations(ME).count { it == "Bearer AT2" }).isEqualTo(2)
        }

    // tests.md: mob-auth-connect A21
    @Test
    fun three_waiting_requests_share_one_failed_refresh() =
        realTimeTest {
            val gate = Gate()
            val failed = noConnection.behind(gate)
            // More answers than expected, so a second refresh fails the count and not the fake.
            backend.answer(REFRESH, failed, failed, failed)
            val storage = FakeSessionStorage()
            val koin = signedIn(storage)

            val calls = List(3) { async { koin.loadUser() } }
            awaitTrue("all three 401s") { backend.answeredCount(ME) == 3 }
            delay(500.milliseconds)
            gate.open()

            val noInternet = Result.Error(NetworkError(DataError.Network.NO_INTERNET))
            assertThat(calls.awaitAll()).containsExactly(noInternet, noInternet, noInternet)
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(1)
            assertThat(backend.requestsTo(ME).size).isEqualTo(3)
            assertThat(koin.session.state.value).isEqualTo(annSignedIn)
            assertThat(storage.state).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect A22
    @Test
    fun a_late_401_uses_the_token_of_the_finished_refresh() =
        realTimeTest {
            val gate = Gate()
            backend.answer(LABELS, unauthenticated.behind(gate))
            backend.answer(REFRESH, firstTokens)
            backend.validToken = "AT2"
            val koin = signedIn(FakeSessionStorage())

            val late = async { koin.loadLabels() }
            awaitArrived(LABELS)
            assertSucceeded(koin.loadUser())
            gate.open()

            assertSucceeded(late.await())
            assertThat(authorizations(LABELS)).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(1)
        }

    // tests.md: mob-auth-connect A23
    @Test
    fun a_request_after_a_failed_refresh_tries_again() =
        realTimeTest {
            backend.answer(REFRESH, emptyAnswer(HttpStatusCode.ServiceUnavailable), firstTokens)
            backend.validToken = "AT2"
            val koin = signedIn(FakeSessionStorage())

            val first = koin.loadUser()
            val second = koin.loadUser()

            assertThat(errorOf(first)?.type).isEqualTo(DataError.Network.SERVICE_UNAVAILABLE)
            assertSucceeded(second)
            assertThat(refreshTokensSent).containsExactly("RT1", "RT1")
        }

    // tests.md: mob-auth-connect A24
    @Test
    fun a_cancelled_request_does_not_stop_its_refresh() =
        realTimeTest {
            val gate = Gate()
            backend.answer(REFRESH, firstTokens.behind(gate))
            backend.validToken = "AT2"
            val storage = FakeSessionStorage()
            val koin = signedIn(storage)
            val refreshed = StoredSessionState.Found(StoredSession("RT2", "ann@example.com"))

            val call = launch { koin.loadUser() }
            awaitArrived(REFRESH)
            call.cancelAndJoin()
            gate.open()
            awaitTrue("RT2 is stored") { storage.state == refreshed }
            val before = backend.requestsTo(ME).size
            assertSucceeded(koin.loadUser())

            assertThat(storage.state).isEqualTo(refreshed)
            assertThat(authorizations(ME).drop(before)).containsExactly("Bearer AT2")
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(1)
        }

    // tests.md: mob-auth-connect A25
    @Test
    fun a_401_of_the_previous_users_request_does_not_touch_the_next_user() =
        realTimeTest {
            val gate = Gate()
            backend.answer(ME, unauthenticated.behind(gate))
            backend.answer(LOGOUT, emptyAnswer(HttpStatusCode.NoContent))
            val storage = FakeSessionStorage()
            val koin = signedIn(storage)

            val annsCall = async { koin.loadUser() }
            awaitArrived(ME)
            koin.session.logout()
            assertThat(koin.get<SessionStarter>().start(NewSession("BT1", "BR1", "bob@example.com")))
                .isEqualTo(Result.Success(Unit))
            gate.open()

            assertThat(errorOf(annsCall.await())?.type).isEqualTo(DataError.Network.UNAUTHORIZED)
            awaitRequestsSettled()
            assertThat(authorizations(ME)).containsExactly("Bearer AT1")
            assertThat(backend.requestsTo(REFRESH)).isEmpty()
            assertThat(koin.session.state.value).isEqualTo(SessionState.SignedIn("bob@example.com"))
            assertThat(storage.state).isEqualTo(StoredSessionState.Found(StoredSession("BR1", "bob@example.com")))
        }

    // tests.md: mob-auth-connect A27
    @Test
    fun an_old_401_during_a_newer_refresh_waits_for_that_refresh() =
        realTimeTest {
            val refreshGate = Gate()
            val lateGate = Gate()
            backend.answer(REFRESH, firstTokens, secondTokens.behind(refreshGate))
            backend.answer(LABELS, unauthenticated.behind(lateGate))
            val storage = FakeSessionStorage()
            val koin = signedIn(storage)

            val late = async { koin.loadLabels() }
            awaitArrived(LABELS)
            backend.validToken = "AT2"
            assertSucceeded(koin.loadUser())
            backend.validToken = "AT3"
            val current = async { koin.loadUser() }
            awaitArrived(REFRESH, count = 2)
            lateGate.open()
            delay(500.milliseconds)
            assertThat(authorizations(LABELS)).containsExactly("Bearer AT1")

            refreshGate.open()

            assertSucceeded(late.await())
            assertSucceeded(current.await())
            assertThat(authorizations(LABELS)).containsExactly("Bearer AT1", "Bearer AT3")
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(2)
            assertThat(koin.session.state.value).isEqualTo(annSignedIn)
            assertThat(storage.state).isEqualTo(StoredSessionState.Found(StoredSession("RT3", "ann@example.com")))
        }

    // tests.md: mob-auth-connect A28
    @Test
    fun a_second_401_for_a_replaced_token_fails_only_that_request() =
        realTimeTest {
            val gate = Gate()
            val ok: MockRequestHandler = { respond(labelListJson.toString(), HttpStatusCode.OK, jsonHeaders) }
            backend.answer(LABELS, unauthenticated, unauthenticated.behind(gate), ok)
            backend.answer(REFRESH, firstTokens, secondTokens)
            backend.validToken = "AT3"
            val storage = FakeSessionStorage()
            val koin = signedIn(storage)

            val retried = async { koin.loadLabels() }
            awaitArrived(LABELS, count = 2)
            assertSucceeded(koin.loadUser())
            gate.open()
            val result = retried.await()
            awaitRequestsSettled()
            val before = backend.requestsTo(ME).size
            assertSucceeded(koin.loadUser())

            assertUnauthenticated(result)
            assertThat(authorizations(LABELS)).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(koin.session.state.value).isEqualTo(annSignedIn)
            assertThat(storage.state).isEqualTo(StoredSessionState.Found(StoredSession("RT3", "ann@example.com")))
            assertThat(authorizations(ME).drop(before)).containsExactly("Bearer AT3")
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(2)
            assertThat(backend.requestsTo(LOGOUT)).isEmpty()
        }

    // tests.md: mob-auth-connect A29
    @Test
    fun a_second_401_during_a_newer_refresh_fails_only_that_request() =
        realTimeTest {
            val retryGate = Gate()
            val refreshGate = Gate()
            val ok: MockRequestHandler = { respond(labelListJson.toString(), HttpStatusCode.OK, jsonHeaders) }
            backend.answer(LABELS, unauthenticated, unauthenticated.behind(retryGate), ok)
            backend.answer(REFRESH, firstTokens, secondTokens.behind(refreshGate))
            backend.validToken = "AT3"
            val storage = FakeSessionStorage()
            val koin = signedIn(storage)

            val retried = async { koin.loadLabels() }
            awaitArrived(LABELS, count = 2)
            val current = async { koin.loadUser() }
            awaitArrived(REFRESH, count = 2)
            retryGate.open()
            assertUnauthenticated(retried.await())
            assertThat(koin.session.state.value).isEqualTo(annSignedIn)

            refreshGate.open()
            assertSucceeded(current.await())
            awaitRequestsSettled()

            assertThat(authorizations(ME).last()).isEqualTo("Bearer AT3")
            assertThat(koin.session.state.value).isEqualTo(annSignedIn)
            assertThat(storage.state).isEqualTo(StoredSessionState.Found(StoredSession("RT3", "ann@example.com")))
            assertThat(backend.requestsTo(LABELS).size).isEqualTo(2)
            assertThat(backend.requestsTo(REFRESH).size).isEqualTo(2)
            assertThat(backend.requestsTo(LOGOUT)).isEmpty()
        }

    private companion object {
        const val ME = "GET /users/me"
        const val LABELS = "GET /labels"
        const val REFRESH = "POST /auth/refresh"
        const val LOGOUT = "POST /auth/logout"
    }
}
