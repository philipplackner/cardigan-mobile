package com.plcoding.cardiganapp.di

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isSameInstanceAs
import com.plcoding.cardiganapp.core.domain.session.SessionScopedStore
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.feature.boards.data.InMemoryBoardRepository
import com.plcoding.cardiganapp.feature.boards.presentation.deleteboard.DeleteBoardViewModel
import com.plcoding.cardiganapp.feature.boards.presentation.detail.BoardViewModel
import com.plcoding.cardiganapp.feature.boards.presentation.detail.CardMoveQueue
import com.plcoding.cardiganapp.toast.AppToastController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid

// Break vectors: a queue per screen instead of one, sign-out clearing another toast controller than the shown one.
@OptIn(ExperimentalCoroutinesApi::class)
class CardMoveQueueModulesTest {
    private val app = koinApplication { modules(appModules()) }
    private val viewModels = ViewModelStore()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        // why: a load that is still running would resume on the main dispatcher after it is reset.
        viewModels.clear()
        app.close()
        Dispatchers.resetMain()
    }

    // tests.md: mob-card-dnd-search-filter C49
    @Test
    fun theQueueAndTheToastsAreClearedAtSignOut() {
        val koin = app.koin
        val queue = koin.get<CardMoveQueue>()
        val toasts = koin.get<AppToastController>()

        assertThat(koin.get<CardMoveQueue>()).isSameInstanceAs(queue)
        assertThat(koin.get<ToastController>()).isSameInstanceAs(toasts)
        assertThat(koin.getAll<SessionScopedStore>())
            .containsExactlyInAnyOrder(koin.get<InMemoryBoardRepository>(), queue, toasts)
    }

    // tests.md: mob-card-dnd-search-filter C49
    @Test
    fun theViewModelsThatUseTheQueueResolve() {
        val koin = app.koin
        viewModels.put("delete", koin.get<DeleteBoardViewModel> { parametersOf(Uuid.random().toString()) })
        viewModels.put(
            "board",
            koin.get<BoardViewModel> {
                parametersOf(SavedStateHandle(mapOf(BoardViewModel.ARG_BOARD_ID to Uuid.random().toString())))
            },
        )
    }
}
