package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.each
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotEmpty
import com.plcoding.cardiganapp.core.data.generated.dto.BoardDto
import com.plcoding.cardiganapp.core.data.generated.dto.CreateBoardRequest
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.session.AccessTokens
import com.plcoding.cardiganapp.core.data.session.DefaultSessionManager
import com.plcoding.cardiganapp.core.data.session.FakeAccessTokens
import com.plcoding.cardiganapp.core.data.session.FakeAuthBackend
import com.plcoding.cardiganapp.core.data.session.FakeSessionStorage
import com.plcoding.cardiganapp.core.data.session.Gate
import com.plcoding.cardiganapp.core.data.session.RefreshOutcome
import com.plcoding.cardiganapp.core.data.session.SessionApi
import com.plcoding.cardiganapp.core.data.session.behind
import com.plcoding.cardiganapp.core.data.session.emptyAnswer
import com.plcoding.cardiganapp.core.data.session.jsonHeaders
import com.plcoding.cardiganapp.core.data.session.problem
import com.plcoding.cardiganapp.core.data.session.testTimeEngine
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** The signed-in client: which token a request carries, and what happens after a 401. */
@OptIn(ExperimentalCoroutinesApi::class)
class BearerAuthTest {
    // tests.md: mob-auth-connect C25
    @Test
    fun every_request_carries_the_token_that_is_current_when_it_is_sent() =
        runTest {
            val engine = testTimeEngine(testScheduler, currentUserAnswer)
            val tokens = FakeAccessTokens(sessionId = 7)
            val client = signedInClient(engine, tokens)

            listOf("AT1", "BT1", null).forEach { token ->
                tokens.accessToken = token
                client.get<CurrentUserDto>("/users/me")
            }

            assertThat(engine.authorizations()).containsExactly(listOf("Bearer AT1"), listOf("Bearer BT1"), null)
        }

    // tests.md: mob-auth-connect C26
    @Test
    fun the_refresh_gets_the_session_and_the_token_the_request_was_sent_with() =
        runTest {
            val tokens = FakeAccessTokens(sessionId = 7, accessToken = "AT1")
            tokens.onRefresh = { RefreshOutcome.SessionEnded }
            val engine =
                testTimeEngine(testScheduler) { request ->
                    tokens.sessionId = 8
                    tokens.accessToken = "BT1"
                    unauthenticated(this, request)
                }

            signedInClient(engine, tokens).get<CurrentUserDto>("/users/me")

            assertThat(tokens.refreshCalls).isNotEmpty()
            assertThat(tokens.refreshCalls).each { it.isEqualTo(FakeAccessTokens.Call(7, "AT1")) }
        }

    // tests.md: mob-auth-connect C27
    @Test
    fun a_failed_refresh_reaches_the_caller_as_its_category_only() =
        runTest {
            val categories =
                listOf(
                    DataError.Network.NO_INTERNET,
                    DataError.Network.REQUEST_TIMEOUT,
                    DataError.Network.SERVER_ERROR,
                    DataError.Network.TOO_MANY_REQUESTS,
                    DataError.Network.UNAUTHORIZED,
                    DataError.Network.SERIALIZATION,
                )

            categories.forEach { category ->
                val engine = testTimeEngine(testScheduler, unauthenticated)
                val tokens = FakeAccessTokens(sessionId = 7, accessToken = "AT1")
                tokens.onRefresh = { RefreshOutcome.Failed(category) }
                val client = signedInClient(engine, tokens)
                val expected = Result.Error(NetworkError(category, problem = null, retryAfter = null))

                assertThat(client.get<CurrentUserDto>("/users/me"), "GET, $category").isEqualTo(expected)
                assertThat(engine.requestHistory.size, "requests after GET, $category").isEqualTo(1)

                val posted = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)
                assertThat(posted, "POST, $category").isEqualTo(expected)
                assertThat(engine.requestHistory.size, "requests after POST, $category").isEqualTo(2)
            }
        }

    // tests.md: mob-auth-connect C28
    @Test
    fun the_retry_repeats_the_request_with_only_the_token_changed() =
        runTest {
            val engine =
                testTimeEngine(testScheduler) { request ->
                    if (request.headers[HttpHeaders.Authorization] == "Bearer AT2") {
                        respond(boardJson.toString(), HttpStatusCode.Created, jsonHeaders)
                    } else {
                        unauthenticated(this, request)
                    }
                }
            val client = signedInClient(engine, tokensRefreshingToAt2())

            val result = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)

            assertThat(result).isInstanceOf<Result.Success<BoardDto>>()
            assertThat(engine.requestHistory.size).isEqualTo(2)
            val (first, second) = engine.requestHistory
            assertThat(second.method).isEqualTo(first.method)
            assertThat(second.url).isEqualTo(first.url)
            assertThat(first.bodyJson()).isEqualTo(createBoardJson)
            assertThat(second.bodyJson()).isEqualTo(createBoardJson)
            assertThat(engine.authorizations()).containsExactly(listOf("Bearer AT1"), listOf("Bearer AT2"))
        }

    // tests.md: mob-auth-connect C29
    @Test
    fun a_401_without_a_problem_body_triggers_a_refresh() =
        runTest {
            val engine =
                testTimeEngine(testScheduler) { request ->
                    if (request.headers[HttpHeaders.Authorization] == "Bearer AT2") {
                        currentUserAnswer(this, request)
                    } else {
                        emptyAnswer(HttpStatusCode.Unauthorized)(this, request)
                    }
                }

            val result = signedInClient(engine, tokensRefreshingToAt2()).get<CurrentUserDto>("/users/me")

            assertThat(result).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(engine.requestHistory.size).isEqualTo(2)
        }

    // tests.md: mob-auth-connect C30
    @Test
    fun other_error_statuses_do_not_trigger_a_refresh() =
        runTest {
            val cases =
                listOf(
                    Triple(HttpStatusCode.BadRequest, "VALIDATION_FAILED", DataError.Network.BAD_REQUEST),
                    Triple(HttpStatusCode.Forbidden, "FORBIDDEN", DataError.Network.FORBIDDEN),
                    Triple(HttpStatusCode.NotFound, "NOT_FOUND", DataError.Network.NOT_FOUND),
                    Triple(HttpStatusCode.Conflict, "CONFLICT", DataError.Network.CONFLICT),
                    Triple(HttpStatusCode.TooManyRequests, "RATE_LIMITED", DataError.Network.TOO_MANY_REQUESTS),
                    Triple(HttpStatusCode.InternalServerError, "INTERNAL_ERROR", DataError.Network.SERVER_ERROR),
                )

            cases.forEach { (status, code, expected) ->
                val engine = testTimeEngine(testScheduler, problem(status, code))
                val tokens = FakeAccessTokens(sessionId = 7, accessToken = "AT1")

                val result = signedInClient(engine, tokens).get<CurrentUserDto>("/users/me")

                assertThat(result.errorType(), "$status").isEqualTo(expected)
                assertThat(tokens.refreshCalls, "refreshes, $status").isEmpty()
                assertThat(tokens.rejectedRetries, "rejected retries, $status").isEmpty()
                assertThat(engine.requestHistory.size, "requests, $status").isEqualTo(1)
                assertThat(engine.authorizations(), "$status").containsExactly(listOf("Bearer AT1"))
            }
        }

    // tests.md: mob-auth-connect C31
    @Test
    fun a_401_on_the_retry_reports_a_rejected_retry() =
        runTest {
            val engine = testTimeEngine(testScheduler, unauthenticated)
            val tokens = tokensRefreshingToAt2()

            val result = signedInClient(engine, tokens).get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(unauthenticatedError)
            assertThat(engine.requestHistory.size).isEqualTo(2)
            assertThat(tokens.rejectedRetries).containsExactly(FakeAccessTokens.Call(7, "AT2"))
        }

    // tests.md: mob-auth-connect C31
    @Test
    fun another_failure_on_the_retry_does_not_report_a_rejected_retry() =
        runTest {
            val engine =
                testTimeEngine(testScheduler) { request ->
                    if (request.headers[HttpHeaders.Authorization] == "Bearer AT2") {
                        problem(HttpStatusCode.InternalServerError, "INTERNAL_ERROR")(this, request)
                    } else {
                        unauthenticated(this, request)
                    }
                }
            val tokens = tokensRefreshingToAt2()

            val result = signedInClient(engine, tokens).get<CurrentUserDto>("/users/me")

            assertThat(result.errorType()).isEqualTo(DataError.Network.SERVER_ERROR)
            assertThat(engine.requestHistory.size).isEqualTo(2)
            assertThat(tokens.rejectedRetries).isEmpty()
        }

    // tests.md: mob-auth-connect C46
    @Test
    fun a_request_whose_limit_passes_during_the_refresh_fails_with_a_timeout() =
        runTest {
            val endings =
                listOf<Pair<String, FakeAccessTokens.() -> RefreshOutcome>>(
                    "Ready" to {
                        accessToken = "AT2"
                        RefreshOutcome.Ready
                    },
                    "Failed" to { RefreshOutcome.Failed(DataError.Network.NO_INTERNET) },
                    "SessionEnded" to { RefreshOutcome.SessionEnded },
                )

            endings.forEach { (name, ending) ->
                val engine = testTimeEngine(testScheduler, unauthenticated)
                val tokens = FakeAccessTokens(sessionId = 7, accessToken = "AT1")
                tokens.onRefresh = {
                    delay(31.seconds)
                    ending()
                }

                val result = signedInClient(engine, tokens).get<CurrentUserDto>("/users/me")

                assertThat(result, name).isEqualTo(Result.Error(NetworkError(DataError.Network.REQUEST_TIMEOUT)))
                assertThat(engine.requestHistory.size, "requests, $name").isEqualTo(1)
            }
        }

    // tests.md: mob-auth-connect C47
    @Test
    fun requests_waiting_in_the_real_client_share_one_failed_refresh() =
        runTest {
            val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            try {
                val storage = FakeSessionStorage()
                val backend = FakeAuthBackend(testScheduler)
                val gate = Gate()
                val noConnection: MockRequestHandler = { throw noConnectionException() }
                backend.refreshAnswers = listOf(noConnection.behind(gate))
                val manager =
                    DefaultSessionManager(storage, SessionApi(HttpClientFactory.create(backend.engine)), scope)
                assertThat(manager.start(NewSession("AT1", "RT1", "ann@example.com")))
                    .isEqualTo(Result.Success(Unit))
                val client = signedInClient(testTimeEngine(testScheduler, unauthenticated), manager)

                val results = List(3) { async { client.get<CurrentUserDto>("/users/me") } }
                runCurrent()
                assertThat(backend.refreshes.size).isEqualTo(1)

                gate.open()
                val noInternet = Result.Error(NetworkError(DataError.Network.NO_INTERNET))
                assertThat(results.awaitAll()).containsExactly(noInternet, noInternet, noInternet)
                assertThat(backend.refreshes.size).isEqualTo(1)
                assertThat(backend.unexpected).isEmpty()
                assertThat(manager.state.value).isEqualTo(SessionState.SignedIn("ann@example.com"))
                assertThat(storage.state)
                    .isEqualTo(StoredSessionState.Found(StoredSession("RT1", "ann@example.com")))
            } finally {
                scope.cancel()
            }
        }

    // tests.md: mob-auth-connect C50
    @Test
    fun a_rejected_retry_is_reported_with_the_session_and_the_token_it_was_sent_with() =
        runTest {
            val tokens = tokensRefreshingToAt2()
            val engine =
                testTimeEngine(testScheduler) { request ->
                    if (request.headers[HttpHeaders.Authorization] == "Bearer AT2") {
                        tokens.sessionId = 8
                        tokens.accessToken = "AT3"
                    }
                    unauthenticated(this, request)
                }

            val result = signedInClient(engine, tokens).get<CurrentUserDto>("/users/me")

            assertThat(tokens.rejectedRetries).containsExactly(FakeAccessTokens.Call(7, "AT2"))
            assertThat(result).isEqualTo(unauthenticatedError)
            assertThat(engine.requestHistory.size).isEqualTo(2)
        }

    private val createBoard = CreateBoardRequest(key = "CRD", name = "x")
    private val createBoardJson =
        buildJsonObject {
            put("key", "CRD")
            put("name", "x")
        }
    private val boardJson =
        buildJsonObject {
            put("id", "6a1f3c2e-4b5d-4e6f-8a7b-9c0d1e2f3a4b")
            put("key", "CRD")
            put("name", "x")
            put("columns", JsonArray(emptyList()))
            put("createdAt", "2026-11-04T09:15:30.123Z")
            put("updatedAt", "2026-11-04T09:15:30.123Z")
        }
    private val currentUserJson =
        buildJsonObject {
            put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
            put("email", "ann@example.com")
            put("createdAt", "2026-11-04T09:15:30.123Z")
        }
    private val currentUserAnswer: MockRequestHandler = {
        respond(currentUserJson.toString(), HttpStatusCode.OK, jsonHeaders)
    }
    private val unauthenticated = problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED")
    private val unauthenticatedError =
        Result.Error(
            NetworkError(DataError.Network.UNAUTHORIZED, ApiProblem(ApiErrorCode.UNAUTHENTICATED, emptyList())),
        )

    private fun signedInClient(
        engine: MockEngine,
        accessTokens: AccessTokens,
    ): HttpClient = HttpClientFactory.create(engine, accessTokens = accessTokens)

    private fun tokensRefreshingToAt2(): FakeAccessTokens =
        FakeAccessTokens(sessionId = 7, accessToken = "AT1").apply {
            onRefresh = {
                accessToken = "AT2"
                RefreshOutcome.Ready
            }
        }

    private fun MockEngine.authorizations(): List<List<String>?> =
        requestHistory.map { it.headers.getAll(HttpHeaders.Authorization) }

    private suspend fun HttpRequestData.bodyJson() = Json.parseToJsonElement(body.toByteArray().decodeToString())

    private fun Result<*, NetworkError>.errorType(): DataError.Network? = (this as? Result.Error)?.error?.type
}
