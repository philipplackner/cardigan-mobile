package com.plcoding.cardiganapp.feature.boards.presentation.detail

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpSize
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isLessThan
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardLoadError
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.FilterFixture
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.boardContent
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.card
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.column
import com.plcoding.cardiganapp.feature.boards.presentation.fakes.label
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test

/** Acceptance tests of search and label filter: the real board screen and ViewModel over fakes. */
@OptIn(ExperimentalTestApi::class)
class BoardFilterUiTest {
    private val fixture = FilterFixture
    private val allNumbers = listOf(101, 102, 103, 106, 109, 112, 115, 118, 120, 121, 122, 123)

    private fun ComposeUiTest.board(
        size: DpSize = DesktopSize,
        content: BoardContent = fixture.board,
        labels: List<Label> = fixture.labels,
    ) = BoardRobot(this, content, labels).show(size)

    private fun BoardRobot.assertUnfiltered() {
        assertThat(exists(BoardTestTags.FILTER_BAR), "filter bar").isFalse()
        assertThat(showsAddCardButton, "add card buttons").isTrue()
        assertThat(countOf("To do")).isEqualTo("4")
    }

    private fun BoardRobot.barShows(text: String) = showsTextIn(BoardTestTags.FILTER_BAR, text)

    private fun removeChip(name: String) = "Remove “$name” from the filter"

    private fun ComposeUiTest.assertControlsNeedTheBoard(
        size: DpSize,
        searchTag: String,
    ) {
        val robot = BoardRobot(this, fixture.board, fixture.labels)
        val load = CompletableDeferred<Unit>().also { robot.repository.gates += it }
        robot.repository.loadResults += Result.Error(BoardLoadError.Failed)
        robot.show(size, awaitBoard = false)
        val controls = listOf(BoardTestTags.SEARCH, BoardTestTags.SEARCH_TOGGLE, BoardTestTags.LABEL_FILTER)
        robot.await("the skeleton shows") { robot.exists(BoardTestTags.SKELETON) }
        assertThat(controls.filter { robot.exists(it) }, "controls while loading").isEmpty()

        load.release()
        robot.await("the load failed") { robot.showsText("Try again") }
        assertThat(controls.filter { robot.exists(it) }, "controls in the error state").isEmpty()

        robot.tapText("Try again")
        robot.awaitBoard()
        assertThat(controls.filter { robot.exists(it) }, "controls after the load")
            .containsExactly(searchTag, BoardTestTags.LABEL_FILTER)
    }

    // tests.md: mob-card-dnd-search-filter A51
    @Test
    fun noFilterControlsBeforeThePhoneBoardIsThere() =
        runComposeUiTest { assertControlsNeedTheBoard(PhoneSize, BoardTestTags.SEARCH_TOGGLE) }

    // tests.md: mob-card-dnd-search-filter A51
    @Test
    fun noFilterControlsBeforeTheDesktopBoardIsThere() =
        runComposeUiTest { assertControlsNeedTheBoard(DesktopSize, BoardTestTags.SEARCH) }

    // tests.md: mob-card-dnd-search-filter A52
    @Test
    fun withoutLabelsThereIsOnlyTheSearch() =
        runComposeUiTest {
            val robot = board(labels = emptyList())
            assertThat(robot.exists(BoardTestTags.SEARCH), "search").isTrue()
            assertThat(robot.exists(BoardTestTags.LABEL_FILTER), "label filter").isFalse()
        }

    // tests.md: mob-card-dnd-search-filter A52
    @Test
    fun aBoardWithoutColumnsHasBothControls() =
        runComposeUiTest {
            val robot = board(content = boardContent(), labels = listOf(label("api")))
            assertThat(robot.exists(BoardTestTags.SEARCH), "search").isTrue()
            assertThat(robot.exists(BoardTestTags.LABEL_FILTER), "label filter").isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A53
    @Test
    fun filteringSendsNothing() =
        runComposeUiTest {
            val robot = board()

            fun calls() =
                listOf(
                    robot.repository.calls.size,
                    robot.cards.calls.size,
                    robot.moves.calls.size,
                    robot.labelSource.calls,
                )
            val before = calls()

            robot.search("token")
            assertThat(robot.visibleNumbers()).containsExactly(101, 109, 112)
            robot.selectLabel("api")
            assertThat(robot.visibleNumbers()).containsExactly(101, 112)
            robot.selectLabel("api")
            assertThat(robot.visibleNumbers()).containsExactly(101, 109, 112)
            robot.tapText("Clear filters")
            assertThat(robot.visibleNumbers()).isEqualTo(allNumbers)

            assertThat(calls()).isEqualTo(before)
        }

    // tests.md: mob-card-dnd-search-filter A54
    @Test
    fun whatASearchTextMatches() =
        runComposeUiTest {
            val todo =
                column(
                    "To do",
                    card(1, "Single-flight token refresh"),
                    card(2, "Refresh token transport"),
                    card(3, "Sync", description = "Uses a websocket."),
                    card(4, "Café"),
                    card(5, "Straße"),
                    card(11, "Plain"),
                    card(112, "Plain"),
                    card(118, "Plain"),
                    card(101, "Plain"),
                )
            val robot = board(content = boardContent(todo), labels = emptyList())

            mapOf(
                "TOKEN ref" to listOf(1),
                "websocket" to listOf(3),
                "crd-11" to listOf(11, 112, 118),
                "  token " to listOf(1, 2),
                "café" to listOf(4),
                "STRASSE" to listOf(5),
            ).forEach { (text, numbers) ->
                robot.search(text)
                assertThat(robot.visibleNumbers(), "“$text”").isEqualTo(numbers)
            }
        }

    // tests.md: mob-card-dnd-search-filter A55
    @Test
    fun spacesOnlyIsNoSearch() =
        runComposeUiTest {
            val robot = board()
            robot.search("   ")
            assertThat(robot.visibleNumbers()).isEqualTo(allNumbers)
            robot.assertUnfiltered()
        }

    // tests.md: mob-card-dnd-search-filter A56
    @Test
    fun labelsCombineWithOr() =
        runComposeUiTest {
            val robot = board()
            robot.selectLabel("api", "bug")
            assertThat(robot.visibleNumbers()).containsExactly(101, 106, 112, 115, 123)
        }

    // tests.md: mob-card-dnd-search-filter A57
    @Test
    fun textAndLabelsCombineWithAnd() =
        runComposeUiTest {
            val robot = board()
            robot.search("token")
            robot.selectLabel("api")
            assertThat(robot.visibleNumbers()).containsExactly(101, 112)
        }

    // tests.md: mob-card-dnd-search-filter A58
    @Test
    fun theListHasAllLabelsInLabelOrder() =
        runComposeUiTest {
            val frontend = label("frontend")
            val bug = label("Bug")
            val api = label("api")
            val todo = column("To do", card(1, "One", listOf(frontend, bug)), card(2, "Two", listOf(api)))
            val robot = board(content = boardContent(todo), labels = listOf(frontend, bug, label("docs"), api))
            robot.openLabels()
            assertThat(robot.showsTextIn(BoardTestTags.LABEL_LIST, "Filter by label"), "title").isTrue()
            assertThat(robot.labelRows()).containsExactly("api", "Bug", "docs", "frontend")
        }

    private fun ComposeUiTest.assertFiltersBehindTheList(size: DpSize) {
        val robot = board(size)
        robot.openLabels()
        assertThat(robot.exists(BoardTestTags.card("CRD-102")), "CRD-102 before").isTrue()
        robot.tapLabel("api")
        assertThat(robot.labelsOpen, "the list is open").isTrue()
        assertThat(robot.exists(BoardTestTags.card("CRD-102")), "CRD-102 after").isFalse()
        assertThat(robot.exists(BoardTestTags.card("CRD-101")), "CRD-101 after").isTrue()
    }

    // tests.md: mob-card-dnd-search-filter A59
    @Test
    fun aCheckedLabelFiltersBehindTheOpenPopover() = runComposeUiTest { assertFiltersBehindTheList(DesktopSize) }

    // tests.md: mob-card-dnd-search-filter A59
    @Test
    fun aCheckedLabelFiltersBehindTheOpenSheet() = runComposeUiTest { assertFiltersBehindTheList(PhoneSize) }

    // tests.md: mob-card-dnd-search-filter A60
    @Test
    fun clearInTheListOnlyUnchecksTheLabels() =
        runComposeUiTest {
            val robot = board()
            robot.search("token")
            robot.openLabels()
            robot.tapLabel("api")
            robot.tapLabel("web")
            assertThat(robot.isChecked("api") && robot.isChecked("web"), "both are checked").isTrue()

            onNode(
                hasText("Clear") and hasClickAction() and hasAnyAncestor(hasTestTag(BoardTestTags.LABEL_LIST)),
            ).performClick()
            waitForIdle()

            assertThat(robot.labelsOpen, "the list is open").isTrue()
            assertThat(
                fixture.labels
                    .map { it.name }
                    .filter { robot.isChecked(it) },
                "checked labels",
            ).isEmpty()
            assertThat(robot.searchText).isEqualTo("token")
            assertThat(robot.visibleNumbers()).containsExactly(101, 109, 112)
        }

    // tests.md: mob-card-dnd-search-filter A61
    @Test
    fun theSheetButtonCountsLive() =
        runComposeUiTest {
            val robot = board(PhoneSize)

            fun assertButton(text: String) {
                onNode(hasText(text) and hasClickAction()).assertIsEnabled()
            }

            robot.openLabels()
            assertButton("Show 12 cards")
            robot.closeLabels()
            robot.search("token")
            robot.openLabels()
            assertButton("Show 3 cards")
            robot.tapLabel("api")
            assertButton("Show 2 cards")
            robot.tapLabel("api")
            robot.tapLabel("bug")
            assertButton("Show 1 card")
            robot.tapLabel("bug")
            robot.tapLabel("docs")
            assertButton("Show 0 cards")

            robot.closeLabels()
            assertThat(robot.describes(removeChip("docs")), "the docs chip").isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A62
    @Test
    fun swipingTheSheetAwayKeepsTheFilter() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.openLabels()
            robot.tapLabel("api")
            onNodeWithTag(BoardTestTags.LABEL_LIST).performTouchInput {
                swipeDown(startY = top + 5f, endY = top + 800f, durationMillis = 200)
            }
            robot.await("the sheet is gone") { !robot.labelsOpen }
            assertThat(robot.barShows("4 of 12 cards match")).isTrue()
            assertThat(robot.describes(removeChip("api")), "the api chip").isTrue()
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101")
        }

    private val backend = label("backend")

    private fun ComposeUiTest.boardWithBackend(): BoardRobot {
        val content =
            boardContent(
                column("To do", card(1, "One", listOf(fixture.api)), card(2, "Two", listOf(fixture.bug))),
            )
        val robot = board(TabletSize, content, listOf(fixture.api, backend, fixture.bug))
        robot.openLabels()
        robot.tapLabel("api")
        return robot
    }

    // tests.md: mob-card-dnd-search-filter A63
    @Test
    fun findALabel() =
        runComposeUiTest {
            val robot = boardWithBackend()

            fun assertStillFilteredByApi() = assertThat(robot.visibleNumbers()).containsExactly(1)

            robot.findLabel("END")
            assertThat(robot.labelRows()).containsExactly("backend")
            assertStillFilteredByApi()

            robot.findLabel(" zzz ")
            assertThat(robot.labelRows()).isEmpty()
            assertThat(robot.showsText("No labels match “zzz”."), "no match text").isTrue()
            assertStillFilteredByApi()

            robot.findLabel("")
            assertThat(robot.labelRows()).containsExactly("api", "backend", "bug")
            assertThat(robot.isChecked("api"), "api is checked").isTrue()
            assertThat(robot.isChecked("backend") || robot.isChecked("bug"), "others are checked").isFalse()
            assertStillFilteredByApi()
        }

    // tests.md: mob-card-dnd-search-filter A94
    @Test
    fun findALabelIsEmptyWhenTheListOpensAgain() =
        runComposeUiTest {
            val robot = boardWithBackend()
            robot.findLabel("END")
            robot.closeLabels()
            robot.openLabels()

            assertThat(robot.labelSearchText).isEmpty()
            assertThat(robot.labelRows()).containsExactly("api", "backend", "bug")
            assertThat(robot.isChecked("api"), "api is checked").isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A64
    @Test
    fun theSearchIconClosesTheFieldAndClearsTheText() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.selectLabel("api")
            robot.tapTag(BoardTestTags.SEARCH_TOGGLE)
            robot.await("the search field is focused") { robot.isSearchFocused }
            robot.search("token")
            assertThat(robot.barShows("2 of 12 cards match")).isTrue()

            robot.tapTag(BoardTestTags.SEARCH_TOGGLE)
            assertThat(robot.exists(BoardTestTags.SEARCH), "the field after the second tap").isFalse()
            assertThat(robot.barShows("4 of 12 cards match")).isTrue()
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101")
            assertThat(robot.describes(removeChip("api")), "the api chip").isTrue()

            robot.tapTag(BoardTestTags.SEARCH_TOGGLE)
            assertThat(robot.exists(BoardTestTags.SEARCH), "the field after the third tap").isTrue()
            assertThat(robot.searchText).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A66
    @Test
    fun theXClearsTheTextAndKeepsTheField() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.search("token")
            robot.tapDescription("Clear search")

            assertThat(robot.exists(BoardTestTags.SEARCH), "the field").isTrue()
            assertThat(robot.searchText).isEmpty()
            assertThat(robot.describes("Clear search"), "the X").isFalse()
            robot.assertUnfiltered()
        }

    // tests.md: mob-card-dnd-search-filter A67
    @Test
    fun aSearchTextStaysVisibleWhenTheWindowShrinks() =
        runComposeUiTest {
            val robot = board(TabletSize)
            robot.search("token")
            robot.resize(PhoneSize)
            assertThat(robot.searchText).isEqualTo("token")

            robot.tapTag(BoardTestTags.SEARCH_TOGGLE)
            assertThat(robot.exists(BoardTestTags.SEARCH), "the field after one tap").isFalse()
            robot.assertUnfiltered()
        }

    private fun ComposeUiTest.assertClearedTextLeavesNoField(robot: BoardRobot) {
        robot.search("token")
        robot.tapDescription("Clear search")
        robot.resize(PhoneSize)
        assertThat(robot.exists(BoardTestTags.SEARCH), "the field on the phone").isFalse()

        robot.tapTag(BoardTestTags.SEARCH_TOGGLE)
        waitForIdle()
        assertThat(robot.exists(BoardTestTags.SEARCH), "the field after one tap").isTrue()
    }

    // tests.md: mob-card-dnd-search-filter A95
    @Test
    fun aTextClearedOnATabletLeavesNoOpenField() =
        runComposeUiTest { assertClearedTextLeavesNoField(board(TabletSize)) }

    // tests.md: mob-card-dnd-search-filter A95
    @Test
    fun aFieldOpenedOnAPhoneIsForgottenOnATablet() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.tapTag(BoardTestTags.SEARCH_TOGGLE)
            assertThat(robot.exists(BoardTestTags.SEARCH), "the field on the phone").isTrue()
            robot.resize(TabletSize)
            assertClearedTextLeavesNoField(robot)
        }

    // tests.md: mob-card-dnd-search-filter A70
    @Test
    fun theFilterBarOnWideWindows() =
        runComposeUiTest {
            val robot = board()
            robot.search(" token ")
            robot.selectLabel("api")
            listOf("2 of 12 cards match", "“token”", "api", "Clear filters").forEach {
                assertThat(robot.barShows(it), "$it in the bar").isTrue()
            }
            assertThat(robot.showsTextIn(BoardTestTags.LABEL_FILTER, "1"), "the filter button shows 1").isTrue()

            robot.tapText("Clear filters")
            robot.search("websocket")
            assertThat(robot.barShows("1 of 12 cards match")).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A71
    @Test
    fun removeALabelChipOnAPhone() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.selectLabel("api", "web")
            robot.tapDescription(removeChip("api"))

            assertThat(robot.barShows("4 of 12 cards match")).isTrue()
            assertThat(robot.describes(removeChip("api")), "the api chip").isFalse()
            assertThat(
                robot
                    .boundsOfDescription(removeChip("web"))
                    .center.y,
                "the web chip is above the bar",
            ).isLessThan(robot.bounds(BoardTestTags.FILTER_BAR).top)
        }

    // tests.md: mob-card-dnd-search-filter A72
    @Test
    fun clearFiltersOnAPhoneKeepsTheFieldOpen() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.search("token")
            robot.selectLabel("api")
            robot.tapText("Clear filters")

            robot.assertUnfiltered()
            assertThat(robot.describes(removeChip("api")), "the api chip").isFalse()
            assertThat(robot.exists(BoardTestTags.SEARCH), "the field").isTrue()
            assertThat(robot.searchText).isEmpty()
        }

    private fun ComposeUiTest.boardWithTokenAndApi(): BoardRobot =
        board().apply {
            search("token")
            selectLabel("api")
        }

    // tests.md: mob-card-dnd-search-filter A73
    @Test
    fun columnCountsWhileFiltered() =
        runComposeUiTest {
            val robot = boardWithTokenAndApi()
            assertThat(robot.countOf("To do")).isEqualTo("1/4")
            assertThat(robot.cardsOf("To do")).containsExactly("CRD-101")
            assertThat(robot.countOf("Review")).isEqualTo("0/2")
            assertThat(robot.showsTextIn(BoardTestTags.column("Review"), "No matching cards")).isTrue()
            assertThat(robot.columnNames()).containsExactly("To do", "In progress", "Review", "Done")
        }

    // tests.md: mob-card-dnd-search-filter A74
    @Test
    fun anEmptyColumnWhileFiltered() =
        runComposeUiTest {
            val robot = board(content = fixture.board.copy(columns = fixture.board.columns + column("Later")))
            robot.search("token")
            robot.scrollBoardToColumn(4)
            assertThat(robot.countOf("Later")).isEqualTo("0/0")
            assertThat(robot.showsTextIn(BoardTestTags.column("Later"), "No matching cards")).isTrue()
            assertThat(robot.showsTextIn(BoardTestTags.column("Later"), "No cards yet")).isFalse()
        }

    // tests.md: mob-card-dnd-search-filter A75
    @Test
    fun theDeleteDialogCountsAllCards() =
        runComposeUiTest {
            val robot = boardWithTokenAndApi()
            robot.tapDescription("Actions for column “To do”")
            robot.tapText("Delete column")
            robot.await("the dialog is open") { robot.showsText("Delete column “To do”?") }
            assertThat(robot.showsText("Its 4 cards will be deleted too. This can’t be undone."), "body").isTrue()
            assertThat(robot.showsText("Delete column and 4 cards"), "button").isTrue()
        }

    private fun BoardRobot.assertNoSearchMatch() {
        assertThat(barShows("No cards match your search"), "bar text").isTrue()
        assertThat(barShows("“kubernetes”"), "quoted text").isTrue()
        assertThat(barShows("Clear filters"), "clear button").isTrue()
        columnNames().forEach {
            assertThat(showsTextIn(BoardTestTags.column(it), "No matching cards"), "box in $it").isTrue()
        }
    }

    // tests.md: mob-card-dnd-search-filter A76
    @Test
    fun noMatchForASearchOnAWideWindow() =
        runComposeUiTest {
            val robot = board(TabletSize)
            robot.search("kubernetes")
            robot.assertNoSearchMatch()
        }

    // tests.md: mob-card-dnd-search-filter A76
    @Test
    fun noMatchForASearchWithALabelOnAWideWindow() =
        runComposeUiTest {
            val robot = board(TabletSize)
            robot.selectLabel("api")
            robot.search("kubernetes")
            robot.assertNoSearchMatch()
        }

    // tests.md: mob-card-dnd-search-filter A77
    @Test
    fun noMatchWithOnlyLabelsOnAWideWindow() =
        runComposeUiTest {
            val robot = board(TabletSize)
            robot.selectLabel("docs")
            assertThat(robot.barShows("No cards match")).isTrue()
            assertThat(robot.showsText("No cards match your search")).isFalse()
        }

    // tests.md: mob-card-dnd-search-filter A78
    @Test
    fun noMatchOnAPhone() =
        runComposeUiTest {
            val robot = board(PhoneSize)
            robot.search("kubernetes")
            assertThat(robot.barShows("No cards match")).isTrue()
            assertThat(robot.barShows("Clear filters")).isTrue()
            assertThat(robot.showsText("No cards match your search")).isFalse()
        }

    private fun ComposeUiTest.boardWithOpenFieldAndSearch(): BoardRobot =
        board().apply {
            openQuickAdd("Review", "Write docs")
            search("token")
        }

    // tests.md: mob-card-dnd-search-filter A79
    @Test
    fun anOpenQuickAddFieldStaysWhileFiltering() =
        runComposeUiTest {
            val robot = boardWithOpenFieldAndSearch()
            assertThat(robot.inlineText).isEqualTo("Write docs")
            assertThat(robot.countOf("Review")).isEqualTo("0/2")
            assertThat(robot.showsTextIn(BoardTestTags.column("Review"), "No matching cards"), "Review's box").isFalse()
            assertThat(robot.showsTextIn(BoardTestTags.column("Done"), "No matching cards"), "Done's box").isTrue()
            assertThat(robot.showsAddCardButton, "add card buttons").isFalse()
            assertThat(robot.exists(BoardTestTags.ADD_COLUMN), "add column button").isFalse()
        }

    // tests.md: mob-card-dnd-search-filter A80
    @Test
    fun aNewCardThatDoesNotMatchIsSavedButHidden() =
        runComposeUiTest {
            val robot = boardWithOpenFieldAndSearch()
            assertThat(robot.countOf("Review")).isEqualTo("0/2")
            robot.submitInline()
            robot.await("the card is saved") { robot.countOf("Review") == "0/3" }
            assertThat(robot.cards.calls).containsExactly("Write docs")
            assertThat(robot.cardsOf("Review")).isEmpty()
        }

    // tests.md: mob-card-dnd-search-filter A81
    @Test
    fun theButtonsStayHiddenAfterTheFieldCloses() =
        runComposeUiTest {
            val robot = boardWithOpenFieldAndSearch()
            robot.tapText("Cancel")
            assertThat(robot.exists(BoardTestTags.INLINE_FIELD), "the field").isFalse()
            assertThat(robot.showsAddCardButton, "add card buttons").isFalse()
            assertThat(robot.showsTextIn(BoardTestTags.column("Review"), "No matching cards"), "Review's box").isTrue()

            robot.tapText("Clear filters")
            robot.columnNames().forEach {
                assertThat(robot.describes("Add card to “$it”"), "add card button of $it").isTrue()
            }
            assertThat(robot.exists(BoardTestTags.ADD_COLUMN), "add column button").isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A107
    @Test
    fun anOpenAddColumnFieldStaysWhileFiltering() =
        runComposeUiTest {
            val robot = board()

            fun showsAddColumnAtTheEnd(): Boolean {
                robot.scrollBoardBy(robot.px(DesktopSize.width))
                return robot.exists(BoardTestTags.ADD_COLUMN)
            }

            robot.tapTag(BoardTestTags.ADD_COLUMN)
            robot.typeInline("Blocked")
            robot.search("token")
            assertThat(robot.inlineText).isEqualTo("Blocked")

            robot.submitInline()
            robot.await("the column shows") { "Blocked" in robot.columnNames() }
            assertThat(
                robot.repository.calls
                    .filter { it.startsWith("addColumn") },
            ).containsExactly("addColumn:Blocked")
            assertThat(robot.countOf("Blocked")).isEqualTo("0/0")
            assertThat(showsAddColumnAtTheEnd(), "add column button while filtered").isFalse()

            robot.tapText("Clear filters")
            assertThat(showsAddColumnAtTheEnd(), "add column button after clearing").isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A82
    @Test
    fun aDeletedLabelDropsOutOfTheSelection() =
        runComposeUiTest {
            val robot = board()
            robot.selectLabel("api")
            assertThat(robot.visibleNumbers()).containsExactly(101, 112, 115, 123)
            robot.labelSource.labels = fixture.labels - fixture.api
            robot.repository.server = fixture.boardWithoutApi

            robot.pullToRefresh("To do")
            robot.await("all cards show") { robot.visibleNumbers() == allNumbers }
            robot.assertUnfiltered()
        }

    // tests.md: mob-card-dnd-search-filter A83
    @Test
    fun theFilterSurvivesTheAppBeingEndedByTheSystem() =
        runComposeUiTest {
            val robot = boardWithTokenAndApi()
            val load = CompletableDeferred<Unit>().also { robot.repository.gates += it }
            robot.restoreAfterProcessDeath()
            assertThat(robot.exists(BoardTestTags.SKELETON), "the board loads again").isTrue()

            load.release()
            robot.awaitBoard()
            assertThat(robot.searchText).isEqualTo("token")
            assertThat(robot.visibleNumbers()).containsExactly(101, 112)
            assertThat(robot.barShows("2 of 12 cards match")).isTrue()
        }

    // tests.md: mob-card-dnd-search-filter A85
    @Test
    fun theSearchIconHasAName() =
        runComposeUiTest {
            board(PhoneSize)
            val icon = onNodeWithTag(BoardTestTags.SEARCH_TOGGLE)
            icon.assertHasClickAction()
            assertThat(
                icon
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsProperties.ContentDescription),
            ).isEqualTo(listOf("Search cards"))
        }

    private fun BoardRobot.assertAnnounced(text: String) {
        assertThat(announcement(BoardTestTags.MATCH_ANNOUNCEMENT), "announcement").isEqualTo(text)
        assertThat(isPoliteLiveRegion(BoardTestTags.MATCH_ANNOUNCEMENT), "polite live region").isTrue()
    }

    private fun ComposeUiTest.assertCountChangeIsAnnounced(size: DpSize) {
        val robot = board(size)
        for ((text, match) in listOf("in" to "3 of 12 cards match", "ing" to "2 of 12 cards match")) {
            robot.search(text)
            robot.assertAnnounced(match)
            assertThat(robot.barShows(match), "$match in the bar").isTrue()
            assertThat(robot.liveRegionsIn(BoardTestTags.FILTER_BAR), "live regions in the bar").isEqualTo(0)
        }
    }

    // tests.md: mob-card-dnd-search-filter A86
    @Test
    fun aChangedMatchCountIsAnnouncedOnAPhone() = runComposeUiTest { assertCountChangeIsAnnounced(PhoneSize) }

    // tests.md: mob-card-dnd-search-filter A86
    @Test
    fun aChangedMatchCountIsAnnouncedOnADesktop() = runComposeUiTest { assertCountChangeIsAnnounced(DesktopSize) }

    private fun ComposeUiTest.assertFirstLetterIsAnnounced(
        size: DpSize,
        noMatch: String,
    ) {
        val robot = board(size)
        robot.assertAnnounced("")
        robot.search("p")
        robot.assertAnnounced("3 of 12 cards match")
        robot.search("pqz")
        robot.assertAnnounced(noMatch)
        robot.tapText("Clear filters")
        robot.assertAnnounced("")
    }

    // tests.md: mob-card-dnd-search-filter A109
    @Test
    fun theFirstLetterIsAnnouncedOnAPhone() =
        runComposeUiTest { assertFirstLetterIsAnnounced(PhoneSize, noMatch = "No cards match") }

    // tests.md: mob-card-dnd-search-filter A109
    @Test
    fun theFirstLetterIsAnnouncedOnADesktop() =
        runComposeUiTest { assertFirstLetterIsAnnounced(DesktopSize, noMatch = "No cards match your search") }
}
