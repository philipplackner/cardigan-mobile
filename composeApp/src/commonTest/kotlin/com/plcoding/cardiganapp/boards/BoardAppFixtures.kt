package com.plcoding.cardiganapp.boards

import com.plcoding.cardiganapp.core.domain.board.Board
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.fakes.summary
import com.plcoding.cardiganapp.feature.boards.domain.BoardSummary
import kotlin.uuid.Uuid

private const val BOARD_ID = "0b5c8a6e-1f00-4a3c-9a43-6f5e0e3c1d2a"

private fun card(
    number: Long,
    title: String = "Card $number",
    labels: List<Label> = emptyList(),
    description: String = "",
) = Card(Uuid.random(), number, title, labels.map { it.id }, description)

private fun column(
    name: String,
    vararg cards: Card,
) = Column(Uuid.random(), name, cards.toList())

private fun board(
    name: String,
    vararg columns: Column,
) = BoardContent(Board(Uuid.parse(BOARD_ID), name, "CRD"), columns.toList())

/** The board as the board list has it. */
fun BoardContent.inList(): BoardSummary = summary(BOARD_ID, board.name, board.key)

/** Fixture M of tests.md. */
object MoveFixture {
    val alpha = card(101, "Alpha")
    val beta = card(102, "Beta")
    val tokenCache = card(115, "Token cache")
    val board =
        board(
            "Cardigan v1",
            column("To do", alpha, beta),
            column("In progress", tokenCache, card(116, "Sync")),
            column("Review", card(104), card(105)),
            column("Done", card(110)),
        )
}

/** Fixture F of tests.md. */
class FilterFixture(
    name: String = "Cardigan v1",
) {
    val api = label("api")
    private val bug = label("bug")
    private val web = label("web")
    val labels = listOf(api, bug, label("docs"), web)
    val board =
        board(
            name,
            column(
                "To do",
                card(101, "Single-flight token refresh", listOf(api)),
                card(102, "Board list paging", listOf(web)),
                card(103, "Login form"),
                card(106, "Fix crash on start", listOf(bug)),
            ),
            column(
                "In progress",
                card(109, "Token cache", listOf(web)),
                card(112, "Store token safely", listOf(api, bug)),
                card(115, "Column menu", listOf(api)),
            ),
            column(
                "Review",
                card(118, "Import dialog", listOf(web), "Reconnect the websocket after sleep."),
                card(120, "Dark theme"),
            ),
            column(
                "Done",
                card(121, "Set up project"),
                card(122, "Add icons", listOf(web)),
                card(123, "Write readme", listOf(api)),
            ),
        )

    private fun label(name: String) = Label(Uuid.random(), name, LabelColor.Blue)
}
