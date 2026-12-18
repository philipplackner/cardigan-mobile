package com.plcoding.cardiganapp.boards

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.BoardSaveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveError
import com.plcoding.cardiganapp.feature.boards.presentation.detail.BoardTestTags
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** Acceptance tests of card moves that outlive the board screen: the real app with fakes at the boundaries. */
@OptIn(ExperimentalTestApi::class)
class CardMoveAppUiTest {
    private val fixture = MoveFixture
    private lateinit var host: BoardAppTestHost

    private val toReview = "Move to “Review”"
    private val toDone = "Move to “Done”"
    private val refreshFailed = "Couldn't refresh the board. Check your connection and try again."
    private val boardGone = "This board no longer exists."
    private val deleteFailed = "Couldn't delete “Cardigan v1”. Check your connection and try again."
    private val sessionExpired = "Your session has expired. Log in again to continue."

    private fun failed(
        displayId: String,
        column: String,
    ) = "Couldn’t move $displayId. It’s back in $column."

    private fun stale(displayId: String) =
        "Couldn't move $displayId. The board changed on another device, so it was reloaded."

    @AfterTest
    fun tearDown() = host.stop()

    // The app with the board open. With [goneFromList] every later board list is without the board.
    private fun ComposeUiTest.openBoard(
        goneFromList: Boolean = false,
        ownToasts: Boolean = false,
    ): BoardAppTestHost {
        host =
            BoardAppTestHost(
                this,
                fixture.board,
                laterLists = if (goneFromList) listOf(emptyList()) else emptyList(),
                ownToasts = ownToasts,
            )
        host.show()
        host.openBoard()
        return host
    }

    private fun ComposeUiTest.release(gate: CompletableDeferred<Unit>) {
        gate.complete(Unit)
        waitForIdle()
    }

    private fun BoardAppTestHost.awaitToast() = await("a toast came") { toasts.messages.isNotEmpty() }

    // Gives anything still running time to show up, on the test clock and on the real one.
    private fun ComposeUiTest.letEverythingSettle() {
        val start = TimeSource.Monotonic.markNow()
        waitUntil(timeoutMillis = 5_000) { start.elapsedNow() > 200.milliseconds }
        waitForIdle()
    }

    // tests.md: mob-card-dnd-search-filter A21
    @Test
    fun aWaitingMoveIsStillThereWhenTheBoardIsOpenedAgain() =
        runComposeUiTest {
            val app = openBoard()
            val move = app.moves.holdBack()
            app.moveCard("CRD-101", toDone)
            app.tapAllBoards()
            app.tapBoard()
            app.await("the board is open") { app.isOnBoard }
            letEverythingSettle()

            assertThat(app.exists(BoardTestTags.SKELETON), "skeleton").isTrue()
            assertThat(app.exists(BoardTestTags.column("To do")), "a column").isFalse()
            assertThat(app.boards.loads, "loads while the move runs").isEqualTo(1)

            release(move)
            app.awaitLoadedBoard()
            assertThat(app.cardsOfColumn(0)).containsExactly("CRD-102")
            assertThat(app.cardsOfColumn(3)).containsExactly("CRD-110", "CRD-101")
            assertThat(app.moves.movedCards.size).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A90
    @Test
    fun theReloadAfterAFailureFindsNoBoard() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true)
            app.moves.answers += { CardMoveError.Failed }
            app.boards.loadResults += Result.Error(BoardLoadError.BoardNotFound)
            app.moveCard("CRD-115", toReview)

            app.awaitBoardList()
            app.await("the board is gone from the list") { !app.isInList && !app.isInSidebar }
            letEverythingSettle()
            assertThat(app.toastTexts()).containsExactly(failed("CRD-115", "In progress"), boardGone)
        }

    // tests.md: mob-card-dnd-search-filter A91
    @Test
    fun aBoardDeletedElsewhereIsFoundOutAfterLeaving() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true)
            val move = app.moves.holdBack()
            app.moves.answers += { CardMoveError.Failed }
            app.moveCard("CRD-115", toReview)
            app.tapAllBoards()
            assertThat(app.isInList, "in the list before the failure").isTrue()

            release(move)
            app.await("the board is gone from the list") { !app.isInList && !app.isInSidebar }
            letEverythingSettle()
            assertThat(app.toastTexts()).containsExactly(failed("CRD-115", "In progress"))
            assertThat(app.boards.loads).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A34
    @Test
    fun aFailureAfterLeavingShowsOnTheBoardList() =
        runComposeUiTest {
            val app = openBoard(ownToasts = true)
            val move = app.moves.holdBack()
            app.moves.answers += { CardMoveError.Failed }
            app.moveCard("CRD-115", toReview)
            app.tapAllBoards()

            release(move)
            app.await("the toast is on screen") { app.showsText(failed("CRD-115", "In progress")) }
            assertThat(app.isOnBoardList).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A35
    @Test
    fun movesAreStillSentAfterLeaving() =
        runComposeUiTest {
            val app = openBoard()
            val first = app.moves.holdBack()
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-115", toReview)
            app.tapAllBoards()
            assertThat(app.moves.movedCards.size).isEqualTo(1)

            release(first)
            app.await("the second move is sent") { app.moves.movedCards.size == 2 }
            letEverythingSettle()
            assertThat(
                app.moves.movedCards,
            ).containsExactly(fixture.alpha.id, fixture.tokenCache.id)
            assertThat(app.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A36
    @Test
    fun theBoardIsGoneWhileTheUserIsOnTheLabelsPage() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true)
            val first = app.moves.holdBack()
            app.moves.answers += { CardMoveError.BoardNotFound }
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-102", toDone)
            app.tapText("Labels")
            app.await("the Labels page shows") { app.isOnLabels }

            release(first)
            app.awaitToast()
            letEverythingSettle()
            assertThat(app.isOnLabels, "still on the Labels page").isTrue()
            assertThat(app.toastTexts()).containsExactly(stale("CRD-101"))
            assertThat(app.moves.movedCards.size).isEqualTo(1)
            assertThat(app.isInSidebar, "in the sidebar").isFalse()

            app.tapAllBoards()
            assertThat(app.isInList, "in the list").isFalse()
            letEverythingSettle()
            assertThat(app.toasts.messages.size, "toasts on the board list").isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A101
    @Test
    fun theBoardIsGoneAndTheBoardListCannotReload() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true)
            app.remote.failedCalls = setOf(2)
            val move = app.moves.holdBack()
            app.moves.answers += { CardMoveError.BoardNotFound }
            app.moveCard("CRD-101", toDone)
            app.tapAllBoards()

            release(move)
            app.awaitToast()
            letEverythingSettle()
            assertThat(app.toastTexts()).containsExactly(refreshFailed)
            assertThat(app.isInList, "in the list after the failed reload").isTrue()
            assertThat(app.isInSidebar, "in the sidebar after the failed reload").isTrue()

            app.pullBoardListToRefresh()
            app.await("the board is gone from the list") { !app.isInList && !app.isInSidebar }
            letEverythingSettle()
            assertThat(app.toasts.messages.size).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A96
    @Test
    fun aCoveredBoardTurnsOutToBeGoneAfterANetworkError() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true)
            val move = app.moves.holdBack()
            app.moves.answers += { CardMoveError.Failed }
            app.boards.loadResults += Result.Error(BoardLoadError.BoardNotFound)
            app.moveCard("CRD-115", toReview)
            app.openLabelsPage()

            release(move)
            app.await("the board is gone from the sidebar") { !app.isInSidebar }
            letEverythingSettle()
            assertThat(app.isOnLabels, "still on the Labels page").isTrue()
            assertThat(app.toastTexts()).containsExactly(failed("CRD-115", "In progress"))
        }

    private suspend fun ComposeUiTest.assertGoneOnReturn(
        error: CardMoveError,
        firstToast: String,
    ) {
        val app = openBoard(goneFromList = true)
        val move = app.moves.holdBack()
        app.moves.answers += { error }
        if (error == CardMoveError.Failed) app.boards.loadResults += Result.Error(BoardLoadError.BoardNotFound)
        app.moveCard("CRD-101", toDone)
        app.openLabelsPage()

        release(move)
        app.awaitToast()
        app.await("the board is gone from the sidebar") { !app.isInSidebar }
        letEverythingSettle()
        assertThat(app.isOnLabels, "still on the Labels page").isTrue()
        assertThat(app.toastTexts(), "on the Labels page").containsExactly(firstToast)

        app.goBack()
        app.awaitBoardList()
        letEverythingSettle()
        assertThat(app.isInList, "in the list").isFalse()
        assertThat(app.toastTexts(), "after going back").containsExactly(firstToast, boardGone)
    }

    // tests.md: mob-card-dnd-search-filter A92
    @Test
    fun goingBackToACoveredBoardThatAMoveFoundGone() =
        runComposeUiTest { assertGoneOnReturn(CardMoveError.BoardNotFound, stale("CRD-101")) }

    // tests.md: mob-card-dnd-search-filter A92
    @Test
    fun goingBackToACoveredBoardThatTheReloadFoundGone() =
        runComposeUiTest { assertGoneOnReturn(CardMoveError.Failed, failed("CRD-101", "To do")) }

    // tests.md: mob-card-dnd-search-filter A37
    @Test
    fun deletingTheBoardDropsItsWaitingMoves() =
        runComposeUiTest {
            val app = openBoard()
            app.remote.deleteResult = Result.Success(Unit)
            val first = app.moves.holdBack()
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-102", toDone)
            app.confirmDeleteBoard()
            app.awaitBoardList()

            release(first)
            letEverythingSettle()
            assertThat(app.isOnBoardList).isTrue()
            assertThat(app.moves.movedCards.size).isEqualTo(1)
            assertThat(app.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A38
    @Test
    fun aRunningMoveFailsDuringASuccessfulDelete() =
        runComposeUiTest {
            val app = openBoard()
            app.remote.deleteResult = Result.Success(Unit)
            val delete = CompletableDeferred<Unit>().also { app.remote.deleteGate = it }
            val move = app.moves.holdBack()
            app.moves.answers += { CardMoveError.BoardNotFound }
            app.moveCard("CRD-101", toDone)
            app.confirmDeleteBoard()

            release(move)
            letEverythingSettle()
            assertThat(app.toasts.messages, "toasts during the delete").isEmpty()
            release(delete)
            app.awaitBoardList()
            letEverythingSettle()
            assertThat(app.toasts.messages, "toasts after the delete").isEmpty()
        }

    // A reload after a failed move finds no board while the delete runs. Returns the gate of the delete.
    private suspend fun ComposeUiTest.missingBoardDuringTheDelete(): CompletableDeferred<Unit> {
        val app = openBoard(goneFromList = true)
        val delete = CompletableDeferred<Unit>().also { app.remote.deleteGate = it }
        app.moves.answers += { CardMoveError.Failed }
        val reload = app.boards.holdBack()
        app.boards.loadResults += Result.Error(BoardLoadError.BoardNotFound)
        app.moveCard("CRD-115", toReview)
        app.await("the reload runs") { app.boards.loads == 2 }
        app.confirmDeleteBoard()

        release(reload)
        letEverythingSettle()
        assertThat(app.toastTexts(), "during the delete").containsExactly(failed("CRD-115", "In progress"))
        assertThat(app.isOnBoard, "the board shows during the delete").isTrue()
        return delete
    }

    // tests.md: mob-card-dnd-search-filter A100
    @Test
    fun aReloadThatFindsNoBoardIsSilentAfterASuccessfulDelete() =
        runComposeUiTest {
            val delete = missingBoardDuringTheDelete()
            host.remote.deleteResult = Result.Success(Unit)
            release(delete)

            host.awaitBoardList()
            letEverythingSettle()
            assertThat(host.toastTexts()).containsExactly(failed("CRD-115", "In progress"))
        }

    private val offline = Result.Error(BoardSaveError.Network(DataError.Network.NO_INTERNET))

    // tests.md: mob-card-dnd-search-filter A100
    @Test
    fun aReloadThatFindsNoBoardIsReportedAfterAFailedDelete() =
        runComposeUiTest {
            val delete = missingBoardDuringTheDelete()
            host.remote.deleteResult = offline
            release(delete)

            host.awaitBoardList()
            letEverythingSettle()
            assertThat(host.toastTexts())
                .containsExactly(failed("CRD-115", "In progress"), deleteFailed, boardGone)
        }

    // tests.md: mob-card-dnd-search-filter A39
    @Test
    fun bothFailuresAreReportedAndMovesGoOnWhenTheDeleteFails() =
        runComposeUiTest {
            val app = openBoard()
            app.remote.deleteResult = offline
            val delete = CompletableDeferred<Unit>().also { app.remote.deleteGate = it }
            val first = app.moves.holdBack()
            app.moves.answers += { CardMoveError.Failed }
            app.moveCard("CRD-115", toReview)
            app.moveCard("CRD-101", toDone)
            app.confirmDeleteBoard()

            release(first)
            letEverythingSettle()
            assertThat(app.moves.movedCards.size, "moves during the delete").isEqualTo(1)
            assertThat(app.toasts.messages, "toasts during the delete").isEmpty()

            release(delete)
            app.await("the second move is sent") { app.moves.movedCards.size == 2 }
            letEverythingSettle()
            assertThat(app.toastTexts()).containsExactly(failed("CRD-115", "In progress"), deleteFailed)
            assertThat(app.cardsOfColumn(1)).containsExactly("CRD-115", "CRD-116")
            assertThat(app.cardsOfColumn(3)).containsExactly("CRD-110", "CRD-101")
        }

    // tests.md: mob-card-dnd-search-filter A40
    @Test
    fun logoutDropsWaitingMoves() =
        runComposeUiTest {
            val app = openBoard()
            val first = app.moves.holdBack()
            app.moves.answers += { CardMoveError.Failed }
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-102", toDone)
            app.logOut()

            release(first)
            letEverythingSettle()
            app.awaitLogin()
            assertThat(app.moves.movedCards.size).isEqualTo(1)
            assertThat(app.toasts.messages).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A41
    @Test
    fun theNextUsersMovesDoNotWaitForTheOldOne() =
        runComposeUiTest {
            val app = openBoard()
            val annsMove = app.moves.holdBack()
            app.moves.answers += { CardMoveError.Failed }
            app.moveCard("CRD-101", toDone)
            app.logOut()
            app.logIn("bob@example.com")
            app.openBoard()

            app.moveCard("CRD-102", toDone)
            app.await("Bob's move is sent") { app.moves.movedCards.size == 2 }
            assertThat(
                app.moves.movedCards
                    .last(),
            ).isEqualTo(fixture.beta.id)
            letEverythingSettle()
            val loads = app.boards.loads
            val lists = app.remote.getBoardsCalls

            release(annsMove)
            letEverythingSettle()
            assertThat(app.toasts.messages).isEmpty()
            assertThat(app.cardsOfColumn(3)).containsExactly("CRD-110", "CRD-102")
            assertThat(app.boards.loads, "board loads").isEqualTo(loads)
            assertThat(app.remote.getBoardsCalls, "list loads").isEqualTo(lists)
        }

    private fun BoardAppTestHost.assertNoToast(
        text: String,
        moment: String,
    ) {
        assertThat(showsText(text), "$moment: the old text").isFalse()
        assertThat(showsErrorToast, "$moment: an error toast").isFalse()
    }

    // Signs in again after [toast] was on screen, and checks that only a new failure shows.
    private fun ComposeUiTest.assertOnlyNewToastsAfterSignIn(
        app: BoardAppTestHost,
        toast: String,
    ) {
        app.await("the toast is gone from the login") { !app.showsText(toast) && !app.showsErrorToast }
        letEverythingSettle()
        app.assertNoToast(toast, "on the login")

        app.logIn("bob@example.com")
        app.openBoard()
        letEverythingSettle()
        app.assertNoToast(toast, "after the sign-in")

        app.moves.answers += { CardMoveError.Failed }
        app.moveCard("CRD-102", toDone)
        app.await("the new toast shows") { app.showsText(failed("CRD-102", "To do")) }
    }

    // tests.md: mob-card-dnd-search-filter A97
    @Test
    fun aMoveToastDoesNotSurviveALogout() =
        runComposeUiTest {
            val app = openBoard(ownToasts = true)
            val toast = failed("CRD-115", "In progress")
            app.moves.answers += { CardMoveError.Failed }
            app.moveCard("CRD-115", toReview)
            app.await("the toast shows") { app.showsText(toast) }

            app.logOut()
            assertOnlyNewToastsAfterSignIn(app, toast)
        }

    // tests.md: mob-card-dnd-search-filter A97
    @Test
    fun aRefreshToastDoesNotSurviveTheEndOfTheSession() =
        runComposeUiTest {
            val app = openBoard(ownToasts = true)
            app.boards.loadResults += Result.Error(BoardLoadError.Failed)
            app.pullBoardToRefresh()
            app.await("the toast shows") { app.showsText(refreshFailed) }

            runOnUiThread { app.session.expire() }
            app.awaitLogin()
            assertThat(app.showsText(sessionExpired), "session expired banner").isTrue()
            assertOnlyNewToastsAfterSignIn(app, refreshFailed)
        }

    // tests.md: mob-card-dnd-search-filter A98
    @Test
    fun theSessionEndsWhileTheAppIsClosed() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true, ownToasts = true)
            val gates = List(2) { app.moves.holdBack() }
            repeat(2) { app.moves.answers += { CardMoveError.Failed } }
            app.moveCard("CRD-115", toReview)
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-102", toDone)

            fun assertNothingOfAnn(moment: String) {
                letEverythingSettle()
                app.assertNoToast(failed("CRD-115", "In progress"), moment)
                app.assertNoToast(failed("CRD-101", "To do"), moment)
                assertThat(app.moves.movedCards.size, "$moment: moves sent").isEqualTo(2)
            }

            app.closeApp()
            release(gates[0])
            app.await("the second move is sent") { app.moves.movedCards.size == 2 }
            app.session.restoreTo = null
            runOnUiThread { app.session.expire() }
            app.reopenApp()
            app.awaitLogin()
            assertNothingOfAnn("on the login")

            val bobsList = CompletableDeferred<Unit>().also { app.remote.listGate = it }
            app.logIn("bob@example.com")
            assertNothingOfAnn("while Bob's list loads")
            assertThat(app.isInList || app.isInSidebar, "Ann's board while Bob's list loads").isFalse()

            release(gates[1])
            assertNothingOfAnn("after the second answer")
            release(bobsList)
            app.await("Bob's list is loaded") { app.showsText("No boards yet") }
            assertNothingOfAnn("after Bob's list loaded")
            assertThat(app.isInList || app.isInSidebar, "Ann's board in Bob's list").isFalse()
        }

    // tests.md: mob-card-dnd-search-filter A99
    @Test
    fun aMoveFindsTheSessionEnded() =
        runComposeUiTest {
            val app = openBoard(ownToasts = true)
            val first = app.moves.holdBack()
            app.moves.answers += {
                app.session.expire()
                CardMoveError.Failed
            }
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-102", toDone)

            release(first)
            app.awaitLogin()
            assertThat(app.showsText(sessionExpired), "session expired banner").isTrue()
            repeat(60) {
                mainClock.advanceTimeByFrame()
                app.assertNoToast(failed("CRD-101", "To do"), "frame $it")
            }
            assertThat(app.moves.movedCards.size).isEqualTo(1)
            assertThat(app.boards.loads).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter A49
    @Test
    fun aBoardDeletedOnAnotherDevice() =
        runComposeUiTest {
            host = BoardAppTestHost(this, fixture.board, laterLists = listOf(emptyList()))
            host.boards.loadResults += Result.Error(BoardLoadError.BoardNotFound)
            host.show()
            host.tapBoard()

            host.awaitToast()
            host.awaitBoardList()
            host.await("the board is gone from the list") { !host.isInList && !host.isInSidebar }
            letEverythingSettle()
            assertThat(host.toastTexts()).containsExactly(boardGone)
        }

    // tests.md: mob-card-dnd-search-filter A50
    @Test
    fun aCardMoveFindsTheBoardGoneWhileItIsOnScreen() =
        runComposeUiTest {
            val app = openBoard(goneFromList = true)
            val first = app.moves.holdBack()
            app.moves.answers += { CardMoveError.BoardNotFound }
            app.moveCard("CRD-101", toDone)
            app.moveCard("CRD-102", toDone)

            release(first)
            app.awaitBoardList()
            app.await("the board is gone from the list") { !app.isInList && !app.isInSidebar }
            letEverythingSettle()
            assertThat(app.toastTexts()).containsExactly(boardGone)
            assertThat(app.moves.movedCards.size).isEqualTo(1)
        }
}
