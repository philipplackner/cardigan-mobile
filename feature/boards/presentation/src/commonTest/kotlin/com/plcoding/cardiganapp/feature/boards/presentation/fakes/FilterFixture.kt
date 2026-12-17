package com.plcoding.cardiganapp.feature.boards.presentation.fakes

import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card

/** Fixture F of tests.md: 12 cards. `token` matches 101, 109 and 112, `token` with `api` 101 and 112. */
object FilterFixture {
    val api = label("api")
    val bug = label("bug")
    val docs = label("docs")
    val web = label("web")
    val labels = listOf(api, bug, docs, web)
    val login = card(103, "Login form")
    val todo =
        column(
            "To do",
            card(101, "Single-flight token refresh", listOf(api)),
            card(102, "Board list paging", listOf(web)),
            login,
            card(106, "Fix crash on start", listOf(bug)),
        )
    val doing =
        column(
            "In progress",
            card(109, "Token cache", listOf(web)),
            card(112, "Store token safely", listOf(api, bug)),
            card(115, "Column menu", listOf(api)),
        )
    val review =
        column(
            "Review",
            card(118, "Import dialog", listOf(web), description = "Reconnect the websocket after sleep."),
            card(120, "Dark theme"),
        )
    val done =
        column(
            "Done",
            card(121, "Set up project"),
            card(122, "Add icons", listOf(web)),
            card(123, "Write readme", listOf(api)),
        )
    val board = boardContent(todo, doing, review, done)

    /** The board as the server has it once `api` was deleted. */
    val boardWithoutApi: BoardContent = board.mapCards { it.copy(labelIds = it.labelIds - api.id) }
}

fun BoardContent.mapCards(change: (Card) -> Card): BoardContent =
    copy(columns = columns.map { column -> column.copy(cards = column.cards.map(change)) })
