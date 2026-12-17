package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.networking.noConnectionException
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSessionManagerTest {
    // tests.md: mob-auth-connect C07
    @Test
    fun a_refresh_failure_other_than_a_rejected_refresh_token_keeps_the_session() =
        runTest {
            val cases =
                listOf(
                    FailureCase(
                        "401 UNAUTHENTICATED",
                        problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED"),
                        DataError.Network.UNAUTHORIZED,
                    ),
                    FailureCase(
                        "401 without a body",
                        emptyAnswer(HttpStatusCode.Unauthorized),
                        DataError.Network.UNAUTHORIZED,
                    ),
                    FailureCase(
                        "403 INVALID_REFRESH_TOKEN",
                        problem(HttpStatusCode.Forbidden, "INVALID_REFRESH_TOKEN"),
                        DataError.Network.FORBIDDEN,
                    ),
                    FailureCase(
                        "400 VALIDATION_FAILED",
                        problem(HttpStatusCode.BadRequest, "VALIDATION_FAILED"),
                        DataError.Network.BAD_REQUEST,
                    ),
                    FailureCase(
                        "429 RATE_LIMITED",
                        problem(HttpStatusCode.TooManyRequests, "RATE_LIMITED"),
                        DataError.Network.TOO_MANY_REQUESTS,
                    ),
                    FailureCase(
                        "500 INTERNAL_ERROR",
                        problem(HttpStatusCode.InternalServerError, "INTERNAL_ERROR"),
                        DataError.Network.SERVER_ERROR,
                    ),
                    FailureCase("200 without refreshToken", tokens("AT2", null), DataError.Network.SERIALIZATION),
                    FailureCase("200 with a cut-off body", cutOffTokens, DataError.Network.SERIALIZATION),
                )

            cases.forEach { case ->
                withSession {
                    signInAnn()
                    backend.refreshAnswers = listOf(case.answer)

                    val outcome = manager.refresh(manager.sessionId, "AT1")
                    advanceUntilIdle()

                    assertThat(outcome, case.name).isEqualTo(RefreshOutcome.Failed(case.expected))
                    assertThat(manager.state.value, case.name).isEqualTo(ANN_SIGNED_IN)
                    assertThat(manager.accessToken, case.name).isEqualTo("AT1")
                    assertThat(storage.state, case.name).isEqualTo(storedAnn("RT1"))
                    assertThat(backend.logouts, case.name).isEmpty()
                }
            }
        }

    // tests.md: mob-auth-connect C08
    @Test
    fun a_refresh_while_signed_out_sends_nothing() =
        runTest {
            withSession {
                manager.restore()

                assertThat(manager.refresh(null, null)).isEqualTo(RefreshOutcome.SessionEnded)

                advanceUntilIdle()
                assertThat(backend.refreshes).isEmpty()
            }
        }

    // tests.md: mob-auth-connect C08
    @Test
    fun a_refresh_for_a_request_sent_before_the_login_sends_nothing() =
        runTest {
            withSession {
                signInAnn()
                val id = manager.sessionId

                assertThat(manager.refresh(null, null)).isEqualTo(RefreshOutcome.SessionEnded)

                advanceUntilIdle()
                assertThat(backend.refreshes).isEmpty()
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(manager.sessionId).isEqualTo(id)
                assertThat(manager.accessToken).isEqualTo("AT1")
                assertThat(storage.state).isEqualTo(storedAnn("RT1"))
            }
        }

    // tests.md: mob-auth-connect C08
    @Test
    fun a_refresh_for_the_previous_session_sends_nothing() =
        runTest {
            withSession {
                signInAnn()
                val annId = manager.sessionId
                manager.logout()
                signInBob()
                val bobId = manager.sessionId

                assertThat(manager.refresh(annId, "AT1")).isEqualTo(RefreshOutcome.SessionEnded)

                advanceUntilIdle()
                assertThat(backend.refreshes).isEmpty()
                assertThat(manager.sessionId).isEqualTo(bobId)
                assertBobSignedIn()
            }
        }

    // tests.md: mob-auth-connect C09
    @Test
    fun without_a_running_refresh_only_a_newer_current_token_is_answered_without_a_call() =
        runTest {
            withSession(storedAnn("RT1")) {
                backend.refreshAnswers = listOf(serviceUnavailable, tokens("AT2", "RT2"))
                manager.restore()
                assertThat(manager.accessToken).isNull()
                assertThat(backend.refreshes.size).isEqualTo(1)

                assertThat(manager.refresh(manager.sessionId, "AT0")).isEqualTo(RefreshOutcome.Ready)
                assertThat(manager.accessToken).isEqualTo("AT2")
                assertThat(backend.refreshes.size).isEqualTo(2)

                assertThat(manager.refresh(manager.sessionId, null)).isEqualTo(RefreshOutcome.Ready)
                advanceUntilIdle()
                assertThat(backend.refreshes.size).isEqualTo(2)
            }
        }

    // tests.md: mob-auth-connect C10
    @Test
    fun a_401_during_the_restore_joins_the_refresh_of_the_restore() =
        runTest {
            withSession(storedAnn("RT1")) {
                backend.refreshAnswers =
                    listOf({ request ->
                        delay(1.seconds)
                        tokens("AT2", "RT2")(this, request)
                    })
                launch { manager.restore() }
                runCurrent()
                assertThat(backend.refreshes.size).isEqualTo(1)
                assertThat(manager.sessionId).isNotNull()

                val outcome = async { manager.refresh(manager.sessionId, null) }
                advanceTimeBy(999.milliseconds)
                assertThat(manager.state.value).isEqualTo(SessionState.Restoring)
                assertThat(outcome.isCompleted).isFalse()

                advanceUntilIdle()
                assertThat(outcome.await()).isEqualTo(RefreshOutcome.Ready)
                assertThat(backend.refreshes.size).isEqualTo(1)
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
            }
        }

    // tests.md: mob-auth-connect C11
    @Test
    fun restore_does_nothing_after_it_has_finished() =
        runTest {
            withSession(storedAnn("RT1")) {
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))

                manager.restore()
                manager.restore()
                advanceUntilIdle()
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)

                manager.logout()
                manager.restore()
                advanceUntilIdle()
                assertThat(manager.state.value).isEqualTo(LOGGED_OUT)
                assertThat(storage.readCalls).isEqualTo(1)
                assertThat(backend.refreshes.size).isEqualTo(1)
            }
        }

    // tests.md: mob-auth-connect C12
    @Test
    fun a_logout_during_the_restore_is_not_undone_by_the_late_answer() =
        runTest {
            val lateAnswers =
                listOf(
                    "200" to tokens("AT2", "RT2"),
                    "503" to serviceUnavailable,
                    "401 INVALID_REFRESH_TOKEN" to rejectedRefresh,
                )

            lateAnswers.forEach { (name, answer) ->
                withSession(storedAnn("RT1")) {
                    val gate = Gate()
                    backend.refreshAnswers = listOf(answer.behind(gate))
                    val states = recordStates()
                    val restore = launch { manager.restore() }
                    runCurrent()
                    assertThat(gate.isReached, name).isTrue()

                    manager.logout()
                    assertThat(manager.state.value, name).isEqualTo(LOGGED_OUT)

                    gate.open()
                    advanceUntilIdle()
                    assertThat(restore.isCompleted, name).isTrue()
                    assertThat(states, name).containsExactly(SessionState.Restoring, LOGGED_OUT)
                    assertThat(storage.state, name).isEqualTo(StoredSessionState.None)
                }
            }
        }

    // tests.md: mob-auth-connect C13
    @Test
    fun a_failed_save_during_the_restore_ends_the_session() =
        runTest {
            withSession(storedAnn("RT1")) {
                storage.saveResult = Result.Error(SessionStorageError)
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                val states = recordStates()

                manager.restore()
                advanceUntilIdle()

                assertThat(states).containsExactly(SessionState.Restoring, EXPIRED)
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(backend.logoutTokensSent).containsExactly("RT2")
            }
        }

    // tests.md: mob-auth-connect C14
    @Test
    fun the_new_access_token_is_not_available_before_it_is_saved() =
        runTest {
            withSession {
                signInAnn()
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                val saveGate = Gate()
                storage.saveGate = saveGate

                val outcome = async { manager.refresh(manager.sessionId, "AT1") }
                runCurrent()
                assertThat(saveGate.isReached).isTrue()
                assertThat(manager.accessToken).isEqualTo("AT1")
                assertThat(outcome.isCompleted).isFalse()

                saveGate.open()
                advanceUntilIdle()
                assertThat(manager.accessToken).isEqualTo("AT2")
                assertThat(outcome.await()).isEqualTo(RefreshOutcome.Ready)
            }
        }

    // tests.md: mob-auth-connect C15
    @Test
    fun the_second_refresh_uses_the_rotated_refresh_token() =
        runTest {
            withSession {
                signInAnn()
                val id = manager.sessionId
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"), tokens("AT3", "RT3"))

                manager.refresh(id, "AT1")
                assertThat(manager.sessionId).isEqualTo(id)
                manager.refresh(id, "AT2")
                assertThat(manager.sessionId).isEqualTo(id)
                manager.logout()
                advanceUntilIdle()

                assertThat(backend.refreshTokensSent).containsExactly("RT1", "RT2")
                assertThat(backend.logoutTokensSent).containsExactly("RT3")
            }
        }

    // tests.md: mob-auth-connect C16
    @Test
    fun start_saves_before_it_signs_in_and_gives_each_login_a_new_id() =
        runTest {
            withSession {
                manager.restore()
                val saveGate = Gate()
                storage.saveGate = saveGate

                val result = async { manager.start(ANN) }
                runCurrent()
                assertThat(saveGate.isReached).isTrue()
                assertThat(manager.state.value).isEqualTo(SessionState.SignedOut(SignOutReason.NoSession))
                assertThat(manager.sessionId).isNull()
                assertThat(manager.accessToken).isNull()

                saveGate.open()
                assertThat(result.await()).isEqualTo(Result.Success(Unit))
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(manager.accessToken).isEqualTo("AT1")
                val firstId = manager.sessionId
                assertThat(firstId).isNotNull()

                manager.logout()
                assertThat(manager.sessionId).isNull()
                assertThat(manager.accessToken).isNull()

                signInAnn()
                assertThat(manager.sessionId).isNotNull()
                assertThat(manager.sessionId).isNotEqualTo(firstId)
            }
        }

    // tests.md: mob-auth-connect C17
    @Test
    fun a_caller_cancelled_during_the_save_still_signs_in() =
        runTest {
            withSession {
                manager.restore()
                val saveGate = Gate()
                storage.saveGate = saveGate
                val job = launch { manager.start(ANN) }
                runCurrent()
                assertThat(saveGate.isReached).isTrue()

                job.cancel()
                saveGate.open()
                advanceUntilIdle()

                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(storage.state).isEqualTo(storedAnn("RT1"))
            }
        }

    // tests.md: mob-auth-connect C18
    @Test
    fun a_failed_start_keeps_the_state_and_does_not_wait_for_the_server() =
        runTest {
            withSession(StoredSessionState.Unreadable) {
                manager.restore()
                assertThat(manager.state.value).isEqualTo(EXPIRED)
                storage.saveResult = Result.Error(SessionStorageError)
                backend.logoutAnswer = noAnswer
                val states = recordStates()
                val before = currentTime

                val result = manager.start(ANN)

                assertThat(result).isEqualTo(Result.Error(SessionStorageError))
                assertThat(currentTime).isEqualTo(before)
                runCurrent()
                assertThat(states).containsExactly(EXPIRED)
                assertThat(manager.sessionId).isNull()
                assertThat(manager.accessToken).isNull()
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(backend.logoutTokensSent).containsExactly("RT1")
            }
        }

    // tests.md: mob-auth-connect C19
    @Test
    fun logout_clears_the_device_first_and_tells_the_server_once_without_waiting() =
        runTest {
            withSession {
                signInAnn()
                val seenByServer = mutableListOf<Pair<StoredSessionState, SessionState>>()
                backend.logoutAnswer = { request ->
                    seenByServer += storage.state to manager.state.value
                    noAnswer(this, request)
                }
                val before = currentTime

                manager.logout()
                assertThat(currentTime).isEqualTo(before)
                manager.logout()
                advanceUntilIdle()

                assertThat(seenByServer).containsExactly(StoredSessionState.None to LOGGED_OUT)
                assertThat(backend.logouts).containsExactly(
                    AuthRequest(
                        body =
                            buildJsonObject {
                                put("refreshToken", "RT1")
                                put("refreshTokenTransport", "BODY")
                            },
                        authorization = null,
                    ),
                )
            }
        }

    // tests.md: mob-auth-connect C20
    @Test
    fun logout_without_a_session_does_nothing() =
        runTest {
            withSession(StoredSessionState.Unreadable) {
                manager.restore()
                assertThat(manager.state.value).isEqualTo(EXPIRED)

                manager.logout()
                advanceUntilIdle()

                assertThat(manager.state.value).isEqualTo(EXPIRED)
                assertThat(backend.logouts).isEmpty()
                assertThat(backend.refreshes).isEmpty()
            }
        }

    // tests.md: mob-auth-connect C21
    @Test
    fun a_logout_while_a_refreshed_token_is_being_saved_leaves_nothing_stored() =
        runTest {
            withSession {
                signInAnn()
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                val saveGate = Gate()
                storage.saveGate = saveGate
                launch { manager.refresh(manager.sessionId, "AT1") }
                runCurrent()
                assertThat(saveGate.isReached).isTrue()

                launch { manager.logout() }
                runCurrent()
                saveGate.open()
                advanceUntilIdle()

                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(manager.state.value).isEqualTo(LOGGED_OUT)
                assertThat(manager.accessToken).isNull()
                assertThat(backend.logouts.size).isEqualTo(1)
            }
        }

    // tests.md: mob-auth-connect C22
    @Test
    fun a_late_refresh_answer_of_the_old_session_does_not_touch_the_new_one() =
        runTest {
            val lateAnswers =
                listOf("200" to tokens("AT2", "RT2"), "401 INVALID_REFRESH_TOKEN" to rejectedRefresh)

            lateAnswers.forEach { (name, answer) ->
                withSession {
                    signInAnn()
                    val gate = Gate()
                    backend.refreshAnswers = listOf(answer.behind(gate))
                    val outcome = async { manager.refresh(manager.sessionId, "AT1") }
                    runCurrent()
                    assertThat(gate.isReached, name).isTrue()

                    manager.logout()
                    signInBob()
                    gate.open()
                    advanceUntilIdle()

                    assertThat(outcome.await(), name).isEqualTo(RefreshOutcome.SessionEnded)
                    assertBobSignedIn(name)
                    assertThat(backend.logoutTokensSent, name).containsExactly("RT1")
                }
            }
        }

    // tests.md: mob-auth-connect C23
    @Test
    fun a_rejected_retry_ends_only_its_own_session() =
        runTest {
            withSession {
                signInAnn()
                val annId = manager.sessionId
                manager.logout()
                signInBob()

                listOf(annId, null).forEach { id ->
                    manager.onRetryRejected(id, "BT1")
                    advanceUntilIdle()

                    assertBobSignedIn("session id $id")
                }
            }
        }

    // tests.md: mob-auth-connect C24
    @Test
    fun the_restore_gives_up_with_the_30_second_request_timeout() =
        runTest {
            withSession(storedAnn("RT1")) {
                backend.refreshAnswers = listOf(noAnswer)
                val restore = launch { manager.restore() }
                runCurrent()
                assertThat(backend.refreshes.size).isEqualTo(1)

                advanceTimeBy(29.seconds)
                runCurrent()
                assertThat(manager.state.value).isEqualTo(SessionState.Restoring)

                advanceTimeBy(2.seconds)
                runCurrent()
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(restore.isCompleted).isTrue()
                assertThat(storage.state).isEqualTo(storedAnn("RT1"))
                assertThat(backend.refreshes.size).isEqualTo(1)
            }
        }

    // tests.md: mob-auth-connect C41
    @Test
    fun a_restore_whose_caller_is_cancelled_still_finishes() =
        runTest {
            withSession(storedAnn("RT1")) {
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                val readGate = Gate()
                storage.readGate = readGate
                val job = launch { manager.restore() }
                runCurrent()
                assertThat(readGate.isReached).isTrue()

                job.cancel()
                runCurrent()
                assertThat(job.isCompleted).isTrue()

                readGate.open()
                advanceUntilIdle()
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(storage.readCalls).isEqualTo(1)
                assertThat(backend.refreshes.size).isEqualTo(1)
            }
        }

    // tests.md: mob-auth-connect C42
    @Test
    fun a_second_restore_waits_for_the_running_one() =
        runTest {
            withSession(storedAnn("RT1")) {
                val gate = Gate()
                backend.refreshAnswers = listOf(tokens("AT2", "RT2").behind(gate))
                val first = launch { manager.restore() }
                runCurrent()
                assertThat(gate.isReached).isTrue()

                val second = launch { manager.restore() }
                runCurrent()
                assertThat(first.isCompleted).isFalse()
                assertThat(second.isCompleted).isFalse()

                gate.open()
                advanceUntilIdle()
                assertThat(first.isCompleted).isTrue()
                assertThat(second.isCompleted).isTrue()
                assertThat(storage.readCalls).isEqualTo(1)
                assertThat(backend.refreshes.size).isEqualTo(1)
            }
        }

    // tests.md: mob-auth-connect C43
    @Test
    fun an_old_401_gets_the_failure_of_the_refresh_it_joined() =
        runTest {
            withSession {
                val gate = Gate()
                signInAnnAndRefreshOnce(
                    secondAnswer = problem(HttpStatusCode.InternalServerError, "INTERNAL_ERROR").behind(gate),
                )
                val current = async { manager.refresh(manager.sessionId, "AT2") }
                runCurrent()
                assertThat(gate.isReached).isTrue()

                val old = async { manager.refresh(manager.sessionId, "AT1") }
                runCurrent()
                assertThat(old.isCompleted).isFalse()

                gate.open()
                advanceUntilIdle()
                val failed = RefreshOutcome.Failed(DataError.Network.SERVER_ERROR)
                assertThat(current.await()).isEqualTo(failed)
                assertThat(old.await()).isEqualTo(failed)
                assertThat(backend.refreshes.size).isEqualTo(2)
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(storage.state).isEqualTo(storedAnn("RT2"))
            }
        }

    // tests.md: mob-auth-connect C44
    @Test
    fun a_cancelled_caller_does_not_stop_the_end_of_a_session() =
        runTest {
            val cases =
                listOf(
                    EndCase("logout", LOGGED_OUT, listOf("RT1")) { logout() },
                    EndCase("onRetryRejected", EXPIRED, emptyList()) { onRetryRejected(sessionId, "AT1") },
                )

            cases.forEach { case ->
                withSession {
                    signInAnn()
                    val clearGate = Gate()
                    storage.clearGate = clearGate
                    val job = launch { case.end(manager) }
                    runCurrent()
                    assertThat(clearGate.isReached, case.name).isTrue()

                    job.cancel()
                    clearGate.open()
                    advanceUntilIdle()

                    assertThat(storage.state, case.name).isEqualTo(StoredSessionState.None)
                    assertThat(manager.sessionId, case.name).isNull()
                    assertThat(manager.state.value, case.name).isEqualTo(case.expected)
                    assertThat(backend.logoutTokensSent, case.name).isEqualTo(case.logoutTokens)
                }
            }
        }

    // tests.md: mob-auth-connect C45
    @Test
    fun a_failed_logout_request_is_never_sent_again() =
        runTest {
            val failures =
                listOf<Pair<String, MockRequestHandler>>(
                    "500" to problem(HttpStatusCode.InternalServerError, "INTERNAL_ERROR"),
                    "no connection" to { throw noConnectionException() },
                )

            failures.forEach { (name, answer) ->
                withSession {
                    signInAnn()
                    backend.logoutAnswer = answer

                    manager.logout()
                    advanceTimeBy(10.minutes)
                    runCurrent()
                    val nextStart = newManager()
                    nextStart.restore()
                    advanceTimeBy(10.minutes)
                    runCurrent()

                    assertThat(backend.logouts.size, name).isEqualTo(1)
                    assertThat(manager.state.value, name).isEqualTo(LOGGED_OUT)
                    assertThat(nextStart.state.value, name)
                        .isEqualTo(SessionState.SignedOut(SignOutReason.NoSession))
                }
            }
        }

    // tests.md: mob-auth-connect C48
    @Test
    fun a_rejected_retry_keeps_the_session_when_its_token_was_replaced() =
        runTest {
            withSession {
                signInAnnAndRefreshOnce(secondAnswer = tokens("AT3", "RT3"))
                val id = manager.sessionId
                assertThat(manager.refresh(id, "AT2")).isEqualTo(RefreshOutcome.Ready)

                manager.onRetryRejected(id, "AT2")
                advanceUntilIdle()

                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(manager.sessionId).isEqualTo(id)
                assertThat(manager.accessToken).isEqualTo("AT3")
                assertThat(storage.state).isEqualTo(storedAnn("RT3"))
                assertThat(backend.logouts).isEmpty()
            }
        }

    // tests.md: mob-auth-connect C48
    @Test
    fun a_rejected_retry_with_the_current_token_ends_the_session_after_a_failed_refresh() =
        runTest {
            withSession {
                signInAnnAndRefreshOnce(secondAnswer = serviceUnavailable)
                val id = manager.sessionId
                assertThat(manager.refresh(id, "AT2"))
                    .isEqualTo(RefreshOutcome.Failed(DataError.Network.SERVICE_UNAVAILABLE))

                manager.onRetryRejected(id, "AT2")
                advanceUntilIdle()

                assertThat(manager.state.value).isEqualTo(EXPIRED)
                assertThat(manager.sessionId).isNull()
                assertThat(manager.accessToken).isNull()
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(backend.logouts).isEmpty()
            }
        }

    // tests.md: mob-auth-connect C49
    @Test
    fun a_rejected_retry_during_a_refresh_leaves_the_session_to_that_refresh() =
        runTest {
            val cases =
                listOf(
                    LateCase("200", tokens("AT3", "RT3"), RefreshOutcome.Ready, "AT3", "RT3"),
                    LateCase(
                        "503",
                        serviceUnavailable,
                        RefreshOutcome.Failed(DataError.Network.SERVICE_UNAVAILABLE),
                        "AT2",
                        "RT2",
                    ),
                )

            cases.forEach { case ->
                withSession {
                    val gate = Gate()
                    signInAnnAndRefreshOnce(secondAnswer = case.answer.behind(gate))
                    val id = manager.sessionId
                    val outcome = async { manager.refresh(id, "AT2") }
                    runCurrent()
                    assertThat(gate.isReached, case.name).isTrue()

                    val rejected = launch { manager.onRetryRejected(id, "AT2") }
                    runCurrent()
                    assertThat(rejected.isCompleted, case.name).isTrue()
                    assertThat(manager.state.value, case.name).isEqualTo(ANN_SIGNED_IN)
                    assertThat(manager.accessToken, case.name).isEqualTo("AT2")
                    assertThat(storage.state, case.name).isEqualTo(storedAnn("RT2"))

                    gate.open()
                    advanceUntilIdle()
                    assertThat(outcome.await(), case.name).isEqualTo(case.outcome)
                    assertThat(manager.state.value, case.name).isEqualTo(ANN_SIGNED_IN)
                    assertThat(manager.accessToken, case.name).isEqualTo(case.accessToken)
                    assertThat(storage.state, case.name).isEqualTo(storedAnn(case.refreshToken))
                    assertThat(backend.refreshes.size, case.name).isEqualTo(2)
                    assertThat(backend.logouts, case.name).isEmpty()
                }
            }
        }

    private class FailureCase(
        val name: String,
        val answer: MockRequestHandler,
        val expected: DataError.Network,
    )

    private class EndCase(
        val name: String,
        val expected: SessionState,
        val logoutTokens: List<String>,
        val end: suspend DefaultSessionManager.() -> Unit,
    )

    private class LateCase(
        val name: String,
        val answer: MockRequestHandler,
        val outcome: RefreshOutcome,
        val accessToken: String,
        val refreshToken: String,
    )

    private class Setup(
        private val testScope: TestScope,
        stored: StoredSessionState,
    ) {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScope.testScheduler))
        val storage = FakeSessionStorage(stored)
        val backend = FakeAuthBackend(testScope.testScheduler)
        val manager = newManager()

        fun newManager() = DefaultSessionManager(storage, SessionApi(HttpClientFactory.create(backend.engine)), scope)

        suspend fun signInAnn() {
            assertThat(manager.start(ANN)).isEqualTo(Result.Success(Unit))
        }

        suspend fun signInBob() {
            assertThat(manager.start(BOB)).isEqualTo(Result.Success(Unit))
        }

        /** Ends with `AT2` and `RT2` as the current tokens. */
        suspend fun signInAnnAndRefreshOnce(secondAnswer: MockRequestHandler) {
            signInAnn()
            backend.refreshAnswers = listOf(tokens("AT2", "RT2"), secondAnswer)
            assertThat(manager.refresh(manager.sessionId, "AT1")).isEqualTo(RefreshOutcome.Ready)
        }

        /** Every state from now on, the current one first. */
        fun recordStates(): List<SessionState> {
            val states = mutableListOf<SessionState>()
            scope.launch(UnconfinedTestDispatcher(testScope.testScheduler)) {
                manager.state.collect { states += it }
            }
            return states
        }

        fun assertBobSignedIn(name: String = "Bob") {
            assertThat(manager.state.value, name).isEqualTo(SessionState.SignedIn("bob@example.com"))
            assertThat(manager.accessToken, name).isEqualTo("BT1")
            assertThat(storage.state, name)
                .isEqualTo(StoredSessionState.Found(StoredSession("BR1", "bob@example.com")))
        }
    }

    private suspend fun TestScope.withSession(
        stored: StoredSessionState = StoredSessionState.None,
        block: suspend Setup.() -> Unit,
    ) {
        val setup = Setup(this, stored)
        try {
            setup.block()
            assertThat(setup.backend.unexpected, "unexpected requests").isEmpty()
        } finally {
            setup.scope.cancel()
        }
    }

    private companion object {
        val ANN = NewSession("AT1", "RT1", "ann@example.com")
        val BOB = NewSession("BT1", "BR1", "bob@example.com")
        val ANN_SIGNED_IN = SessionState.SignedIn("ann@example.com")
        val LOGGED_OUT = SessionState.SignedOut(SignOutReason.LoggedOut)
        val EXPIRED = SessionState.SignedOut(SignOutReason.Expired)

        val serviceUnavailable = emptyAnswer(HttpStatusCode.ServiceUnavailable)

        val cutOffTokens: MockRequestHandler = {
            respond(
                content = authTokensJson("AT2", "RT2").toString().dropLast(10),
                status = HttpStatusCode.OK,
                headers = jsonHeaders,
            )
        }

        fun storedAnn(refreshToken: String) = StoredSessionState.Found(StoredSession(refreshToken, "ann@example.com"))
    }
}
