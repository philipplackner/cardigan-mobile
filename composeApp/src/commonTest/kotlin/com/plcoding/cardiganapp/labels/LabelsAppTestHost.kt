package com.plcoding.cardiganapp.labels

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.plcoding.cardiganapp.App
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.di.appModules
import com.plcoding.cardiganapp.fakes.FakeAuthRepository
import com.plcoding.cardiganapp.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.fakes.FakeBoardTransferRepository
import com.plcoding.cardiganapp.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.fakes.FakeExportFileChecker
import com.plcoding.cardiganapp.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.fakes.FakeLabelSource
import com.plcoding.cardiganapp.fakes.FakeRemoteBoardDataSource
import com.plcoding.cardiganapp.fakes.FakeSessionManager
import com.plcoding.cardiganapp.fakes.RecordingToastController
import com.plcoding.cardiganapp.fakes.summary
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import com.plcoding.cardiganapp.feature.boards.domain.RemoteBoardDataSource
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateRepository
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.transfer.domain.BoardTransferRepository
import com.plcoding.cardiganapp.feature.transfer.domain.ExportFileChecker
import com.plcoding.cardiganapp.feature.transfer.domain.ImportError
import com.plcoding.cardiganapp.session.AppViewModel
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/**
 * The real [App] for a signed-in user, with fakes at the network boundaries and the labels page
 * backed by a [FakeLabelRepository]. App measures its window class from the window, so the window
 * size is set for [windowClass]. Call [close] after each test.
 */
@OptIn(ExperimentalTestApi::class)
class LabelsAppTestHost(
    labels: List<Label>,
) {
    val boardName = "Cardigan v1"
    val labelRepository = FakeLabelRepository(labels)
    private val board = summary("0b5c8a6e-1f00-4a3c-9a43-6f5e0e3c1d2a", boardName, "CRD")
    lateinit var navController: NavHostController
        private set

    fun show(
        test: ComposeUiTest,
        windowClass: WindowClass,
    ) {
        val session = FakeSessionManager(restoreTo = SessionState.SignedIn("ann@example.com"))
        val koin =
            startKoin {
                modules(
                    appModules() +
                        module {
                            single<SessionManager> { session }
                            single<AuthRepository> { FakeAuthRepository(session) }
                            single<RemoteBoardDataSource> { FakeRemoteBoardDataSource(listOf(board)) }
                            single<BoardTransferRepository> {
                                FakeBoardTransferRepository(
                                    Result.Error(ImportError.Failed),
                                )
                            }
                            single<ExportFileChecker> { FakeExportFileChecker(null) }
                            single<BoardDetailRepository> { FakeBoardDetailRepository() }
                            single<CardCreateRepository> { FakeCardCreateRepository }
                            single<LabelSource> { FakeLabelSource }
                            single<LabelRepository> { labelRepository }
                            single<ToastController> { RecordingToastController() }
                        },
                )
            }.koin
        val appViewModel = koin.get<AppViewModel>()
        val size =
            when (windowClass) {
                WindowClass.Phone -> DpSize(390.dp, 844.dp)
                WindowClass.Tablet -> DpSize(834.dp, 1112.dp)
                WindowClass.Desktop -> DpSize(1440.dp, 900.dp)
            }
        test.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalWindowInfo provides FixedWindowInfo(size, density)) {
                Box(Modifier.requiredSize(size.width, size.height)) {
                    navController = rememberNavController()
                    App(appViewModel = appViewModel, navController = navController)
                }
            }
        }
        test.waitUntil(timeoutMillis = 5_000) { screens(test).isNotEmpty() }
    }

    fun screens(test: ComposeUiTest): List<NavDestination> =
        test.runOnIdle {
            navController.currentBackStack.value
                .map { it.destination }
                .filter { it !is NavGraph }
        }

    /** Waits until the board list shows the board. */
    fun awaitBoardList(test: ComposeUiTest) {
        test.waitUntil(timeoutMillis = 5_000) {
            test
                .onAllNodes(hasContentDescription("$boardName,", substring = true))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    fun close() {
        stopKoin()
    }
}

/** A window of [size], whatever the size of the test window. */
internal class FixedWindowInfo(
    size: DpSize,
    density: Density,
) : WindowInfo {
    override val isWindowFocused: Boolean = true
    override val containerDpSize: DpSize = size
    override val containerSize: IntSize =
        with(density) { IntSize(size.width.roundToPx(), size.height.roundToPx()) }
}
