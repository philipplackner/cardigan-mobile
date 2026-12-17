package com.plcoding.cardiganapp.boards

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.plcoding.cardiganapp.App
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerTestTags
import com.plcoding.cardiganapp.core.domain.board.BoardContent
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.di.appModules
import com.plcoding.cardiganapp.fakes.FakeAuthRepository
import com.plcoding.cardiganapp.fakes.FakeBoardTransferRepository
import com.plcoding.cardiganapp.fakes.FakeCardCreateRepository
import com.plcoding.cardiganapp.fakes.FakeCardMoveRepository
import com.plcoding.cardiganapp.fakes.FakeExportFileChecker
import com.plcoding.cardiganapp.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.fakes.FakeRemoteBoardDataSource
import com.plcoding.cardiganapp.fakes.FakeSessionManager
import com.plcoding.cardiganapp.fakes.FixedLabelSource
import com.plcoding.cardiganapp.fakes.RecordingToastController
import com.plcoding.cardiganapp.fakes.StableBoardDetailRepository
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import com.plcoding.cardiganapp.feature.auth.presentation.navigation.LoginRoute
import com.plcoding.cardiganapp.feature.boards.domain.BoardSummary
import com.plcoding.cardiganapp.feature.boards.domain.RemoteBoardDataSource
import com.plcoding.cardiganapp.feature.boards.domain.detail.BoardDetailRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardCreateRepository
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveRepository
import com.plcoding.cardiganapp.feature.boards.presentation.boardlist.BoardListTestTags
import com.plcoding.cardiganapp.feature.boards.presentation.detail.BoardTestTags
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardListRoute
import com.plcoding.cardiganapp.feature.boards.presentation.navigation.BoardRoute
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.navigation.LabelsRoute
import com.plcoding.cardiganapp.feature.labels.presentation.navigation.navigateToLabels
import com.plcoding.cardiganapp.feature.transfer.domain.BoardTransferRepository
import com.plcoding.cardiganapp.feature.transfer.domain.ExportFileChecker
import com.plcoding.cardiganapp.feature.transfer.domain.ImportError
import com.plcoding.cardiganapp.labels.FixedWindowInfo
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

val PhoneSize = DpSize(390.dp, 844.dp)
val TabletSize = DpSize(834.dp, 1112.dp)

private const val TIMEOUT = 5_000L

/**
 * The real [App] for a user with one board, with fakes at the boundaries. With [ownToasts] the app shows its
 * toasts itself, otherwise they only go to [toasts]. [laterLists] are the board lists after the first one.
 * Call [stop] after each test.
 */
@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions")
class BoardAppTestHost(
    private val test: ComposeUiTest,
    private val content: BoardContent,
    labels: List<Label> = emptyList(),
    laterLists: List<List<BoardSummary>> = emptyList(),
    ownToasts: Boolean = false,
) {
    val session = FakeSessionManager(restoreTo = SessionState.SignedIn("ann@example.com"))
    val remote = FakeRemoteBoardDataSource(listOf(content.inList()), *laterLists.toTypedArray())
    val boards = StableBoardDetailRepository(content)
    val moves = FakeCardMoveRepository(boards)
    val toasts = RecordingToastController()
    lateinit var navController: NavHostController
        private set

    private val labelIds = labels.associate { it.name to it.id.toString() }
    private val viewModelOwner =
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    private var isOpen by mutableStateOf(true)

    init {
        startKoin {
            modules(
                appModules() +
                    module {
                        single<SessionManager> { session }
                        single<AuthRepository> { FakeAuthRepository(session) }
                        single<RemoteBoardDataSource> { remote }
                        single<BoardTransferRepository> {
                            FakeBoardTransferRepository(
                                Result.Error(ImportError.Failed),
                            )
                        }
                        single<ExportFileChecker> { FakeExportFileChecker(null) }
                        single<BoardDetailRepository> { boards }
                        single<CardCreateRepository> { FakeCardCreateRepository }
                        single<CardMoveRepository> { moves }
                        single<LabelSource> { FixedLabelSource(labels) }
                        single<LabelRepository> { FakeLabelRepository(labels) }
                    } +
                    if (ownToasts) emptyList() else listOf(module { single<ToastController> { toasts } }),
            )
        }
    }

    fun show(size: DpSize = TabletSize): BoardAppTestHost {
        test.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalWindowInfo provides FixedWindowInfo(size, density),
                LocalViewModelStoreOwner provides viewModelOwner,
            ) {
                Box(
                    Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize(size.width, size.height),
                ) {
                    if (isOpen) {
                        navController = rememberNavController()
                        App(navController = navController)
                    }
                }
            }
        }
        awaitBoardList()
        await("the board is in the list") { isInList }
        return this
    }

    fun stop() = stopKoin()

    /** Closes the app like Android's back on the first screen: the UI and its ViewModels end, the process doesn't. */
    fun closeApp() {
        test.runOnUiThread { isOpen = false }
        test.waitForIdle()
        test.runOnUiThread { viewModelOwner.viewModelStore.clear() }
        test.waitForIdle()
    }

    fun reopenApp() {
        test.runOnUiThread { isOpen = true }
        test.waitForIdle()
    }

    fun await(
        what: String,
        condition: () -> Boolean,
    ) = test.waitUntil(conditionDescription = what, timeoutMillis = TIMEOUT, condition = condition)

    // Screens

    private fun screens(): List<NavDestination> =
        test.runOnIdle {
            navController.currentBackStack.value
                .map { it.destination }
                .filter { it !is NavGraph && it.navigatorName != "dialog" }
        }

    // The screen on top, below any dialog.
    private val screen: NavDestination? get() = screens().lastOrNull()

    val isOnBoardList: Boolean get() = screen?.hasRoute<BoardListRoute>() == true
    val isOnBoard: Boolean get() = screen?.hasRoute<BoardRoute>() == true
    val isOnLabels: Boolean get() = screen?.hasRoute<LabelsRoute>() == true

    fun awaitBoardList() = await("the board list shows") { isOnBoardList }

    fun awaitLogin() {
        await("the login shows") { screen?.hasRoute<LoginRoute>() == true }
        await("the login is drawn") { showsText("Log in to Cardigan") }
    }

    /** Taps the board in the list without waiting for what happens. */
    fun tapBoard() = test.onNode(listItem).performClick()

    fun openBoard() {
        await("the board is in the list") { isInList }
        tapBoard()
        awaitLoadedBoard()
    }

    fun awaitLoadedBoard() {
        await("the board is loaded") { exists(BoardTestTags.column("To do")) }
        test.waitForIdle()
    }

    fun tapAllBoards() {
        tapText("All boards")
        awaitBoardList()
        test.waitForIdle()
    }

    /** Opens the Labels page on top of the current screen. */
    fun openLabelsPage() {
        test.runOnIdle { navController.navigateToLabels() }
        await("the Labels page shows") { isOnLabels }
        test.waitForIdle()
    }

    fun goBack() {
        test.runOnIdle { navController.popBackStack() }
        test.waitForIdle()
    }

    fun logOut() {
        test.onNodeWithContentDescription("Log out").performClick()
        awaitLogin()
    }

    fun logIn(email: String) {
        val fields = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        test.onAllNodes(fields)[0].performTextReplacement(email)
        test.onAllNodes(fields)[1].performTextReplacement("secret")
        tapText("Log in")
        awaitBoardList()
    }

    // Reading the screen

    private val SemanticsNode.rect get() = Rect(positionInRoot, size.toSize())

    fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
        test
            .onAllNodes(matcher, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }

    fun exists(tag: String): Boolean = nodes(hasTestTag(tag)).isNotEmpty()

    fun showsText(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    fun describes(description: String): Boolean = nodes(hasContentDescription(description)).isNotEmpty()

    private fun only(
        what: String,
        matcher: SemanticsMatcher,
    ): SemanticsNode {
        val found = nodes(matcher)
        return found.singleOrNull() ?: throw AssertionError("expected one node for $what, found ${found.size}")
    }

    fun bounds(tag: String): Rect = only("tag $tag", hasTestTag(tag)).rect

    // The board list's entry, which reads the name, key, card count and last change.
    private val listItem = hasContentDescription("${content.board.name},", substring = true)

    val isInList: Boolean get() = nodes(listItem).isNotEmpty()

    /** The board's entry in the sidebar, next to the navigation items. */
    val isInSidebar: Boolean
        get() {
            val sidebarRight = only("All boards", hasText("All boards")).rect.right
            return nodes(hasText(content.board.name)).any { it.rect.left < sidebarRight }
        }

    /** The board's name in the header of the open board. */
    fun headerName(): SemanticsNode =
        nodes(hasText(content.board.name)).singleOrNull { it.rect.left >= contentLeft }
            ?: throw AssertionError("the board name isn't in the header")

    /** Where the screen next to the sidebar starts. The board fills it. */
    val contentLeft: Float get() = bounds(BoardTestTags.STRIP).left

    /** Scrolls the [index]th column into view and returns the display IDs of its cards, top to bottom. */
    fun cardsOfColumn(index: Int): List<String> {
        test.onNodeWithTag(BoardTestTags.STRIP).performScrollToIndex(index)
        test.waitForIdle()
        return cardsIn(content.columns[index].name)
    }

    private fun cardsIn(column: String): List<String> = cards(inTag(BoardTestTags.columnCards(column)))

    /** The display IDs of all cards on screen. */
    fun cards(matcher: SemanticsMatcher = inTag(BoardTestTags.STRIP)): List<String> {
        val prefix = BoardTestTags.card("")
        val isCard =
            SemanticsMatcher("is a card tile") {
                val tag =
                    it.config
                        .getOrNull(SemanticsProperties.TestTag)
                        .orEmpty()
                tag.startsWith(prefix) && tag != BoardTestTags.CARD_GAP
            }
        return nodes(isCard and matcher)
            .sortedBy { it.rect.top }
            .map { it.config[SemanticsProperties.TestTag].removePrefix(prefix) }
    }

    // Toasts

    suspend fun toastTexts(): List<String> = toasts.messages.map { it.text.asStringAsync() }

    /** True while one of the app's own error toasts is on screen. Only they have this button. */
    val showsErrorToast: Boolean get() = describes("Close")

    // Acting on the board

    fun moveCard(
        displayId: String,
        actionLabel: String,
    ) {
        val actions =
            nodes(inTag(BoardTestTags.card(displayId)))
                .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.CustomActions) }
                .orEmpty()
        val action =
            actions.singleOrNull { it.label == actionLabel }
                ?: throw AssertionError("$displayId has no single action $actionLabel: ${actions.map { it.label }}")
        test.runOnUiThread { action.action() }
        test.waitForIdle()
    }

    fun tapText(text: String) {
        test.onNode(hasText(text) and hasClickAction()).performClick()
        test.waitForIdle()
    }

    fun tapTag(tag: String) {
        test.onNodeWithTag(tag).performClick()
        test.waitForIdle()
    }

    /** Opens the delete dialog from the board menu and confirms it. */
    fun confirmDeleteBoard() {
        tapTag(BoardTestTags.BOARD_MENU)
        tapText("Delete board")
        await("the delete dialog is open") { showsText("Delete board “${content.board.name}”?") }
        test.onNode(hasText("Delete board") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        test.waitForIdle()
    }

    fun pullBoardToRefresh() = pullDown(BoardTestTags.columnCards("To do"))

    fun pullBoardListToRefresh() = pullDown(BoardListTestTags.GRID)

    private fun pullDown(tag: String) {
        test.onNodeWithTag(tag).performTouchInput {
            swipeDown(startY = top + 1f, endY = top + 600f, durationMillis = 400)
        }
        test.waitForIdle()
    }

    // Filter

    private val searchField = hasSetTextAction() and inTag(BoardTestTags.SEARCH)

    val searchText: String
        get() =
            nodes(inTag(BoardTestTags.SEARCH))
                .firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.EditableText) }
                ?.text ?: throw AssertionError("no search field")

    fun search(text: String) {
        if (!exists(BoardTestTags.SEARCH)) tapTag(BoardTestTags.SEARCH_TOGGLE)
        test.onNode(searchField, useUnmergedTree = true).performTextReplacement(text)
        test.waitForIdle()
    }

    /** Checks [name] in the label filter and closes the list again, on phones with its button. */
    fun selectLabel(
        name: String,
        onPhone: Boolean,
    ) {
        tapTag(BoardTestTags.LABEL_FILTER)
        await("the label list is open") { exists(BoardTestTags.LABEL_LIST) }
        test.onNodeWithTag(LabelPickerTestTags.row(labelIds.getValue(name))).performClick()
        test.waitForIdle()
        if (onPhone) {
            test.onNode(hasText("Show ", substring = true) and hasClickAction()).performClick()
        } else {
            test.onNodeWithTag(BoardTestTags.STRIP).performTouchInput { click(Offset(3f, 400f)) }
        }
        await("the label list is closed") { !exists(BoardTestTags.LABEL_LIST) }
        test.waitForIdle()
    }
}

/** The node tagged [tag] or any node inside it; use with the unmerged tree. */
fun inTag(tag: String): SemanticsMatcher = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))
