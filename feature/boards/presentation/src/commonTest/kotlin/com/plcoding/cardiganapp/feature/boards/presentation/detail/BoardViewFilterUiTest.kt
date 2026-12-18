package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import kotlin.test.Test

/** Acceptance tests of the board view with and without a filter. */
@OptIn(ExperimentalTestApi::class)
class BoardViewFilterUiTest {
    private val fixture = FilterFixture

    // tests.md: mob-card-dnd-search-filter A45
    @Test
    fun anUnfilteredBoardShowsEverythingInOrder() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board, fixture.labels).show()

            listOf("Cardigan v1", "CRD", "12 cards").forEach {
                assertThat(robot.showsText(it), "$it shows").isTrue()
            }
            assertThat(robot.columnNames()).containsExactly("To do", "In progress", "Review", "Done")
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101", "CRD-102", "CRD-103", "CRD-106")
            assertThat(robot.cardsOf("In progress")).containsExactly("CRD-109", "CRD-112", "CRD-115")
            assertThat(robot.cardsOf("Review")).containsExactly("CRD-118", "CRD-120")
            assertThat(robot.cardsOf("Done")).containsExactly("CRD-121", "CRD-122", "CRD-123")
            assertThat(robot.columnNames().map { robot.countOf(it) }).containsExactly("4", "3", "2", "3")
            robot.columnNames().forEach {
                assertThat(robot.describes("Add card to “$it”"), "add card button of $it").isTrue()
            }
        }

    // tests.md: mob-card-dnd-search-filter A45
    @Test
    fun aBoardWithOneCardSaysSo() =
        runComposeUiTest {
            val robot = BoardRobot(this, boardContent(column("To do", card(1, "Setup")))).show()
            assertThat(robot.showsText("1 card")).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A46
    @Test
    fun theHeaderKeepsCountingAllCardsWhileFiltered() =
        runComposeUiTest {
            val robot = BoardRobot(this, fixture.board, fixture.labels).show()
            robot.search("token")
            robot.selectLabel("api")
            assertThat(robot.visibleNumbers()).containsExactly(101, 112)
            assertThat(robot.showsText("12 cards")).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A47
    @Test
    fun emptyColumnsAndAnEmptyBoardWithoutAFilter() =
        runComposeUiTest {
            val robot = BoardRobot(this, boardContent(column("To do"), column("Done"))).show()
            assertThat(robot.nodes(hasText("No cards yet")).size).isEqualTo(2)

            robot.deleteColumn("To do")
            robot.await("To do is deleted") { robot.columnNames() == listOf("Done") }
            robot.deleteColumn("Done")
            robot.await("the empty state shows") { robot.showsText("This board has no columns") }
            assertThat(robot.showsText("Add column")).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A48
    @Test
    fun aBoardWithoutColumnsKeepsItsEmptyStateWhileFiltered() =
        runComposeUiTest {
            val robot = BoardRobot(this, boardContent(column("To do", card(1, "Token cache")))).show()
            robot.search("token")
            robot.deleteColumn("To do")
            robot.await("the empty state shows") { robot.showsText("This board has no columns") }
            assertThat(robot.exists(BoardTestTags.INLINE_FIELD)).isFalse()

            robot.tapText("Add column")
            assertThat(robot.exists(BoardTestTags.INLINE_FIELD), "the add column field").isTrue()
        }
}
