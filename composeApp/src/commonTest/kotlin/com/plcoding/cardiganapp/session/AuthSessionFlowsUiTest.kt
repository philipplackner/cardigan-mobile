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
import assertk.assertions.doesNotContain
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.App
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.networking.get
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.di.appModules
import com.plcoding.cardiganapp.fakes.FakeAuthBackend
import com.plcoding.cardiganapp.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.fakes.FakeBoardTransferRepository
import com.plcoding.cardiganapp.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.fakes.FakeExportFileChecker
import com.plcoding.cardiganapp.fakes.FakeLabelSource
import com.plcoding.cardiganapp.fakes.FakeRemoteBoardDataSource
import com.plcoding.cardiganapp.fakes.FakeSessionStorage
import com.plcoding.cardiganapp.fakes.Gate
import com.plcoding.cardiganapp.fakes.ReceivedRequest
import com.plcoding.cardiganapp.fakes.authSession
import com.plcoding.cardiganapp.fakes.authTokens
import com.plcoding.cardiganapp.fakes.behind
import com.plcoding.cardiganapp.fakes.currentUserFor
import com.plcoding.cardiganapp.fakes.noContent
import com.plcoding.cardiganapp.fakes.problem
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
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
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

/** The real [App] with the real session, with fakes only for the backend and the storage on the device. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class AuthSessionFlowsUiTest {
    private val expiredText = "Your session has expired. Log in again to continue."
    private val connectionText = "Couldn't reach Cardigan. Check your connection and try again."
    private val isTextField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)

    private val annStored = StoredSessionState.Found(StoredSession("RT1", "ann@example.com"))
    private val annRefreshed = StoredSessionState.Found(StoredSession("RT2", "ann@example.com"))
    private val annSignedIn = SessionState.SignedIn("ann@example.com")
    private val rejectedRefresh = problem(HttpStatusCode.Unauthorized, "INVALID_REFRESH_TOKEN")

    private val backend = FakeAuthBackend()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val destinations = mutableListOf<NavDestination>()
    private lateinit var storage: FakeSessionStorage
    private lateinit var koin: Koin
    private lateinit var navController: NavHostController
    private lateinit var appViewModel: AppViewModel

    private val sessionState: SessionState get() =
        koin
            .get<SessionManager>()
            .state.value

    @AfterTest
    fun tearDown() {
        scope.cancel()
        stopKoin()
        assertThat(backend.unexpected).isEmpty()
    }

    private fun startApp(stored: StoredSessionState) {
        storage = FakeSessionStorage(stored)
        val cardigan = summary("0b5c8a6e-1f00-4a3c-9a43-6f5e0e3c1d2a", "Cardigan v1", "CRD")
        koin =
            startKoin {
                modules(
                    appModules(isDebug = false) +
                        module {
                            single<HttpClientEngine> { backend.engine }
                            single<SessionStorage> { storage }
                            single<RemoteBoardDataSource> { FakeRemoteBoardDataSource(listOf(cardigan)) }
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
            navController = rememberNavController()
            remember(navController) {
                navController.addOnDestinationChangedListener { _, destination, _ -> destinations += destination }
            }
            App(appViewModel = appViewModel, navController = navController)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.showApp(stored: StoredSessionState) {
        startApp(stored)
        showApp()
    }

    private fun ComposeUiTest.showAppSignedIn() {
        showApp(StoredSessionState.None)
        awaitLogin()
        val start = scope.async { koin.get<SessionStarter>().start(NewSession("AT1", "RT1", "ann@example.com")) }
        assertThat(await(start)).isEqualTo(Result.Success(Unit))
        awaitBoardList()
    }

    private fun ComposeUiTest.awaitTrue(condition: () -> Boolean) =
        waitUntil(timeoutMillis = 5_000, condition = condition)

    private fun <T> ComposeUiTest.await(call: Deferred<T>): T {
        awaitTrue { call.isCompleted }
        return call.getCompleted()
    }

    private fun ComposeUiTest.awaitRequest(route: String) = awaitTrue { route in backend.routes }

    private fun ComposeUiTest.awaitRequestsSettled() {
        var count = backend.requests.size
        var since = TimeSource.Monotonic.markNow()
        awaitTrue {
            if (backend.requests.size != count) {
                count = backend.requests.size
                since = TimeSource.Monotonic.markNow()
            }
            since.elapsedNow() >= 500.milliseconds
        }
        waitForIdle()
    }

    private fun ComposeUiTest.screens(): List<NavDestination> =
        runOnIdle {
            navController.currentBackStack.value
                .map { it.destination }
                .filter { it !is NavGraph }
        }

    private fun ComposeUiTest.awaitScreen(check: (NavDestination) -> Boolean) =
        awaitTrue { screens().lastOrNull()?.let(check) == true }

    private fun ComposeUiTest.awaitBoardList() = awaitScreen { it.hasRoute<BoardListRoute>() }

    private fun ComposeUiTest.awaitLogin() {
        awaitScreen { it.hasRoute<LoginRoute>() }
        onNodeWithText("Log in to Cardigan").assertExists()
    }

    private fun ComposeUiTest.awaitText(text: String) = awaitTrue { isShown(text) }

    private fun ComposeUiTest.isShown(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.assertNotShown(text: String) = assertThat(isShown(text), text).isEqualTo(false)

    private fun ComposeUiTest.assertOnlyScreenIsBoardList() =
        assertThat(screens().map { it.hasRoute<BoardListRoute>() }).containsExactly(true)

    private fun ComposeUiTest.assertOnlyScreenIsLogin() =
        assertThat(screens().map { it.hasRoute<LoginRoute>() }).containsExactly(true)

    private fun ComposeUiTest.assertSplash() {
        assertThat(screens()).isEmpty()
        assertNotShown("Log in to Cardigan")
        assertThat(onAllNodes(isTextField).fetchSemanticsNodes()).isEmpty()
    }

    private fun ComposeUiTest.logIn(email: String = "ann@example.com") {
        onAllNodes(isTextField)[0].performTextReplacement(email)
        onAllNodes(isTextField)[1].performTextReplacement("secret")
        onNodeWithText("Log in").performClick()
    }

    private fun ComposeUiTest.register() {
        onNodeWithText("Create one").performClick()
        awaitScreen { it.hasRoute<RegisterRoute>() }
        onAllNodes(isTextField)[0].performTextReplacement("ann@example.com")
        onAllNodes(isTextField)[1].performTextReplacement("Correct horse 7")
        onAllNodes(isTextField)[2].performTextReplacement("Correct horse 7")
        onNodeWithText("Create account").performClick()
    }

    private fun ComposeUiTest.logOut() = runOnIdle { appViewModel.onLogout() }

    private fun loadCurrentUser(): Deferred<Result<CurrentUserDto, NetworkError>> =
        scope.async { koin.get<HttpClient>().get<CurrentUserDto>("/users/me") }

    private fun errorTypeOf(result: Result<*, NetworkError>): DataError.Network? =
        (result as? Result.Error)?.error?.type

    private fun requestsTo(route: String): List<ReceivedRequest> = backend.requests.filter { it.route == route }

    // tests.md: mob-auth-connect A01
    @Test
    fun loginOpensTheBoardListAndStoresTheRefreshTokenAndTheBackendsEmail() =
        runComposeUiTest {
            backend.answer("POST /auth/login", authSession("AT1", "RT1", "ann@example.com"))
            showApp(StoredSessionState.None)
            awaitLogin()

            logIn(email = "Ann@Example.com")

            awaitBoardList()
            awaitRequestsSettled()
            assertOnlyScreenIsBoardList()
            assertThat(sessionState).isEqualTo(annSignedIn)
            assertThat(storage.state.value).isEqualTo(annStored)
            assertThat(storage.savedSessions).containsExactly(StoredSession("RT1", "ann@example.com"))
            assertThat(backend.routes).containsExactly("POST /auth/login")
        }

    // tests.md: mob-auth-connect A02
    @Test
    fun registerSignsTheUserIn() =
        runComposeUiTest {
            val created = authSession("AT1", "RT1", "ann@example.com", HttpStatusCode.Created)
            backend.answer("POST /auth/register", created)
            showApp(StoredSessionState.None)
            awaitLogin()

            register()

            awaitBoardList()
            awaitRequestsSettled()
            assertThat(storage.state.value).isEqualTo(annStored)
            assertThat(backend.routes).containsExactly("POST /auth/register")
        }

    // tests.md: mob-auth-connect A03
    @Test
    fun usedEmailShowsItsMessageOnRegister() =
        runComposeUiTest {
            backend.answer(
                "POST /auth/register",
                problem(HttpStatusCode.Conflict, "CONFLICT", "email" to "ALREADY_USED"),
            )
            showApp(StoredSessionState.None)
            awaitLogin()

            register()

            awaitText("An account with this email already exists.")
            assertNotShown(connectionText)
            assertThat(storage.savedSessions).isEmpty()
        }

    // tests.md: mob-auth-connect A04
    @Test
    fun wrongPasswordShowsTheBannerAndCausesNoRefresh() =
        runComposeUiTest {
            backend.answer("POST /auth/login", problem(HttpStatusCode.Unauthorized, "INVALID_CREDENTIALS"))
            showApp(StoredSessionState.None)
            awaitLogin()

            logIn()

            awaitText("Email or password is incorrect.")
            awaitRequestsSettled()
            assertOnlyScreenIsLogin()
            assertThat(backend.requests).containsExactly(
                ReceivedRequest("POST /auth/login", authorization = null, refreshToken = null),
            )
        }

    // tests.md: mob-auth-connect A05
    @Test
    fun loginThatCannotBeSavedShowsTheConnectionBannerAndEndsTheServerSession() =
        runComposeUiTest {
            backend.answer("POST /auth/login", authSession("AT1", "RT1", "ann@example.com"))
            backend.answer("POST /auth/logout", noContent)
            showApp(StoredSessionState.None)
            storage.saveResult = Result.Error(SessionStorageError)
            awaitLogin()

            logIn()

            awaitText(connectionText)
            awaitRequest("POST /auth/logout")
            awaitRequestsSettled()
            assertOnlyScreenIsLogin()
            onNodeWithText(connectionText).assertExists()
            assertThat(sessionState).isInstanceOf<SessionState.SignedOut>()
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(requestsTo("POST /auth/logout").map { it.refreshToken }).containsExactly("RT1")
        }

    // tests.md: mob-auth-connect A06
    @Test
    fun registerThatCannotBeSavedShowsTheConnectionBannerOnRegister() =
        runComposeUiTest {
            val created = authSession("AT1", "RT1", "ann@example.com", HttpStatusCode.Created)
            backend.answer("POST /auth/register", created)
            backend.answer("POST /auth/logout", noContent)
            showApp(StoredSessionState.None)
            storage.saveResult = Result.Error(SessionStorageError)
            awaitLogin()

            register()

            awaitText(connectionText)
            awaitRequestsSettled()
            assertThat(screens().last().hasRoute<RegisterRoute>()).isEqualTo(true)
            onNodeWithText(connectionText).assertExists()
            assertThat(sessionState).isInstanceOf<SessionState.SignedOut>()
        }

    // tests.md: mob-auth-connect A07
    @Test
    fun storedSessionThatCannotBeReadOpensLoginWithTheExpiredBanner() =
        runComposeUiTest {
            showApp(StoredSessionState.Unreadable)

            awaitLogin()
            awaitRequestsSettled()
            onNodeWithText(expiredText).assertExists()
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(backend.requests).isEmpty()
        }

    // tests.md: mob-auth-connect A08
    @Test
    fun splashStaysUntilASlowRestoreTimesOutThenTheBoardListOpens() =
        runComposeUiTest {
            val gate = Gate()
            val timeout: MockRequestHandler = { throw SocketTimeoutException("No answer") }
            backend.answer("POST /auth/refresh", timeout.behind(gate))
            showApp(annStored)
            awaitRequest("POST /auth/refresh")
            waitForIdle()
            assertSplash()

            gate.open()

            awaitBoardList()
            assertOnlyScreenIsBoardList()
            assertThat(storage.state.value).isEqualTo(annStored)
        }

    // tests.md: mob-auth-connect A09
    @Test
    fun successfulRestoreOpensTheBoardListFirst() =
        runComposeUiTest {
            val gate = Gate()
            backend.answer("POST /auth/refresh", authTokens("AT2", "RT2").behind(gate))
            showApp(annStored)
            awaitRequest("POST /auth/refresh")

            gate.open()

            awaitBoardList()
            awaitRequestsSettled()
            assertThat(destinations.map { it.hasRoute<BoardListRoute>() }).containsExactly(true)
            assertThat(sessionState).isEqualTo(annSignedIn)
        }

    // tests.md: mob-auth-connect A10
    @Test
    fun sessionRejectedAtStartOpensLoginWithTheExpiredBanner() =
        runComposeUiTest {
            backend.answer("POST /auth/refresh", rejectedRefresh)
            showApp(annStored)

            awaitLogin()
            onNodeWithText(expiredText).assertExists()
            assertThat(destinations.map { it.hasRoute<LoginRoute>() }).containsExactly(true)
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
        }

    // tests.md: mob-auth-connect A11
    @Test
    fun refreshRejectedWhileTheAppIsOpenEndsTheSession() =
        runComposeUiTest {
            backend.answer("GET /users/me", problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED"))
            backend.answer("POST /auth/refresh", rejectedRefresh)
            showAppSignedIn()

            val result = await(loadCurrentUser())

            awaitLogin()
            awaitRequestsSettled()
            onNodeWithText(expiredText).assertExists()
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(backend.routes).containsExactly("GET /users/me", "POST /auth/refresh")
            assertThat(requestsTo("POST /auth/refresh").map { it.authorization }).containsExactly(null)
            assertThat(errorTypeOf(result)).isEqualTo(DataError.Network.UNAUTHORIZED)
        }

    // tests.md: mob-auth-connect A12
    @Test
    fun second401AfterTheRetryEndsTheSessionWithoutAnotherRefresh() =
        runComposeUiTest {
            backend.answer("GET /users/me", problem(HttpStatusCode.Unauthorized, "UNAUTHENTICATED"))
            backend.answer("POST /auth/refresh", authTokens("AT2", "RT2"))
            showAppSignedIn()

            await(loadCurrentUser())

            awaitLogin()
            awaitRequestsSettled()
            onNodeWithText(expiredText).assertExists()
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(backend.requests).containsExactly(
                ReceivedRequest("GET /users/me", authorization = "Bearer AT1", refreshToken = null),
                ReceivedRequest("POST /auth/refresh", authorization = null, refreshToken = "RT1"),
                ReceivedRequest("GET /users/me", authorization = "Bearer AT2", refreshToken = null),
            )
        }

    // tests.md: mob-auth-connect A13
    @Test
    fun refreshedTokenThatCannotBeSavedEndsTheSession() =
        runComposeUiTest {
            backend.answer("GET /users/me", currentUserFor("AT2"))
            backend.answer("POST /auth/refresh", authTokens("AT2", "RT2"))
            backend.answer("POST /auth/logout", noContent)
            showAppSignedIn()
            storage.saveResult = Result.Error(SessionStorageError)

            await(loadCurrentUser())

            awaitLogin()
            awaitRequest("POST /auth/logout")
            awaitRequestsSettled()
            onNodeWithText(expiredText).assertExists()
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(requestsTo("GET /users/me").size).isEqualTo(1)
            assertThat(backend.requests.map { it.authorization }).doesNotContain("Bearer AT2")
            assertThat(requestsTo("POST /auth/logout").map { it.refreshToken }).containsExactly("RT2")
        }

    // tests.md: mob-auth-connect A14
    @Test
    fun logoutDuringARefreshWins() =
        runComposeUiTest {
            val gate = Gate()
            backend.answer("GET /users/me", currentUserFor("AT2"))
            backend.answer("POST /auth/refresh", authTokens("AT2", "RT2").behind(gate))
            backend.answer("POST /auth/logout", noContent)
            showAppSignedIn()
            val call = loadCurrentUser()
            awaitRequest("POST /auth/refresh")

            logOut()
            awaitLogin()
            assertNotShown(expiredText)

            gate.open()
            await(call)
            awaitRequestsSettled()
            assertOnlyScreenIsLogin()
            assertNotShown(expiredText)
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(requestsTo("GET /users/me").size).isEqualTo(1)
        }

    // tests.md: mob-auth-connect A15
    @Test
    fun failedLogoutRequestIsIgnoredAndNotRepeated() =
        runComposeUiTest {
            backend.answer("POST /auth/logout", problem(HttpStatusCode.InternalServerError, "INTERNAL_ERROR"))
            showAppSignedIn()

            logOut()

            awaitLogin()
            awaitRequest("POST /auth/logout")
            awaitRequestsSettled()
            assertOnlyScreenIsLogin()
            assertNotShown(expiredText)
            assertNotShown(connectionText)
            assertThat(storage.state.value).isEqualTo(StoredSessionState.None)
            assertThat(requestsTo("POST /auth/logout").map { it.refreshToken }).containsExactly("RT1")
        }

    // tests.md: mob-auth-connect A26
    @Test
    fun appReopenedDuringTheSplashWaitsForTheSameRestore() =
        runComposeUiTest {
            val gate = Gate()
            backend.answer("POST /auth/refresh", authTokens("AT2", "RT2").behind(gate))
            startApp(annStored)
            val first = koin.get<AppViewModel>()
            awaitRequest("POST /auth/refresh")
            first.viewModelScope.cancel()

            showApp()
            assertSplash()

            gate.open()
            awaitBoardList()
            awaitRequestsSettled()
            assertOnlyScreenIsBoardList()
            assertThat(storage.state.value).isEqualTo(annRefreshed)
            assertThat(requestsTo("POST /auth/refresh").size).isEqualTo(1)
        }
}
