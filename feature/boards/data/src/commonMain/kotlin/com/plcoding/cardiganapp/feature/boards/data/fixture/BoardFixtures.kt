@file:Suppress("MagicNumber")

package com.plcoding.cardiganapp.feature.boards.data.fixture

import com.plcoding.cardiganapp.core.domain.board.Board
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.board.Card
import com.plcoding.cardiganapp.core.domain.board.Column
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.BoardSaveError
import com.plcoding.cardiganapp.feature.boards.domain.BoardSummary
import com.plcoding.cardiganapp.feature.boards.domain.RemoteBoardDataSource
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveError
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.ColumnWriteError
import com.plcoding.cardiganapp.feature.boards.domain.detail.MovedCards
import kotlinx.coroutines.delay
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

// TODO(mob-card-dnd-search-filter 8.3): remove this package. Only for manual checks in debug builds.

/** In-memory boards in place of the sources that aren't connected yet. Add it after the modules it overrides. */
val boardsFixtureModule =
    module {
        single { FixtureServer() }
        single<RemoteBoardDataSource> { FixtureRemoteBoardDataSource(get()) }
        single<BoardDetailRepository> { FixtureBoardDetailRepository(get()) }
        single<CardCreateRepository> { FixtureCardCreateRepository(get()) }
        single<CardMoveRepository> { FixtureCardMoveRepository(get()) }
        single<LabelSource> { LabelSource { Result.Success(fixtureLabels) } }
    }

private val answerDelay = 300.milliseconds
private val failDelay = 2.seconds
private const val LONG_BOARD_CARDS = 30L

private fun label(
    name: String,
    color: LabelColor,
) = Label(Uuid.random(), name, color)

private val fixtureLabels =
    listOf(
        label("api", LabelColor.Blue),
        label("bug", LabelColor.Red),
        label("design", LabelColor.Pink),
        label("docs", LabelColor.Slate),
        label("infra", LabelColor.Amber),
        label("mobile", LabelColor.Violet),
        label("web", LabelColor.Teal),
    )

private fun card(
    number: Long,
    title: String,
    vararg labels: String,
) = Card(Uuid.random(), number, title, labels.map { name -> fixtureLabels.first { it.name == name }.id })

private fun column(
    name: String,
    vararg cards: Card,
) = Column(Uuid.random(), name, cards.toList())

private fun figmaBoard() =
    BoardContent(
        Board(Uuid.random(), "Cardigan v1", "CRD"),
        listOf(
            column(
                "To do",
                card(118, "Decide card ordering: fractional ranks vs. integer positions", "api"),
                card(121, "Define export file format v1", "api", "infra"),
                card(124, "Empty state for the board list", "web", "mobile", "design"),
                card(127, "Refresh token transport on web", "web", "api"),
            ),
            column(
                "In progress",
                card(109, "Single-flight token refresh in the Ktor client", "mobile", "api"),
                card(112, "Column menu with move left and right", "web"),
                card(115, "Long-press drag with auto-scroll between columns", "mobile"),
            ),
            column(
                "Review",
                card(104, "Import fails on a board with an empty column", "api", "bug"),
                card(106, "Reverse proxy and TLS on the VPS", "infra"),
            ),
            column(
                "Done",
                card(101, "First draft of the REST contract", "api", "docs"),
                card(102, "CMP project scaffolding with CI", "mobile", "infra"),
                card(103, "React and TypeScript scaffold", "web"),
            ),
        ),
    )

private fun longBoard() =
    BoardContent(
        Board(Uuid.random(), "Long columns", "LONG"),
        listOf(
            column("To do", *(1..LONG_BOARD_CARDS).map { card(it, "Card $it") }.toTypedArray()),
            column("Empty"),
            column("Done", card(LONG_BOARD_CARDS + 1, "Last card")),
        ),
    )

internal class FixtureServer {
    private val boards = listOf(figmaBoard(), longBoard()).associateByTo(linkedMapOf()) { it.board.id }

    fun summaries(): List<BoardSummary> = boards.values.map { it.summary() }

    fun find(id: Uuid): BoardContent? = boards[id]

    fun save(content: BoardContent): BoardSummary {
        boards[content.board.id] = content
        return content.summary()
    }

    fun delete(id: Uuid) {
        boards.remove(id)
    }

    private fun BoardContent.summary(): BoardSummary {
        val now = Clock.System.now()
        return BoardSummary(board.id, board.name, board.key, cardCount, createdAt = now, updatedAt = now)
    }
}

private class FixtureRemoteBoardDataSource(
    private val server: FixtureServer,
) : RemoteBoardDataSource {
    override suspend fun getBoards(): Result<List<BoardSummary>, DataError.Network> {
        delay(answerDelay)
        return Result.Success(server.summaries())
    }

    override suspend fun createBoard(
        name: String,
        key: String,
    ): Result<BoardSummary, BoardSaveError> =
        Result.Success(server.save(BoardContent(Board(Uuid.random(), name, key), listOf(column("To do")))))

    override suspend fun renameBoard(
        id: Uuid,
        name: String,
    ): Result<BoardSummary, BoardSaveError> {
        val content = server.find(id) ?: return Result.Error(BoardSaveError.NotFound)
        return Result.Success(server.save(content.copy(board = content.board.copy(name = name))))
    }

    override suspend fun deleteBoard(id: Uuid): EmptyResult<BoardSaveError> {
        server.delete(id)
        return Result.Success(Unit)
    }
}

private class FixtureBoardDetailRepository(
    private val server: FixtureServer,
) : BoardDetailRepository {
    override suspend fun loadBoard(boardId: Uuid): Result<BoardContent, BoardLoadError> {
        delay(answerDelay)
        return server.find(boardId)?.let { Result.Success(it) } ?: Result.Error(BoardLoadError.BoardNotFound)
    }

    override suspend fun addColumn(
        boardId: Uuid,
        name: String,
    ): Result<Column, ColumnWriteError> {
        val content = server.find(boardId) ?: return Result.Error(ColumnWriteError.BoardNotFound)
        val added = column(name)
        server.save(content.copy(columns = content.columns + added))
        return Result.Success(added)
    }

    override suspend fun renameColumn(
        boardId: Uuid,
        columnId: Uuid,
        name: String,
    ): Result<Column, ColumnWriteError> {
        val content = server.find(boardId) ?: return Result.Error(ColumnWriteError.BoardNotFound)
        val renamed =
            content.columns
                .first { it.id == columnId }
                .copy(name = name)
        server.save(content.copy(columns = content.columns.map { if (it.id == columnId) renamed else it }))
        return Result.Success(renamed)
    }

    override suspend fun moveColumn(
        boardId: Uuid,
        columnId: Uuid,
        position: Int,
    ): Result<List<Uuid>, ColumnWriteError> {
        val content = server.find(boardId) ?: return Result.Error(ColumnWriteError.BoardNotFound)
        val moved = content.columns.first { it.id == columnId }
        val columns = (content.columns - moved).toMutableList().apply { add(position, moved) }
        server.save(content.copy(columns = columns))
        return Result.Success(columns.map { it.id })
    }

    override suspend fun deleteColumn(
        boardId: Uuid,
        columnId: Uuid,
    ): EmptyResult<ColumnWriteError> {
        val content = server.find(boardId) ?: return Result.Error(ColumnWriteError.BoardNotFound)
        server.save(content.copy(columns = content.columns.filterNot { it.id == columnId }))
        return Result.Success(Unit)
    }
}

private class FixtureCardCreateRepository(
    private val server: FixtureServer,
) : CardCreateRepository {
    override suspend fun createCard(
        boardId: Uuid,
        columnId: Uuid,
        title: String,
    ): Result<Card, CardCreateError> {
        val content = server.find(boardId) ?: return Result.Error(CardCreateError.BoardNotFound)
        val created =
            card(
                content.columns
                    .flatMap { it.cards }
                    .maxOf { it.number } + 1,
                title,
            )
        server.save(
            content.copy(
                columns = content.columns.map { if (it.id == columnId) it.copy(cards = it.cards + created) else it },
            ),
        )
        return Result.Success(created)
    }
}

/** A card whose title starts with "Fail" fails its moves. */
private class FixtureCardMoveRepository(
    private val server: FixtureServer,
) : CardMoveRepository {
    override suspend fun moveCard(
        boardId: Uuid,
        cardId: Uuid,
        columnId: Uuid,
        position: Int,
    ): Result<MovedCards, CardMoveError> {
        val content = server.find(boardId) ?: return Result.Error(CardMoveError.BoardNotFound)
        val source = content.columns.first { column -> column.cards.any { it.id == cardId } }
        val card = source.cards.first { it.id == cardId }
        if (card.title.startsWith("Fail")) {
            delay(failDelay)
            return Result.Error(CardMoveError.Failed)
        }
        delay(answerDelay)
        val columns =
            content.columns.map { column ->
                val others = column.cards - card
                if (column.id == columnId) {
                    column.copy(cards = others.take(position) + card + others.drop(position))
                } else {
                    column.copy(cards = others)
                }
            }
        server.save(content.copy(columns = columns))
        val affected = columns.filter { it.id == columnId || it.id == source.id }
        return Result.Success(MovedCards(affected.associate { it.id to it.cards }))
    }
}
