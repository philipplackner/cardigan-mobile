package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.CustomAccessibilityAction
import cardiganapp.feature.boards.presentation.generated.resources.Res
import cardiganapp.feature.boards.presentation.generated.resources.board_view_card_move_down
import cardiganapp.feature.boards.presentation.generated.resources.board_view_card_move_to
import cardiganapp.feature.boards.presentation.generated.resources.board_view_card_move_to_numbered
import cardiganapp.feature.boards.presentation.generated.resources.board_view_card_move_up
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.uuid.Uuid

// Compose on Android throws at 32 or more actions on one node. Two are for up and down.
private const val MAX_MOVE_TARGETS = 29

/** Another column a screen reader user can move a card to, with the name of that action. */
internal data class MoveTarget(
    val columnId: Uuid,
    val label: String,
)

/**
 * The columns closest to the one at [ownIndex], in board order. Columns that share their name get
 * their position in the label, because Android finds an action by its label.
 */
@Composable
internal fun moveTargets(
    columns: List<Column>,
    ownIndex: Int,
): List<MoveTarget> =
    columns.indices
        .filter { it != ownIndex }
        .sortedBy { abs(it - ownIndex) }
        .take(MAX_MOVE_TARGETS)
        .sorted()
        .map { index ->
            val name = columns[index].name
            val label =
                if (columns.count { it.name == name } > 1) {
                    stringResource(Res.string.board_view_card_move_to_numbered, name, index + 1)
                } else {
                    stringResource(Res.string.board_view_card_move_to, name)
                }
            MoveTarget(columns[index].id, label)
        }

/** The invisible move actions of one card among the column's visible [cards]. */
@Composable
internal fun moveActions(
    cardId: Uuid,
    cards: List<Card>,
    targets: List<MoveTarget>,
    onAction: (BoardAction) -> Unit,
): List<CustomAccessibilityAction> {
    fun action(
        label: String,
        action: BoardAction,
    ) = CustomAccessibilityAction(label) {
        onAction(action)
        true
    }
    val up = stringResource(Res.string.board_view_card_move_up)
    val down = stringResource(Res.string.board_view_card_move_down)
    return buildList {
        if (cards.first().id != cardId) add(action(up, BoardAction.MoveCardUp(cardId)))
        if (cards.last().id != cardId) add(action(down, BoardAction.MoveCardDown(cardId)))
        targets.forEach { add(action(it.label, BoardAction.MoveCardToColumn(cardId, it.columnId))) }
    }
}
