package com.plcoding.cardiganapp.boards

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isBetween
import assertk.assertions.isCloseTo
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThanOrEqualTo
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.feature.boards.presentation.detail.BoardTestTags
import kotlin.test.AfterTest
import kotlin.test.Test

/** Acceptance tests of the filter next to the sidebar and across screens: the real app with fakes at the boundaries. */
@OptIn(ExperimentalTestApi::class)
class BoardFilterAppUiTest {
    private lateinit var host: BoardAppTestHost

    @AfterTest
    fun tearDown() = host.stop()

    private fun ComposeUiTest.openBoard(
        size: DpSize,
        name: String = "Cardigan v1",
    ): BoardAppTestHost {
        val fixture = FilterFixture(name)
        host = BoardAppTestHost(this, fixture.board, fixture.labels)
        host.show(size)
        host.openBoard()
        return host
    }

    private fun ComposeUiTest.widthInDp(bounds: Rect): Float =
        with(density) {
            bounds.width
                .toDp()
                .value
        }

    // Checks that the controls tagged [tags] and the board name fit into the window without an overlap.
    private fun ComposeUiTest.assertHeaderFits(
        size: DpSize,
        vararg tags: String,
    ) {
        val name = host.headerName().let { Rect(it.positionInRoot, it.size.toSize()) }
        val parts = tags.associateWith { host.bounds(it) } + ("board name" to name)
        val window = with(density) { Rect(0f, 0f, size.width.toPx(), size.height.toPx()) }
        parts.forEach { (part, bounds) ->
            assertThat(bounds.left, "$part: left").isGreaterThanOrEqualTo(host.contentLeft)
            assertThat(bounds.right, "$part: right").isBetween(0f, window.right)
            assertThat(bounds.top, "$part: top").isBetween(0f, window.bottom)
            assertThat(bounds.bottom, "$part: bottom").isBetween(0f, window.bottom)
        }
        val overlapping =
            parts.keys.flatMap { first -> parts.keys.map { first to it } }.filter { (first, second) ->
                first < second && parts.getValue(first).overlaps(parts.getValue(second))
            }
        assertThat(overlapping, "overlapping parts").isEmpty()
    }

    private val wideControls = arrayOf(BoardTestTags.SEARCH, BoardTestTags.LABEL_FILTER, BoardTestTags.BOARD_MENU)

    // tests.md: mob-card-dnd-search-filter A68
    @Test
    fun theTabletHeaderFitsNextToTheSidebar() =
        runComposeUiTest {
            val app = openBoard(TabletSize)
            assertHeaderFits(TabletSize, *wideControls)
            assertThat(widthInDp(app.bounds(BoardTestTags.SEARCH))).isBetween(137f, 240f)
        }

    private fun ComposeUiTest.assertLongNameGivesWay(size: DpSize) {
        val app = openBoard(size, name = "Board ".repeat(17).take(100))
        assertHeaderFits(size, *wideControls)
        assertThat(widthInDp(app.bounds(BoardTestTags.SEARCH))).isCloseTo(137f, 0.5f)

        val layouts = mutableListOf<TextLayoutResult>()
        val name = app.headerName()
        runOnUiThread {
            name
                .config[SemanticsActions.GetTextLayoutResult]
                .action
                ?.invoke(layouts)
        }
        val layout = layouts.single()
        assertThat(layout.lineCount, "lines of the name").isEqualTo(1)
        // isLineEllipsized is always false on iOS, so this checks that the name is cut off and how.
        assertThat(layout.multiParagraph.didExceedMaxLines, "the name is cut off").isTrue()
        assertThat(layout.layoutInput.overflow, "how the name is cut off").isEqualTo(TextOverflow.Ellipsis)
    }

    // tests.md: mob-card-dnd-search-filter A69
    @Test
    fun aLongBoardNameGivesWayInTheNarrowestTabletWindow() =
        runComposeUiTest { assertLongNameGivesWay(DpSize(600.dp, 1000.dp)) }

    // tests.md: mob-card-dnd-search-filter A69
    @Test
    fun aLongBoardNameGivesWayOnATablet() = runComposeUiTest { assertLongNameGivesWay(TabletSize) }

    // tests.md: mob-card-dnd-search-filter A106
    @Test
    fun theNarrowestTabletWindowFitsTheControlsNextToTheSidebar() =
        runComposeUiTest {
            val size = DpSize(600.dp, 1000.dp)
            val app = openBoard(size)
            assertThat(app.showsText("All boards"), "sidebar").isTrue()
            assertHeaderFits(size, *wideControls)
            assertThat(widthInDp(app.bounds(BoardTestTags.SEARCH))).isGreaterThanOrEqualTo(137f)
        }

    // tests.md: mob-card-dnd-search-filter A106
    @Test
    fun theWidestPhoneWindowHasTheSearchIconAndNoSidebar() =
        runComposeUiTest {
            val size = DpSize(599.dp, 1000.dp)
            val app = openBoard(size)
            assertThat(app.showsText("All boards"), "sidebar").isFalse()
            assertThat(app.exists(BoardTestTags.SEARCH), "search field").isFalse()
            assertHeaderFits(size, BoardTestTags.SEARCH_TOGGLE, BoardTestTags.LABEL_FILTER, BoardTestTags.BOARD_MENU)
        }

    // tests.md: mob-card-dnd-search-filter A108
    @Test
    fun theFilterSurvivesAScreenOnTopOfTheBoard() =
        runComposeUiTest {
            val app = openBoard(PhoneSize)
            app.search("token")
            app.selectLabel("api", onPhone = true)

            app.openLabelsPage()
            app.goBack()
            app.awaitLoadedBoard()

            assertThat(app.searchText).isEqualTo("token")
            assertThat(app.describes("Remove “api” from the filter"), "the api chip").isTrue()
            assertThat(app.showsText("2 of 12 cards match"), "bar").isTrue()
            assertThat(app.cards()).containsExactlyInAnyOrder("CRD-101", "CRD-112")
        }

    // tests.md: mob-card-dnd-search-filter A84
    @Test
    fun openingTheBoardAgainStartsWithoutAFilter() =
        runComposeUiTest {
            val app = openBoard(TabletSize)
            app.search("token")
            app.selectLabel("api", onPhone = false)
            assertThat(app.showsText("2 of 12 cards match"), "filtered before leaving").isTrue()

            app.tapAllBoards()
            app.openBoard()

            assertThat(app.searchText).isEmpty()
            assertThat(app.exists(BoardTestTags.FILTER_BAR), "filter bar").isFalse()
            assertThat(app.cardsOfColumn(0)).containsExactlyInAnyOrder("CRD-101", "CRD-102", "CRD-103", "CRD-106")
            assertThat(app.cardsOfColumn(3)).containsExactlyInAnyOrder("CRD-121", "CRD-122", "CRD-123")
        }
}
