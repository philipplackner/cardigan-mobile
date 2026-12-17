package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.core.domain.board.displayId
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.text.normalizeText
import com.plcoding.cardiganapp.core.domain.text.validateName
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMove
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardPlacement
import com.plcoding.cardiganapp.feature.boards.domain.detail.ColumnWriteError
import com.plcoding.cardiganapp.feature.boards.domain.detail.placementAtEnd
import com.plcoding.cardiganapp.feature.boards.domain.detail.placementFor
import com.plcoding.cardiganapp.feature.boards.domain.detail.withMovedCards
import com.plcoding.cardiganapp.feature.boards.domain.detail.withMoves
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

/** Column name limit from cardigan-shared-specs `domain-column`. */
const val COLUMN_NAME_MAX_LENGTH = 30

/** Card title limit from cardigan-shared-specs `domain-card`. */
const val CARD_TITLE_MAX_LENGTH = 200

/**
 * One board. Column and card writes wait for the server (D21), card moves show at once and are sent
 * by the [CardMoveQueue]. Writes, moves and reloads run one at a time through the queue, in the order
 * they arrive, and each response is applied to the [confirmed] board the previous one left. The shown
 * board is always the confirmed one with the waiting moves on top. A failed create or move reloads the
 * board in the background, so a lost response can't lead to a duplicate (`api-conventions` "Retries
 * after a lost response").
 */
class BoardViewModel(
    private val boardRepository: BoardDetailRepository,
    private val cardRepository: CardCreateRepository,
    private val labelSource: LabelSource,
    private val toastController: ToastController,
    private val savedStateHandle: SavedStateHandle,
    private val moves: CardMoveQueue,
) : ViewModel() {
    private val boardId: Uuid = Uuid.parse(requireNotNull(savedStateHandle.get<String>(ARG_BOARD_ID)))

    private val _state =
        MutableStateFlow(
            BoardState(headerHint = readHint(), inlineField = restoreInlineField(), filter = restoreFilter()),
        )
    val state: StateFlow<BoardState> = _state.asStateFlow()

    private val _events = Channel<BoardEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val matcher = CardMatcher()
    private val attachment = moves.attach(boardId)

    // The board as the server last answered, without the waiting moves.
    private var confirmed: BoardContent? = null
    private var isOnScreen = false
    private var needsReload = false
    private var goneWhileCovered = false

    // Saved before process death. Held until the loaded column lets it reopen.
    private var pendingDialog: SavedDialog? = restoreDialog()
    private var missingReported = false

    init {
        viewModelScope.launch { _state.collect(::persist) }
        viewModelScope.launch {
            moves.events
                .filter { it.boardId == boardId }
                .collect(::onMoveEvent)
        }
        loadFirst()
    }

    override fun onCleared() = attachment.close()

    @Suppress("LongMethod")
    fun onAction(action: BoardAction) {
        when (action) {
            BoardAction.Retry -> {
                if (_state.value.content == BoardLoadState.Error) {
                    _state.update { it.copy(content = BoardLoadState.Loading) }
                    loadFirst()
                }
            }

            is BoardAction.Refresh -> {
                refresh(action.columnId)
            }

            is BoardAction.BoardRenamed -> {
                renameBoardLocally(action.newName)
            }

            BoardAction.BoardDeleted -> {
                _events.trySend(BoardEvent.BoardDeleted)
            }

            is BoardAction.OpenQuickAdd,
            BoardAction.OpenAddColumn,
            is BoardAction.InlineTextChange,
            BoardAction.InlineSubmit,
            BoardAction.InlineCancel,
            BoardAction.InlineOutsideTap,
            BoardAction.DiscardKeepEditing,
            BoardAction.DiscardConfirm,
            -> {
                onInlineAction(action)
            }

            is BoardAction.MoveColumnLeft,
            is BoardAction.MoveColumnRight,
            is BoardAction.RenameColumnClick,
            is BoardAction.DeleteColumnClick,
            is BoardAction.RenameTextChange,
            BoardAction.RenameSave,
            BoardAction.DeleteConfirm,
            BoardAction.DialogDismiss,
            -> {
                onColumnAction(action)
            }

            BoardAction.BackClick,
            is BoardAction.CardClick,
            BoardAction.RenameBoardClick,
            BoardAction.DeleteBoardClick,
            BoardAction.ExportClick,
            -> {
                Unit
            }

            is BoardAction.MoveCard,
            is BoardAction.MoveCardUp,
            is BoardAction.MoveCardDown,
            is BoardAction.MoveCardToColumn,
            -> {
                onMoveAction(action)
            }

            is BoardAction.OnScreenChange -> {
                changeOnScreen(action.onScreen)
            }

            is BoardAction.LayoutChange,
            BoardAction.SearchClick,
            is BoardAction.SearchTextChange,
            BoardAction.SearchTextClear,
            BoardAction.LabelFilterClick,
            BoardAction.LabelFilterDismiss,
            is BoardAction.LabelFilterToggle,
            BoardAction.LabelFilterClear,
            is BoardAction.LabelQueryChange,
            BoardAction.ClearFilters,
            -> {
                _state.update { it.copy(filter = it.filter.after(action)).refiltered() }
            }
        }
    }

    private fun onInlineAction(action: BoardAction) {
        when (action) {
            is BoardAction.OpenQuickAdd -> {
                openInline(InlineTarget.QuickAdd(action.columnId))
            }

            BoardAction.OpenAddColumn -> {
                openInline(InlineTarget.AddColumn)
            }

            is BoardAction.InlineTextChange -> {
                changeInlineText(action.text)
            }

            BoardAction.InlineSubmit -> {
                submitInline()
            }

            BoardAction.InlineCancel -> {
                updateField { if (it.isSaving) it else null }
            }

            BoardAction.InlineOutsideTap -> {
                updateField { field ->
                    val closes = !field.isSaving && normalizeText(field.text).isEmpty()
                    if (closes) null else field
                }
            }

            BoardAction.DiscardKeepEditing -> {
                keepEditing()
            }

            BoardAction.DiscardConfirm -> {
                discardAndSwitch()
            }

            else -> {
                Unit
            }
        }
    }

    private fun onColumnAction(action: BoardAction) {
        when (action) {
            is BoardAction.MoveColumnLeft -> {
                moveColumn(action.columnId, -1)
            }

            is BoardAction.MoveColumnRight -> {
                moveColumn(action.columnId, 1)
            }

            is BoardAction.RenameColumnClick -> {
                openRenameColumn(action.columnId)
            }

            is BoardAction.DeleteColumnClick -> {
                openDeleteColumn(action.columnId)
            }

            is BoardAction.RenameTextChange -> {
                changeRenameText(action.text)
            }

            BoardAction.RenameSave -> {
                saveRename()
            }

            BoardAction.DeleteConfirm -> {
                confirmDelete()
            }

            BoardAction.DialogDismiss -> {
                dismissDialog()
            }

            else -> {
                Unit
            }
        }
    }

    // region Card moves

    private fun onMoveAction(action: BoardAction) {
        when (action) {
            is BoardAction.MoveCard -> {
                val loaded = _state.value.loaded ?: return
                move(
                    action.cardId,
                    loaded.content.placementFor(
                        action.cardId,
                        action.columnId,
                        action.visibleSlot,
                        loaded.visibleCardIds,
                    ),
                )
            }

            is BoardAction.MoveCardUp -> {
                moveBy(action.cardId, -1)
            }

            is BoardAction.MoveCardDown -> {
                moveBy(action.cardId, 1)
            }

            is BoardAction.MoveCardToColumn -> {
                val content =
                    _state.value.loaded
                        ?.content ?: return
                val hasMoved = move(action.cardId, content.placementAtEnd(action.cardId, action.columnId))
                if (hasMoved) announce(action.cardId)
            }

            else -> {
                Unit
            }
        }
    }

    private fun moveBy(
        cardId: Uuid,
        delta: Int,
    ) {
        val state = _state.value
        val loaded = state.loaded ?: return
        val column = loaded.content.columnOf(cardId) ?: return
        val visible = state.visibleCards(column)
        val index = visible.indexOfFirst { it.id == cardId }
        val slot = index + delta
        if (index < 0 || slot !in visible.indices) return
        if (move(cardId, loaded.content.placementFor(cardId, column.id, slot, loaded.visibleCardIds))) announce(cardId)
    }

    private fun move(
        cardId: Uuid,
        placement: CardPlacement?,
    ): Boolean {
        val content =
            _state.value.loaded
                ?.content
        val from = content?.columnOf(cardId)
        if (from == null || placement == null) return false
        moves.enqueue(
            CardMove(
                id = Uuid.random(),
                boardId = boardId,
                cardId = cardId,
                displayId =
                    from.cards
                        .first { it.id == cardId }
                        .displayId(content.board.key),
                fromColumnId = from.id,
                fromColumnName = from.name,
                placement = placement,
            ),
        )
        showBoard()
        return true
    }

    private fun announce(cardId: Uuid) {
        val state = _state.value
        val column =
            state.loaded
                ?.content
                ?.columnOf(cardId) ?: return
        val visible = state.visibleCards(column)
        val position = visible.indexOfFirst { it.id == cardId } + 1
        _events.trySend(BoardEvent.CardMoved(column.name, position, visible.size))
    }

    private fun BoardContent.columnOf(cardId: Uuid): Column? =
        columns.firstOrNull { column -> column.cards.any { it.id == cardId } }

    // Must not suspend: the queue goes on as soon as the event is taken.
    private fun onMoveEvent(event: CardMoveEvent) {
        when (event) {
            is CardMoveEvent.Confirmed -> {
                event.moved?.let { moved ->
                    val columnIds =
                        confirmed
                            ?.columns
                            .orEmpty()
                            .map { it.id }
                    if (!columnIds.containsAll(moved.cardsByColumn.keys)) needsReload = true
                    // Not passed to the queue: it already has this answer, and maybe a newer load of another copy.
                    confirmed = confirmed?.withMovedCards(moved)
                }
            }

            is CardMoveEvent.Undone -> {
                needsReload = true
            }

            is CardMoveEvent.BoardGone -> {
                needsReload = false
                reportGoneAfterMove()
            }
        }
        showBoard()
        if (needsReload && moves.waiting(boardId).isEmpty()) reloadAfterMoves()
    }

    private fun reloadAfterMoves() {
        needsReload = false
        // The first load is still in line behind these moves, so it does the reload.
        if (_state.value.content == BoardLoadState.Loading) return
        viewModelScope.launch {
            moves.inOrder(boardId) {
                val result = fetch()
                when {
                    result is Result.Success -> {
                        applyLoaded(result.data)
                        attachment.reloadFinished(ReloadOutcome.Loaded)
                    }

                    (result as Result.Error).error == BoardLoadError.Failed -> {
                        attachment.reloadFinished(ReloadOutcome.Failed)
                    }

                    !moves.awaitDelete(boardId) -> {
                        attachment.reloadFinished(ReloadOutcome.BoardMissing)
                        reportGoneAfterMove()
                    }
                }
            }
        }
    }

    // While another screen covers the board, the user stays there and learns it on return (D25).
    private fun reportGoneAfterMove() {
        if (isOnScreen) showBoardMissing() else goneWhileCovered = true
    }

    private fun changeOnScreen(onScreen: Boolean) {
        isOnScreen = onScreen
        attachment.isOnScreen = onScreen
        if (!onScreen) return
        showBoard()
        if (goneWhileCovered) showBoardMissing()
    }

    // endregion

    // region Loading

    // Also counts as the reload of moves that failed before this board was opened again.
    private fun loadFirst() {
        write {
            when (val result = fetch()) {
                is Result.Success -> {
                    applyLoaded(result.data)
                    attachment.reloadFinished(ReloadOutcome.Loaded)
                }

                is Result.Error -> {
                    when (result.error) {
                        BoardLoadError.BoardNotFound -> {
                            attachment.reloadFinished(ReloadOutcome.BoardMissing)
                            reportBoardMissing()
                        }

                        BoardLoadError.Failed -> {
                            _state.update { it.copy(content = BoardLoadState.Error) }
                            attachment.reloadFinished(ReloadOutcome.Failed)
                        }
                    }
                }
            }
        }
    }

    private fun refresh(columnId: Uuid?) {
        val current = _state.value
        if (current.isRefreshing || current.loaded == null) return
        _state.update { it.copy(isRefreshing = true, refreshingColumnId = columnId) }
        viewModelScope.launch {
            try {
                moves.inOrder(boardId) {
                    when (val result = fetch()) {
                        is Result.Success -> {
                            applyLoaded(result.data)
                        }

                        is Result.Error -> {
                            when (result.error) {
                                BoardLoadError.BoardNotFound -> reportBoardMissing()
                                BoardLoadError.Failed -> reportRefreshFailed()
                            }
                        }
                    }
                }
            } finally {
                _state.update { it.copy(isRefreshing = false, refreshingColumnId = null) }
            }
        }
    }

    // Call inside a write. A failure keeps the board as shown and shows nothing.
    private suspend fun reloadInBackground() {
        when (val result = fetch()) {
            is Result.Success -> applyLoaded(result.data)
            is Result.Error -> if (result.error == BoardLoadError.BoardNotFound) reportBoardMissing()
        }
    }

    // Either load failing fails the whole load (review A2).
    private suspend fun fetch(): Result<BoardLoadState.Loaded, BoardLoadError> =
        coroutineScope {
            val board = async { boardRepository.loadBoard(boardId) }
            val labels = async { labelSource.labels() }
            val boardResult = board.await()
            val labelsResult = labels.await()
            when {
                boardResult is Result.Error -> {
                    boardResult
                }

                labelsResult is Result.Error -> {
                    Result.Error(BoardLoadError.Failed)
                }

                else -> {
                    Result.Success(
                        BoardLoadState.Loaded(
                            content = (boardResult as Result.Success).data,
                            labelsById = (labelsResult as Result.Success).data.associateBy { it.id },
                        ),
                    )
                }
            }
        }

    private fun applyLoaded(loaded: BoardLoadState.Loaded) {
        confirmed = loaded.content
        moves.confirm(loaded.content)
        _state.update { state ->
            val labelIds =
                state.filter.labelIds
                    .intersect(loaded.labelsById.keys)
            state
                .copy(
                    content = loaded.copy(content = withWaitingMoves(loaded.content)),
                    filter = state.filter.copy(labelIds = labelIds),
                ).reconciled()
                .refiltered()
        }
        pendingDialog?.let { saved ->
            pendingDialog = null
            _state.update { it.copy(dialog = it.dialog ?: saved.reopen(it)) }
        }
    }

    // D37: only fields and dialogs whose column is gone close. Others keep their text.
    private fun BoardState.reconciled(): BoardState {
        val field =
            inlineField?.takeUnless { field ->
                val target = field.target
                target is InlineTarget.QuickAdd && column(target.columnId) == null
            }
        val dialog =
            when (val dialog = dialog) {
                is BoardDialog.RenameColumn -> {
                    dialog.takeIf { column(it.columnId) != null }
                }

                is BoardDialog.DeleteColumn -> {
                    dialog.takeIf { column(it.columnId) != null }
                }

                is BoardDialog.DiscardInlineField -> {
                    dialog.takeIf { discard ->
                        val pending = discard.pending
                        field != null && (pending !is InlineTarget.QuickAdd || column(pending.columnId) != null)
                    }
                }

                null -> {
                    null
                }
            }
        return copy(inlineField = field, dialog = dialog)
    }

    private suspend fun reportBoardMissing() {
        // A move already found it gone. The covering screen stays, and the return reports it (D25).
        if (goneWhileCovered && !isOnScreen) return
        // The user's own delete explains a missing board, so only a failed delete lets the message through.
        if (!moves.awaitDelete(boardId)) showBoardMissing()
    }

    private suspend fun reportRefreshFailed() {
        if (!moves.awaitDelete(boardId)) toast(BoardViewMessages.refreshFailed())
    }

    private fun showBoardMissing() {
        if (missingReported) return
        missingReported = true
        toast(BoardViewMessages.boardGone())
        _events.trySend(BoardEvent.BoardMissing)
    }

    private fun renameBoardLocally(newName: String) {
        updateContent { it.copy(board = it.board.copy(name = newName)) }
        _state.update { it.copy(headerHint = it.headerHint?.copy(name = newName)) }
    }

    // endregion

    // region Inline fields

    private fun openInline(target: InlineTarget) {
        val current = _state.value
        if (current.loaded == null || current.dialog != null) return
        val open = current.inlineField
        when {
            open == null || (normalizeText(open.text).isEmpty() && !open.isSaving) -> {
                if (open?.target != target) _state.update { it.copy(inlineField = InlineField(target)) }
                _events.trySend(BoardEvent.FocusInlineField(target))
            }

            open.target == target -> {
                _events.trySend(BoardEvent.FocusInlineField(target))
            }

            open.isSaving -> {
                Unit
            }

            else -> {
                _state.update { it.copy(dialog = BoardDialog.DiscardInlineField(target)) }
            }
        }
    }

    private fun keepEditing() {
        val current = _state.value
        if (current.dialog !is BoardDialog.DiscardInlineField) return
        _state.update { it.copy(dialog = null) }
        current.inlineField?.let { _events.trySend(BoardEvent.FocusInlineField(it.target)) }
    }

    private fun discardAndSwitch() {
        val dialog = _state.value.dialog as? BoardDialog.DiscardInlineField ?: return
        _state.update { it.copy(dialog = null, inlineField = InlineField(dialog.pending)) }
        _events.trySend(BoardEvent.FocusInlineField(dialog.pending))
    }

    private fun changeInlineText(text: String) =
        updateField { field ->
            if (field.isSaving) field else field.copy(text = text).revalidated()
        }

    private fun submitInline() {
        val field = _state.value.inlineField ?: return
        if (field.isSaving) return
        val normalized = normalizeText(field.text)
        if (field.target is InlineTarget.QuickAdd && normalized.isEmpty()) return
        val checked = field.copy(showErrors = true).revalidated()
        if (checked.error != null) {
            _state.update { it.copy(inlineField = checked) }
            return
        }
        _state.update { it.copy(inlineField = checked.copy(isSaving = true)) }
        when (val target = field.target) {
            InlineTarget.AddColumn -> write { addColumn(normalized) }
            is InlineTarget.QuickAdd -> write { createCard(target.columnId, normalized) }
        }
    }

    private suspend fun addColumn(name: String) {
        when (val result = boardRepository.addColumn(boardId, name)) {
            is Result.Success -> {
                val column = result.data
                updateContent { it.copy(columns = it.columns + column) }
                _state.update { it.copy(inlineField = null) }
                _events.send(BoardEvent.ScrollToColumn(column.id))
            }

            is Result.Error -> {
                updateField { it.copy(isSaving = false) }
                when (val error = result.error) {
                    is ColumnWriteError.InvalidName -> {
                        showFieldError(error.rule)
                    }

                    ColumnWriteError.BoardNotFound -> {
                        reportBoardMissing()
                    }

                    ColumnWriteError.ColumnNotFound,
                    ColumnWriteError.Stale,
                    ColumnWriteError.Failed,
                    -> {
                        toast(BoardViewMessages.addColumnFailed())
                        reloadInBackground()
                    }
                }
            }
        }
    }

    private suspend fun createCard(
        columnId: Uuid,
        title: String,
    ) {
        val columnName =
            _state.value
                .column(columnId)
                ?.name
                .orEmpty()
        when (val result = cardRepository.createCard(boardId, columnId, title)) {
            is Result.Success -> {
                val card = result.data
                updateContent { content ->
                    content.copy(
                        columns =
                            content.columns.map {
                                if (it.id ==
                                    columnId
                                ) {
                                    it.copy(cards = it.cards + card)
                                } else {
                                    it
                                }
                            },
                    )
                }
                updateField { InlineField(it.target) }
            }

            is Result.Error -> {
                updateField { it.copy(isSaving = false) }
                when (val error = result.error) {
                    is CardCreateError.InvalidTitle -> {
                        showFieldError(error.rule)
                    }

                    CardCreateError.BoardNotFound -> {
                        reportBoardMissing()
                    }

                    CardCreateError.ColumnNotFound -> {
                        _state.update { it.copy(inlineField = null) }
                        reloadInBackground()
                        toast(BoardViewMessages.columnGone(columnName))
                    }

                    CardCreateError.Failed -> {
                        toast(BoardViewMessages.addCardFailed())
                        reloadInBackground()
                    }
                }
            }
        }
    }

    private fun showFieldError(error: NameError) = updateField { it.copy(showErrors = true, error = error) }

    private fun InlineField.revalidated(): InlineField {
        if (!showErrors) return copy(error = null)
        val normalized = normalizeText(text)
        val error =
            when (target) {
                InlineTarget.AddColumn -> {
                    validateName(normalized, COLUMN_NAME_MAX_LENGTH)
                }

                // Empty quick add does nothing (D22), so it never shows "Enter a name."
                is InlineTarget.QuickAdd -> {
                    if (normalized.isEmpty()) {
                        null
                    } else {
                        validateName(
                            normalized,
                            CARD_TITLE_MAX_LENGTH,
                        )
                    }
                }
            }
        return copy(error = error)
    }

    // endregion

    // region Column menu

    private fun moveColumn(
        columnId: Uuid,
        delta: Int,
    ) {
        if (_state.value.loaded == null) return
        write {
            val columns =
                _state.value.loaded
                    ?.content
                    ?.columns ?: return@write
            val index = columns.indexOfFirst { it.id == columnId }
            val target = index + delta
            if (index < 0 || target !in columns.indices) return@write
            val name = columns[index].name
            when (val result = boardRepository.moveColumn(boardId, columnId, target)) {
                is Result.Success -> {
                    applyColumnOrder(result.data)
                }

                is Result.Error -> {
                    when (result.error) {
                        ColumnWriteError.Stale -> {
                            reloadInBackground()
                            toast(BoardViewMessages.moveStale(name))
                        }

                        ColumnWriteError.ColumnNotFound -> {
                            reloadInBackground()
                            toast(BoardViewMessages.columnGone(name))
                        }

                        ColumnWriteError.BoardNotFound -> {
                            reportBoardMissing()
                        }

                        is ColumnWriteError.InvalidName,
                        ColumnWriteError.Failed,
                        -> {
                            toast(BoardViewMessages.moveColumnFailed(name))
                            reloadInBackground()
                        }
                    }
                }
            }
        }
    }

    private suspend fun applyColumnOrder(ids: List<Uuid>) {
        val byId = confirmed?.columns?.associateBy { it.id } ?: return
        if (ids.size != byId.size || ids.toSet() != byId.keys) {
            reloadInBackground()
            return
        }
        updateContent { it.copy(columns = ids.map(byId::getValue)) }
    }

    private fun openRenameColumn(columnId: Uuid) {
        val column = _state.value.column(columnId) ?: return
        if (_state.value.dialog != null) return
        _state.update { it.copy(dialog = BoardDialog.RenameColumn(columnId, column.name, column.name)) }
    }

    private fun openDeleteColumn(columnId: Uuid) {
        val column = _state.value.column(columnId) ?: return
        if (_state.value.dialog != null) return
        _state.update { it.copy(dialog = BoardDialog.DeleteColumn(columnId, column.name, column.cards.size)) }
    }

    private fun changeRenameText(text: String) =
        updateRename { dialog ->
            if (dialog.isSaving) dialog else dialog.copy(text = text).revalidated()
        }

    private fun saveRename() {
        val dialog = _state.value.dialog as? BoardDialog.RenameColumn ?: return
        if (dialog.isSaving) return
        val checked = dialog.copy(showErrors = true).revalidated()
        if (checked.error != null) {
            _state.update { it.copy(dialog = checked) }
            return
        }
        val name = normalizeText(checked.text)
        if (name == normalizeText(dialog.originalName)) {
            _state.update { it.copy(dialog = null) }
            return
        }
        _state.update { it.copy(dialog = checked.copy(isSaving = true)) }
        write {
            when (val result = boardRepository.renameColumn(boardId, dialog.columnId, name)) {
                is Result.Success -> onColumnRenamed(dialog.columnId, result.data.name)
                is Result.Error -> onRenameColumnFailed(dialog, result.error)
            }
        }
    }

    private fun onColumnRenamed(
        columnId: Uuid,
        newName: String,
    ) {
        updateContent { content ->
            content.copy(columns = content.columns.map { if (it.id == columnId) it.copy(name = newName) else it })
        }
        _state.update { it.copy(dialog = null) }
    }

    private suspend fun onRenameColumnFailed(
        dialog: BoardDialog.RenameColumn,
        error: ColumnWriteError,
    ) {
        updateRename { it.copy(isSaving = false) }
        when (error) {
            is ColumnWriteError.InvalidName -> {
                updateRename { it.copy(showErrors = true, error = error.rule) }
            }

            ColumnWriteError.ColumnNotFound -> {
                _state.update { it.copy(dialog = null) }
                reloadInBackground()
                toast(BoardViewMessages.columnGone(dialog.originalName))
            }

            ColumnWriteError.BoardNotFound -> {
                reportBoardMissing()
            }

            ColumnWriteError.Stale,
            ColumnWriteError.Failed,
            -> {
                toast(BoardViewMessages.renameColumnFailed(dialog.originalName))
            }
        }
    }

    private fun BoardDialog.RenameColumn.revalidated(): BoardDialog.RenameColumn =
        copy(error = if (showErrors) validateName(normalizeText(text), COLUMN_NAME_MAX_LENGTH) else null)

    private fun confirmDelete() {
        val dialog = _state.value.dialog as? BoardDialog.DeleteColumn ?: return
        if (dialog.isSaving) return
        _state.update { it.copy(dialog = dialog.copy(isSaving = true)) }
        write {
            val result = boardRepository.deleteColumn(boardId, dialog.columnId)
            val error = (result as? Result.Error)?.error
            when (error) {
                null, ColumnWriteError.ColumnNotFound -> {
                    updateContent { content ->
                        content.copy(
                            columns =
                                content.columns.filterNot {
                                    it.id ==
                                        dialog.columnId
                                },
                        )
                    }
                    _state.update { it.copy(dialog = null).reconciled() }
                    if (error != null) reloadInBackground()
                }

                ColumnWriteError.BoardNotFound -> {
                    updateDelete { it.copy(isSaving = false) }
                    reportBoardMissing()
                }

                else -> {
                    updateDelete { it.copy(isSaving = false) }
                    toast(BoardViewMessages.deleteColumnFailed(dialog.name))
                }
            }
        }
    }

    private fun dismissDialog() {
        when (val dialog = _state.value.dialog) {
            is BoardDialog.RenameColumn -> if (!dialog.isSaving) _state.update { it.copy(dialog = null) }
            is BoardDialog.DeleteColumn -> if (!dialog.isSaving) _state.update { it.copy(dialog = null) }
            is BoardDialog.DiscardInlineField -> keepEditing()
            null -> Unit
        }
    }

    // endregion

    // region Helpers

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { moves.inOrder(boardId, block) }
    }

    private fun updateContent(transform: (BoardContent) -> BoardContent) {
        val content = transform(confirmed ?: return)
        confirmed = content
        moves.confirm(content)
        showBoard()
    }

    private fun withWaitingMoves(content: BoardContent): BoardContent = content.withMoves(moves.waiting(boardId))

    private fun showBoard() {
        val content = withWaitingMoves(confirmed ?: return)
        _state.update { state ->
            val loaded = state.loaded ?: return@update state
            state.copy(content = loaded.copy(content = content)).refiltered()
        }
    }

    private fun BoardState.refiltered(): BoardState {
        val loaded = loaded ?: return this
        return copy(content = loaded.copy(visibleCardIds = matcher.matchingIds(loaded.content, filter)))
    }

    private fun updateField(transform: (InlineField) -> InlineField?) =
        _state.update { state ->
            val field = state.inlineField ?: return@update state
            state.copy(inlineField = transform(field))
        }

    private fun updateRename(transform: (BoardDialog.RenameColumn) -> BoardDialog.RenameColumn) =
        _state.update { state ->
            val dialog = state.dialog as? BoardDialog.RenameColumn ?: return@update state
            state.copy(dialog = transform(dialog))
        }

    private fun updateDelete(transform: (BoardDialog.DeleteColumn) -> BoardDialog.DeleteColumn) =
        _state.update { state ->
            val dialog = state.dialog as? BoardDialog.DeleteColumn ?: return@update state
            state.copy(dialog = transform(dialog))
        }

    private fun toast(message: ToastMessage) = toastController.show(message)

    // endregion

    // region Saved state

    private fun readHint(): BoardHeaderHint? {
        val name = savedStateHandle.get<String>(ARG_NAME) ?: return null
        val key = savedStateHandle.get<String>(ARG_KEY) ?: return null
        return BoardHeaderHint(name, key)
    }

    private fun restoreInlineField(): InlineField? {
        val target =
            when (savedStateHandle.get<String>(KEY_INLINE_KIND)) {
                KIND_ADD_COLUMN -> {
                    InlineTarget.AddColumn
                }

                KIND_QUICK_ADD -> {
                    savedStateHandle
                        .get<String>(
                            KEY_INLINE_COLUMN,
                        )?.let { InlineTarget.QuickAdd(Uuid.parse(it)) }
                }

                else -> {
                    null
                }
            } ?: return null
        return InlineField(
            target = target,
            text = savedStateHandle.get<String>(KEY_INLINE_TEXT).orEmpty(),
            showErrors = savedStateHandle.get<Boolean>(KEY_INLINE_SHOW_ERRORS) ?: false,
        ).revalidated()
    }

    private fun restoreFilter(): BoardFilter =
        BoardFilter(
            query = savedStateHandle.get<String>(KEY_FILTER_QUERY).orEmpty(),
            labelIds =
                savedStateHandle
                    .get<String>(KEY_FILTER_LABELS)
                    .orEmpty()
                    .split(LABEL_SEPARATOR)
                    .filter { it.isNotEmpty() }
                    .map(Uuid::parse)
                    .toSet(),
            isSearchOpen = savedStateHandle.get<Boolean>(KEY_FILTER_SEARCH_OPEN) ?: false,
        )

    private fun restoreDialog(): SavedDialog? {
        val kind = savedStateHandle.get<String>(KEY_DIALOG_KIND) ?: return null
        val columnId = savedStateHandle.get<String>(KEY_DIALOG_COLUMN)?.let(Uuid::parse) ?: return null
        return SavedDialog(
            kind = kind,
            columnId = columnId,
            text = savedStateHandle.get<String>(KEY_DIALOG_TEXT),
            showErrors = savedStateHandle.get<Boolean>(KEY_DIALOG_SHOW_ERRORS) ?: false,
        )
    }

    private fun SavedDialog.reopen(state: BoardState): BoardDialog? {
        val column = state.column(columnId) ?: return null
        return when (kind) {
            KIND_RENAME -> {
                BoardDialog
                    .RenameColumn(
                        columnId,
                        column.name,
                        text ?: column.name,
                        showErrors = showErrors,
                    ).revalidated()
            }

            KIND_DELETE -> {
                BoardDialog.DeleteColumn(columnId, column.name, column.cards.size)
            }

            else -> {
                null
            }
        }
    }

    private fun persist(state: BoardState) {
        val field = state.inlineField
        savedStateHandle[KEY_INLINE_KIND] =
            when (field?.target) {
                InlineTarget.AddColumn -> KIND_ADD_COLUMN
                is InlineTarget.QuickAdd -> KIND_QUICK_ADD
                null -> null
            }
        savedStateHandle[KEY_INLINE_COLUMN] = (field?.target as? InlineTarget.QuickAdd)?.columnId?.toString()
        savedStateHandle[KEY_INLINE_TEXT] = field?.text
        savedStateHandle[KEY_INLINE_SHOW_ERRORS] = field?.showErrors
        savedStateHandle[KEY_FILTER_QUERY] = state.filter.query
        savedStateHandle[KEY_FILTER_LABELS] =
            state.filter.labelIds
                .joinToString(LABEL_SEPARATOR)
        savedStateHandle[KEY_FILTER_SEARCH_OPEN] = state.filter.isSearchOpen
        if (pendingDialog != null) return
        val dialog = state.dialog
        savedStateHandle[KEY_DIALOG_KIND] =
            when (dialog) {
                is BoardDialog.RenameColumn -> KIND_RENAME
                is BoardDialog.DeleteColumn -> KIND_DELETE
                else -> null
            }
        savedStateHandle[KEY_DIALOG_COLUMN] =
            when (dialog) {
                is BoardDialog.RenameColumn -> dialog.columnId.toString()
                is BoardDialog.DeleteColumn -> dialog.columnId.toString()
                else -> null
            }
        savedStateHandle[KEY_DIALOG_TEXT] = (dialog as? BoardDialog.RenameColumn)?.text
        savedStateHandle[KEY_DIALOG_SHOW_ERRORS] = (dialog as? BoardDialog.RenameColumn)?.showErrors
    }

    private data class SavedDialog(
        val kind: String,
        val columnId: Uuid,
        val text: String?,
        val showErrors: Boolean,
    )

    companion object {
        /** Route argument names of `BoardRoute`. Navigation puts them in the [SavedStateHandle]. */
        const val ARG_BOARD_ID = "boardId"
        const val ARG_NAME = "name"
        const val ARG_KEY = "key"

        private const val KEY_INLINE_KIND = "board_inline_kind"
        private const val KEY_INLINE_COLUMN = "board_inline_column"
        private const val KEY_INLINE_TEXT = "board_inline_text"
        private const val KEY_INLINE_SHOW_ERRORS = "board_inline_show_errors"
        private const val KEY_DIALOG_KIND = "board_dialog_kind"
        private const val KEY_DIALOG_COLUMN = "board_dialog_column"
        private const val KEY_DIALOG_TEXT = "board_dialog_text"
        private const val KEY_DIALOG_SHOW_ERRORS = "board_dialog_show_errors"
        private const val KEY_FILTER_QUERY = "board_filter_query"
        private const val KEY_FILTER_LABELS = "board_filter_labels"
        private const val KEY_FILTER_SEARCH_OPEN = "board_filter_search_open"
        private const val LABEL_SEPARATOR = ","
        private const val KIND_ADD_COLUMN = "add_column"
        private const val KIND_QUICK_ADD = "quick_add"
        private const val KIND_RENAME = "rename"
        private const val KIND_DELETE = "delete"
    }
}
