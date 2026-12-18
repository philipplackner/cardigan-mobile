package com.plcoding.cardiganapp.toast

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import assertk.assertThat
import assertk.assertions.isEmpty
import cardiganapp.composeapp.generated.resources.Res
import cardiganapp.composeapp.generated.resources.shell_boards_heading
import com.plcoding.cardiganapp.App
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.di.appModules
import com.plcoding.cardiganapp.fakes.FakeBoardTransferRepository
import com.plcoding.cardiganapp.fakes.FakeExportFileChecker
import com.plcoding.cardiganapp.fakes.FakeRemoteBoardDataSource
import com.plcoding.cardiganapp.fakes.FakeSessionManager
import com.plcoding.cardiganapp.fakes.summary
import com.plcoding.cardiganapp.feature.boards.domain.RemoteBoardDataSource
import com.plcoding.cardiganapp.feature.transfer.domain.BoardTransferRepository
import com.plcoding.cardiganapp.feature.transfer.domain.ExportFileChecker
import com.plcoding.cardiganapp.feature.transfer.domain.ImportError
import com.plcoding.cardiganapp.session.AppViewModel
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test

// Break vectors: a clear as a one-time event that a stopped host misses, a message the host already took.
@OptIn(ExperimentalTestApi::class)
class AppToastHostUiTest {
    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    private val owner = TestLifecycleOwner()
    private lateinit var koin: Koin
    private val controller get() = koin.get<AppToastController>()

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    private fun ComposeUiTest.showApp() {
        val session = FakeSessionManager(restoreTo = SessionState.SignedIn("ann@example.com"))
        val board = summary("0b5c8a6e-1f00-4a3c-9a43-6f5e0e3c1d2a", "Cardigan v1", "CRD")
        koin =
            startKoin {
                modules(
                    appModules() +
                        module {
                            single<SessionManager> { session }
                            single<RemoteBoardDataSource> { FakeRemoteBoardDataSource(listOf(board)) }
                            single<BoardTransferRepository> {
                                FakeBoardTransferRepository(Result.Error(ImportError.Failed))
                            }
                            single<ExportFileChecker> { FakeExportFileChecker(null) }
                        },
                )
            }.koin
        val appViewModel = koin.get<AppViewModel>()
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { App(appViewModel = appViewModel) }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasContentDescription("Cardigan v1,", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun error(text: String) = ToastMessage(UiText.DynamicString(text), ToastType.Error)

    private fun ComposeUiTest.count(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun ComposeUiTest.awaitText(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.moveTo(state: Lifecycle.State) {
        runOnUiThread { owner.registry.currentState = state }
        waitForIdle()
    }

    private fun ComposeUiTest.assertLaterMessageShows() {
        runOnUiThread { controller.show(error("later message")) }
        awaitText("later message")
    }

    // Runs the clock for a second and checks that [text] shows on no frame more than [allowed] times.
    private fun ComposeUiTest.assertNeverMoreThan(
        allowed: Int,
        text: String,
    ) {
        repeat(60) {
            mainClock.advanceTimeByFrame()
            assertThat(List((count(text) - allowed).coerceAtLeast(0)) { text }, "toast on frame $it").isEmpty()
        }
    }

    // tests.md: mob-card-dnd-search-filter C70
    @Test
    fun aMessageClearedBeforeItsTextIsResolvedNeverShows() =
        runComposeUiTest {
            showApp()
            // why: a resource text, because its text is resolved in a coroutine. The sidebar may show it as well.
            val text = "Boards"
            val before = count(text)
            runOnUiThread {
                controller.show(ToastMessage(UiText.Resource(Res.string.shell_boards_heading), ToastType.Error))
                controller.clear()
            }
            assertNeverMoreThan(before, text)
            assertLaterMessageShows()
        }

    // tests.md: mob-card-dnd-search-filter C70
    @Test
    fun aToastOnScreenIsGoneWhenTheStoppedAppReturnsAfterAClear() =
        runComposeUiTest {
            showApp()
            runOnUiThread { controller.show(error("first message")) }
            awaitText("first message")

            moveTo(Lifecycle.State.CREATED)
            runOnUiThread { controller.clear() }
            moveTo(Lifecycle.State.RESUMED)

            waitUntil(timeoutMillis = 5_000) { count("first message") == 0 }
            assertLaterMessageShows()
            assertNeverMoreThan(0, "first message")
        }

    // tests.md: mob-card-dnd-search-filter C70
    @Test
    fun aMessageShownAndClearedWhileTheAppIsStoppedNeverShows() =
        runComposeUiTest {
            showApp()
            moveTo(Lifecycle.State.CREATED)
            runOnUiThread {
                controller.show(error("first message"))
                controller.clear()
            }
            moveTo(Lifecycle.State.RESUMED)

            assertNeverMoreThan(0, "first message")
            assertLaterMessageShows()
        }
}
