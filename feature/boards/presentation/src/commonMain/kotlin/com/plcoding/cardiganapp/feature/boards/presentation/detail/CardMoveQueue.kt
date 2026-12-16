package com.plcoding.cardiganapp.feature.boards.presentation.detail

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.session.SessionScopedStore
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Error
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMove
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardListReloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlin.uuid.Uuid

/**
 * Sends card moves one after another per board, app-wide, so they outlive the board screen (D22).
 * All state is touched on the main thread only, so [scope] must run there.
 */
@Suppress("UnusedPrivateProperty", "UnusedParameter", "RedundantSuspendModifier")
class CardMoveQueue(
    private val repository: CardMoveRepository,
    private val toastController: ToastController,
    private val boardListReloader: BoardListReloader,
    private val scope: CoroutineScope,
) : SessionScopedStore {
    val events: SharedFlow<CardMoveEvent> get() = TODO()

    /** Moves of [boardId] that aren't confirmed yet, in drop order. */
    fun waiting(boardId: Uuid): List<CardMove> = TODO()

    /** Tells the queue the confirmed board: the card order for positions, the column names for messages. */
    fun confirm(content: BoardContent): Unit = TODO()

    fun enqueue(move: CardMove): Unit = TODO()

    /** Runs [block] in order with the board's moves. */
    suspend fun <T> inOrder(
        boardId: Uuid,
        block: suspend () -> T,
    ): T = TODO()

    /** Registers an open board until [BoardAttachment.close]. A board can be open more than once. */
    fun attach(boardId: Uuid): BoardAttachment = TODO()

    /** Runs the user's [delete]. Holds messages of the board's moves back until the result is known. */
    suspend fun <E : Error> deleteBoard(
        boardId: Uuid,
        delete: suspend () -> EmptyResult<E>,
    ): EmptyResult<E> = TODO()

    /** Waits for a running [deleteBoard]. True if the user deleted the board, also if that finished earlier. */
    suspend fun awaitDelete(boardId: Uuid): Boolean = TODO()

    override fun clear(): Unit = TODO()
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
