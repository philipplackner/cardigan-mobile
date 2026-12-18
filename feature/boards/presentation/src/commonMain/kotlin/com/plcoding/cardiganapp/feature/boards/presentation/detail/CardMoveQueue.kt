package com.plcoding.cardiganapp.feature.boards.presentation.detail

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.session.SessionScopedStore
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Error
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMove
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import com.plcoding.cardiganapp.feature.boards.domain.detail.positionIn
import com.plcoding.cardiganapp.feature.boards.domain.detail.withMovedCards
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardListReloader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlin.uuid.Uuid

/**
 * Sends card moves one after another per board, app-wide, so they outlive the board screen (D22).
 * All state is touched on the main thread only, so [scope] must run there.
 *
 * A move counts as long as it is in its board's waiting list. [clear], a delete and a missing board
 * empty that list, so the answer of a move that was already running changes nothing afterwards.
 */
class CardMoveQueue(
    private val repository: CardMoveRepository,
    private val toastController: ToastController,
    private val boardListReloader: BoardListReloader,
    private val scope: CoroutineScope,
) : SessionScopedStore {
    private val _events = MutableSharedFlow<CardMoveEvent>()
    val events: SharedFlow<CardMoveEvent> = _events.asSharedFlow()

    private val lines = mutableMapOf<Uuid, BoardLine>()

    /** Moves of [boardId] that aren't confirmed yet, in drop order. */
    fun waiting(boardId: Uuid): List<CardMove> =
        lines[boardId]
            ?.waiting
            ?.toList()
            .orEmpty()

    /** Tells the queue the confirmed board: the card order for positions, the column names for messages. */
    fun confirm(content: BoardContent) {
        line(content.board.id).confirmed = content
    }

    fun enqueue(move: CardMove) {
        val line = line(move.boardId)
        if (line.isDeleted) return
        line.waiting += move
        // Undispatched, so moves and other work get in line in call order.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { line.lock.withLock { send(line, move.id) } }
    }

    /** Runs [block] in order with the board's moves. */
    suspend fun <T> inOrder(
        boardId: Uuid,
        block: suspend () -> T,
    ): T = line(boardId).lock.withLock { block() }

    /** Registers an open board until [BoardAttachment.close]. A board can be open more than once. */
    fun attach(boardId: Uuid): BoardAttachment {
        val line = line(boardId)
        return Attachment(line).also { line.attachments += it }
    }

    /** Runs the user's [delete]. Holds messages of the board's moves back until the result is known. */
    suspend fun <E : Error> deleteBoard(
        boardId: Uuid,
        delete: suspend () -> EmptyResult<E>,
    ): EmptyResult<E> {
        val line = line(boardId)
        val run = DeleteRun()
        line.delete = run
        var deleted = false
        try {
            val result = delete()
            deleted = result is Result.Success
            if (deleted) {
                line.isDeleted = true
                line.forgetMoves()
            }
            run.answer.complete(deleted)
            run.held.joinAll()
            return result
        } finally {
            run.answer.complete(deleted)
            settleLater(line, run)
        }
    }

    private fun settleLater(
        line: BoardLine,
        run: DeleteRun,
    ) {
        scope.launch {
            // Lets the caller handle the result first, so a missing board shows after its failure toast.
            yield()
            if (line.delete === run) line.delete = null
            run.settled.complete(Unit)
        }
    }

    /** Waits for a running [deleteBoard]. True if the user deleted the board, also if that finished earlier. */
    suspend fun awaitDelete(boardId: Uuid): Boolean {
        val line = lines[boardId] ?: return false
        while (true) {
            val run = line.delete ?: break
            run.settled.await()
        }
        return line.isDeleted
    }

    override fun clear() {
        lines.values.forEach { line ->
            line.isForgotten = true
            line.forgetMoves()
            line.attachments.clear()
        }
        lines.clear()
    }

    private fun line(boardId: Uuid): BoardLine = lines.getOrPut(boardId) { BoardLine() }

    private suspend fun send(
        line: BoardLine,
        moveId: Uuid,
    ) {
        line.awaitDeleteAnswer()
        val move = line.find(moveId) ?: return
        val position = line.targetPosition(move)
        if (position == null) {
            line.waiting -= move
            _events.emit(CardMoveEvent.Confirmed(move.boardId, move, moved = null))
        } else {
            val result = repository.moveCard(move.boardId, move.cardId, move.placement.columnId, position)
            // The answer may have ended the session. This lets the sign-out clear the queue first.
            yield()
            line.holdDuringDelete()
            handle(line, line.find(moveId) ?: return, result)
        }
        if (line.needsListReload) reloadBoardList(line)
    }

    private suspend fun handle(
        line: BoardLine,
        move: CardMove,
        result: Result<MovedCards, CardMoveError>,
    ) {
        when (result) {
            is Result.Success -> {
                line.waiting -= move
                line.confirmed = line.confirmed?.withMovedCards(result.data)
                _events.emit(CardMoveEvent.Confirmed(move.boardId, move, result.data))
            }

            is Result.Error -> {
                if (result.error == CardMoveError.BoardNotFound) {
                    onBoardGone(line, move)
                } else {
                    undo(line, move, isStale = result.error == CardMoveError.Stale)
                }
            }
        }
    }

    private suspend fun undo(
        line: BoardLine,
        move: CardMove,
        isStale: Boolean,
    ) {
        line.waiting -= move
        line.needsReload = true
        val later = line.waiting.indexOfFirst { it.cardId == move.cardId }
        when {
            // The later move decides whether a message shows, and names where the card came from (D20).
            later >= 0 -> {
                line.waiting[later] =
                    line.waiting[later].copy(
                        fromColumnId = move.fromColumnId,
                        fromColumnName = move.fromColumnName,
                    )
            }

            isStale -> {
                line.rejectedIds += move.displayId
            }

            else -> {
                toastController.show(BoardViewMessages.cardMoveFailed(move.displayId, line.nameOfColumnBackIn(move)))
            }
        }
        _events.emit(CardMoveEvent.Undone(move.boardId, move))
    }

    private suspend fun onBoardGone(
        line: BoardLine,
        move: CardMove,
    ) {
        val isOnScreen = line.isOnScreen
        line.forgetMoves()
        _events.emit(CardMoveEvent.BoardGone(move.boardId))
        if (!isOnScreen) reloadBoardList(line, listOf(move.displayId))
    }

    private fun reloadBoardList(
        line: BoardLine,
        rejectedIds: List<String> = line.takeRejectedIds(),
    ) {
        line.needsReload = false
        scope.launch {
            val result = boardListReloader.reload()
            showRejected(line, rejectedIds, isReloaded = result is Result.Success)
        }
    }

    private suspend fun showRejected(
        line: BoardLine,
        displayIds: List<String>,
        isReloaded: Boolean,
    ) {
        line.holdDuringDelete()
        if (line.isForgotten || line.isDeleted || displayIds.isEmpty()) return
        if (isReloaded) {
            displayIds.forEach { toastController.show(BoardViewMessages.cardMoveStale(it)) }
        } else {
            toastController.show(BoardViewMessages.refreshFailed())
        }
    }

    private fun onReloadFinished(
        line: BoardLine,
        outcome: ReloadOutcome,
    ) {
        if (!line.needsReload) return
        line.needsReload = false
        val rejectedIds = line.takeRejectedIds()
        if (outcome == ReloadOutcome.BoardMissing) {
            line.forgetMoves()
            if (!line.isOnScreen) reloadBoardList(line, rejectedIds.takeLast(1))
        } else {
            scope.launch { showRejected(line, rejectedIds, isReloaded = outcome == ReloadOutcome.Loaded) }
        }
    }

    private inner class Attachment(
        private val line: BoardLine,
    ) : BoardAttachment {
        override var isOnScreen: Boolean = false

        override fun reloadFinished(outcome: ReloadOutcome) = onReloadFinished(line, outcome)

        override fun close() {
            val wasOpen = line.attachments.remove(this)
            if (wasOpen && line.needsListReload) reloadBoardList(line)
        }
    }

    /** Everything the queue knows about one board in the running session. */
    private class BoardLine {
        val lock = Mutex()
        val waiting = mutableListOf<CardMove>()
        val attachments = mutableListOf<BoardAttachment>()
        var confirmed: BoardContent? = null

        /** Display IDs of rejected moves whose message waits for the reload. */
        val rejectedIds = mutableListOf<String>()

        /** A move failed and no reload has followed yet. */
        var needsReload = false
        var delete: DeleteRun? = null
        var isDeleted = false

        /** The session of this line has ended. */
        var isForgotten = false

        /** No open board is left to do the reload, so the board list reloads instead (D29). */
        val needsListReload: Boolean get() = needsReload && waiting.isEmpty() && attachments.isEmpty()

        val isOnScreen: Boolean get() = attachments.any { it.isOnScreen }

        fun find(moveId: Uuid): CardMove? = waiting.firstOrNull { it.id == moveId }

        fun takeRejectedIds(): List<String> = rejectedIds.toList().also { rejectedIds.clear() }

        fun forgetMoves() {
            waiting.clear()
            rejectedIds.clear()
            needsReload = false
        }

        /** The position to send, or null if the confirmed board already has the card there. */
        fun targetPosition(move: CardMove): Int? {
            val cardIds =
                confirmed
                    ?.columns
                    ?.firstOrNull { it.id == move.placement.columnId }
                    ?.cards
                    ?.map { it.id }
                    ?: return move.placement.index
            val position = move.placement.positionIn(cardIds - move.cardId)
            return position.takeUnless { it == cardIds.indexOf(move.cardId) }
        }

        /** The column an undone [move] leaves the card in. A load may have put it in another one since the drop. */
        fun nameOfColumnBackIn(move: CardMove): String {
            val columns = confirmed?.columns.orEmpty()
            val column =
                columns.firstOrNull { column -> column.cards.any { it.id == move.cardId } }
                    ?: columns.firstOrNull { it.id == move.fromColumnId }
            return column?.name ?: move.fromColumnName
        }

        suspend fun awaitDeleteAnswer() {
            while (true) {
                val run = delete ?: return
                run.answer.await()
                if (delete === run) return
            }
        }

        /** Like [awaitDeleteAnswer], and lets a failed delete return only after the caller has finished. */
        suspend fun holdDuringDelete() {
            delete
                ?.takeIf { !it.answer.isCompleted }
                ?.held
                ?.add(currentCoroutineContext().job)
            awaitDeleteAnswer()
        }
    }

    private class DeleteRun {
        val answer = CompletableDeferred<Boolean>()
        val held = mutableListOf<Job>()

        /** Completes once the caller of the delete has handled its result. */
        val settled = CompletableDeferred<Unit>()
    }
}

interface BoardAttachment {
    /** False while another screen covers the board. Starts as false. */
    var isOnScreen: Boolean

    /** Reports the reload after failed moves, so the queue can show the messages that waited for it. */
    fun reloadFinished(outcome: ReloadOutcome)

    fun close()
}

enum class ReloadOutcome { Loaded, Failed, BoardMissing }

sealed interface CardMoveEvent {
    val boardId: Uuid

    /** [moved] is null if the card was already in place and nothing was sent. */
    data class Confirmed(
        override val boardId: Uuid,
        val move: CardMove,
        val moved: MovedCards?,
    ) : CardMoveEvent

    data class Undone(
        override val boardId: Uuid,
        val move: CardMove,
    ) : CardMoveEvent

    data class BoardGone(
        override val boardId: Uuid,
    ) : CardMoveEvent
}
