package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import kotlin.test.Test

/** Acceptance test of the Android back press on the open search field. iOS has no back press. */
@OptIn(ExperimentalTestApi::class)
class SearchFieldBackUiTest {
    // tests.md: mob-card-dnd-search-filter A65
    @Test
    fun backClosesTheSearchFieldFirst() =
        runComposeUiTest {
            val fixture = FilterFixture
            val robot = BoardRobot(this, fixture.board, fixture.labels).show(PhoneSize, onTopOfAnotherScreen)
            robot.search("token")
            assertThat(robot.cardsOf("To do").size, "matches in To do").isEqualTo(1)

            pressBack()

            robot.await("the search field is closed") { !robot.exists(BoardTestTags.SEARCH) }
            waitForIdle()
            assertThat(robot.cardsOf("To do").size, "cards in To do").isEqualTo(4)
            assertThat(robot.exists(BoardTestTags.FILTER_BAR), "filter bar").isFalse()
            assertThat(robot.exists(BoardTestTags.STRIP), "the board shows").isTrue()
            assertThat(robot.backs, "onBack calls").isEqualTo(0)
        }
}
