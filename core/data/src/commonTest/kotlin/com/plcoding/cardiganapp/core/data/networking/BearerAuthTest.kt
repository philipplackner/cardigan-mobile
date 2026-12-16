package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.generated.dto.BoardDto
import com.plcoding.cardiganapp.core.data.generated.dto.CreateBoardRequest
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.session.ANN_EMAIL
import com.plcoding.cardiganapp.core.data.session.Answer
import com.plcoding.cardiganapp.core.data.session.FakeAccessTokens
import com.plcoding.cardiganapp.core.data.session.FakeBackend
import com.plcoding.cardiganapp.core.data.session.ME
import com.plcoding.cardiganapp.core.data.session.REFRESH
import com.plcoding.cardiganapp.core.data.session.RefreshOutcome
import com.plcoding.cardiganapp.core.data.session.TestEvent
import com.plcoding.cardiganapp.core.data.session.annStored
import com.plcoding.cardiganapp.core.data.session.checkingToken
import com.plcoding.cardiganapp.core.data.session.noConnectionException
import com.plcoding.cardiganapp.core.data.session.refreshToAt2
import com.plcoding.cardiganapp.core.data.session.respondJson
import com.plcoding.cardiganapp.core.data.session.respondProblemCode
import com.plcoding.cardiganapp.core.data.session.respondUnauthenticated
import com.plcoding.cardiganapp.core.data.session.respondUser
import com.plcoding.cardiganapp.core.data.session.sessionTest
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** The signed-in client of [HttpClientFactory], with fake or real access tokens. */
class BearerAuthTest {
    private val boards = "/boards"
    private val createBoard = CreateBoardRequest(key = "CRD", name = "x")
    private val unauthenticated: Answer = { _, _ -> respondUnauthenticated() }
    private val boardJson =
        buildJsonObject {
            put("id", "6a1f3c2e-4b5d-4e6f-8a7b-9c0d1e2f3a4b")
            put("key", "CRD")
            put("name", "x")
            put("columns", buildJsonArray { })
            put("createdAt", "2026-11-04T09:15:30.123Z")
            put("updatedAt", "2026-11-04T09:15:30.123Z")
        }.toString()

    // On the test scheduler, so delays and the client's timeouts use virtual time.
    private fun TestScope.backend(answerMe: Answer): FakeBackend =
        FakeBackend(engineDispatcher = StandardTestDispatcher(testScheduler)).apply { on(ME, answerMe) }

    private fun FakeBackend.client(tokens: FakeAccessTokens): HttpClient =
        HttpClientFactory.create(engine, accessTokens = tokens)

    private fun errorOf(result: Result<*, NetworkError>): NetworkError {
        assertThat(result).isInstanceOf<Result.Error<NetworkError>>()
        return (result as Result.Error<NetworkError>).error
    }

    // tests.md: mob-auth-connect C25
    @Test
    fun every_request_carries_the_token_that_is_current_when_it_is_sent() =
        runTest {
            val backend = backend { _, _ -> respondUser() }
            val tokens = FakeAccessTokens()
            val client = backend.client(tokens)

            listOf("AT1", "BT1", null).forEach { token ->
                tokens.accessToken = token
                client.get<CurrentUserDto>(ME)
            }

            assertThat(backend.requests(ME).map { it.authorization })
                .containsExactly("Bearer AT1", "Bearer BT1", null)
        }

    // tests.md: mob-auth-connect C26
    @Test
    fun the_refresh_gets_the_session_and_the_token_the_request_was_sent_with() =
        runTest {
            val tokens = FakeAccessTokens { RefreshOutcome.SessionEnded }
            val backend =
                backend { _, _ ->
                    tokens.sessionId = 8
                    tokens.accessToken = "BT1"
                    respondUnauthenticated()
                }

            backend.client(tokens).get<CurrentUserDto>(ME)

            assertThat(tokens.refreshCalls.distinct())
                .containsExactly(FakeAccessTokens.RefreshCall(sessionId = 7, rejectedToken = "AT1"))
        }

    // tests.md: mob-auth-connect C27
    @Test
    fun a_failed_refresh_reaches_the_caller_as_its_category_only() =
        runTest {
            listOf(
                DataError.Network.NO_INTERNET,
                DataError.Network.REQUEST_TIMEOUT,
                DataError.Network.SERVER_ERROR,
                DataError.Network.TOO_MANY_REQUESTS,
                DataError.Network.UNAUTHORIZED,
                DataError.Network.SERIALIZATION,
            ).forEach { error ->
                val backend = backend(unauthenticated).apply { on(boards, unauthenticated) }
                val client = backend.client(FakeAccessTokens { RefreshOutcome.Failed(error) })
                val expected = Result.Error(NetworkError(error, problem = null, retryAfter = null))

                assertThat(client.get<CurrentUserDto>(ME), name = "GET, $error").isEqualTo(expected)
                assertThat(client.post<CreateBoardRequest, BoardDto>(boards, createBoard), name = "POST, $error")
                    .isEqualTo(expected)
                assertThat(backend.requests(ME), name = "GET requests, $error").hasSize(1)
                assertThat(backend.requests(boards), name = "POST requests, $error").hasSize(1)
            }
        }

    // tests.md: mob-auth-connect C28
    @Test
    fun the_retry_repeats_the_request_with_only_the_token_changed() =
        runTest {
            val backend =
                backend(unauthenticated).apply {
                    on(boards) { request, _ ->
                        checkingToken(request, "AT2") { respondJson(boardJson, HttpStatusCode.Created) }
                    }
                }

            val result =
                backend
                    .client(FakeAccessTokens(refreshToAt2))
                    .post<CreateBoardRequest, BoardDto>(boards, createBoard)

            assertThat(result).isInstanceOf<Result.Success<BoardDto>>()
            val body =
                buildJsonObject {
                    put("key", "CRD")
                    put("name", "x")
                }
            assertThat(backend.requests(boards)).containsExactly(
                TestEvent.Request("POST", boards, authorization = "Bearer AT1", body = body),
                TestEvent.Request("POST", boards, authorization = "Bearer AT2", body = body),
            )
        }

    // tests.md: mob-auth-connect C29
    @Test
    fun a_401_without_a_problem_body_also_triggers_a_refresh() =
        runTest {
            val backend =
                backend { request, _ ->
                    if (request.authorization == "Bearer AT2") {
                        respondUser()
                    } else {
                        respond(content = "", status = HttpStatusCode.Unauthorized)
                    }
                }

            val result = backend.client(FakeAccessTokens(refreshToAt2)).get<CurrentUserDto>(ME)

            assertThat(result).isInstanceOf<Result.Success<CurrentUserDto>>()
            assertThat(backend.requests(ME).map { it.authorization }).containsExactly("Bearer AT1", "Bearer AT2")
        }

    // tests.md: mob-auth-connect C30
    @Test
    fun other_error_statuses_do_not_trigger_a_refresh() =
        runTest {
            listOf(
                Triple(HttpStatusCode.BadRequest, "VALIDATION_FAILED", DataError.Network.BAD_REQUEST),
                Triple(HttpStatusCode.Forbidden, "UNAUTHENTICATED", DataError.Network.FORBIDDEN),
                Triple(HttpStatusCode.NotFound, "NOT_FOUND", DataError.Network.NOT_FOUND),
                Triple(HttpStatusCode.Conflict, "CONFLICT", DataError.Network.CONFLICT),
                Triple(HttpStatusCode.TooManyRequests, "RATE_LIMITED", DataError.Network.TOO_MANY_REQUESTS),
                Triple(HttpStatusCode.InternalServerError, "INTERNAL_ERROR", DataError.Network.SERVER_ERROR),
            ).forEach { (status, code, category) ->
                val backend = backend { _, _ -> respondProblemCode(status, code) }
                val tokens = FakeAccessTokens(refreshToAt2)

                val result = backend.client(tokens).get<CurrentUserDto>(ME)

                assertThat(errorOf(result).type, name = "$status").isEqualTo(category)
                assertThat(tokens.refreshCalls, name = "$status: refresh").isEmpty()
                assertThat(tokens.rejectedRetryCalls, name = "$status: rejected retry").isEmpty()
                assertThat(backend.requests(ME), name = "$status: requests").hasSize(1)
            }
        }

    // tests.md: mob-auth-connect C31
    @Test
    fun a_401_on_the_retry_reports_a_rejected_retry() =
        runTest {
            val backend = backend(unauthenticated)
            val tokens = FakeAccessTokens(refreshToAt2)

            val result = backend.client(tokens).get<CurrentUserDto>(ME)

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(DataError.Network.UNAUTHORIZED, ApiProblem(ApiErrorCode.UNAUTHENTICATED, emptyList())),
                ),
            )
            assertThat(tokens.rejectedRetryCalls).containsExactly(
                FakeAccessTokens.RejectedRetryCall(sessionId = 7, rejectedToken = "AT2"),
            )
            assertThat(backend.requests(ME)).hasSize(2)
        }

    // tests.md: mob-auth-connect C31
    @Test
    fun another_error_on_the_retry_does_not_report_a_rejected_retry() =
        runTest {
            val backend =
                backend { _, number ->
                    if (number == 1) {
                        respondUnauthenticated()
                    } else {
                        respondProblemCode(HttpStatusCode.InternalServerError, "INTERNAL_ERROR")
                    }
                }
            val tokens = FakeAccessTokens(refreshToAt2)

            val result = backend.client(tokens).get<CurrentUserDto>(ME)

            assertThat(backend.requests(ME)).hasSize(2)
            assertThat(errorOf(result).type).isEqualTo(DataError.Network.SERVER_ERROR)
            assertThat(tokens.rejectedRetryCalls).isEmpty()
        }

    // tests.md: mob-auth-connect C46
    @Test
    fun a_request_whose_limit_passes_during_the_refresh_fails_with_a_timeout() =
        runTest {
            listOf<Pair<String, suspend FakeAccessTokens.() -> RefreshOutcome>>(
                "refresh succeeds" to refreshToAt2,
                "refresh fails" to { RefreshOutcome.Failed(DataError.Network.NO_INTERNET) },
                "refresh ends the session" to { RefreshOutcome.SessionEnded },
            ).forEach { (case, finishRefresh) ->
                val backend = backend(unauthenticated)
                val tokens =
                    FakeAccessTokens {
                        delay(31.seconds)
                        finishRefresh()
                    }

                val result = backend.client(tokens).get<CurrentUserDto>(ME)

                assertThat(result, name = case)
                    .isEqualTo(Result.Error(NetworkError(DataError.Network.REQUEST_TIMEOUT)))
                assertThat(backend.requests(ME), name = "$case: requests").hasSize(1)
            }
        }

    // tests.md: mob-auth-connect C47
    @Test
    fun requests_waiting_in_the_real_client_share_one_failed_refresh() =
        sessionTest {
            val gate = CompletableDeferred<Unit>()
            backend.on(ME, unauthenticated)
            backend.on(REFRESH) { _, _ ->
                gate.await()
                throw noConnectionException()
            }
            signInAnn()
            val client = HttpClientFactory.create(backend.engine, accessTokens = manager)

            val calls = List(3) { async { client.get<CurrentUserDto>(ME) } }
            runCurrent()
            assertThat(backend.answeredCount(ME)).isEqualTo(3)
            assertThat(backend.requests(REFRESH)).hasSize(1)
            gate.complete(Unit)
            val results = calls.awaitAll()
            advanceUntilIdle()

            val noInternet = Result.Error(NetworkError(DataError.Network.NO_INTERNET))
            assertThat(results).containsExactly(noInternet, noInternet, noInternet)
            assertThat(backend.requests(REFRESH)).hasSize(1)
            assertThat(state).isEqualTo(SessionState.SignedIn(ANN_EMAIL))
            assertThat(storage.state).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect C50
    @Test
    fun a_rejected_retry_is_reported_with_the_session_and_the_token_it_was_sent_with() =
        runTest {
            val tokens = FakeAccessTokens(refreshToAt2)
            val backend =
                backend { _, number ->
                    if (number == 2) {
                        tokens.sessionId = 8
                        tokens.accessToken = "AT3"
                    }
                    respondUnauthenticated()
                }

            val result = backend.client(tokens).get<CurrentUserDto>(ME)

            assertThat(tokens.rejectedRetryCalls).containsExactly(
                FakeAccessTokens.RejectedRetryCall(sessionId = 7, rejectedToken = "AT2"),
            )
            assertThat(errorOf(result).type).isEqualTo(DataError.Network.UNAUTHORIZED)
            assertThat(backend.requests(ME)).hasSize(2)
        }
}
