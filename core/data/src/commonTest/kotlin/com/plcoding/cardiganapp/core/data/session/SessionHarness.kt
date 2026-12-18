package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.time.Duration

internal val annSession = NewSession(accessToken = "AT1", refreshToken = "RT1", email = ANN_EMAIL)
internal val bobSession = NewSession(accessToken = "BT1", refreshToken = "BR1", email = "bob@example.com")
internal val annStored = StoredSessionState.Found(StoredSession("RT1", ANN_EMAIL))
internal val bobStored = StoredSessionState.Found(StoredSession("BR1", "bob@example.com"))

internal fun annStoredWith(refreshToken: String) = StoredSessionState.Found(StoredSession(refreshToken, ANN_EMAIL))

/** The real session classes, wired as `coreDataModule` wires them. */
internal class SessionParts(
    storage: SessionStorage,
    api: SessionApi,
    scope: CoroutineScope,
) {
    private val store = SessionStore(storage)
    val tokens = TokenRefresher(store, api, scope)
    val manager = DefaultSessionManager(store, tokens, api, scope)
}

/**
 * The real [DefaultSessionManager], [TokenRefresher] and [SessionApi] with a fake storage and backend, all on the
 * virtual time of [testScope]. While a gate is closed, use [runCurrent]: advancing until idle would
 * also run the 30-second request timeout.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SessionHarness(
    private val testScope: TestScope,
    stored: StoredSessionState,
) : CoroutineScope by testScope {
    private val dispatcher = StandardTestDispatcher(testScope.testScheduler)
    private val appScope = CoroutineScope(SupervisorJob() + dispatcher)
    val events = EventLog()
    val storage = FakeSessionStorage(stored, events)
    val backend = FakeBackend(events, dispatcher)
    private val parts = newParts()
    val manager = parts.manager
    val tokens = parts.tokens
    val state: SessionState get() = manager.state.value
    val currentTime: Long get() = testScope.currentTime

    /** A second set of session classes on the same storage and backend, as after an app restart. */
    fun newManager() = newParts().manager

    private fun newParts() = SessionParts(storage, SessionApi(HttpClientFactory.create(backend.engine)), appScope)

    suspend fun signInAnn() {
        assertThat(manager.start(annSession), name = "sign-in").isEqualTo(Result.Success(Unit))
    }

    /** Every state from now on, the current one first. */
    fun recordStates(): List<SessionState> {
        val states = mutableListOf<SessionState>()
        appScope.launch(UnconfinedTestDispatcher(testScope.testScheduler)) { manager.state.collect { states += it } }
        return states
    }

    fun runCurrent() = testScope.runCurrent()

    fun advanceUntilIdle() = testScope.advanceUntilIdle()

    fun advanceBy(time: Duration) {
        testScope.advanceTimeBy(time)
        testScope.runCurrent()
    }

    fun close() = appScope.cancel()
}

/** Runs [block] with its own harness, so a parameterized test can have one per case. */
internal suspend fun TestScope.withSession(
    stored: StoredSessionState = StoredSessionState.None,
    block: suspend SessionHarness.() -> Unit,
) {
    val harness = SessionHarness(this, stored)
    try {
        harness.block()
        harness.backend.assertNoUnexpectedRequests()
    } finally {
        harness.close()
    }
}

internal fun sessionTest(
    stored: StoredSessionState = StoredSessionState.None,
    block: suspend SessionHarness.() -> Unit,
) = runTest { withSession(stored, block) }
