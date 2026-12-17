package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import cardiganapp.feature.boards.presentation.generated.resources.Res
import cardiganapp.feature.boards.presentation.generated.resources.delete_board_failed
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.feature.boards.domain.BoardSaveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.BOARD_GONE_TOAST
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeBoardRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeCardMoveRepository
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeLabelSource
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveAnswer
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.MoveFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.REFRESH_FAILED_TOAST
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.cardMoveQueue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.described
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.failedToast
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.numbersIn
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.staleToast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

/*
 * Break vectors: a load that replaces the board without the waiting moves, a reload per failure, up and down
 * swapping with a hidden neighbor, positions counting hidden cards, a write that still uses another lock, a
 * move removed in one state and its answer applied in the next, a covered board that forgets it is gone, a
 * missing board reported although the user just deleted it, a reload that holds up the queue.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelMoveTest : BoardViewModelTestBase() {
    /** One app with one board server, so every row of a table starts fresh. */
    private inner class Setup(
        private val test: TestScope,
        content: BoardContent = MoveFixture.board,
        vararg otherBoards: BoardContent,
    ) {
        val boardId: Uuid = content.board.id
        val server = FakeBoardDetailRepository(content)
        val moves = FakeCardMoveRepository(server, *otherBoards.map { FakeBoardDetailRepository(it) }.toTypedArray())
        val creates = FakeCardCreateRepository(server)
        val labelSource = FakeLabelSource()
        val toasts = FakeToastController()
        val boardList = FakeBoardRepository(emptyList())
        val queue =
            cardMoveQueue(moves, toasts, test.backgroundScope + UnconfinedTestDispatcher(test.testScheduler), boardList)

        fun open(): BoardViewModel =
            BoardViewModel(server, creates, labelSource, toasts, handle(), queue).also {
                it.onAction(BoardAction.OnScreenChange(true))
                test.runCurrent()
            }

        val loads get() = server.calls.count { it == "load" }
        val shownToasts: List<String> get() = toasts.described()

        fun release(gate: CompletableDeferred<Unit>) {
            gate.release()
            test.runCurrent()
        }
    }

    private fun BoardViewModel.drop(
        card: Card,
        columnId: Uuid,
        slot: Int = Int.MAX_VALUE,
    ) = onAction(BoardAction.MoveCard(card.id, columnId, slot))

    private fun BoardViewModel.find(title: String): Card =
        board.columns
            .flatMap { it.cards }
            .single { it.title == title }

    private fun BoardViewModel.columnId(name: String): Uuid =
        board.columns
            .single { it.name == name }
            .id

    private fun BoardViewModel.titlesIn(name: String) =
        board.columns
            .single { it.name == name }
            .cards
            .map { it.title }

    // Records every state's board from now on.
    private fun TestScope.boards(viewModel: BoardViewModel): List<BoardContent> {
        val boards = mutableListOf<BoardContent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect { state -> state.loaded?.let { boards += it.content } }
        }
        return boards
    }

    private val List<BoardEvent>.missingBoards get() = count { it == BoardEvent.BoardMissing }

    // tests.md: mob-card-dnd-search-filter C24
    @Test
    fun newCardsOfAMoveAnswerGoThroughTheFilter() =
        runTest {
            val fixture = FilterFixture
            val setup = Setup(this, fixture.board)
            val viewModel = setup.open()
            viewModel.onAction(BoardAction.SearchTextChange("token"))
            val added = listOf(card(130, "Token bucket"), card(131, "Other"))
            setup.server.server =
                fixture.board.copy(
                    columns =
                        fixture.board.columns.map {
                            if (it.id == fixture.review.id) it.copy(cards = it.cards + added) else it
                        },
                )

            viewModel.drop(fixture.login, fixture.review.id)
            runCurrent()

            val review =
                viewModel.board.columns
                    .single { it.id == fixture.review.id }
            assertThat(
                review.cards
                    .map { it.number }
                    .containsAll(listOf(130L, 131L)),
                "new cards in the column",
            ).isEqualTo(true)
            assertThat(
                viewModel.state.value
                    .visibleCards(review)
                    .map { it.number },
            ).containsExactly(130L)
            assertThat(viewModel.state.value.matchCount).isEqualTo(4)
            assertThat(setup.loads).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter C25
    @Test
    fun aLoadThatFinishesAfterADropKeepsTheCardInItsNewPlace() =
        runTest {
            val fixture = MoveFixture
            val setup = Setup(this, fixture.board)
            val viewModel = setup.open()
            val load = CompletableDeferred<Unit>().also { setup.server.gates += it }
            val move = setup.moves.holdBack()
            viewModel.onAction(BoardAction.Refresh(fixture.todo.id))
            runCurrent()

            viewModel.drop(fixture.alpha, fixture.done.id)
            val boards = boards(viewModel)
            runCurrent()
            assertThat(setup.server.calls).containsExactly("load", "load")
            setup.release(load)
            assertThat(setup.server.calls).containsExactly("load", "load", "moveCard")
            setup.release(move)

            assertThat(boards).isNotEmpty()
            boards.forEachIndexed { i, board ->
                assertThat(board.numbersIn("Done"), "state $i").containsExactly(110L, 101L)
                assertThat(board.numbersIn("To do"), "state $i").containsExactly(102L)
            }
            assertThat(setup.moves.calls.size).isEqualTo(1)
        }

    // Drops one card per answer, or one card twice, all before the first answer.
    private fun TestScope.assertReloads(
        answers: List<MoveAnswer>,
        extraLoads: Int,
        toasts: List<String>,
        sameCard: Boolean = false,
        failReload: Setup.() -> Unit = {},
    ) {
        val fixture = MoveFixture
        val setup = Setup(this, fixture.board)
        val viewModel = setup.open()
        setup.failReload()
        setup.moves.answers += answers
        val gate = setup.moves.holdBack()
        val cards = listOf(fixture.alpha, fixture.beta, fixture.tokenCache)
        val targets = listOf(fixture.review, fixture.done, fixture.review)
        answers.indices.forEach { viewModel.drop(if (sameCard) cards[0] else cards[it], targets[it].id) }
        runCurrent()
        val name = "$answers, same card: $sameCard"
        answers.indices.forEach {
            val card = if (sameCard) cards[0] else cards[it]
            val target = if (sameCard) targets[answers.lastIndex] else targets[it]
            assertThat(
                viewModel.board
                    .numbersIn(target.name)
                    .contains(card.number),
                "$name: ${card.number} shows",
            ).isEqualTo(true)
        }
        setup.release(gate)

        assertThat(setup.moves.calls.size, "$name: moves").isEqualTo(answers.size)
        assertThat(setup.loads, "$name: loads").isEqualTo(1 + extraLoads)
        if (extraLoads > 0) {
            assertThat(
                setup.server.calls
                    .last(),
                "$name: last call",
            ).isEqualTo("load")
        }
        assertThat(setup.shownToasts, "$name: toasts").isEqualTo(toasts)
        assertThat(viewModel.board, "$name: board").isEqualTo(setup.server.server)
    }

    private val failed = MoveAnswer.Failed
    private val stale = MoveAnswer.Stale
    private val ok = MoveAnswer.Applied

    // tests.md: mob-card-dnd-search-filter C26
    @Test
    fun severalFailuresReloadOnceAfterTheLastMove() =
        runTest {
            assertReloads(
                listOf(failed, failed, failed),
                extraLoads = 1,
                toasts =
                    listOf(
                        failedToast("CRD-101", "To do"),
                        failedToast("CRD-102", "To do"),
                        failedToast("CRD-115", "In progress"),
                    ),
            )
            assertReloads(
                listOf(stale, ok, stale),
                extraLoads = 1,
                toasts = listOf(staleToast("CRD-101"), staleToast("CRD-115")),
            )
        }

    // tests.md: mob-card-dnd-search-filter C26
    @Test
    fun successesDoNotReloadButASilencedFailureDoes() =
        runTest {
            assertReloads(listOf(ok, ok), extraLoads = 0, toasts = emptyList())
            assertReloads(listOf(failed, ok), extraLoads = 1, toasts = emptyList(), sameCard = true)
        }

    // tests.md: mob-card-dnd-search-filter C26
    @Test
    fun aFailedReloadKeepsTheBoardAndShowsNoToastOfItsOwn() =
        runTest {
            val failures: List<Setup.() -> Unit> =
                listOf(
                    { server.loadResults += Result.Error(BoardLoadError.Failed) },
                    { labelSource.results += Result.Error(DataError.Network.NO_INTERNET) },
                )
            for (fail in failures) {
                assertReloads(
                    listOf(failed),
                    extraLoads = 1,
                    toasts = listOf(failedToast("CRD-101", "To do")),
                    failReload = fail,
                )
                assertReloads(listOf(stale), extraLoads = 1, toasts = listOf(REFRESH_FAILED_TOAST), failReload = fail)
            }
        }

    // V1 and the others with "zeta" match the search `zeta`; h and d2 don't.
    private fun filterBoard() =
        boardContent(
            column("To do", card(1, "V1 zeta"), card(2, "h"), card(3, "V2 zeta"), card(4, "V3 zeta")),
            column("Done", card(5, "D1 zeta"), card(6, "d2")),
        )

    private fun plainBoard() =
        boardContent(column("To do", card(1, "A"), card(2, "B"), card(3, "C")), column("Done", card(4, "D")))

    private fun TestScope.afterMove(
        content: BoardContent,
        search: String?,
        action: BoardViewModel.() -> BoardAction,
    ): Pair<BoardViewModel, Int> {
        val setup = Setup(this, content)
        val viewModel = setup.open()
        search?.let { viewModel.onAction(BoardAction.SearchTextChange(it)) }
        viewModel.onAction(viewModel.action())
        runCurrent()
        assertThat(setup.loads, "loads").isEqualTo(1)
        return viewModel to setup.moves.calls.size
    }

    // tests.md: mob-card-dnd-search-filter C28
    @Test
    fun upAndDownWithoutAFilter() =
        runTest {
            val (up, sentUp) = afterMove(plainBoard(), null) { BoardAction.MoveCardUp(find("B").id) }
            assertThat(up.titlesIn("To do")).containsExactly("B", "A", "C")
            assertThat(sentUp).isEqualTo(1)

            val (down, sentDown) = afterMove(plainBoard(), null) { BoardAction.MoveCardDown(find("B").id) }
            assertThat(down.titlesIn("To do")).containsExactly("A", "C", "B")
            assertThat(sentDown).isEqualTo(1)
        }

    // tests.md: mob-card-dnd-search-filter C28
    @Test
    fun upDownAndMoveToWhileFiltered() =
        runTest {
            fun order(action: BoardViewModel.() -> BoardAction): BoardViewModel {
                val (viewModel, sent) = afterMove(filterBoard(), "zeta", action)
                assertThat(sent, "moves sent").isEqualTo(1)
                return viewModel
            }

            assertThat(order { BoardAction.MoveCardUp(find("V3 zeta").id) }.titlesIn("To do"), "V3 up")
                .containsExactly("V1 zeta", "V3 zeta", "h", "V2 zeta")
            assertThat(order { BoardAction.MoveCardUp(find("V2 zeta").id) }.titlesIn("To do"), "V2 up")
                .containsExactly("V2 zeta", "V1 zeta", "h", "V3 zeta")
            assertThat(order { BoardAction.MoveCardDown(find("V1 zeta").id) }.titlesIn("To do"), "V1 down")
                .containsExactly("h", "V2 zeta", "V1 zeta", "V3 zeta")
            assertThat(
                order { BoardAction.MoveCardToColumn(find("V1 zeta").id, columnId("Done")) }.titlesIn("Done"),
                "V1 to Done",
            ).containsExactly("D1 zeta", "d2", "V1 zeta")
        }

    // tests.md: mob-card-dnd-search-filter C28
    @Test
    fun impossibleMovesChangeAndSendNothing() =
        runTest {
            val actions: Map<String, BoardViewModel.() -> BoardAction> =
                mapOf(
                    "first visible up" to { BoardAction.MoveCardUp(find("V1 zeta").id) },
                    "last visible down" to { BoardAction.MoveCardDown(find("V3 zeta").id) },
                    "unknown card up" to { BoardAction.MoveCardUp(Uuid.random()) },
                    "unknown card down" to { BoardAction.MoveCardDown(Uuid.random()) },
                    "unknown card to a column" to { BoardAction.MoveCardToColumn(Uuid.random(), columnId("Done")) },
                    "to an unknown column" to { BoardAction.MoveCardToColumn(find("V1 zeta").id, Uuid.random()) },
                )
            actions.forEach { (name, action) ->
                val content = filterBoard()
                val (viewModel, sent) = afterMove(content, "zeta", action)
                assertThat(viewModel.board, name).isEqualTo(content)
                assertThat(sent, "$name: moves sent").isEqualTo(0)
            }
        }

    // tests.md: mob-card-dnd-search-filter C29
    @Test
    fun onlyAccessibilityMovesAreAnnouncedWithVisiblePositions() =
        runTest {
            val x = card(1, "X zeta")
            val done = column("Done", card(2, "D1 zeta"), card(3, "d2"), card(4, "D3 zeta"))
            val todo = column("To do", x)
            val setup = Setup(this, boardContent(todo, done))
            val viewModel = setup.open()
            val events = events(viewModel)
            viewModel.onAction(BoardAction.SearchTextChange("zeta"))
            setup.moves.holdBack()

            viewModel.onAction(BoardAction.MoveCardToColumn(x.id, done.id))
            runCurrent()
            assertThat(events.filterIsInstance<BoardEvent.CardMoved>(), "before the answer")
                .containsExactly(BoardEvent.CardMoved("Done", 3, 3))

            viewModel.onAction(BoardAction.MoveCardUp(x.id))
            runCurrent()
            assertThat(events.filterIsInstance<BoardEvent.CardMoved>())
                .containsExactly(BoardEvent.CardMoved("Done", 3, 3), BoardEvent.CardMoved("Done", 2, 3))

            viewModel.drop(x, todo.id, slot = 0)
            runCurrent()
            assertThat(viewModel.titlesIn("To do"), "the drop worked").containsExactly("X zeta")
            assertThat(events.filterIsInstance<BoardEvent.CardMoved>().size, "events after the drop").isEqualTo(2)
        }

    // tests.md: mob-card-dnd-search-filter C30
    @Test
    fun everyOtherWriteWaitsForARunningMove() =
        runTest {
            fun inline(
                open: BoardAction,
                text: String,
            ) = listOf(open, BoardAction.InlineTextChange(text), BoardAction.InlineSubmit)
            val writes: Map<String, (MoveFixture) -> List<BoardAction>> =
                mapOf(
                    "load" to { listOf(BoardAction.Refresh(it.todo.id)) },
                    "addColumn:Blocked" to { inline(BoardAction.OpenAddColumn, "Blocked") },
                    "renameColumn:QA" to {
                        listOf(
                            BoardAction.RenameColumnClick(it.review.id),
                            BoardAction.RenameTextChange("QA"),
                            BoardAction.RenameSave,
                        )
                    },
                    "moveColumn:1" to { listOf(BoardAction.MoveColumnRight(it.todo.id)) },
                    "Write docs" to { inline(BoardAction.OpenQuickAdd(it.review.id), "Write docs") },
                )
            writes.forEach { (call, actions) ->
                val fixture = MoveFixture
                val setup = Setup(this, fixture.board)
                val viewModel = setup.open()
                val move = setup.moves.holdBack()
                viewModel.drop(fixture.alpha, fixture.done.id)
                actions(fixture).forEach(viewModel::onAction)
                runCurrent()
                assertThat(setup.server.calls + setup.creates.calls, "$call while the move runs")
                    .containsExactly("load", "moveCard")

                setup.release(move)

                assertThat(setup.server.calls + setup.creates.calls, "$call after the move")
                    .containsExactly("load", "moveCard", call)
            }
        }

    // tests.md: mob-card-dnd-search-filter C53
    @Test
    fun aConfirmedMoveDoesNotFlicker() =
        runTest {
            val fixture = MoveFixture
            val setup = Setup(this, fixture.board)
            val viewModel = setup.open()
            val gates = List(2) { setup.moves.holdBack() }
            val added = card(200, "From another device")
            setup.moves.answers +=
                MoveAnswer.Returned(
                    MovedCards(
                        mapOf(
                            fixture.todo.id to listOf(fixture.beta),
                            fixture.done.id to listOf(added, fixture.c110, fixture.alpha),
                        ),
                    ),
                )
            viewModel.drop(fixture.alpha, fixture.done.id)
            viewModel.drop(fixture.beta, fixture.review.id)
            val boards = boards(viewModel)
            runCurrent()

            gates.forEach { setup.release(it) }

            boards.forEachIndexed { i, board ->
                val all =
                    board.columns
                        .flatMap { it.cards }
                        .map { it.number }
                assertThat(all.filter { it == 101L || it == 102L }.sorted(), "state $i").containsExactly(101L, 102L)
                assertThat(board.numbersIn("Done").last(), "state $i").isEqualTo(101L)
                assertThat(board.numbersIn("Review").last(), "state $i").isEqualTo(102L)
            }
            assertThat(boards.last().numbersIn("Done")).containsExactly(200L, 110L, 101L)
        }

    // tests.md: mob-card-dnd-search-filter C54
    @Test
    fun anAnswerForAnUnknownColumnReloadsTheBoard() =
        runTest {
            val fixture = MoveFixture
            val setup = Setup(this, fixture.board)
            val viewModel = setup.open()
            setup.moves.answers += MoveAnswer.Returned(MovedCards(mapOf(Uuid.random() to listOf(fixture.alpha))))

            viewModel.drop(fixture.alpha, fixture.done.id)
            runCurrent()

            assertThat(setup.server.calls).containsExactly("load", "moveCard", "load")
            assertThat(setup.shownToasts).isEmpty()
        }

    private fun TestScope.assertGoneWhileCovered(
        answer: MoveAnswer,
        reloadFindsNoBoard: Boolean,
        toast: String,
    ) {
        val name = "$answer"
        val fixture = MoveFixture
        val setup = Setup(this, fixture.board)
        val viewModel = setup.open()
        val events = events(viewModel)
        val gate = setup.moves.holdBack()
        setup.moves.answers += answer
        viewModel.drop(fixture.alpha, fixture.done.id)
        viewModel.onAction(BoardAction.OnScreenChange(false))
        runCurrent()
        if (reloadFindsNoBoard) setup.server.loadResults += Result.Error(BoardLoadError.BoardNotFound)

        setup.release(gate)
        assertThat(events.missingBoards, "$name: events while covered").isEqualTo(0)
        assertThat(setup.shownToasts, "$name: toasts while covered").containsExactly(toast)

        viewModel.onAction(BoardAction.OnScreenChange(true))
        runCurrent()
        assertThat(events.missingBoards, "$name: events after the return").isEqualTo(1)
        assertThat(setup.shownToasts, "$name: toasts after the return").containsExactly(toast, BOARD_GONE_TOAST)

        viewModel.onAction(BoardAction.OnScreenChange(false))
        viewModel.onAction(BoardAction.OnScreenChange(true))
        runCurrent()
        assertThat(events.missingBoards, "$name: events after the second return").isEqualTo(1)
        assertThat(setup.shownToasts.size, "$name: toasts after the second return").isEqualTo(2)
    }

    // tests.md: mob-card-dnd-search-filter C55
    @Test
    fun aBoardGoneWhileCoveredIsReportedOnceOnReturn() =
        runTest {
            assertGoneWhileCovered(
                MoveAnswer.BoardNotFound,
                reloadFindsNoBoard = false,
                toast = staleToast("CRD-101"),
            )
            assertGoneWhileCovered(failed, reloadFindsNoBoard = true, toast = failedToast("CRD-101", "To do"))
            assertGoneWhileCovered(stale, reloadFindsNoBoard = true, toast = staleToast("CRD-101"))
        }

    /** A delete whose caller shows the failure, like the delete dialog. */
    private inner class UserDelete(
        private val test: TestScope,
        private val setup: Setup,
    ) {
        private val answer = CompletableDeferred<EmptyResult<BoardSaveError>>()

        init {
            // Unconfined, like the main-immediate scope of the delete dialog's ViewModel.
            test.launch(UnconfinedTestDispatcher(test.testScheduler)) {
                val result = setup.queue.deleteBoard(setup.boardId) { answer.await() }
                if (result is Result.Error) {
                    val text = UiText.Resource(Res.string.delete_board_failed, arrayOf("Cardigan v1"))
                    setup.toasts.show(ToastMessage(text, ToastType.Error))
                }
            }
            test.runCurrent()
        }

        fun end(works: Boolean) {
            answer.complete(
                if (works) {
                    Result.Success(Unit)
                } else {
                    Result.Error(BoardSaveError.Network(DataError.Network.NO_INTERNET))
                },
            )
            test.runCurrent()
        }
    }

    private enum class Load { AfterAFailedMove, PullToRefresh }

    private enum class LoadAnswers { WhileTheDeleteRuns, AfterTheDelete }

    private fun TestScope.assertMissingDuringDelete(
        load: Load,
        answers: LoadAnswers,
        deleteWorks: Boolean,
    ) {
        val name = "$load, $answers, delete works: $deleteWorks"
        val fixture = MoveFixture
        val setup = Setup(this, fixture.board)
        val viewModel = setup.open()
        val events = events(viewModel)
        val gate = CompletableDeferred<Unit>().also { setup.server.gates += it }
        setup.server.loadResults += Result.Error(BoardLoadError.BoardNotFound)
        when (load) {
            Load.AfterAFailedMove -> {
                setup.moves.answers += MoveAnswer.Failed
                viewModel.drop(fixture.alpha, fixture.done.id)
            }

            Load.PullToRefresh -> {
                viewModel.onAction(BoardAction.Refresh(fixture.todo.id))
            }
        }
        runCurrent()
        assertThat(setup.loads, "$name: the load runs").isEqualTo(2)
        val moveToasts = if (load == Load.AfterAFailedMove) listOf(failedToast("CRD-101", "To do")) else emptyList()
        val delete = UserDelete(this, setup)

        fun assertNothingReported(moment: String) {
            assertThat(events.missingBoards, "$name, $moment: events").isEqualTo(0)
            assertThat(setup.shownToasts, "$name, $moment: toasts").isEqualTo(moveToasts)
        }
        when (answers) {
            LoadAnswers.WhileTheDeleteRuns -> {
                setup.release(gate)
                assertNothingReported("while the delete runs")
                delete.end(deleteWorks)
            }

            LoadAnswers.AfterTheDelete -> {
                delete.end(deleteWorks)
                setup.release(gate)
            }
        }

        if (deleteWorks) {
            assertNothingReported("at the end")
        } else {
            assertThat(events.missingBoards, "$name: events").isEqualTo(1)
            assertThat(setup.shownToasts, "$name: toasts")
                .isEqualTo(moveToasts + "delete_board_failed|Cardigan v1" + BOARD_GONE_TOAST)
        }
    }

    // tests.md: mob-card-dnd-search-filter C63
    @Test
    fun aMissingBoardIsNotReportedAfterASuccessfulDelete() =
        runTest {
            for (load in Load.entries) {
                for (answers in LoadAnswers.entries) assertMissingDuringDelete(load, answers, deleteWorks = true)
            }
        }

    // tests.md: mob-card-dnd-search-filter C63
    @Test
    fun aMissingBoardIsReportedAfterAFailedDelete() =
        runTest {
            for (load in Load.entries) {
                assertMissingDuringDelete(load, LoadAnswers.WhileTheDeleteRuns, deleteWorks = false)
            }
        }

    private fun TestScope.twoCopies(answer: MoveAnswer): Triple<Setup, BoardViewModel, BoardViewModel> {
        val fixture = MoveFixture
        val setup = Setup(this, fixture.board)
        val first = setup.open()
        first.onAction(BoardAction.OnScreenChange(false))
        val second = setup.open()
        val gate = setup.moves.holdBack()
        setup.moves.answers += answer

        second.drop(fixture.alpha, fixture.done.id)
        runCurrent()
        second.onAction(BoardAction.OnScreenChange(false))
        first.onAction(BoardAction.OnScreenChange(true))
        runCurrent()
        assertThat(first.board.numbersIn("Done"), "first copy before the answer").containsExactly(110L, 101L)
        assertThat(first.board.numbersIn("To do"), "first copy before the answer").containsExactly(102L)

        setup.release(gate)
        return Triple(setup, first, second)
    }

    // tests.md: mob-card-dnd-search-filter C64
    @Test
    fun bothOpenCopiesShowAConfirmedMove() =
        runTest {
            val (setup, first, second) = twoCopies(MoveAnswer.Applied)

            listOf(first, second).forEach { copy ->
                assertThat(copy.board.numbersIn("Done")).containsExactly(110L, 101L)
                assertThat(copy.board.numbersIn("To do")).containsExactly(102L)
            }
            assertThat(setup.shownToasts).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter C64
    @Test
    fun bothOpenCopiesUndoARejectedMoveWithOneMessage() =
        runTest {
            val (setup, first, second) = twoCopies(MoveAnswer.Stale)

            listOf(first, second).forEach { copy ->
                assertThat(copy.board.numbersIn("Done")).containsExactly(110L)
                assertThat(copy.board.numbersIn("To do")).containsExactly(101L, 102L)
            }
            assertThat(setup.shownToasts).containsExactly(staleToast("CRD-101"))
        }

    // tests.md: mob-card-dnd-search-filter C65
    @Test
    fun aRunningReloadDoesNotHoldUpAnotherBoard() =
        runTest {
            val other = OtherBoard()
            val fixture = MoveFixture
            val setup = Setup(this, fixture.board, other.content)
            val viewModel = setup.open()
            setup.queue.confirm(other.content)
            setup.moves.answers += MoveAnswer.Failed
            val reload = CompletableDeferred<Unit>().also { setup.server.gates += it }
            viewModel.drop(fixture.alpha, fixture.done.id)
            runCurrent()
            assertThat(setup.loads, "the reload runs").isEqualTo(2)

            setup.queue.enqueue(other.moveFirst())
            setup.queue.enqueue(other.moveSecond())
            runCurrent()
            assertThat(
                setup.moves.calls
                    .count { it.boardId == other.id },
                "moves of the other board",
            ).isEqualTo(2)
            assertThat(setup.queue.waiting(other.id)).isEmpty()

            setup.server.server =
                fixture.board.copy(
                    columns =
                        fixture.board.columns
                            .filterNot { it.id == fixture.review.id },
                )
            setup.release(reload)
            assertThat(viewModel.board).isEqualTo(setup.server.server)
        }
}
