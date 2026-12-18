package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.REFRESH_FAILED_TOAST
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.failedToast
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.staleToast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors: the on-screen flag kept once per board instead of per attachment, a message per dropped
 * move, the board list's own failure toast, a stale text although nothing was reloaded, a second toast after
 * a network failure, a reload per failure, a message lost with the screen that should have reported it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CardMoveQueueReloadTest {
    private val offline = Result.Error(DataError.Network.NO_INTERNET)

    private class GoneCase(
        test: TestScope,
    ) {
        val other = OtherBoard()
        val setup = QueueSetup(test, other.content)
        val refresh = CompletableDeferred<Unit>().also { setup.boardList.gate = it }
    }

    // Runs the case "the first of three moves finds no board", with the attachments that [attach] leaves.
    private fun TestScope.assertBoardGone(
        name: String,
        showsOnScreen: Boolean,
        attach: GoneCase.() -> Unit,
    ) {
        val case = GoneCase(this)
        val setup = case.setup
        val fixture = setup.fixture
        setup.collectEvents(this)
        val gate = setup.moves.holdBack()
        setup.moves.answers += MoveAnswer.BoardNotFound
        case.attach()
        listOf(fixture.alpha to fixture.todo, fixture.beta to fixture.todo, fixture.tokenCache to fixture.doing)
            .forEach { (card, from) -> setup.queue.enqueue(move(setup.board, card, from, fixture.done)) }
        setup.queue.enqueue(case.other.moveFirst())

        gate.release()
        runCurrent()

        assertThat(setup.events.filterIsInstance<CardMoveEvent.BoardGone>(), "$name: events")
            .containsExactly(CardMoveEvent.BoardGone(setup.boardId))
        assertThat(setup.queue.waiting(setup.boardId), "$name: waiting").isEmpty()
        assertThat(setup.callsOf(case.other.id).size, "$name: calls of the other board").isEqualTo(1)
        assertThat(setup.boardList.refreshCalls, "$name: refreshes").isEqualTo(if (showsOnScreen) 0 else 1)
        assertThat(setup.shownToasts, "$name: toasts before the refresh ends").isEmpty()

        case.refresh.release()
        runCurrent()

        assertThat(setup.callsOf(setup.boardId).size, "$name: calls").isEqualTo(1)
        assertThat(setup.boardList.refreshCalls, "$name: refreshes at the end").isEqualTo(if (showsOnScreen) 0 else 1)
        assertThat(setup.shownToasts, "$name: toasts")
            .isEqualTo(if (showsOnScreen) emptyList() else listOf(staleToast("CRD-101")))
    }

    // tests.md: mob-card-dnd-search-filter C19
    @Test
    fun aGoneBoardOnScreenIsLeftToItsScreen() =
        runTest {
            assertBoardGone("on screen", showsOnScreen = true) { setup.attached(onScreen = true) }
            assertBoardGone("one covered copy, one on screen", showsOnScreen = true) {
                setup.attached(onScreen = true)
                setup.attached(onScreen = false)
            }
        }

    // tests.md: mob-card-dnd-search-filter C19
    @Test
    fun aGoneBoardOffScreenReloadsTheListAndShowsOneMessage() =
        runTest {
            assertBoardGone("never attached", showsOnScreen = false) {}
            assertBoardGone("attached and untouched", showsOnScreen = false) { setup.queue.attach(setup.boardId) }
            assertBoardGone("covered", showsOnScreen = false) {
                setup.attached(onScreen = true).isOnScreen = false
            }
            assertBoardGone("closed", showsOnScreen = false) { setup.attached(onScreen = true).close() }
            assertBoardGone("only the other board on screen", showsOnScreen = false) {
                setup.queue
                    .attach(other.id)
                    .isOnScreen = true
            }
        }

    // tests.md: mob-card-dnd-search-filter C19
    @Test
    fun closingTheCopyOnScreenLeavesTheCoveredOne() =
        runTest {
            assertBoardGone("on-screen copy closed", showsOnScreen = false) {
                setup.attached(onScreen = false)
                setup.attached(onScreen = true).close()
            }
            assertBoardGone("covered copy closed", showsOnScreen = true) {
                setup.attached(onScreen = true)
                setup.attached(onScreen = false).close()
            }
        }

    private fun TestScope.staleThenGone(listReloads: Boolean): List<String> {
        val setup = QueueSetup(this)
        val fixture = setup.fixture
        if (!listReloads) setup.boardList.refreshResult = offline
        setup.moves.answers += listOf(MoveAnswer.Stale, MoveAnswer.BoardNotFound)
        val gate = setup.moves.holdBack()
        setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
        setup.queue.enqueue(move(setup.board, fixture.tokenCache, fixture.doing, fixture.done))
        gate.release()
        runCurrent()
        return setup.shownToasts
    }

    // tests.md: mob-card-dnd-search-filter C20
    @Test
    fun aGoneBoardDropsEarlierMessagesAndNeverShowsASecondToast() =
        runTest {
            assertThat(staleThenGone(listReloads = true), "list reloads").containsExactly(staleToast("CRD-115"))
            assertThat(staleThenGone(listReloads = false), "list fails").containsExactly(REFRESH_FAILED_TOAST)
        }

    private enum class Place { OnScreen, Covered, Left }

    private class Reload(
        val place: Place,
        val outcome: ReloadOutcome? = null,
        val listWorks: Boolean = true,
    )

    // Toasts that came with the reload after [answers], without the ones the moves showed themselves.
    private fun TestScope.assertReload(
        answers: List<MoveAnswer>,
        reload: Reload,
        refreshes: Int,
        vararg toasts: String,
    ) {
        val name = "$answers, ${reload.place}, ${reload.outcome}, list works: ${reload.listWorks}"
        val setup = QueueSetup(this)
        val fixture = setup.fixture
        val refresh = CompletableDeferred<Unit>().also { setup.boardList.gate = it }
        if (!reload.listWorks) setup.boardList.refreshResult = offline
        setup.moves.answers += answers
        val attachment =
            if (reload.place == Place.Left) null else setup.attached(onScreen = reload.place == Place.OnScreen)
        val gate = setup.moves.holdBack()
        val drops = listOf(fixture.alpha to fixture.todo, fixture.tokenCache to fixture.doing)
        answers.indices.forEach { i ->
            setup.queue.enqueue(move(setup.board, drops[i].first, drops[i].second, fixture.done))
        }
        gate.release()
        runCurrent()
        val ownToasts =
            answers.indices
                .filter { answers[it] == MoveAnswer.Failed }
                .map { failedToast("CRD-${drops[it].first.number}", drops[it].second.name) }
        assertThat(setup.shownToasts, "$name: before the reload ends").isEqualTo(ownToasts)

        reload.outcome?.let { attachment!!.reloadFinished(it) }
        runCurrent()
        refresh.release()
        runCurrent()

        assertThat(setup.shownToasts, name).isEqualTo(ownToasts + toasts)
        assertThat(setup.boardList.refreshCalls, "$name: list refreshes").isEqualTo(refreshes)

        if (reload.outcome == ReloadOutcome.Loaded || reload.outcome == ReloadOutcome.Failed) {
            attachment!!.close()
            runCurrent()
            assertThat(setup.boardList.refreshCalls, "$name: list refreshes after closing").isEqualTo(refreshes)
            assertThat(setup.shownToasts, "$name: after closing").isEqualTo(ownToasts + toasts)
        }
    }

    // A move fails, and the reload that follows finds no board while another card is dropped.
    private fun TestScope.assertDropDuringTheReloadIsNotSent(onScreen: Boolean) {
        val name = "dropped during the reload, on screen: $onScreen"
        val setup = QueueSetup(this)
        val fixture = setup.fixture
        val attachment = setup.attached(onScreen)
        setup.moves.answers += MoveAnswer.Failed
        setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
        runCurrent()
        val reload = CompletableDeferred<Unit>()
        launch {
            setup.queue.inOrder(setup.boardId) {
                reload.await()
                attachment.reloadFinished(ReloadOutcome.BoardMissing)
            }
        }
        runCurrent()
        setup.queue.enqueue(move(setup.board, fixture.beta, fixture.todo, fixture.done))

        reload.release()
        runCurrent()

        assertThat(setup.moves.calls.size, "$name: moves sent").isEqualTo(1)
        assertThat(setup.queue.waiting(setup.boardId), "$name: waiting").isEmpty()
        assertThat(setup.shownToasts, "$name: toasts").containsExactly(failedToast("CRD-101", "To do"))
    }

    private val stale = listOf(MoveAnswer.Stale)
    private val failed = listOf(MoveAnswer.Failed)

    // tests.md: mob-card-dnd-search-filter C56
    @Test
    fun messagesAfterABoardReload() =
        runTest {
            val loaded = Reload(Place.OnScreen, ReloadOutcome.Loaded)
            assertReload(stale + stale, loaded, refreshes = 0, staleToast("CRD-101"), staleToast("CRD-115"))
            listOf(Place.OnScreen, Place.Covered).forEach { place ->
                assertReload(stale + stale, Reload(place, ReloadOutcome.Failed), refreshes = 0, REFRESH_FAILED_TOAST)
            }
            val reloadFailed = Reload(Place.OnScreen, ReloadOutcome.Failed)
            assertReload(failed + stale, reloadFailed, refreshes = 0, REFRESH_FAILED_TOAST)
            assertReload(failed + failed, reloadFailed, refreshes = 0)
        }

    // tests.md: mob-card-dnd-search-filter C56
    @Test
    fun messagesAfterAReloadThatFoundNoBoard() =
        runTest {
            assertReload(stale, Reload(Place.OnScreen, ReloadOutcome.BoardMissing), refreshes = 0)

            val covered = Reload(Place.Covered, ReloadOutcome.BoardMissing)
            val coveredOffline = Reload(Place.Covered, ReloadOutcome.BoardMissing, listWorks = false)
            assertReload(stale, covered, refreshes = 1, staleToast("CRD-101"))
            assertReload(stale, coveredOffline, refreshes = 1, REFRESH_FAILED_TOAST)
            assertReload(stale + stale, covered, refreshes = 1, staleToast("CRD-115"))
            assertReload(failed, covered, refreshes = 1)
            assertReload(failed, coveredOffline, refreshes = 1)

            listOf(true, false).forEach { assertDropDuringTheReloadIsNotSent(onScreen = it) }
        }

    // tests.md: mob-card-dnd-search-filter C56
    @Test
    fun messagesAfterTheListReloadOfALeftBoard() =
        runTest {
            assertReload(stale, Reload(Place.Left), refreshes = 1, staleToast("CRD-101"))
            assertReload(stale, Reload(Place.Left, listWorks = false), refreshes = 1, REFRESH_FAILED_TOAST)
            assertReload(failed, Reload(Place.Left), refreshes = 1)
            assertReload(failed, Reload(Place.Left, listWorks = false), refreshes = 1)
        }

    // tests.md: mob-card-dnd-search-filter C57
    @Test
    fun theListReloadsOnceAfterTheLastMove() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            val gates = List(3) { setup.moves.holdBack() }
            setup.moves.answers += listOf(MoveAnswer.Failed, MoveAnswer.Applied, MoveAnswer.Stale)
            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            setup.queue.enqueue(move(setup.board, fixture.beta, fixture.todo, fixture.done))
            setup.queue.enqueue(move(setup.board, fixture.tokenCache, fixture.doing, fixture.done))

            gates.forEachIndexed { i, gate ->
                assertThat(setup.boardList.refreshCalls, "after $i answers").isEqualTo(0)
                gate.release()
                runCurrent()
            }
            assertThat(setup.boardList.refreshCalls).isEqualTo(1)

            val attachment = setup.attached(onScreen = true)
            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            runCurrent()
            attachment.close()
            runCurrent()
            assertThat(setup.moves.calls.size, "moves sent").isEqualTo(4)
            assertThat(setup.boardList.refreshCalls, "after a later success").isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter C57
    @Test
    fun theListReloadsWhenTheLastAttachmentClosesBeforeItsReport() =
        runTest {
            val setup = QueueSetup(this)
            val fixture = setup.fixture
            val attachments = List(2) { setup.attached(onScreen = false) }
            setup.moves.answers += MoveAnswer.Stale
            setup.queue.enqueue(move(setup.board, fixture.alpha, fixture.todo, fixture.done))
            runCurrent()

            attachments[0].close()
            runCurrent()
            assertThat(setup.boardList.refreshCalls, "one copy is still open").isEqualTo(0)
            assertThat(setup.shownToasts).isEmpty()

            val refresh = CompletableDeferred<Unit>().also { setup.boardList.gate = it }
            attachments[1].close()
            runCurrent()
            assertThat(setup.boardList.refreshCalls).isEqualTo(1)
            assertThat(setup.shownToasts, "while the list reloads").isEmpty()
            refresh.release()
            runCurrent()
            assertThat(setup.shownToasts).containsExactly(staleToast("CRD-101"))
        }
}
