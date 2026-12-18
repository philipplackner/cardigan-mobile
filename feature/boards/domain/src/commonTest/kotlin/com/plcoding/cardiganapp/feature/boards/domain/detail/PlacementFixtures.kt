package com.plcoding.cardiganapp.feature.boards.domain.detail

import com.plcoding.cardiganapp.core.domain.board.Board
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import kotlin.uuid.Uuid

private var nextNumber = 1L

internal fun card(title: String) = Card(Uuid.random(), nextNumber++, title, emptyList())

internal fun column(
    name: String,
    vararg cards: Card,
) = Column(Uuid.random(), name, cards.toList())

internal fun board(vararg columns: Column) = BoardContent(Board(Uuid.random(), "Cardigan v1", "CRD"), columns.toList())

/** The titles of the cards in [column], top to bottom. */
internal fun BoardContent.titles(column: Column): List<String> =
    columns
        .single { it.id == column.id }
        .cards
        .map { it.title }
