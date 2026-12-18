package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import assertk.assertThat
import assertk.assertions.isBetween
import assertk.assertions.isCloseTo
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.label
import kotlin.test.Test

/*
 * Break vectors: a field that fills the free space, a field that vanishes with its text, chips in the order
 * of selection, wrapped, or pushing "Clear filters" out, "0 selected", small touch targets, header buttons
 * that drift from the edge in a wider window.
 */
@OptIn(ExperimentalTestApi::class)
class BoardFilterPartsUiTest {
    private val fixture = FilterFixture

    private fun ComposeUiTest.board(size: DpSize) = BoardRobot(this, fixture.board, fixture.labels).show(size)

    // tests.md: mob-card-dnd-search-filter C46
    @Test
    fun theWideSearchFieldIsLimitedAndHasAnXOnlyWithText() =
        runComposeUiTest {
            val robot = board(DesktopSize)
            with(density) {
                assertThat(
                    robot
                        .bounds(BoardTestTags.SEARCH)
                        .width
                        .toDp()
                        .value,
                ).isCloseTo(240f, 0.5f)
            }
            assertThat(robot.describes("Clear search"), "X without text").isFalse()

            robot.search("t")
            assertThat(robot.describes("Clear search"), "X with text").isTrue()

            robot.tapDescription("Clear search")
            assertThat(robot.searchText).isEmpty()
            assertThat(robot.describes("Clear search"), "X after clearing").isFalse()
        }

    private fun ComposeUiTest.assertFieldStaysOpenAfter(clear: BoardRobot.() -> Unit) {
        val robot = board(TabletSize)
        robot.search("token")
        robot.resize(PhoneSize)
        assertThat(robot.searchText, "after the resize").isEqualTo("token")

        robot.clear()

        assertThat(robot.exists(BoardTestTags.SEARCH), "the field is open").isTrue()
        assertThat(robot.searchText).isEmpty()
    }

    // tests.md: mob-card-dnd-search-filter C36
    @Test
    fun theFieldStaysOpenAfterTheX() = runComposeUiTest { assertFieldStaysOpenAfter { tapDescription("Clear search") } }

    // tests.md: mob-card-dnd-search-filter C36
    @Test
    fun theFieldStaysOpenAfterClearFilters() =
        runComposeUiTest { assertFieldStaysOpenAfter { tapText("Clear filters") } }

    // tests.md: mob-card-dnd-search-filter C36
    @Test
    fun theFieldStaysOpenAfterDeletingTheText() = runComposeUiTest { assertFieldStaysOpenAfter { search("") } }

    private val manyLabels: List<Label> =
        (1..20).map { label("l" + it.toString().padStart(2, '0')) } + label("Bug") + label("api")
    private val sortedNames = listOf("api", "Bug") + (1..20).map { "l" + it.toString().padStart(2, '0') }

    private class Chip(
        val name: String,
        node: SemanticsNode,
    ) {
        val bounds = Rect(node.positionInRoot, node.size.toSize())
        val isFullyVisible = node.boundsInRoot.width >= bounds.width - 1f
    }

    // The shown label chips from left to right, also the ones scrolled out of their row.
    private fun BoardRobot.chips(size: DpSize): List<Chip> {
        val matcher: (String) -> SemanticsMatcher =
            if (size == PhoneSize) {
                { name -> hasContentDescription(removeChip(name)) }
            } else {
                { name -> hasText(name) and inTag(BoardTestTags.FILTER_BAR) }
            }
        return manyLabels
            .mapNotNull { label -> nodes(matcher(label.name)).firstOrNull()?.let { Chip(label.name, it) } }
            .sortedBy { it.bounds.left }
    }

    private fun removeChip(name: String) = "Remove “$name” from the filter"

    private fun ComposeUiTest.assertManyChips(size: DpSize) {
        val robot = BoardRobot(this, fixture.board, manyLabels).show(size)
        listOf(7, 21, 0, 20, 13, 3, 19, 1, 5, 11, 2, 4, 6, 8, 9, 10, 12, 14, 15, 16, 17, 18)
            .forEach { robot.act(BoardAction.LabelFilterToggle(manyLabels[it].id)) }
        val windowWidth = robot.px(size.width)

        fun assertClearFiltersInside(moment: String) {
            val bounds = robot.boundsOfText("Clear filters")
            assertThat(bounds.left, "Clear filters $moment: left").isBetween(0f, windowWidth)
            assertThat(bounds.right, "Clear filters $moment: right").isBetween(0f, windowWidth)
        }
        assertClearFiltersInside("before scrolling")

        val order = linkedSetOf<String>()
        var swipes = 0
        while (true) {
            val chips = robot.chips(size)
            assertThat(chips.isEmpty(), "no label chip shows").isFalse()
            order += chips.map { it.name }
            chips.forEach {
                assertThat(it.bounds.center.y, "${it.name} is on the same line")
                    .isCloseTo(
                        chips
                            .first()
                            .bounds.center.y,
                        1f,
                    )
            }
            if (chips.any {
                    it.name == sortedNames.last() && it.isFullyVisible && it.bounds.right <= windowWidth
                }
            ) {
                break
            }
            check(swipes++ < 40) { "the last chip can't be scrolled into view" }
            val start =
                chips
                    .first { it.isFullyVisible }
                    .bounds.center
                    .copy(x = windowWidth * SWIPE_START)
            onAllNodes(isRoot()).onFirst().performTouchInput {
                swipe(start, start - Offset(windowWidth * SWIPE_LENGTH, 0f), durationMillis = 300)
            }
            waitForIdle()
        }
        assertThat(order.toList()).isEqualTo(sortedNames)
        assertClearFiltersInside("after scrolling")
    }

    // tests.md: mob-card-dnd-search-filter C50
    @Test
    fun manyChipsOnAPhoneAreSortedAndScrollSideways() = runComposeUiTest { assertManyChips(PhoneSize) }

    // tests.md: mob-card-dnd-search-filter C50
    @Test
    fun manyChipsOnADesktopAreSortedAndScrollSideways() = runComposeUiTest { assertManyChips(DesktopSize) }

    private fun BoardRobot.assertTouchTarget(description: String) {
        val target = touchTargetOf(description)
        assertThat(target.width, "$description: width").isGreaterThanOrEqualTo(48.dp)
        assertThat(target.height, "$description: height").isGreaterThanOrEqualTo(48.dp)
    }

    // tests.md: mob-card-dnd-search-filter C52
    @Test
    fun phoneFilterControlsHaveNamesAndTouchTargets() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.search("token")

            fun nameOfLabelFilter() = robot.textsIn(BoardTestTags.LABEL_FILTER).filter { it.startsWith("Filter by") }

            assertThat(nameOfLabelFilter()).isEqualTo(listOf("Filter by label"))
            robot.assertTouchTarget("Filter by label")
            robot.selectLabel("api")
            assertThat(nameOfLabelFilter()).isEqualTo(listOf("Filter by label, 1 selected"))
            robot.selectLabel("web")
            assertThat(nameOfLabelFilter()).isEqualTo(listOf("Filter by label, 2 selected"))

            listOf(
                "Filter by label, 2 selected",
                "Search cards",
                "Clear search",
                "Remove “api” from the filter",
            ).forEach { robot.assertTouchTarget(it) }
        }

    // tests.md: mob-card-dnd-search-filter C52
    @Test
    fun wideFilterControlsHaveTouchTargets() =
        runComposeUiTest {
            val robot = board(DesktopSize)
            robot.search("token")
            robot.assertTouchTarget("Clear search")
            val filter = onNodeWithLabelFilter().fetchSemanticsNode().touchBoundsInRoot
            assertThat(filter.width, "label filter: width").isGreaterThanOrEqualTo(robot.px(48.dp))
            assertThat(filter.height, "label filter: height").isGreaterThanOrEqualTo(robot.px(48.dp))
        }

    private fun ComposeUiTest.onNodeWithLabelFilter() =
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, BoardTestTags.LABEL_FILTER))

    private fun ComposeUiTest.assertMenuKeepsItsDistance(
        narrow: DpSize,
        wide: DpSize,
    ) {
        val content = boardContent(column("To do", card(1, "Setup")), name = "Home")
        val robot = BoardRobot(this, content, fixture.labels).show(narrow)

        fun distance(size: DpSize) =
            with(density) { (robot.px(size.width) - robot.bounds(BoardTestTags.BOARD_MENU).right).toDp().value }
        val atNarrow = distance(narrow)
        robot.resize(wide)
        assertThat(distance(wide)).isCloseTo(atNarrow, 1f)
        assertThat(robot.exists(BoardTestTags.SEARCH), "the search field shows").isTrue()
    }

    // tests.md: mob-card-dnd-search-filter C72
    @Test
    fun theBoardMenuStaysAtTheRightEdgeOnTablets() =
        runComposeUiTest { assertMenuKeepsItsDistance(DpSize(700.dp, 1112.dp), DpSize(834.dp, 1112.dp)) }

    // tests.md: mob-card-dnd-search-filter C72
    @Test
    fun theBoardMenuStaysAtTheRightEdgeOnDesktops() =
        runComposeUiTest { assertMenuKeepsItsDistance(DpSize(1000.dp, 900.dp), DpSize(1440.dp, 900.dp)) }

    private companion object {
        /** Where a swipe over the chips starts and how far it goes, as a share of the window width. */
        const val SWIPE_START = 0.5f
        const val SWIPE_LENGTH = 0.3f
    }
}
