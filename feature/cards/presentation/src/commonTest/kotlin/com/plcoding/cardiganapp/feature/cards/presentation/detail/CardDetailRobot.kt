package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.plcoding.cardiganapp.core.designsystem.components.labelpicker.LabelPickerTestTags
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeCardRepository
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeClock
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeLabelSource
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.plusTwo
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId

/**
 * Drives `CardDetailRoot` with the real view model and fakes below it, and finds nodes the way a
 * user sees them: by the English copy, content descriptions and the test tags the design names.
 * The Root gets [ROOT_TAG] as its modifier, which design.md puts on the outermost container, so
 * dialog buttons are the ones outside it.
 */
@OptIn(ExperimentalTestApi::class)
class CardDetailRobot(
    private val test: ComposeUiTest,
    val windowClass: WindowClass = WindowClass.Desktop,
) {
    val repository = FakeCardRepository()
    val labelSource = FakeLabelSource()
    val toasts = FakeToastController()
    val clock = FakeClock()

    var closed = 0
        private set
    val deleted = mutableListOf<String>()
    val missing = mutableListOf<String>()
    var openedLabels = 0
        private set

    /** The handle the current view model was built from. */
    var handle = SavedStateHandle(mapOf("cardId" to sampleCardId.toString()))
        private set

    lateinit var leaveHandle: CardDetailLeaveHandle
        private set

    private var generation by mutableIntStateOf(0)

    val size =
        when (windowClass) {
            WindowClass.Phone -> 390.dp to 844.dp
            WindowClass.Tablet -> 834.dp to 1194.dp
            WindowClass.Desktop -> 1440.dp to 900.dp
        }

    fun show(awaitCard: Boolean = true) {
        test.setContent {
            AppTheme(darkTheme = false, windowClass = windowClass) {
                Box(
                    Modifier
                        .wrapContentSize(
                            Alignment.TopStart,
                            unbounded = true,
                        ).requiredSize(size.first, size.second),
                ) {
                    val handleForRoot = rememberCardDetailLeaveHandle()
                    leaveHandle = handleForRoot
                    key(generation) {
                        val viewModel =
                            remember {
                                CardDetailViewModel(repository, labelSource, toasts, clock, plusTwo, handle)
                            }
                        CardDetailRoot(
                            viewModel = viewModel,
                            onClose = { closed++ },
                            onCardDeleted = { deleted += it },
                            onCardMissing = { missing += it },
                            onOpenLabels = { openedLabels++ },
                            leaveHandle = handleForRoot,
                            modifier = Modifier.testTag(ROOT_TAG),
                        )
                    }
                }
            }
        }
        if (awaitCard) awaitText("CRD-109") else test.waitForIdle()
    }

    /** Builds a new view model from a copy of every key and value of [handle], as after process death. */
    fun recreateAfterProcessDeath() {
        test.runOnIdle {
            val old = handle
            handle = SavedStateHandle(old.keys().associateWith { old.get<Any?>(it) })
            generation++
        }
        test.waitForIdle()
    }

    fun awaitText(
        text: String,
        substring: Boolean = false,
    ) = test.waitUntil(timeoutMillis = TIMEOUT) {
        test
            .onAllNodes(hasText(text, substring = substring))
            .fetchSemanticsNodes()
            .isNotEmpty()
    }

    fun awaitGone(text: String) =
        test.waitUntil(timeoutMillis = TIMEOUT) {
            test
                .onAllNodes(hasText(text))
                .fetchSemanticsNodes()
                .isEmpty()
        }

    fun awaitTag(tag: String) =
        test.waitUntil(timeoutMillis = TIMEOUT) {
            test
                .onAllNodes(hasTestTag(tag), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

    fun awaitTagGone(tag: String) =
        test.waitUntil(timeoutMillis = TIMEOUT) {
            test
                .onAllNodes(hasTestTag(tag), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty()
        }

    fun await(condition: () -> Boolean) = test.waitUntil(timeoutMillis = TIMEOUT, condition = condition)

    fun exists(
        matcher: SemanticsMatcher,
        unmerged: Boolean = false,
    ): Boolean =
        test
            .onAllNodes(matcher, useUnmergedTree = unmerged)
            .fetchSemanticsNodes()
            .isNotEmpty()

    fun textExists(
        text: String,
        substring: Boolean = false,
    ): Boolean = exists(hasText(text, substring = substring))

    fun tagExists(tag: String): Boolean = exists(hasTestTag(tag), unmerged = true)

    /** The title field: the first text field of the form while the picker is closed. */
    fun titleField(): SemanticsNodeInteraction = test.onAllNodes(textField)[0]

    /** The description field: the second text field of the form while the picker is closed. */
    fun descriptionField(): SemanticsNodeInteraction = test.onAllNodes(textField)[1]

    fun SemanticsNodeInteraction.editableText(): String? =
        fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.EditableText)
            ?.text

    fun titleText(): String? = titleField().editableText()

    fun descriptionText(): String? = descriptionField().editableText()

    fun setTitle(value: String) {
        titleField().performTextReplacement(value)
        test.waitForIdle()
    }

    fun setDescription(value: String) {
        descriptionField().performTextReplacement(value)
        test.waitForIdle()
    }

    fun typeInTitle(value: String) {
        titleField().performTextInput(value)
        test.waitForIdle()
    }

    fun tap(text: String) {
        test.onNodeWithText(text).performClick()
        test.waitForIdle()
    }

    fun tapDescription(description: String) {
        test.onNodeWithContentDescription(description).performClick()
        test.waitForIdle()
    }

    fun tapClose() = tapDescription("Close card")

    /** The panel's "Cancel" in the footer, not the one of a dialog. */
    fun footerCancel(): SemanticsNodeInteraction = test.onNode(hasText("Cancel") and inRoot)

    /** A dialog button: dialogs are drawn outside the Root's container. */
    fun dialogButton(text: String): SemanticsNodeInteraction = test.onNode(hasText(text) and !inRoot)

    fun saveChanges() = tap("Save changes")

    fun openPicker() = tap("Edit labels")

    fun row(label: Label): SemanticsMatcher = hasTestTag(LabelPickerTestTags.row(label.id.toString()))

    fun awaitRow(label: Label) = test.waitUntil(timeoutMillis = TIMEOUT) { exists(row(label), unmerged = true) }

    fun rowExists(label: Label): Boolean = exists(row(label), unmerged = true)

    fun anyRowExists(): Boolean = exists(anyRow, unmerged = true)

    fun tapRow(label: Label) {
        test.onNode(row(label), useUnmergedTree = true).performClick()
        test.waitForIdle()
    }

    fun typeSearch(query: String) {
        val search = hasTestTag(LabelPickerTestTags.SEARCH)
        test
            .onNode(
                hasSetTextAction() and (search or hasAnyAncestor(search)),
                useUnmergedTree = true,
            ).performTextInput(query)
        test.waitForIdle()
    }

    /** Content descriptions of the label chips on the form, in tree order. */
    fun chipDescriptions(): List<String> =
        test
            .onAllNodes(chip)
            .fetchSemanticsNodes()
            .flatMap {
                it.config
                    .getOrNull(SemanticsProperties.ContentDescription)
                    .orEmpty()
            }.filter { it.startsWith(CHIP_PREFIX) }

    suspend fun toastTexts(): List<String> = toasts.messages.map { it.text.asStringAsync() }

    companion object {
        const val ROOT_TAG = "cardDetail"
        const val PICKER_SHEET = "card_detail_picker_sheet"
        const val PICKER_POPOVER = "card_detail_picker_popover"
        const val SKELETON = "card_detail_skeleton"
        private const val CHIP_PREFIX = "Label "
        private const val ROW_PREFIX = "label_picker_row_"
        private const val TIMEOUT = 5_000L

        val textField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val inRoot = hasTestTag(ROOT_TAG) or hasAnyAncestor(hasTestTag(ROOT_TAG))
        val chip =
            SemanticsMatcher("is a label chip") { node ->
                node.config
                    .getOrNull(
                        SemanticsProperties.ContentDescription,
                    ).orEmpty()
                    .any { it.startsWith(CHIP_PREFIX) }
            }
        val anyRow =
            SemanticsMatcher("is a picker row") { node ->
                node.config
                    .getOrNull(SemanticsProperties.TestTag)
                    ?.startsWith(ROW_PREFIX) == true
            }
    }
}
