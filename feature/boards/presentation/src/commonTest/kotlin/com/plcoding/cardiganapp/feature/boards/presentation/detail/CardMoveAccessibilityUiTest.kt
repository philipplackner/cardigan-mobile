package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import kotlin.test.Test

/** Acceptance tests of the screen reader's move actions: the real board screen, ViewModel and queue over fakes. */
@OptIn(ExperimentalTestApi::class)
class CardMoveAccessibilityUiTest {
    // tests.md: mob-card-dnd-search-filter A42
    @Test
    fun aCardOffersOnlyTheMovesThatApplyAndShowsNoneOfThem() =
        runComposeUiTest {
            val todo = column("To do", card(1), card(2), card(3))
            val robot = BoardRobot(this, boardContent(todo, column("Done", card(4)))).show()

            assertThat(robot.actionsOf("CRD-2")).containsExactly("Move up", "Move down", "Move to “Done”")
            assertThat(robot.actionsOf("CRD-4")).containsExactly("Move to “To do”")
            listOf("Move up", "Move down", "Move to “Done”", "Move to “To do”").forEach {
                assertThat(robot.showsText(it), "$it shows").isFalse()
            }
        }

    // tests.md: mob-card-dnd-search-filter A43
    @Test
    fun moveToPutsTheCardAtTheEndAndSavesIt() =
        runComposeUiTest {
            val todo = column("To do", card(101), card(102))
            val done = column("Done", card(1), card(2), card(3))
            val robot = BoardRobot(this, boardContent(todo, done)).show()

            robot.pick("CRD-101", "Move to “Done”")

            assertThat(robot.cardsOf("Done")).containsExactly("CRD-1", "CRD-2", "CRD-3", "CRD-101")
            val call =
                robot.moves.calls
                    .single()
            assertThat(call.columnId).isEqualTo(done.id)
            assertThat(call.position).isEqualTo(3)
        }

    // tests.md: mob-card-dnd-search-filter A104
    @Test
    fun columnsWithTheSameNameHaveTheirOwnActions() =
        runComposeUiTest {
            val todo = column("To do", card(1), card(2))
            val second = column("Review", card(3))
            val third = column("Review", card(4), card(5))
            val robot = BoardRobot(this, boardContent(todo, second, third)).show()

            assertThat(robot.actionsOf("CRD-1"))
                .containsExactly("Move down", "Move to “Review”, column 2", "Move to “Review”, column 3")
            robot.pick("CRD-1", "Move to “Review”, column 3")

            assertThat(robot.cardsOfColumnAt(2)).containsExactly("CRD-4", "CRD-5", "CRD-1")
            assertThat(robot.cardsOfColumnAt(1)).containsExactly("CRD-3")
            assertThat(
                robot.moves.calls
                    .single()
                    .columnId,
            ).isEqualTo(third.id)
        }

    // tests.md: mob-card-dnd-search-filter A105
    @Test
    fun aBoardWithManyColumnsOffersTheClosestOnes() =
        runComposeUiTest {
            val columns =
                listOf(column("Column 1", card(1), card(2), card(3))) + (2..40).map { column("Column $it") }
            val robot = BoardRobot(this, boardContent(*columns.toTypedArray())).show()

            assertThat(robot.actionsOf("CRD-2"))
                .isEqualTo(listOf("Move up", "Move down") + (2..30).map { "Move to “Column $it”" })
            robot.pick("CRD-2", "Move to “Column 30”")

            robot.scrollBoardToColumn(29)
            assertThat(robot.cardsOf("Column 30")).containsExactly("CRD-2")
        }

    // tests.md: mob-card-dnd-search-filter A44
    @Test
    fun theMoveIsAnnounced() =
        runComposeUiTest {
            val done = column("Done", card(1), card(2), card(3))
            val robot = BoardRobot(this, boardContent(column("To do", card(101)), done)).show()

            robot.pick("CRD-101", "Move to “Done”")

            robot.await("the move is announced") {
                robot.announcement(BoardTestTags.MOVE_ANNOUNCEMENT) == "Moved to “Done”, position 4 of 4"
            }
            assertThat(robot.isPoliteLiveRegion(BoardTestTags.MOVE_ANNOUNCEMENT)).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A93
    @Test
    fun whileFilteredTheAnnouncementCountsVisibleCards() =
        runComposeUiTest {
            val done = column("Done", card(1, "D1 zeta"), card(2, "D2"), card(3, "D3"))
            val robot = BoardRobot(this, boardContent(column("To do", card(9, "X zeta")), done)).show()
            robot.search("zeta")

            robot.pick("CRD-9", "Move to “Done”")

            robot.await("the move is announced") {
                robot.announcement(BoardTestTags.MOVE_ANNOUNCEMENT) == "Moved to “Done”, position 2 of 2"
            }
            assertThat(
                robot.moves.calls
                    .single()
                    .position,
            ).isEqualTo(3)
            robot.tapText("Clear filters")
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-1", "CRD-2", "CRD-3", "CRD-9")
        }
}
