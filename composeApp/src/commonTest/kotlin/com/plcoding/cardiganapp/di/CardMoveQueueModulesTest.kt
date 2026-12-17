package com.plcoding.cardiganapp.di

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isSameInstanceAs
import com.plcoding.cardiganapp.core.domain.session.SessionScopedStore
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.feature.boards.data.InMemoryBoardRepository
import com.plcoding.cardiganapp.feature.boards.presentation.detail.CardMoveQueue
import com.plcoding.cardiganapp.toast.AppToastController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

// Break vectors: a queue per screen instead of one, sign-out clearing another toast controller than the shown one.
@OptIn(ExperimentalCoroutinesApi::class)
class CardMoveQueueModulesTest {
    private val app = koinApplication { modules(appModules()) }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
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
}
