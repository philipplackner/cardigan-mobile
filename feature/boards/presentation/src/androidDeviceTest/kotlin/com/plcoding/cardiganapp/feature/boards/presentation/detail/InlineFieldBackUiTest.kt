package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import kotlin.test.Test

// Break vector: the search field's back handler registered after the inline field's, so it wins.
@OptIn(ExperimentalTestApi::class)
class InlineFieldBackUiTest {
    // tests.md: mob-card-dnd-search-filter C51
    @Test
    fun backClosesTheInlineFieldThenTheSearchThenTheBoard() =
        runComposeUiTest {
            val fixture = FilterFixture
            val robot = BoardRobot(this, fixture.board, fixture.labels).show(PhoneSize, onTopOfAnotherScreen)
            robot.openQuickAdd("To do", "")
            robot.search("token")

            pressBack()
            robot.await("the inline field is closed") { !robot.exists(BoardTestTags.INLINE_FIELD) }
            assertThat(robot.searchText).isEqualTo("token")

            pressBack()
            robot.await("the search field is closed") { !robot.exists(BoardTestTags.SEARCH) }
            assertThat(robot.exists(BoardTestTags.STRIP), "the board shows").isTrue()

            pressBack()
            robot.await("the board is left") { robot.showsText(SCREEN_BEFORE_THE_BOARD) }
            waitForIdle()
            assertThat(robot.exists(BoardTestTags.STRIP), "the board shows").isFalse()
        }
}
