package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SignOutReason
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

internal val ANN = NewSession("AT1", "RT1", "ann@example.com")
internal val BOB = NewSession("BT1", "BR1", "bob@example.com")
internal val ANN_SIGNED_IN = SessionState.SignedIn("ann@example.com")
internal val LOGGED_OUT = SessionState.SignedOut(SignOutReason.LoggedOut)
internal val EXPIRED = SessionState.SignedOut(SignOutReason.Expired)

internal fun storedAnn(refreshToken: String) = StoredSessionState.Found(StoredSession(refreshToken, "ann@example.com"))

/** A real [DefaultSessionManager] on the test's virtual time, with a fake storage and a fake backend. */
internal class SessionSetup(
    private val testScope: TestScope,
    stored: StoredSessionState,
) {
    val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScope.testScheduler))
    val storage = FakeSessionStorage(stored)
    val backend = FakeAuthBackend(testScope.testScheduler)
    val manager = newManager()

    fun newManager() = DefaultSessionManager(storage, SessionApi(HttpClientFactory.create(backend.engine)), scope)

    suspend fun signIn(session: NewSession) {
        assertThat(manager.start(session)).isEqualTo(Result.Success(Unit))
    }

    /** Every state from now on, the current one first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun recordStates(): List<SessionState> {
        val states = mutableListOf<SessionState>()
        scope.launch(UnconfinedTestDispatcher(testScope.testScheduler)) {
            manager.state.collect { states += it }
        }
        return states
    }
}

/** Runs [block] on a fresh [SessionSetup] and fails if the backend got a request it has no answer for. */
internal suspend fun TestScope.withSession(
    stored: StoredSessionState = StoredSessionState.None,
    block: suspend SessionSetup.() -> Unit,
) {
    val setup = SessionSetup(this, stored)
    try {
        setup.block()
        assertThat(setup.backend.unexpected, "unexpected requests").isEmpty()
    } finally {
        setup.scope.cancel()
    }
}
