package com.plcoding.cardiganapp.session

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import com.plcoding.cardiganapp.App
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.networking.get
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.di.appModules
import com.plcoding.cardiganapp.fakes.BackendAnswer
import com.plcoding.cardiganapp.fakes.FakeAuthBackend
import com.plcoding.cardiganapp.fakes.FakeAuthBackend.Companion.LOGIN
import com.plcoding.cardiganapp.fakes.FakeAuthBackend.Companion.LOGOUT
import com.plcoding.cardiganapp.fakes.FakeAuthBackend.Companion.ME
import com.plcoding.cardiganapp.fakes.FakeAuthBackend.Companion.REFRESH
import com.plcoding.cardiganapp.fakes.FakeAuthBackend.Companion.REGISTER
import com.plcoding.cardiganapp.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.fakes.FakeBoardTransferRepository
import com.plcoding.cardiganapp.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.fakes.FakeExportFileChecker
import com.plcoding.cardiganapp.fakes.FakeLabelSource
import com.plcoding.cardiganapp.fakes.FakeRemoteBoardDataSource
import com.plcoding.cardiganapp.fakes.FakeSessionStorage
import com.plcoding.cardiganapp.fakes.newSession
import com.plcoding.cardiganapp.fakes.noContent
import com.plcoding.cardiganapp.fakes.problem
import com.plcoding.cardiganapp.fakes.refreshedTokens
import com.plcoding.cardiganapp.fakes.summary
import com.plcoding.cardiganapp.feature.auth.presentation.navigation.LoginRoute
import com.plcoding.cardiganapp.feature.auth.presentation.navigation.RegisterRoute
import com.plcoding.cardiganapp.feature.boards.domain.RemoteBoardDataSource
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateRepository
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardListRoute
import com.plcoding.cardiganapp.feature.transfer.domain.BoardTransferRepository
import com.plcoding.cardiganapp.feature.transfer.domain.ExportFileChecker
import com.plcoding.cardiganapp.feature.transfer.domain.ImportError
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** The real [App], session and auth repository, with fakes only for the HTTP engine, the storage and the boards. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class AuthSessionFlowsUiTest {
    private val expiredBanner = "Your session has expired. Log in again to continue."
    private val connectionBanner = "Couldn't reach Cardigan. Check your connection and try again."
    private val loginTitle = "Log in to Cardigan"
    private val isTextField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
    private val signedInAnn = SessionState.SignedIn("ann@example.com")
    private val annStored = StoredSessionState.Found(StoredSession("RT1", "ann@example.com"))

    private val unauthenticated: BackendAnswer = { problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED") }
    private val loggedOut: BackendAnswer = { noContent() }
    private val refreshed: BackendAnswer = { refreshedTokens() }

    private val background = CoroutineScope(Dispatchers.Default)
    private val destinations = mutableListOf<NavDestination>()
    private lateinit var backend: FakeAuthBackend
    private lateinit var storage: FakeSessionStorage
    private lateinit var koin: Koin
    private lateinit var navController: NavHostController
    private lateinit var appViewModel: AppViewModel

    @AfterTest
    fun tearDown() {
        background.cancel()
        stopKoin()
        assertThat(backend.unexpected, name = "unexpected requests").isEmpty()
    }

    private fun startApp(
        stored: StoredSessionState,
        vararg answers: Pair<String, BackendAnswer>,
    ) {
        backend = FakeAuthBackend(*answers)
        storage = FakeSessionStorage(stored)
        koin =
            startKoin {
                modules(
                    appModules(isDebug = false) +
                        module {
                            single<HttpClientEngine> { backend.engine }
                            single<SessionStorage> { storage }
                            single<RemoteBoardDataSource> {
                                FakeRemoteBoardDataSource(
                                    listOf(summary("0b5c8a6e-1f00-4a3c-9a43-6f5e0e3c1d2a", "Cardigan v1", "CRD")),
                                )
                            }
                            single<BoardTransferRepository> {
                                FakeBoardTransferRepository(Result.Error(ImportError.Failed))
                            }
                            single<ExportFileChecker> { FakeExportFileChecker(null) }
                            single<BoardDetailRepository> { FakeBoardDetailRepository() }
                            single<CardCreateRepository> { FakeCardCreateRepository }
                            single<LabelSource> { FakeLabelSource }
                        },
                )
            }.koin
    }

    private fun ComposeUiTest.showApp() {
        appViewModel = koin.get<AppViewModel>()
        setContent {
            val controller = rememberNavController()
            remember(controller) {
                controller.addOnDestinationChangedListener { _, destination, _ -> destinations += destination }
                navController = controller
                controller
            }
            App(appViewModel = appViewModel, navController = controller)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.showAppSignedIn(vararg answers: Pair<String, BackendAnswer>) {
        startApp(StoredSessionState.None, *answers)
        showApp()
        awaitLogin()
        val started =
            background.async {
                koin.get<SessionStarter>().start(NewSession("AT1", "RT1", "ann@example.com"))
            }
        waitUntil(timeoutMillis = 5_000) { started.isCompleted }
        assertThat(started.getCompleted(), name = "sign-in").isEqualTo(Result.Success(Unit))
        awaitBoardList()
    }

    private val sessionState: SessionState get() =
        koin
            .get<SessionManager>()
            .state.value

    private fun requestMe(): Deferred<Result<CurrentUserDto, NetworkError>> =
        background.async { koin.get<HttpClient>().get<CurrentUserDto>(ME) }

    private fun ComposeUiTest.screens(): List<NavDestination> =
        runOnIdle {
            navController.currentBackStack.value
                .map { it.destination }
                .filter { it !is NavGraph }
        }

    private fun ComposeUiTest.awaitScreen(check: (NavDestination) -> Boolean) =
        waitUntil(timeoutMillis = 5_000) { screens().lastOrNull()?.let(check) == true }

    private fun ComposeUiTest.awaitBoardList() = awaitScreen { it.hasRoute<BoardListRoute>() }

    private fun ComposeUiTest.awaitLogin() {
        awaitScreen { it.hasRoute<LoginRoute>() }
        awaitText(loginTitle)
    }

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 5_000) { shows(text) }

    private fun ComposeUiTest.shows(text: String): Boolean =
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.awaitRequest(path: String) =
        waitUntil(timeoutMillis = 5_000) { backend.requestsTo(path).isNotEmpty() }

    private fun ComposeUiTest.awaitNoMoreRequests() {
        var count = -1
        var since = TimeSource.Monotonic.markNow()
        waitUntil(timeoutMillis = 10_000) {
            if (backend.requests.size != count) {
                count = backend.requests.size
                since = TimeSource.Monotonic.markNow()
            }
            since.elapsedNow() > 500.milliseconds
        }
        waitForIdle()
    }

    private fun ComposeUiTest.assertOnlyBoardList() =
        assertThat(screens().map { it.hasRoute<BoardListRoute>() }, name = "board list is the only screen")
            .containsExactly(true)

    private fun ComposeUiTest.assertNothingIsShown() {
        assertThat(screens()).isEmpty()
        assertThat(shows(loginTitle), name = "login title shown").isEqualTo(false)
        assertThat(onAllNodes(isTextField).fetchSemanticsNodes()).isEmpty()
    }

    private fun ComposeUiTest.assertBanners(
        expired: Boolean = false,
        connection: Boolean = false,
    ) {
        assertThat(shows(expiredBanner), name = "expired banner shown").isEqualTo(expired)
        assertThat(shows(connectionBanner), name = "connection banner shown").isEqualTo(connection)
    }

    private fun ComposeUiTest.logIn(
        email: String = "ann@example.com",
        password: String = "secret",
    ) {
        awaitLogin()
        onAllNodes(isTextField)[0].performTextReplacement(email)
        onAllNodes(isTextField)[1].performTextReplacement(password)
        onNodeWithText("Log in").performClick()
    }

    private fun ComposeUiTest.registerAnn() {
        awaitLogin()
        onNodeWithText("Create one").performClick()
        awaitScreen { it.hasRoute<RegisterRoute>() }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(isTextField).fetchSemanticsNodes().size == 3 }
        onAllNodes(isTextField)[0].performTextReplacement("ann@example.com")
        onAllNodes(isTextField)[1].performTextReplacement("Correct horse 7")
        onAllNodes(isTextField)[2].performTextReplacement("Correct horse 7")
        onNodeWithText("Create account").performClick()
    }

    // tests.md: mob-auth-connect A01
    @Test
    fun a_login_opens_the_board_list_and_stores_the_refresh_token_and_the_backends_email() =
        runComposeUiTest {
            startApp(StoredSessionState.None, LOGIN to { newSession(HttpStatusCode.OK) })
            showApp()

            logIn(email = "Ann@Example.com")

            awaitBoardList()
            awaitNoMoreRequests()
            assertOnlyBoardList()
            assertThat(sessionState).isEqualTo(signedInAnn)
            assertThat(storage.state).isEqualTo(annStored)
            assertThat(storage.savedSessions).containsExactly(StoredSession("RT1", "ann@example.com"))
            assertThat(backend.paths).containsExactly(LOGIN)
        }

    // tests.md: mob-auth-connect A02
    @Test
    fun a_register_signs_the_user_in() =
        runComposeUiTest {
            startApp(StoredSessionState.None, REGISTER to { newSession(HttpStatusCode.Created) })
            showApp()

            registerAnn()

            awaitBoardList()
            awaitNoMoreRequests()
            assertThat(storage.state).isEqualTo(annStored)
            assertThat(backend.paths).containsExactly(REGISTER)
        }

    // tests.md: mob-auth-connect A03
    @Test
    fun a_used_email_shows_its_message_on_register() =
        runComposeUiTest {
            startApp(
                StoredSessionState.None,
                REGISTER to { problem(HttpStatusCode.Conflict, "CONFLICT", field = "email" to "ALREADY_USED") },
            )
            showApp()

            registerAnn()

            awaitText("An account with this email already exists.")
            assertBanners(connection = false)
            assertThat(storage.savedSessions).isEmpty()
        }

    // tests.md: mob-auth-connect A04
    @Test
    fun a_wrong_password_shows_the_banner_and_causes_no_refresh() =
        runComposeUiTest {
            startApp(
                StoredSessionState.None,
                LOGIN to { problem(HttpStatusCode.Unauthorized, "INVALID_CREDENTIALS") },
            )
            showApp()

            logIn()

            awaitText("Email or password is incorrect.")
            awaitNoMoreRequests()
            assertThat(screens().last().hasRoute<LoginRoute>()).isEqualTo(true)
            assertThat(backend.paths).containsExactly(LOGIN)
            assertThat(
                backend.requests
                    .single()
                    .authorization,
            ).isNull()
        }

    // tests.md: mob-auth-connect A05
    @Test
    fun a_login_that_cannot_be_saved_shows_the_connection_banner_and_ends_the_server_session() =
        runComposeUiTest {
            startApp(StoredSessionState.None, LOGIN to { newSession(HttpStatusCode.OK) }, LOGOUT to loggedOut)
            storage.failSaves()
            showApp()

            logIn()

            awaitText(connectionBanner)
            awaitRequest(LOGOUT)
            awaitNoMoreRequests()
            assertThat(screens().last().hasRoute<LoginRoute>()).isEqualTo(true)
            assertThat(sessionState).isInstanceOf<SessionState.SignedOut>()
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.requestsTo(LOGOUT).map { it.refreshToken }).containsExactly("RT1")
        }

    // tests.md: mob-auth-connect A06
    @Test
    fun a_register_that_cannot_be_saved_shows_the_connection_banner_on_register() =
        runComposeUiTest {
            startApp(StoredSessionState.None, REGISTER to { newSession(HttpStatusCode.Created) }, LOGOUT to loggedOut)
            storage.failSaves()
            showApp()

            registerAnn()

            awaitText(connectionBanner)
            awaitNoMoreRequests()
            assertThat(screens().last().hasRoute<RegisterRoute>()).isEqualTo(true)
            assertBanners(connection = true)
            assertThat(sessionState).isInstanceOf<SessionState.SignedOut>()
        }

    // tests.md: mob-auth-connect A07
    @Test
    fun a_stored_session_that_cannot_be_read_opens_login_with_the_expired_banner() =
        runComposeUiTest {
            startApp(StoredSessionState.Unreadable)
            showApp()

            awaitLogin()
            awaitNoMoreRequests()
            assertBanners(expired = true)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(storage.clearCalls).isGreaterThan(0)
            assertThat(backend.requests).isEmpty()
        }

    // tests.md: mob-auth-connect A08
    @Test
    fun the_splash_stays_until_a_slow_restore_times_out_and_then_the_board_list_opens() =
        runComposeUiTest {
            val gate = CompletableDeferred<Unit>()
            startApp(
                annStored,
                REFRESH to {
                    gate.await()
                    throw SocketTimeoutException("read", null)
                },
            )
            showApp()
            awaitRequest(REFRESH)
            awaitNoMoreRequests()
            assertNothingIsShown()

            gate.complete(Unit)

            awaitBoardList()
            assertOnlyBoardList()
            assertThat(storage.state).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect A09
    @Test
    fun a_successful_restore_opens_the_board_list_first() =
        runComposeUiTest {
            val gate = CompletableDeferred<Unit>()
            startApp(
                annStored,
                REFRESH to {
                    gate.await()
                    refreshedTokens()
                },
            )
            showApp()
            awaitRequest(REFRESH)

            gate.complete(Unit)

            awaitBoardList()
            awaitNoMoreRequests()
            assertThat(destinations.map { it.hasRoute<BoardListRoute>() }, name = "destinations are the board list")
                .containsExactly(true)
            assertThat(sessionState).isEqualTo(signedInAnn)
        }

    // tests.md: mob-auth-connect A10
    @Test
    fun a_session_rejected_at_start_opens_login_with_the_expired_banner() =
        runComposeUiTest {
            startApp(annStored, REFRESH to { problem(HttpStatusCode.Unauthorized, "INVALID_REFRESH_TOKEN") })
            showApp()

            awaitLogin()
            assertThat(destinations.first().hasRoute<LoginRoute>(), name = "login is the first screen").isEqualTo(true)
            assertBanners(expired = true)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
        }

    // tests.md: mob-auth-connect A11
    @Test
    fun a_refresh_rejected_while_the_app_is_open_ends_the_session() =
        runComposeUiTest {
            showAppSignedIn(
                ME to unauthenticated,
                REFRESH to { problem(HttpStatusCode.Unauthorized, "INVALID_REFRESH_TOKEN") },
            )

            val call = requestMe()

            awaitLogin()
            awaitNoMoreRequests()
            assertBanners(expired = true)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.paths).containsExactly(ME, REFRESH)
            assertThat(
                backend
                    .requestsTo(REFRESH)
                    .single()
                    .authorization,
            ).isNull()
            waitUntil(timeoutMillis = 5_000) { call.isCompleted }
            val result = call.getCompleted()
            assertThat(result).isInstanceOf<Result.Error<NetworkError>>()
            assertThat((result as Result.Error<NetworkError>).error.type).isEqualTo(DataError.Network.UNAUTHORIZED)
        }

    // tests.md: mob-auth-connect A12
    @Test
    fun a_second_401_after_the_retry_ends_the_session_without_another_refresh() =
        runComposeUiTest {
            showAppSignedIn(ME to unauthenticated, REFRESH to refreshed)

            requestMe()

            awaitLogin()
            awaitNoMoreRequests()
            assertBanners(expired = true)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.requests.map { it.path to it.authorization })
                .containsExactly(ME to "Bearer AT1", REFRESH to null, ME to "Bearer AT2")
        }

    // tests.md: mob-auth-connect A13
    @Test
    fun a_refreshed_token_that_cannot_be_saved_ends_the_session() =
        runComposeUiTest {
            showAppSignedIn(ME to unauthenticated, REFRESH to refreshed, LOGOUT to loggedOut)
            storage.failSaves()

            requestMe()

            awaitLogin()
            awaitRequest(LOGOUT)
            awaitNoMoreRequests()
            assertBanners(expired = true)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.requestsTo(ME).map { it.authorization }).containsExactly("Bearer AT1")
            assertThat(backend.requests.filter { it.authorization == "Bearer AT2" }).isEmpty()
            assertThat(backend.requestsTo(LOGOUT).map { it.refreshToken }).containsExactly("RT2")
        }

    // tests.md: mob-auth-connect A14
    @Test
    fun a_logout_during_a_refresh_wins() =
        runComposeUiTest {
            val gate = CompletableDeferred<Unit>()
            showAppSignedIn(
                ME to unauthenticated,
                REFRESH to {
                    gate.await()
                    refreshedTokens()
                },
                LOGOUT to loggedOut,
            )

            requestMe()
            awaitRequest(REFRESH)
            runOnIdle { appViewModel.onLogout() }
            awaitLogin()
            assertBanners(expired = false)

            gate.complete(Unit)
            awaitNoMoreRequests()
            assertThat(screens().last().hasRoute<LoginRoute>()).isEqualTo(true)
            assertBanners(expired = false)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.requestsTo(ME)).hasSize(1)
        }

    // tests.md: mob-auth-connect A15
    @Test
    fun a_failed_logout_request_is_ignored_and_not_repeated() =
        runComposeUiTest {
            showAppSignedIn(LOGOUT to { problem(HttpStatusCode.InternalServerError, "INTERNAL_ERROR") })

            runOnIdle { appViewModel.onLogout() }

            awaitLogin()
            awaitRequest(LOGOUT)
            awaitNoMoreRequests()
            assertBanners(expired = false, connection = false)
            assertThat(storage.state).isEqualTo(StoredSessionState.None)
            assertThat(backend.requestsTo(LOGOUT).map { it.refreshToken }).containsExactly("RT1")
        }

    // tests.md: mob-auth-connect A26
    @Test
    fun an_app_reopened_during_the_splash_waits_for_the_same_restore() =
        runComposeUiTest {
            val gate = CompletableDeferred<Unit>()
            startApp(
                annStored,
                REFRESH to {
                    gate.await()
                    refreshedTokens()
                },
            )
            val closedApp = koin.get<AppViewModel>()
            awaitRequest(REFRESH)
            closedApp.viewModelScope.cancel()

            showApp()
            awaitNoMoreRequests()
            assertThat(screens()).isEmpty()

            gate.complete(Unit)
            awaitBoardList()
            awaitNoMoreRequests()
            assertOnlyBoardList()
            assertThat(storage.state).isEqualTo(StoredSessionState.Found(StoredSession("RT2", "ann@example.com")))
            assertThat(backend.requestsTo(REFRESH)).hasSize(1)
        }
}
