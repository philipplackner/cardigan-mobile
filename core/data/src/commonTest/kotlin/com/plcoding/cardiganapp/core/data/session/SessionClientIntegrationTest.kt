package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.each
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.di.coreDataModule
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.generated.dto.LabelListDto
import com.plcoding.cardiganapp.core.data.networking.get
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Session and signed-in client together, through the Koin bindings of [coreDataModule]. The app's
 * scope runs in real time, so effects in the background are waited for.
 */
class SessionClientIntegrationTest {
    private val labels = "/labels"
    private val ann = NewSession(accessToken = "AT1", refreshToken = "RT1", email = "ann@example.com")
    private val signedInAnn = SessionState.SignedIn("ann@example.com")
    private val unauthenticated =
        Result.Error(
            NetworkError(DataError.Network.UNAUTHORIZED, ApiProblem(ApiErrorCode.UNAUTHENTICATED, emptyList())),
        )
    private val apps = mutableListOf<KoinApplication>()
    private val events = EventLog()
    private val backend = FakeBackend(events)
    private lateinit var storage: FakeSessionStorage

    @Volatile
    private var validToken: String? = null

    @AfterTest
    fun tearDown() {
        apps.forEach { it.close() }
        backend.assertNoUnexpectedRequests()
    }

    private fun startKoin(stored: StoredSessionState = StoredSessionState.None): Koin {
        storage = FakeSessionStorage(stored, events)
        backend.on(ME) { request, _ -> checkingToken(request, validToken) { respondUser() } }
        return koinWithStorage()
    }

    private fun koinWithStorage(): Koin =
        koinApplication {
            modules(
                coreDataModule(logHttp = false),
                module {
                    single<HttpClientEngine> { backend.engine }
                    single<SessionStorage> { storage }
                },
            )
        }.also { apps += it }.koin

    private suspend fun signedIn(): Koin =
        startKoin().also {
            assertThat(it.get<SessionStarter>().start(ann), name = "sign-in").isEqualTo(Result.Success(Unit))
        }

    private val Koin.sessionState: SessionState get() = get<SessionManager>().state.value

    private suspend fun Koin.getMe(): Result<CurrentUserDto, NetworkError> = get<HttpClient>().get(ME)

    private suspend fun Koin.getLabels(): Result<LabelListDto, NetworkError> = get<HttpClient>().get(labels)

    private fun answerRefreshWith(vararg tokens: Pair<String, String>) =
        backend.on(REFRESH) { _, number ->
            tokens[number - 1].let { (access, refresh) ->
                respondTokens(access, refresh)
            }
        }

    private fun answerFirstLabelsWith401After(gate: CompletableDeferred<Unit>) =
        backend.on(labels) { request, number ->
            if (number == 1) {
                gate.await()
                respondUnauthenticated()
            } else {
                checkingToken(request, validToken) { respondJson("""{"labels":[]}""") }
            }
        }

    private fun answerTwoLabelsWith401(secondAnswerGate: CompletableDeferred<Unit>) =
        backend.on(labels) { _, number ->
            if (number == 2) secondAnswerGate.await()
            if (number <= 2) respondUnauthenticated() else respondJson("""{"labels":[]}""")
        }

    private fun authorizations(path: String): List<String?> = backend.requests(path).map { it.authorization }

    private suspend fun awaitUntil(
        what: String,
        check: () -> Boolean,
    ) {
        val reached =
            withContext(Dispatchers.Default) {
                withTimeoutOrNull(5.seconds) {
                    while (!check()) delay(10.milliseconds)
                    true
                }
            }
        assertThat(reached, name = what).isEqualTo(true)
    }

    private suspend fun waitInRealTime(milliseconds: Int) =
        withContext(Dispatchers.Default) { delay(milliseconds.milliseconds) }

    private suspend fun awaitNoMoreEvents() {
        var count = -1
        while (events.all.size != count) {
            count = events.all.size
            waitInRealTime(300)
        }
    }

    // tests.md: mob-auth-connect A16
    @Test
    fun the_start_after_an_unreadable_session_is_a_plain_one() =
        runTest {
            val first = startKoin(StoredSessionState.Unreadable)
            first.get<SessionManager>().restore()
            assertThat(first.sessionState, name = "first start")
                .isEqualTo(SessionState.SignedOut(SignOutReason.Expired))
            apps.removeAt(0).close()

            val second = koinWithStorage()
            second.get<SessionManager>().restore()
            assertThat(second.sessionState, name = "second start")
                .isEqualTo(SessionState.SignedOut(SignOutReason.NoSession))
            awaitNoMoreEvents()
            assertThat(events.requests()).isEmpty()
        }

    // tests.md: mob-auth-connect A17
    @Test
    fun a_refresh_saves_the_new_token_before_the_request_is_retried_with_it() =
        runTest {
            answerRefreshWith("AT2" to "RT2")
            validToken = "AT2"
            val koin = signedIn()
            val before = events.all.size

            val result = koin.getMe()

            assertThat(result).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(events.all.drop(before)).containsExactly(
                TestEvent.Request("GET", ME, authorization = "Bearer AT1"),
                TestEvent.Request("POST", REFRESH, authorization = null, body = refreshTokenBody("RT1")),
                TestEvent.Save(StoredSession("RT2", "ann@example.com")),
                TestEvent.Request("GET", ME, authorization = "Bearer AT2"),
            )
        }

    // tests.md: mob-auth-connect A18
    @Test
    fun a_passed_expiry_time_does_not_cause_a_refresh() =
        runTest {
            backend.on(REFRESH) { _, _ ->
                respondJson(tokensJson("not-a-jwt", "RT2", expiresAt = "2020-01-01T00:00:00Z").toString())
            }
            validToken = "not-a-jwt"
            val koin = startKoin(annStored)
            koin.get<SessionManager>().restore()

            val results = List(2) { koin.getMe() }

            assertThat(results).each { it.isInstanceOf<Result.Success<CurrentUserDto>>() }
            awaitNoMoreEvents()
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect A19
    @Test
    fun the_first_401_after_an_offline_start_refreshes_and_retries() =
        runTest {
            backend.on(REFRESH) { _, number ->
                if (number == 1) throw noConnectionException()
                respondTokens("AT2", "RT2")
            }
            validToken = "AT2"
            val koin = startKoin(annStored)

            koin.get<SessionManager>().restore()
            assertThat(koin.sessionState).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStored)

            assertThat(koin.getMe()).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(authorizations(ME)).containsExactly(null, "Bearer AT2")
            assertThat(backend.sentRefreshTokens(REFRESH)).containsExactly("RT1", "RT1")
        }

    // tests.md: mob-auth-connect A20
    @Test
    fun two_requests_that_expire_together_share_one_refresh() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            backend.on(REFRESH) { _, _ ->
                gate.await()
                respondTokens("AT2", "RT2")
            }
            validToken = "AT2"
            val koin = signedIn()

            val calls = List(2) { async { koin.getMe() } }
            awaitUntil("both requests were answered with 401") { backend.answeredCount(ME) == 2 }
            gate.complete(Unit)

            assertThat(calls.awaitAll()).each { it.isInstanceOf<Result.Success<CurrentUserDto>>() }
            assertThat(backend.requests(REFRESH)).hasSize(1)
            assertThat(authorizations(ME).count { it == "Bearer AT2" }).isEqualTo(2)
        }

    // tests.md: mob-auth-connect A21
    @Test
    fun three_waiting_requests_share_one_failed_refresh() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            backend.on(REFRESH) { _, _ ->
                gate.await()
                throw noConnectionException()
            }
            val koin = signedIn()

            val calls = List(3) { async { koin.getMe() } }
            awaitUntil("all requests were answered with 401") { backend.answeredCount(ME) == 3 }
            waitInRealTime(500)
            gate.complete(Unit)

            val noInternet = Result.Error(NetworkError(DataError.Network.NO_INTERNET))
            assertThat(calls.awaitAll()).containsExactly(noInternet, noInternet, noInternet)
            awaitNoMoreEvents()
            assertThat(backend.requests(REFRESH)).hasSize(1)
            assertThat(backend.requests(ME)).hasSize(3)
            assertThat(koin.sessionState).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect A22
    @Test
    fun a_late_401_uses_the_token_of_the_finished_refresh() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            answerFirstLabelsWith401After(gate)
            answerRefreshWith("AT2" to "RT2")
            validToken = "AT2"
            val koin = signedIn()

            val late = async { koin.getLabels() }
            awaitUntil("the labels request arrived") { backend.requests(labels).size == 1 }
            assertThat(koin.getMe()).isInstanceOf<Result.Success<CurrentUserDto>>()
            gate.complete(Unit)

            assertThat(late.await()).isInstanceOf<Result.Success<LabelListDto>>()
            assertThat(authorizations(labels)).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect A23
    @Test
    fun a_request_after_a_failed_refresh_tries_again() =
        runTest {
            backend.on(REFRESH) { _, number ->
                if (number == 1) {
                    respondProblemCode(HttpStatusCode.ServiceUnavailable, "INTERNAL_ERROR")
                } else {
                    respondTokens("AT2", "RT2")
                }
            }
            validToken = "AT2"
            val koin = signedIn()

            val first = koin.getMe()
            val second = koin.getMe()

            assertThat(first).isEqualTo(Result.Error(NetworkError(DataError.Network.SERVICE_UNAVAILABLE)))
            assertThat(second).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(backend.sentRefreshTokens(REFRESH)).containsExactly("RT1", "RT1")
        }

    // tests.md: mob-auth-connect A24
    @Test
    fun a_cancelled_request_does_not_stop_its_refresh() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            backend.on(REFRESH) { _, _ ->
                gate.await()
                respondTokens("AT2", "RT2")
            }
            validToken = "AT2"
            val koin = signedIn()

            val screen = launch { koin.getMe() }
            awaitUntil("the refresh request arrived") { backend.requests(REFRESH).size == 1 }
            screen.cancelAndJoin()
            gate.complete(Unit)
            awaitUntil("the new refresh token is stored") { storage.state == annStoredWith("RT2") }
            awaitNoMoreEvents()

            assertThat(koin.getMe()).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(authorizations(ME)).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect A25
    @Test
    fun a_401_of_the_previous_users_request_does_not_touch_the_next_user() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val koin = signedIn()
            backend.on(LOGOUT) { _, _ -> respondNoContent() }
            backend.on(ME) { _, _ ->
                gate.await()
                respondUnauthenticated()
            }

            val annsCall = async { koin.getMe() }
            awaitUntil("Ann's request arrived") { backend.requests(ME).size == 1 }
            koin.get<SessionManager>().logout()
            koin.get<SessionStarter>().start(NewSession("BT1", "BR1", "bob@example.com"))
            gate.complete(Unit)

            val result = annsCall.await()
            assertThat(result).isInstanceOf<Result.Error<NetworkError>>()
            assertThat((result as Result.Error<NetworkError>).error.type).isEqualTo(DataError.Network.UNAUTHORIZED)
            awaitNoMoreEvents()
            assertThat(authorizations(ME)).containsExactly("Bearer AT1")
            assertThat(backend.requests(REFRESH)).isEmpty()
            assertThat(koin.sessionState).isEqualTo(SessionState.SignedIn("bob@example.com"))
            assertThat(storage.state).isEqualTo(bobStored)
        }

    // tests.md: mob-auth-connect A27
    @Test
    fun an_old_401_during_a_newer_refresh_waits_for_that_refresh() =
        runTest {
            val labelsGate = CompletableDeferred<Unit>()
            val refreshGate = CompletableDeferred<Unit>()
            answerFirstLabelsWith401After(labelsGate)
            backend.on(REFRESH) { _, number ->
                if (number == 1) {
                    respondTokens("AT2", "RT2")
                } else {
                    refreshGate.await()
                    respondTokens("AT3", "RT3")
                }
            }
            val koin = signedIn()

            val old = async { koin.getLabels() }
            awaitUntil("the labels request arrived") { backend.requests(labels).size == 1 }
            validToken = "AT2"
            assertThat(koin.getMe()).isInstanceOf<Result.Success<CurrentUserDto>>()
            validToken = "AT3"
            val newer = async { koin.getMe() }
            awaitUntil("the second refresh request arrived") { backend.requests(REFRESH).size == 2 }
            labelsGate.complete(Unit)
            waitInRealTime(500)
            assertThat(authorizations(labels), name = "before the refresh is answered").containsExactly("Bearer AT1")
            refreshGate.complete(Unit)

            assertThat(old.await()).isInstanceOf<Result.Success<LabelListDto>>()
            assertThat(newer.await()).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(authorizations(labels)).containsExactly("Bearer AT1", "Bearer AT3")
            awaitNoMoreEvents()
            assertThat(backend.requests(REFRESH)).hasSize(2)
            assertThat(koin.sessionState).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStoredWith("RT3"))
        }

    // tests.md: mob-auth-connect A28
    @Test
    fun a_second_401_for_a_replaced_token_fails_only_that_request() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            answerTwoLabelsWith401(secondAnswerGate = gate)
            answerRefreshWith("AT2" to "RT2", "AT3" to "RT3")
            backend.on(LOGOUT) { _, _ -> respondNoContent() }
            validToken = "AT3"
            val koin = signedIn()

            val late = async { koin.getLabels() }
            awaitUntil("the labels retry arrived") { backend.requests(labels).size == 2 }
            assertThat(koin.getMe()).isInstanceOf<Result.Success<CurrentUserDto>>()
            gate.complete(Unit)

            assertThat(late.await()).isEqualTo(unauthenticated)
            awaitNoMoreEvents()
            assertThat(koin.sessionState).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStoredWith("RT3"))
            assertThat(koin.getMe()).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(authorizations(ME)).containsExactly("Bearer AT2", "Bearer AT3", "Bearer AT3")
            assertThat(authorizations(labels)).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(backend.requests(REFRESH)).hasSize(2)
            assertThat(backend.requests(LOGOUT)).isEmpty()
        }

    // tests.md: mob-auth-connect A29
    @Test
    fun a_second_401_during_a_newer_refresh_fails_only_that_request() =
        runTest {
            val labelsGate = CompletableDeferred<Unit>()
            val refreshGate = CompletableDeferred<Unit>()
            answerTwoLabelsWith401(secondAnswerGate = labelsGate)
            backend.on(REFRESH) { _, number ->
                if (number == 1) {
                    respondTokens("AT2", "RT2")
                } else {
                    refreshGate.await()
                    respondTokens("AT3", "RT3")
                }
            }
            backend.on(LOGOUT) { _, _ -> respondNoContent() }
            validToken = "AT3"
            val koin = signedIn()

            val late = async { koin.getLabels() }
            awaitUntil("the labels retry arrived") { backend.requests(labels).size == 2 }
            val newer = async { koin.getMe() }
            awaitUntil("the second refresh request arrived") { backend.requests(REFRESH).size == 2 }
            labelsGate.complete(Unit)
            assertThat(late.await()).isEqualTo(unauthenticated)
            assertThat(koin.sessionState, name = "state before the refresh is answered").isEqualTo(signedInAnn)
            refreshGate.complete(Unit)

            assertThat(newer.await()).isInstanceOf<Result.Success<CurrentUserDto>>()
            awaitNoMoreEvents()
            assertThat(authorizations(ME)).containsExactly("Bearer AT2", "Bearer AT3")
            assertThat(koin.sessionState).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStoredWith("RT3"))
            assertThat(authorizations(labels)).containsExactly("Bearer AT1", "Bearer AT2")
            assertThat(backend.requests(REFRESH)).hasSize(2)
            assertThat(backend.requests(LOGOUT)).isEmpty()
        }
}
