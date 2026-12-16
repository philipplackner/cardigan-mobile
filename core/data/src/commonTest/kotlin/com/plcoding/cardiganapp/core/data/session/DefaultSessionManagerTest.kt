package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class DefaultSessionManagerTest {
    private val signedInAnn = SessionState.SignedIn(ANN_EMAIL)
    private val signedInBob = SessionState.SignedIn("bob@example.com")
    private val noSession = SessionState.SignedOut(SignOutReason.NoSession)
    private val loggedOut = SessionState.SignedOut(SignOutReason.LoggedOut)
    private val expired = SessionState.SignedOut(SignOutReason.Expired)

    private fun MockRequestHandleScope.respondRefreshRejected(): HttpResponseData =
        respondProblemCode(HttpStatusCode.Unauthorized, "INVALID_REFRESH_TOKEN")

    private fun SessionHarness.answerLogout() = backend.on(LOGOUT) { _, _ -> respondNoContent() }

    // tests.md: mob-auth-connect C07
    @Test
    fun only_a_rejected_refresh_token_ends_the_session() =
        runTest {
            val cases =
                listOf<Triple<String, DataError.Network, MockRequestHandleScope.() -> HttpResponseData>>(
                    Triple("401 UNAUTHENTICATED", DataError.Network.UNAUTHORIZED) { respondUnauthenticated() },
                    Triple("401 without a body", DataError.Network.UNAUTHORIZED) {
                        respond(content = "", status = HttpStatusCode.Unauthorized)
                    },
                    Triple("403 INVALID_REFRESH_TOKEN", DataError.Network.FORBIDDEN) {
                        respondProblemCode(HttpStatusCode.Forbidden, "INVALID_REFRESH_TOKEN")
                    },
                    Triple("400", DataError.Network.BAD_REQUEST) {
                        respondProblemCode(HttpStatusCode.BadRequest, "VALIDATION_FAILED")
                    },
                    Triple("429", DataError.Network.TOO_MANY_REQUESTS) {
                        respondProblemCode(HttpStatusCode.TooManyRequests, "RATE_LIMITED")
                    },
                    Triple("500", DataError.Network.SERVER_ERROR) {
                        respondProblemCode(HttpStatusCode.InternalServerError, "INTERNAL_ERROR")
                    },
                    Triple("200 without a refresh token", DataError.Network.SERIALIZATION) {
                        respondTokens("AT2", refreshToken = null)
                    },
                    Triple("200 cut off", DataError.Network.SERIALIZATION) {
                        respondJson("""{"accessToken":"AT2","accessTokenExp""")
                    },
                )

            cases.forEach { (name, error, answer) ->
                withSession {
                    backend.on(REFRESH) { _, _ -> answer() }
                    signInAnn()

                    val outcome = manager.refresh(manager.sessionId, "AT1")
                    advanceUntilIdle()

                    assertThat(outcome, name = name).isEqualTo(RefreshOutcome.Failed(error))
                    assertThat(state, name = name).isEqualTo(signedInAnn)
                    assertThat(manager.accessToken, name = name).isEqualTo("AT1")
                    assertThat(storage.state, name = name).isEqualTo(annStored)
                    assertThat(events.requests().map { it.path }, name = name).containsExactly(REFRESH)
                }
            }
        }

    // tests.md: mob-auth-connect C08
    @Test
    fun a_refresh_while_signed_out_sends_nothing() =
        sessionTest {
            manager.restore()

            assertThat(manager.refresh(null, null)).isEqualTo(RefreshOutcome.SessionEnded)
            assertThat(events.requests()).isEmpty()
        }

    // tests.md: mob-auth-connect C08
    @Test
    fun a_refresh_of_a_request_from_before_the_login_sends_nothing() =
        sessionTest {
            signInAnn()

            assertThat(manager.refresh(null, null)).isEqualTo(RefreshOutcome.SessionEnded)
            assertThat(events.requests()).isEmpty()
            assertThat(state).isEqualTo(signedInAnn)
            assertThat(manager.accessToken).isEqualTo("AT1")
            assertThat(storage.state).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect C08
    @Test
    fun a_refresh_of_the_previous_users_request_sends_nothing() =
        sessionTest {
            answerLogout()
            signInAnn()
            val annId = manager.sessionId
            manager.logout()
            manager.start(bobSession)

            assertThat(manager.refresh(annId, "AT1")).isEqualTo(RefreshOutcome.SessionEnded)
            assertThat(backend.requests(REFRESH)).isEmpty()
            assertThat(state).isEqualTo(signedInBob)
            assertThat(manager.accessToken).isEqualTo("BT1")
            assertThat(storage.state).isEqualTo(bobStored)
        }

    // tests.md: mob-auth-connect C09
    @Test
    fun only_a_newer_current_token_is_answered_without_a_call() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, number ->
                if (number == 1) {
                    respondProblemCode(HttpStatusCode.ServiceUnavailable, "INTERNAL_ERROR")
                } else {
                    respondTokens("AT2", "RT2")
                }
            }
            manager.restore()
            assertThat(manager.accessToken).isNull()

            assertThat(manager.refresh(manager.sessionId, "AT0"), name = "no current token")
                .isEqualTo(RefreshOutcome.Ready)
            assertThat(backend.requests(REFRESH)).hasSize(2)
            assertThat(manager.accessToken).isEqualTo("AT2")

            assertThat(manager.refresh(manager.sessionId, null), name = "request sent without a token")
                .isEqualTo(RefreshOutcome.Ready)
            assertThat(backend.requests(REFRESH)).hasSize(2)
        }

    // tests.md: mob-auth-connect C10
    @Test
    fun a_401_during_the_restore_joins_its_refresh() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, _ ->
                delay(1.seconds)
                respondTokens("AT2", "RT2")
            }
            launch { manager.restore() }
            runCurrent()
            assertThat(backend.requests(REFRESH)).hasSize(1)

            val outcome = async { manager.refresh(manager.sessionId, null) }
            runCurrent()
            assertThat(outcome.isCompleted).isFalse()
            assertThat(state).isEqualTo(SessionState.Restoring)
            advanceBy(1.seconds)

            assertThat(outcome.await()).isEqualTo(RefreshOutcome.Ready)
            assertThat(state).isEqualTo(signedInAnn)
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect C11
    @Test
    fun restore_does_nothing_after_it_has_finished() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            answerLogout()

            manager.restore()
            manager.restore()
            advanceUntilIdle()
            assertThat(state).isEqualTo(signedInAnn)

            manager.logout()
            manager.restore()
            advanceUntilIdle()
            assertThat(state).isEqualTo(loggedOut)
            assertThat(events.reads).isEqualTo(1)
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect C12
    @Test
    fun a_logout_during_the_restore_is_not_undone() =
        runTest {
            val lateAnswers =
                listOf<Pair<String, MockRequestHandleScope.() -> HttpResponseData>>(
                    "200" to { respondTokens("AT2", "RT2") },
                    "503" to { respondProblemCode(HttpStatusCode.ServiceUnavailable, "INTERNAL_ERROR") },
                    "401" to { respondRefreshRejected() },
                )

            lateAnswers.forEach { (name, answer) ->
                withSession(stored = annStored) {
                    val gate = CompletableDeferred<Unit>()
                    backend.on(REFRESH) { _, _ ->
                        gate.await()
                        answer()
                    }
                    answerLogout()
                    val restore = launch { manager.restore() }
                    runCurrent()
                    assertThat(backend.requests(REFRESH), name = name).hasSize(1)

                    manager.logout()
                    assertThat(state, name = "$name: right after the logout").isEqualTo(loggedOut)

                    val states = recordStates()
                    gate.complete(Unit)
                    advanceUntilIdle()
                    assertThat(states, name = "$name: states after the logout").containsExactly(loggedOut)
                    assertThat(storage.state, name = name).isEqualTo(StoredSessionState.None)
                    assertThat(restore.isCompleted, name = "$name: restore returned").isTrue()
                }
            }
        }

    // tests.md: mob-auth-connect C13
    @Test
    fun a_failed_save_during_the_restore_ends_the_session() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            answerLogout()
            storage.saveResult = Result.Error(SessionStorageError)
            val states = recordStates()

            manager.restore()
            advanceUntilIdle()

            assertThat(states).containsExactly(SessionState.Restoring, expired)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.sentRefreshTokens(LOGOUT)).containsExactly("RT2")
        }

    // tests.md: mob-auth-connect C14
    @Test
    fun the_new_access_token_is_not_available_before_the_save_is_done() =
        sessionTest {
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            signInAnn()
            val gate = CompletableDeferred<Unit>()
            storage.saveGate = gate

            val outcome = async { manager.refresh(manager.sessionId, "AT1") }
            runCurrent()
            assertThat(backend.answeredCount(REFRESH)).isEqualTo(1)
            assertThat(manager.accessToken, name = "token while saving").isEqualTo("AT1")
            assertThat(outcome.isCompleted, name = "has an outcome while saving").isFalse()

            gate.complete(Unit)
            runCurrent()
            assertThat(manager.accessToken).isEqualTo("AT2")
            assertThat(outcome.await()).isEqualTo(RefreshOutcome.Ready)
        }

    // tests.md: mob-auth-connect C15
    @Test
    fun the_second_refresh_uses_the_rotated_refresh_token() =
        sessionTest {
            backend.on(REFRESH) { _, number ->
                if (number == 1) respondTokens("AT2", "RT2") else respondTokens("AT3", "RT3")
            }
            answerLogout()
            signInAnn()
            val id = manager.sessionId

            assertThat(manager.refresh(id, "AT1")).isEqualTo(RefreshOutcome.Ready)
            assertThat(manager.sessionId).isEqualTo(id)
            assertThat(manager.refresh(id, "AT2")).isEqualTo(RefreshOutcome.Ready)
            assertThat(manager.sessionId).isEqualTo(id)
            manager.logout()
            advanceUntilIdle()

            assertThat(backend.sentRefreshTokens(REFRESH)).containsExactly("RT1", "RT2")
            assertThat(backend.sentRefreshTokens(LOGOUT)).containsExactly("RT3")
        }

    // tests.md: mob-auth-connect C16
    @Test
    fun start_saves_first_then_signs_in_and_gives_each_login_a_new_id() =
        sessionTest {
            answerLogout()
            manager.restore()
            val gate = CompletableDeferred<Unit>()
            storage.saveGate = gate

            val result = async { manager.start(annSession) }
            runCurrent()
            assertThat(result.isCompleted, name = "returned while saving").isFalse()
            assertThat(state, name = "state while saving").isEqualTo(noSession)
            assertThat(manager.sessionId, name = "id while saving").isNull()
            assertThat(manager.accessToken, name = "token while saving").isNull()

            gate.complete(Unit)
            assertThat(result.await()).isEqualTo(Result.Success(Unit))
            assertThat(state).isEqualTo(signedInAnn)
            assertThat(manager.accessToken).isEqualTo("AT1")
            val firstId = manager.sessionId
            assertThat(firstId).isNotNull()

            manager.logout()
            assertThat(manager.sessionId, name = "id after the logout").isNull()
            assertThat(manager.accessToken, name = "token after the logout").isNull()

            signInAnn()
            assertThat(manager.sessionId).isNotNull()
            assertThat(manager.sessionId).isNotEqualTo(firstId)
        }

    // tests.md: mob-auth-connect C17
    @Test
    fun leaving_the_screen_during_the_save_still_finishes_the_login() =
        sessionTest {
            manager.restore()
            val gate = CompletableDeferred<Unit>()
            storage.saveGate = gate

            val login = launch { manager.start(annSession) }
            runCurrent()
            login.cancel()
            gate.complete(Unit)
            advanceUntilIdle()

            assertThat(state).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect C18
    @Test
    fun a_failed_start_leaves_the_state_alone_and_does_not_wait_for_the_server() =
        sessionTest(stored = StoredSessionState.Unreadable) {
            backend.on(LOGOUT) { _, _ -> awaitCancellation() }
            manager.restore()
            storage.saveResult = Result.Error(SessionStorageError)
            val states = recordStates()
            val before = currentTime

            val result = manager.start(annSession)

            assertThat(result).isEqualTo(Result.Error(SessionStorageError))
            assertThat(currentTime, name = "time after start").isEqualTo(before)
            assertThat(manager.sessionId).isNull()
            assertThat(manager.accessToken).isNull()
            advanceUntilIdle()
            assertThat(states).containsExactly(expired)
        }

    // tests.md: mob-auth-connect C19
    @Test
    fun logout_clears_the_device_first_and_tells_the_server_once_without_waiting() =
        sessionTest {
            val seen = mutableListOf<Pair<StoredSessionState, SessionState>>()
            backend.on(LOGOUT) { _, _ ->
                seen += storage.state to state
                awaitCancellation()
            }
            signInAnn()
            val before = currentTime

            manager.logout()
            assertThat(currentTime, name = "time after the logout").isEqualTo(before)
            manager.logout()
            advanceUntilIdle()

            assertThat(seen).containsExactly(StoredSessionState.None to loggedOut)
            assertThat(events.requests()).containsExactly(
                TestEvent.Request("POST", LOGOUT, authorization = null, body = refreshTokenBody("RT1")),
            )
        }

    // tests.md: mob-auth-connect C20
    @Test
    fun logout_without_a_session_does_nothing() =
        sessionTest(stored = StoredSessionState.Unreadable) {
            manager.restore()

            manager.logout()
            advanceUntilIdle()

            assertThat(state).isEqualTo(expired)
            assertThat(events.requests()).isEmpty()
        }

    // tests.md: mob-auth-connect C21
    @Test
    fun a_logout_while_a_refreshed_token_is_being_saved_leaves_nothing_stored() =
        sessionTest {
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            answerLogout()
            signInAnn()
            val gate = CompletableDeferred<Unit>()
            storage.saveGate = gate

            launch { manager.refresh(manager.sessionId, "AT1") }
            runCurrent()
            assertThat(backend.answeredCount(REFRESH)).isEqualTo(1)
            launch { manager.logout() }
            runCurrent()
            gate.complete(Unit)
            advanceUntilIdle()

            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(state).isEqualTo(loggedOut)
            assertThat(manager.accessToken).isNull()
            assertThat(backend.requests(LOGOUT)).hasSize(1)
        }

    // tests.md: mob-auth-connect C22
    @Test
    fun a_late_refresh_answer_of_the_old_session_does_not_touch_the_new_one() =
        runTest {
            val lateAnswers =
                listOf<Pair<String, MockRequestHandleScope.() -> HttpResponseData>>(
                    "200" to { respondTokens("AT2", "RT2") },
                    "401" to { respondRefreshRejected() },
                )

            lateAnswers.forEach { (name, answer) ->
                withSession {
                    val gate = CompletableDeferred<Unit>()
                    backend.on(REFRESH) { _, _ ->
                        gate.await()
                        answer()
                    }
                    answerLogout()
                    signInAnn()
                    val outcome = async { manager.refresh(manager.sessionId, "AT1") }
                    runCurrent()
                    assertThat(backend.requests(REFRESH), name = name).hasSize(1)

                    manager.logout()
                    manager.start(bobSession)
                    gate.complete(Unit)
                    advanceUntilIdle()

                    assertThat(outcome.await(), name = name).isEqualTo(RefreshOutcome.SessionEnded)
                    assertThat(state, name = name).isEqualTo(signedInBob)
                    assertThat(manager.accessToken, name = name).isEqualTo("BT1")
                    assertThat(storage.state, name = name).isEqualTo(bobStored)
                    assertThat(backend.sentRefreshTokens(LOGOUT), name = name).containsExactly("RT1")
                }
            }
        }

    // tests.md: mob-auth-connect C23
    @Test
    fun a_rejected_retry_ends_only_its_own_session() =
        sessionTest {
            answerLogout()
            signInAnn()
            val annId = manager.sessionId
            manager.logout()
            manager.start(bobSession)

            listOf(annId, null).forEach { id ->
                manager.onRetryRejected(id, "BT1")
                advanceUntilIdle()

                assertThat(state, name = "id $id").isEqualTo(signedInBob)
                assertThat(storage.state, name = "id $id").isEqualTo(bobStored)
                assertThat(manager.accessToken, name = "id $id").isEqualTo("BT1")
            }
        }

    // tests.md: mob-auth-connect C24
    @Test
    fun the_restore_gives_up_with_the_30_second_request_timeout() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, _ -> awaitCancellation() }
            launch { manager.restore() }
            runCurrent()
            assertThat(backend.requests(REFRESH)).hasSize(1)

            advanceBy(29.seconds)
            assertThat(state, name = "at 29 s").isEqualTo(SessionState.Restoring)

            advanceBy(2.seconds)
            assertThat(state, name = "at 31 s").isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStored)
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect C41
    @Test
    fun a_restore_whose_caller_is_cancelled_still_finishes() =
        sessionTest(stored = annStored) {
            backend.on(REFRESH) { _, _ -> respondTokens("AT2", "RT2") }
            val gate = CompletableDeferred<Unit>()
            storage.readGate = gate

            val caller = launch { manager.restore() }
            runCurrent()
            assertThat(events.reads, name = "reads before the cancel").isEqualTo(1)
            caller.cancel()
            runCurrent()
            assertThat(caller.isCompleted, name = "caller ended while the gate is closed").isTrue()

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(state).isEqualTo(signedInAnn)
            assertThat(events.reads).isEqualTo(1)
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect C42
    @Test
    fun a_second_restore_call_waits_for_the_running_one() =
        sessionTest(stored = annStored) {
            val gate = CompletableDeferred<Unit>()
            backend.on(REFRESH) { _, _ ->
                gate.await()
                respondTokens("AT2", "RT2")
            }
            val first = launch { manager.restore() }
            runCurrent()
            assertThat(backend.requests(REFRESH)).hasSize(1)
            val second = launch { manager.restore() }
            runCurrent()
            assertThat(listOf(first, second).map { it.isCompleted }, name = "returned before the answer")
                .containsExactly(false, false)

            gate.complete(Unit)
            runCurrent()
            assertThat(listOf(first, second).map { it.isCompleted }, name = "returned after the answer")
                .containsExactly(true, true)
            assertThat(events.reads).isEqualTo(1)
            assertThat(backend.requests(REFRESH)).hasSize(1)
        }

    // tests.md: mob-auth-connect C43
    @Test
    fun an_old_401_gets_the_failure_of_the_refresh_it_joined() =
        sessionTest {
            val gate = CompletableDeferred<Unit>()
            backend.on(REFRESH) { _, number ->
                if (number == 1) {
                    respondTokens("AT2", "RT2")
                } else {
                    gate.await()
                    respondProblemCode(HttpStatusCode.InternalServerError, "INTERNAL_ERROR")
                }
            }
            signInAnn()
            val id = manager.sessionId
            assertThat(manager.refresh(id, "AT1")).isEqualTo(RefreshOutcome.Ready)

            val current = async { manager.refresh(id, "AT2") }
            runCurrent()
            assertThat(backend.requests(REFRESH)).hasSize(2)
            val old = async { manager.refresh(id, "AT1") }
            runCurrent()
            assertThat(old.isCompleted, name = "old request has an outcome before the answer").isFalse()

            gate.complete(Unit)
            val failed = RefreshOutcome.Failed(DataError.Network.SERVER_ERROR)
            assertThat(current.await()).isEqualTo(failed)
            assertThat(old.await()).isEqualTo(failed)
            advanceUntilIdle()
            assertThat(backend.requests(REFRESH)).hasSize(2)
            assertThat(state).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStoredWith("RT2"))
        }

    // tests.md: mob-auth-connect C44
    @Test
    fun a_cancelled_caller_does_not_stop_the_end_of_a_session() =
        runTest {
            val cases =
                listOf<Triple<String, Pair<SessionState, Int>, suspend DefaultSessionManager.() -> Unit>>(
                    Triple("logout", loggedOut to 1) { logout() },
                    Triple("rejected retry", expired to 0) { onRetryRejected(sessionId, "AT1") },
                )

            cases.forEach { (name, expected, end) ->
                withSession {
                    answerLogout()
                    signInAnn()
                    val gate = CompletableDeferred<Unit>()
                    storage.clearGate = gate

                    val caller = launch { manager.end() }
                    runCurrent()
                    caller.cancel()
                    gate.complete(Unit)
                    advanceUntilIdle()

                    val (expectedState, logoutRequests) = expected
                    assertThat(storage.state, name = name).isEqualTo(StoredSessionState.None)
                    assertThat(manager.sessionId, name = name).isNull()
                    assertThat(state, name = name).isEqualTo(expectedState)
                    assertThat(backend.requests(LOGOUT), name = name).hasSize(logoutRequests)
                }
            }
        }

    // tests.md: mob-auth-connect C45
    @Test
    fun a_failed_logout_request_is_never_sent_again() =
        runTest {
            val failures =
                listOf<Pair<String, MockRequestHandleScope.() -> HttpResponseData>>(
                    "500" to { respondProblemCode(HttpStatusCode.InternalServerError, "INTERNAL_ERROR") },
                    "no connection" to { throw noConnectionException() },
                )

            failures.forEach { (name, answer) ->
                withSession {
                    backend.on(LOGOUT) { _, _ -> answer() }
                    signInAnn()

                    manager.logout()
                    advanceBy(10.minutes)
                    val nextStart = newManager()
                    nextStart.restore()
                    advanceBy(10.minutes)

                    assertThat(backend.requests(LOGOUT), name = name).hasSize(1)
                    assertThat(state, name = name).isEqualTo(loggedOut)
                    assertThat(nextStart.state.value, name = "$name: next start").isEqualTo(noSession)
                }
            }
        }

    // tests.md: mob-auth-connect C48
    @Test
    fun a_rejected_retry_does_not_end_a_session_whose_token_was_replaced() =
        sessionTest {
            backend.on(REFRESH) { _, number ->
                if (number == 1) respondTokens("AT2", "RT2") else respondTokens("AT3", "RT3")
            }
            signInAnn()
            val id = manager.sessionId
            manager.refresh(id, "AT1")
            assertThat(manager.refresh(id, "AT2")).isEqualTo(RefreshOutcome.Ready)

            manager.onRetryRejected(id, "AT2")
            advanceUntilIdle()

            assertThat(state).isEqualTo(signedInAnn)
            assertThat(manager.sessionId).isEqualTo(id)
            assertThat(manager.accessToken).isEqualTo("AT3")
            assertThat(storage.state).isEqualTo(annStoredWith("RT3"))
            assertThat(backend.requests(LOGOUT)).isEmpty()
        }

    // tests.md: mob-auth-connect C48
    @Test
    fun a_rejected_retry_with_the_current_token_ends_the_session_after_a_failed_refresh() =
        sessionTest {
            backend.on(REFRESH) { _, number ->
                if (number == 1) {
                    respondTokens("AT2", "RT2")
                } else {
                    respondProblemCode(HttpStatusCode.ServiceUnavailable, "INTERNAL_ERROR")
                }
            }
            signInAnn()
            val id = manager.sessionId
            manager.refresh(id, "AT1")
            assertThat(manager.refresh(id, "AT2"))
                .isEqualTo(RefreshOutcome.Failed(DataError.Network.SERVICE_UNAVAILABLE))

            manager.onRetryRejected(id, "AT2")
            advanceUntilIdle()

            assertThat(state).isEqualTo(expired)
            assertThat(manager.sessionId).isNull()
            assertThat(manager.accessToken).isNull()
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.requests(LOGOUT)).isEmpty()
        }

    private class LateRefresh(
        val name: String,
        val outcome: RefreshOutcome,
        val accessToken: String,
        val refreshToken: String,
        val answer: MockRequestHandleScope.() -> HttpResponseData,
    )

    // tests.md: mob-auth-connect C49
    @Test
    fun a_rejected_retry_during_a_refresh_leaves_the_session_to_that_refresh() =
        runTest {
            listOf(
                LateRefresh("200", RefreshOutcome.Ready, "AT3", "RT3") { respondTokens("AT3", "RT3") },
                LateRefresh("503", RefreshOutcome.Failed(DataError.Network.SERVICE_UNAVAILABLE), "AT2", "RT2") {
                    respondProblemCode(HttpStatusCode.ServiceUnavailable, "INTERNAL_ERROR")
                },
            ).forEach { late ->
                withSession {
                    val name = late.name
                    val gate = CompletableDeferred<Unit>()
                    backend.on(REFRESH) { _, number ->
                        if (number == 1) {
                            respondTokens("AT2", "RT2")
                        } else {
                            gate.await()
                            late.answer(this)
                        }
                    }
                    signInAnn()
                    val id = manager.sessionId
                    manager.refresh(id, "AT1")
                    val refresh = async { manager.refresh(id, "AT2") }
                    runCurrent()
                    assertThat(backend.requests(REFRESH), name = name).hasSize(2)

                    val rejected = launch { manager.onRetryRejected(id, "AT2") }
                    runCurrent()
                    assertThat(rejected.isCompleted, name = "$name: returned before the answer").isTrue()
                    assertThat(state, name = "$name: before the answer").isEqualTo(signedInAnn)
                    assertThat(manager.accessToken, name = "$name: before the answer").isEqualTo("AT2")
                    assertThat(storage.state, name = "$name: before the answer").isEqualTo(annStoredWith("RT2"))

                    gate.complete(Unit)
                    assertThat(refresh.await(), name = name).isEqualTo(late.outcome)
                    advanceUntilIdle()
                    assertThat(state, name = name).isEqualTo(signedInAnn)
                    assertThat(manager.accessToken, name = name).isEqualTo(late.accessToken)
                    assertThat(storage.state, name = name).isEqualTo(annStoredWith(late.refreshToken))
                    assertThat(backend.requests(REFRESH), name = name).hasSize(2)
                    assertThat(backend.requests(LOGOUT), name = name).isEmpty()
                }
            }
        }
}
