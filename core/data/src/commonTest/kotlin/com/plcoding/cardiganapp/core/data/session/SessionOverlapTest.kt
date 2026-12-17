package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/** Session actions that arrive while the storage is still busy with another one. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionOverlapTest {
    // adversary: mob-auth-connect design.md §4 (401 INVALID_REFRESH_TOKEN), api-auth-tokens > Clients end the session on a rejected refresh
    @Test
    fun a_rejected_refresh_ends_the_session_for_every_waiting_request() =
        runTest {
            withSession {
                signIn(ANN)
                val gate = Gate()
                backend.refreshAnswers = listOf(rejectedRefresh.behind(gate))

                val outcomes = List(2) { async { manager.refresh(manager.sessionId, "AT1") } }
                runCurrent()
                gate.open()

                assertThat(outcomes.awaitAll())
                    .containsExactly(RefreshOutcome.SessionEnded, RefreshOutcome.SessionEnded)
                advanceUntilIdle()
                assertThat(manager.state.value).isEqualTo(EXPIRED)
                assertThat(manager.sessionId).isNull()
                assertThat(manager.accessToken).isNull()
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(backend.refreshes.size).isEqualTo(1)
                assertThat(backend.logouts).isEmpty()
            }
        }

    // adversary: mob-auth-connect session-lifecycle > Rejected session at start shows the expired banner, design.md §4
    @Test
    fun a_session_rejected_at_start_goes_straight_to_expired() =
        runTest {
            withSession(storedAnn("RT1")) {
                backend.refreshAnswers = listOf(rejectedRefresh)
                val states = recordStates()

                manager.restore()
                advanceUntilIdle()

                assertThat(states).containsExactly(SessionState.Restoring, EXPIRED)
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(backend.logouts).isEmpty()
            }
        }

    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind, design.md §4 (storage writes under one lock)
    @Test
    fun a_login_while_the_old_session_is_being_cleared_is_not_cleared_with_it() =
        runTest {
            val endings =
                listOf(
                    Ending("logout", listOf("RT1")) { manager.logout() },
                    Ending("second 401") { manager.onRetryRejected(manager.sessionId, "AT1") },
                    Ending("rejected refresh") {
                        backend.refreshAnswers = listOf(rejectedRefresh)
                        manager.refresh(manager.sessionId, "AT1")
                    },
                    Ending("failed save of a refresh", listOf("RT2")) {
                        storage.saveResult = Result.Error(SessionStorageError)
                        backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                        manager.refresh(manager.sessionId, "AT1")
                    },
                )

            endings.forEach { ending ->
                withSession {
                    signIn(ANN)
                    val clearGate = Gate()
                    storage.clearGate = clearGate
                    launch { ending.end(this@withSession) }
                    runCurrent()
                    assertThat(clearGate.isReached, ending.name).isTrue()

                    storage.saveResult = Result.Success(Unit)
                    val login = async { manager.start(BOB) }
                    runCurrent()
                    clearGate.open()
                    advanceUntilIdle()

                    assertThat(login.await(), ending.name).isEqualTo(Result.Success(Unit))
                    assertThat(manager.state.value, ending.name).isEqualTo(SessionState.SignedIn("bob@example.com"))
                    assertThat(manager.accessToken, ending.name).isEqualTo("BT1")
                    assertThat(storage.state, ending.name)
                        .isEqualTo(StoredSessionState.Found(StoredSession("BR1", "bob@example.com")))
                    assertThat(backend.logoutTokensSent, ending.name).isEqualTo(ending.logoutTokens)
                }
            }
        }

    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind > Logout during a refresh
    @Test
    fun a_refresh_answered_while_the_logout_is_clearing_is_thrown_away() =
        runTest {
            val answers =
                listOf(
                    "200" to tokens("AT2", "RT2"),
                    "401 INVALID_REFRESH_TOKEN" to rejectedRefresh,
                    "503" to emptyAnswer(HttpStatusCode.ServiceUnavailable),
                )

            answers.forEach { (name, answer) ->
                withSession {
                    signIn(ANN)
                    val answerGate = Gate()
                    val clearGate = Gate()
                    backend.refreshAnswers = listOf(answer.behind(answerGate))
                    storage.clearGate = clearGate
                    val states = recordStates()
                    val outcome = async { manager.refresh(manager.sessionId, "AT1") }
                    runCurrent()
                    launch { manager.logout() }
                    runCurrent()
                    assertThat(clearGate.isReached, name).isTrue()

                    answerGate.open()
                    runCurrent()
                    clearGate.open()
                    advanceUntilIdle()

                    assertThat(outcome.await(), name).isEqualTo(RefreshOutcome.SessionEnded)
                    assertThat(states, name).containsExactly(ANN_SIGNED_IN, LOGGED_OUT)
                    assertThat(storage.state, name).isEqualTo(StoredSessionState.None)
                    assertThat(backend.logoutTokensSent, name).containsExactly("RT1")
                }
            }
        }

    // adversary: mob-auth-connect session-tokens > Waiting requests share one refresh and its result; A late second 401 keeps a renewed session
    @Test
    fun a_401_while_the_refreshed_token_is_being_saved_uses_that_refresh() =
        runTest {
            withSession {
                signIn(ANN)
                val id = manager.sessionId
                val saveGate = Gate()
                storage.saveGate = saveGate
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                val first = async { manager.refresh(id, "AT1") }
                runCurrent()
                assertThat(saveGate.isReached).isTrue()

                val late = async { manager.refresh(id, "AT1") }
                val rejected = launch { manager.onRetryRejected(id, "AT1") }
                runCurrent()
                saveGate.open()
                advanceUntilIdle()

                assertThat(first.await()).isEqualTo(RefreshOutcome.Ready)
                assertThat(late.await()).isEqualTo(RefreshOutcome.Ready)
                assertThat(rejected.isCompleted).isTrue()
                assertThat(backend.refreshTokensSent).containsExactly("RT1")
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(manager.accessToken).isEqualTo("AT2")
                assertThat(storage.state).isEqualTo(storedAnn("RT2"))
            }
        }

    // adversary: mob-auth-connect design.md §1 (SessionStarter: on an error nothing is kept), session-tokens > A login that can't be saved fails
    @Test
    fun a_failed_login_that_is_still_cleaning_up_does_not_remove_the_next_login() =
        runTest {
            withSession {
                manager.restore()
                val clearGate = Gate()
                storage.clearGate = clearGate
                storage.saveResult = Result.Error(SessionStorageError)
                val failed = async { manager.start(ANN) }
                runCurrent()
                assertThat(clearGate.isReached).isTrue()
                assertThat(failed.isCompleted).isFalse()

                storage.saveResult = Result.Success(Unit)
                val next = async { manager.start(BOB) }
                runCurrent()
                clearGate.open()
                advanceUntilIdle()

                assertThat(failed.await()).isEqualTo(Result.Error(SessionStorageError))
                assertThat(next.await()).isEqualTo(Result.Success(Unit))
                assertThat(manager.state.value).isEqualTo(SessionState.SignedIn("bob@example.com"))
                assertThat(storage.state)
                    .isEqualTo(StoredSessionState.Found(StoredSession("BR1", "bob@example.com")))
                assertThat(backend.logoutTokensSent).containsExactly("RT1")
            }
        }

    // adversary: mob-auth-connect session-lifecycle > Unreadable stored session at start, > Splash stays while the session restores
    @Test
    fun an_unreadable_session_is_deleted_before_the_restore_ends() =
        runTest {
            withSession(StoredSessionState.Unreadable) {
                val clearGate = Gate()
                storage.clearGate = clearGate
                val states = recordStates()
                val restore = launch { manager.restore() }
                runCurrent()
                assertThat(clearGate.isReached).isTrue()
                assertThat(restore.isCompleted).isFalse()

                clearGate.open()
                advanceUntilIdle()

                assertThat(restore.isCompleted).isTrue()
                assertThat(states).containsExactly(SessionState.Restoring, EXPIRED)
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(backend.refreshes).isEmpty()
            }
        }

    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind > Logout during a refresh, at app start
    @Test
    fun a_logout_while_the_restore_is_saving_is_not_undone() =
        runTest {
            withSession(storedAnn("RT1")) {
                val saveGate = Gate()
                val clearGate = Gate()
                storage.saveGate = saveGate
                storage.clearGate = clearGate
                backend.refreshAnswers = listOf(tokens("AT2", "RT2"))
                val states = recordStates()
                val restore = launch { manager.restore() }
                runCurrent()
                assertThat(saveGate.isReached).isTrue()

                launch { manager.logout() }
                runCurrent()
                saveGate.open()
                runCurrent()
                assertThat(clearGate.isReached).isTrue()
                clearGate.open()
                advanceUntilIdle()

                assertThat(restore.isCompleted).isTrue()
                assertThat(states).containsExactly(SessionState.Restoring, LOGGED_OUT)
                assertThat(storage.state).isEqualTo(StoredSessionState.None)
                assertThat(manager.sessionId).isNull()
                assertThat(backend.logouts.size).isEqualTo(1)
            }
        }

    // adversary: mob-auth-connect session-lifecycle > Splash on a slow connection, api-client > Requests time out the same on both platforms > Slow server
    @Test
    fun a_refresh_answer_that_never_ends_times_out_and_keeps_the_session() =
        runTest {
            withSession(storedAnn("RT1")) {
                // Tied to the request like the body of a real engine, so the time limit reaches it.
                val neverEnding: MockRequestHandler = { request ->
                    val dispatcher = StandardTestDispatcher(testScheduler)
                    val body = CoroutineScope(request.executionContext + dispatcher).writer { awaitCancellation() }
                    respond(body.channel, HttpStatusCode.OK, jsonHeaders)
                }
                backend.refreshAnswers = listOf(neverEnding, neverEnding, tokens("AT2", "RT2"))
                val restore = launch { manager.restore() }
                advanceTimeBy(29.seconds)
                runCurrent()
                assertThat(manager.state.value).isEqualTo(SessionState.Restoring)

                advanceTimeBy(2.seconds)
                runCurrent()
                assertThat(restore.isCompleted).isTrue()
                assertThat(manager.state.value).isEqualTo(ANN_SIGNED_IN)
                assertThat(storage.state).isEqualTo(storedAnn("RT1"))

                assertThat(manager.refresh(manager.sessionId, null))
                    .isEqualTo(RefreshOutcome.Failed(DataError.Network.REQUEST_TIMEOUT))
                assertThat(manager.refresh(manager.sessionId, null)).isEqualTo(RefreshOutcome.Ready)
            }
        }

    private class Ending(
        val name: String,
        val logoutTokens: List<String> = emptyList(),
        val end: suspend SessionSetup.() -> Unit,
    )
}
