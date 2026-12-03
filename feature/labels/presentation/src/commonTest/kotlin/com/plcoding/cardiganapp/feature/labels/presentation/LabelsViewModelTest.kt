package com.plcoding.cardiganapp.feature.labels.presentation

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import cardiganapp.feature.labels.presentation.generated.resources.Res
import cardiganapp.feature.labels.presentation.generated.resources.labels_create_failed
import cardiganapp.feature.labels.presentation.generated.resources.labels_delete_failed
import cardiganapp.feature.labels.presentation.generated.resources.labels_name_taken
import cardiganapp.feature.labels.presentation.generated.resources.labels_no_longer_exists
import cardiganapp.feature.labels.presentation.generated.resources.labels_refresh_failed
import cardiganapp.feature.labels.presentation.generated.resources.labels_save_failed
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.text.toUiText
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.feature.labels.domain.LabelNameFieldError
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.CREATE_FAILED
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.ENTER_A_NAME
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeLabelRepository
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.FakeToastController
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.INVALID_CHARACTER
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.REFRESH_FAILED
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.api
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.deleteFailed
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.frontend
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.label
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.nameTaken
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.noLongerExists
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.saveFailed
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.tooLong
import com.plcoding.cardiganapp.feature.labels.presentation.fakes.ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

/*
 * Break vectors:
 * - load: no load in init, an empty list instead of null while loading, toasts on load failures,
 *   Retry that keeps loadFailed, Refresh that reuses the first-load path, sorting the server's list
 * - guards: Retry/Refresh while a first load, retry or refresh runs; a background reload that blocks a
 *   refresh; double submit or confirm; submit while the lost-create reload runs; dismiss while saving
 * - ordering: a late background result after a newer refresh or retry, a load older than a write
 * - validation: errors before the first submit, UTF-16 counting, no normalization, other max, line
 *   breaks, clash without normalization or with the raw input in the message, clash while not loaded,
 *   the edited label clashing with itself, server field errors that stick or ignore the server's max
 * - writes: raw names sent, rows built from input, appending instead of placing, unchanged edit by raw
 *   or folded compare, update NotFound handled as a generic failure, toasts with the typed name,
 *   automatic retries, a lost-create wait that never ends or applies to every failure or to edits
 * - create from the load error state that becomes the loaded list
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LabelsViewModelTest {
    private lateinit var repository: FakeLabelRepository
    private lateinit var toasts: FakeToastController

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        repository = FakeLabelRepository()
        toasts = FakeToastController()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.create(): LabelsViewModel = LabelsViewModel(repository, toasts).also { advanceUntilIdle() }

    private fun TestScope.loaded(vararg labels: Label): LabelsViewModel {
        repository.returnLabels(*labels)
        return create()
    }

    private fun TestScope.failedLoad(): LabelsViewModel {
        repository.failLabels(DataError.Network.NO_INTERNET)
        return create()
    }

    private fun TestScope.act(
        viewModel: LabelsViewModel,
        vararg actions: LabelsAction,
    ) {
        actions.forEach {
            viewModel.onAction(it)
            advanceUntilIdle()
        }
    }

    private val LabelsViewModel.editor: LabelDialog.Editor
        get() = state.value.dialog as LabelDialog.Editor

    private fun LabelsViewModel.nameErrorText(): String? = editor.nameError?.english()

    private fun FakeToastController.texts(): List<String> = messages.map { it.text.english() }

    // Compose resources can't load on the Android host JVM, so resource ids map to the copy in proposal.md.
    private val englishCopy: Map<StringResource, (List<Any>) -> String> =
        mapOf(
            Res.string.labels_refresh_failed to { _ -> REFRESH_FAILED },
            Res.string.labels_create_failed to { _ -> CREATE_FAILED },
            Res.string.labels_name_taken to { args -> nameTaken(args.single() as String) },
            Res.string.labels_save_failed to { args -> saveFailed(args.single() as String) },
            Res.string.labels_delete_failed to { args -> deleteFailed(args.single() as String) },
            Res.string.labels_no_longer_exists to { args -> noLongerExists(args.single() as String) },
            (NameError.Required.toUiText() as UiText.Resource).id to { _ -> ENTER_A_NAME },
            (NameError.InvalidCharacter.toUiText() as UiText.Resource).id to { _ -> INVALID_CHARACTER },
        )

    private val tooLongId: PluralStringResource = (NameError.TooLong(1).toUiText() as UiText.PluralResource).id

    private fun UiText.english(): String =
        when (this) {
            is UiText.DynamicString -> {
                value
            }

            is UiText.Resource -> {
                val copy = englishCopy[id] ?: error("No English copy for string resource ${id.key}")
                copy(args.toList())
            }

            is UiText.PluralResource -> {
                check(id == tooLongId) { "No English copy for plural resource ${id.key}" }
                val max = args.single() as Int
                check(quantity == max) { "Plural quantity $quantity doesn't match the max $max" }
                tooLong(max)
            }
        }

    private fun TestScope.submitNew(
        viewModel: LabelsViewModel,
        name: String,
    ) = act(viewModel, LabelsAction.NewLabelClick, LabelsAction.NameChange(name), LabelsAction.SubmitClick)

    private fun TestScope.submitEdit(
        viewModel: LabelsViewModel,
        label: Label,
        name: String,
    ) = act(viewModel, LabelsAction.EditClick(label.id), LabelsAction.NameChange(name), LabelsAction.SubmitClick)

    private fun write(
        name: String,
        color: LabelColor = LabelColor.Red,
        id: Uuid? = null,
    ) = FakeLabelRepository.Write(id, name, color)

    private fun assertOneErrorToast() {
        assertThat(toasts.messages).hasSize(1)
        assertThat(
            toasts.messages
                .single()
                .type,
        ).isEqualTo(ToastType.Error)
    }

    private val freshEditor = LabelDialog.Editor(editingId = null, name = "", color = PaletteColor.Red)

    // tests.md: add-labels-ui C14
    @Test
    fun firstLoadStartsOnCreation() =
        runTest {
            val gate = repository.gateLabels(api, bug)
            val viewModel = create()

            assertThat(viewModel.state.value.labels).isNull()
            assertThat(viewModel.state.value.isLoading).isTrue()
            assertThat(viewModel.state.value.loadFailed).isFalse()
            assertThat(repository.labelsCalls).isEqualTo(1)

            gate.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(
                listOf(LabelUi(api.id, "api", PaletteColor.Blue), LabelUi(bug.id, "bug", PaletteColor.Red)),
            )
            assertThat(viewModel.state.value.isLoading).isFalse()
        }

    // tests.md: add-labels-ui C15
    @Test
    fun failedFirstLoadSetsLoadFailed() =
        runTest {
            val viewModel = failedLoad()

            assertThat(viewModel.state.value.labels).isNull()
            assertThat(viewModel.state.value.isLoading).isFalse()
            assertThat(viewModel.state.value.loadFailed).isTrue()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C16
    @Test
    fun retryLoadsAgainAndShowsTheResult() =
        runTest {
            repository.failLabels()
            val gate = repository.gateLabels(bug)
            val viewModel = create()

            act(viewModel, LabelsAction.RetryClick)
            assertThat(viewModel.state.value.isLoading).isTrue()
            assertThat(viewModel.state.value.loadFailed).isFalse()

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(bug.ui()))
            assertThat(viewModel.state.value.isLoading).isFalse()
            assertThat(viewModel.state.value.loadFailed).isFalse()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C16
    @Test
    fun retryThatFailsAgainShowsTheErrorWithoutAToast() =
        runTest {
            repository.failLabels()
            val gate = repository.gateLabelsFailure()
            val viewModel = create()

            act(viewModel, LabelsAction.RetryClick)
            assertThat(viewModel.state.value.isLoading).isTrue()
            assertThat(viewModel.state.value.loadFailed).isFalse()

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.labels).isNull()
            assertThat(viewModel.state.value.isLoading).isFalse()
            assertThat(viewModel.state.value.loadFailed).isTrue()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C17
    @Test
    fun refreshKeepsTheListWhileItRuns() =
        runTest {
            val viewModel = loaded(api)
            val gate = repository.gateLabels(api, bug)

            act(viewModel, LabelsAction.Refresh)
            assertThat(viewModel.state.value.isRefreshing).isTrue()
            assertThat(viewModel.state.value.isLoading).isFalse()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui()))

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.isRefreshing).isFalse()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui(), bug.ui()))
            assertThat(toasts.messages).isEmpty()
        }

    private fun TestScope.assertFailedRefreshKeeps(viewModel: LabelsViewModel) {
        val before = viewModel.state.value
        repository.failLabels()

        act(viewModel, LabelsAction.Refresh)

        assertThat(viewModel.state.value.labels).isEqualTo(before.labels)
        assertThat(viewModel.state.value.loadFailed).isEqualTo(before.loadFailed)
        assertThat(viewModel.state.value.isRefreshing).isFalse()
        assertOneErrorToast()
    }

    // tests.md: add-labels-ui C18
    @Test
    fun failedRefreshKeepsTheList() =
        runTest {
            assertFailedRefreshKeeps(loaded(api))
            assertThat(toasts.texts()).containsExactly(REFRESH_FAILED)
        }

    // tests.md: add-labels-ui C18
    @Test
    fun failedRefreshKeepsTheEmptyState() =
        runTest {
            assertFailedRefreshKeeps(loaded())
            assertThat(toasts.texts()).containsExactly(REFRESH_FAILED)
        }

    // tests.md: add-labels-ui C18
    @Test
    fun failedRefreshKeepsTheLoadError() =
        runTest {
            assertFailedRefreshKeeps(failedLoad())
            assertThat(toasts.texts()).containsExactly(REFRESH_FAILED)
        }

    // tests.md: add-labels-ui C19
    @Test
    fun refreshReplacesTheEmptyState() =
        runTest {
            val viewModel = loaded()
            repository.returnLabels(bug)

            act(viewModel, LabelsAction.Refresh)

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(bug.ui()))
            assertThat(viewModel.state.value.loadFailed).isFalse()
        }

    // tests.md: add-labels-ui C19
    @Test
    fun refreshReplacesTheLoadError() =
        runTest {
            val viewModel = failedLoad()
            repository.returnLabels(bug)

            act(viewModel, LabelsAction.Refresh)

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(bug.ui()))
            assertThat(viewModel.state.value.loadFailed).isFalse()
        }

    // tests.md: add-labels-ui C20
    @Test
    fun newLabelOpensAFreshEditorEveryTime() =
        runTest {
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.Invalid)))

            act(viewModel, LabelsAction.NewLabelClick)
            assertThat(viewModel.editor).isEqualTo(freshEditor)
            assertThat(viewModel.editor.isWaitingForReload).isFalse()
            assertThat(viewModel.editor.canSubmit).isTrue()

            act(viewModel, LabelsAction.NameChange("x"), LabelsAction.ColorSelect(PaletteColor.Violet))
            assertThat(viewModel.editor.color).isEqualTo(PaletteColor.Violet)

            act(viewModel, LabelsAction.SubmitClick, LabelsAction.DismissDialog, LabelsAction.NewLabelClick)
            assertThat(viewModel.editor).isEqualTo(freshEditor)
            assertThat(viewModel.editor.canSubmit).isTrue()
        }

    // tests.md: add-labels-ui C21
    @Test
    fun editAndDeleteOpenTheDialogOfThatLabel() =
        runTest {
            val viewModel = loaded(api, bug)

            act(viewModel, LabelsAction.EditClick(bug.id))
            assertThat(viewModel.state.value.dialog).isEqualTo(
                LabelDialog.Editor(editingId = bug.id, name = "bug", color = PaletteColor.Red),
            )

            act(viewModel, LabelsAction.DismissDialog, LabelsAction.DeleteClick(api.id))
            assertThat(
                viewModel.state.value.dialog,
            ).isEqualTo(LabelDialog.Delete(id = api.id, name = "api", isDeleting = false))
        }

    // tests.md: add-labels-ui C22
    @Test
    fun noErrorsBeforeTheFirstSubmit() =
        runTest {
            val viewModel = loaded(Label(Uuid.random(), "Bug", LabelColor.Red))
            act(viewModel, LabelsAction.NewLabelClick)

            listOf("x", "", "bug", "a".repeat(31)).forEach { name ->
                act(viewModel, LabelsAction.NameChange(name))
                assertThat(viewModel.editor.nameError, "error for \"$name\"").isNull()
                assertThat(viewModel.editor.canSubmit, "canSubmit for \"$name\"").isTrue()
            }
        }

    private suspend fun TestScope.assertSubmitRejects(
        input: String,
        expected: String,
    ) {
        repository = FakeLabelRepository()
        toasts = FakeToastController()
        val viewModel = loaded()
        submitNew(viewModel, input)
        assertThat(repository.createCalls, "calls for \"$input\"").isEmpty()
        assertThat(viewModel.nameErrorText(), "error for \"$input\"").isEqualTo(expected)
    }

    private fun TestScope.assertSubmitSends(
        input: String,
        sent: String,
    ) {
        repository = FakeLabelRepository()
        toasts = FakeToastController()
        val viewModel = loaded()
        submitNew(viewModel, input)
        assertThat(repository.createCalls, "calls for \"$input\"").containsExactly(write(sent))
        assertThat((viewModel.state.value.dialog as? LabelDialog.Editor)?.nameError, "error for \"$input\"").isNull()
    }

    // tests.md: add-labels-ui C23
    @Test
    fun submitRejectsEmptyAndBlankNames() =
        runTest {
            assertSubmitRejects("", ENTER_A_NAME)
            assertSubmitRejects("   ", ENTER_A_NAME)
            assertSubmitRejects(" 　\n", ENTER_A_NAME)
        }

    // tests.md: add-labels-ui C23
    @Test
    fun submitCountsCodePointsUpToThirty() =
        runTest {
            assertSubmitSends("a".repeat(30), "a".repeat(30))
            assertSubmitRejects("a".repeat(31), tooLong(30))
            assertSubmitSends("  " + "a".repeat(30) + "  ", "a".repeat(30))
            assertSubmitSends("👍".repeat(30), "👍".repeat(30))
            assertSubmitRejects("👍".repeat(31), tooLong(30))
        }

    // tests.md: add-labels-ui C23
    @Test
    fun submitRejectsControlCharactersAndUnpairedSurrogates() =
        runTest {
            listOf("a\tb", "a\nb", "a\u0000b", "a\uD83D").forEach { assertSubmitRejects(it, INVALID_CHARACTER) }
        }

    // tests.md: add-labels-ui C24
    @Test
    fun afterTheFirstSubmitErrorsFollowTyping() =
        runTest {
            val viewModel = loaded(Label(Uuid.random(), "Bug", LabelColor.Red))
            submitNew(viewModel, "")
            assertThat(viewModel.nameErrorText()).isEqualTo(ENTER_A_NAME)

            act(viewModel, LabelsAction.NameChange("a"))
            assertThat(viewModel.editor.nameError).isNull()
            assertThat(viewModel.editor.canSubmit).isTrue()

            act(viewModel, LabelsAction.NameChange("bug"))
            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("bug"))
            assertThat(viewModel.editor.canSubmit).isFalse()

            act(viewModel, LabelsAction.NameChange("bugs"))
            assertThat(viewModel.editor.nameError).isNull()
            assertThat(repository.createCalls).isEmpty()
        }

    // tests.md: add-labels-ui C25
    @Test
    fun clashQuotesTheTrimmedTypedName() =
        runTest {
            val viewModel = loaded(Label(Uuid.random(), "Bug", LabelColor.Red))
            submitNew(viewModel, "  bug ")
            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("bug"))
            assertThat(repository.createCalls).isEmpty()
        }

    // tests.md: add-labels-ui C25
    @Test
    fun clashNormalizesBeforeFoldingAndQuotesTheComposedName() =
        runTest {
            val viewModel = loaded(Label(Uuid.random(), "café", LabelColor.Red))
            submitNew(viewModel, "  CAFÉ ")
            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("CAFÉ"))
            assertThat(repository.createCalls).isEmpty()
        }

    private fun TestScope.assertCreateWhileNotLoaded(viewModel: LabelsViewModel) {
        repository.returnCreate(Result.Success(bug))
        submitNew(viewModel, "bug")

        assertThat(repository.createCalls).containsExactly(write("bug"))
        assertThat(viewModel.state.value.dialog).isNull()
        // design.md §4: while `labels` is null the created label is held in createdWhileUnloaded.
        assertThat(viewModel.state.value.labels).isNull()
        assertThat(viewModel.state.value.createdWhileUnloaded).containsExactly(bug.ui())
    }

    // tests.md: add-labels-ui C26
    @Test
    fun createWhileTheFirstLoadRunsSkipsTheClashCheck() =
        runTest {
            repository.gateLabels(bug)
            assertCreateWhileNotLoaded(create())
        }

    // tests.md: add-labels-ui C26
    @Test
    fun createInTheLoadErrorStateSkipsTheClashCheck() =
        runTest {
            assertCreateWhileNotLoaded(failedLoad())
        }

    // tests.md: add-labels-ui C27
    @Test
    fun editingMayRecaseTheLabelItself() =
        runTest {
            val viewModel = loaded(api, bug)
            submitEdit(viewModel, bug, "BUG")
            assertThat(repository.updateCalls).containsExactly(write("BUG", LabelColor.Red, bug.id))
        }

    // tests.md: add-labels-ui C27
    @Test
    fun editingStillClashesWithOtherLabels() =
        runTest {
            val viewModel = loaded(api, bug)
            submitEdit(viewModel, bug, "API")
            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("API"))
            assertThat(repository.updateCalls).isEmpty()
        }

    private suspend fun TestScope.assertServerFieldError(
        error: LabelNameFieldError,
        expected: String,
        update: Boolean,
    ) {
        repository = FakeLabelRepository()
        toasts = FakeToastController()
        val viewModel = loaded(api)
        if (update) {
            repository.returnUpdate(Result.Error(LabelSaveError.InvalidName(error)))
            submitEdit(viewModel, api, "release")
        } else {
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(error)))
            submitNew(viewModel, "release")
        }
        val editor = viewModel.editor
        assertThat(editor.nameError?.english(), "$error update=$update").isEqualTo(expected)
        assertThat(editor.name).isEqualTo("release")
        assertThat(editor.isSaving).isFalse()
        assertThat(editor.canSubmit).isFalse()
        assertThat(toasts.messages).isEmpty()
    }

    // tests.md: add-labels-ui C28
    @Test
    fun serverFieldErrorsOnCreateShowTheFieldTexts() =
        runTest {
            assertServerFieldError(LabelNameFieldError.Required, ENTER_A_NAME, update = false)
            assertServerFieldError(LabelNameFieldError.TooLong(25), tooLong(25), update = false)
            assertServerFieldError(LabelNameFieldError.Invalid, INVALID_CHARACTER, update = false)
        }

    // tests.md: add-labels-ui C28
    @Test
    fun serverFieldErrorsOnUpdateShowTheFieldTexts() =
        runTest {
            assertServerFieldError(LabelNameFieldError.Required, ENTER_A_NAME, update = true)
            assertServerFieldError(LabelNameFieldError.TooLong(25), tooLong(25), update = true)
            assertServerFieldError(LabelNameFieldError.Invalid, INVALID_CHARACTER, update = true)
        }

    // tests.md: add-labels-ui C29
    @Test
    fun serverClashQuotesTheNormalizedTypedName() =
        runTest {
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))

            submitNew(viewModel, "  deploy ")

            assertThat(repository.createCalls).containsExactly(write("deploy"))
            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("deploy"))
            assertThat(toasts.messages).isEmpty()
        }

    private fun TestScope.assertServerClashReloads(
        update: Boolean,
        reloadSucceeds: Boolean,
    ) {
        val deploy = label("deploy")
        val viewModel = loaded(api, bug)
        if (reloadSucceeds) repository.returnLabels(api, deploy) else repository.failLabels()
        val states = mutableListOf<LabelsState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect { states += it } }
        val clash = Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed))
        if (update) {
            repository.returnUpdate(clash)
            submitEdit(viewModel, bug, "deploy")
        } else {
            repository.returnCreate(clash)
            submitNew(viewModel, "deploy")
        }

        assertThat(repository.labelsCalls).isEqualTo(2)
        assertThat(states.none { it.isLoading }, "isLoading stays false").isTrue()
        assertThat(viewModel.state.value.dialog).isNotNull().isInstanceOf<LabelDialog.Editor>()
        if (reloadSucceeds) {
            assertThat(
                viewModel.state.value.labels
                    .orEmpty(),
            ).contains(deploy.ui())
        } else {
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui(), bug.ui()))
            assertThat(viewModel.state.value.loadFailed).isFalse()
            assertThat(toasts.messages).isEmpty()
        }
    }

    // tests.md: add-labels-ui C30
    @Test
    fun serverClashOnCreateReloadsInTheBackground() =
        runTest {
            assertServerClashReloads(update = false, reloadSucceeds = true)
        }

    // tests.md: add-labels-ui C30
    @Test
    fun serverClashOnCreateWithAFailedReloadIsSilent() =
        runTest {
            assertServerClashReloads(update = false, reloadSucceeds = false)
        }

    // tests.md: add-labels-ui C30
    @Test
    fun serverClashOnUpdateReloadsInTheBackground() =
        runTest {
            assertServerClashReloads(update = true, reloadSucceeds = true)
        }

    // tests.md: add-labels-ui C30
    @Test
    fun serverClashOnUpdateWithAFailedReloadIsSilent() =
        runTest {
            assertServerClashReloads(update = true, reloadSucceeds = false)
        }

    private suspend fun TestScope.assertLostCreateWaits(
        createError: DataError.Network,
        reloadSucceeds: Boolean,
    ) {
        val deploy = label("deploy")
        val viewModel = loaded(api)
        repository.returnCreate(Result.Error(LabelSaveError.Network(createError)))
        val gate = if (reloadSucceeds) repository.gateLabels(api, deploy) else repository.gateLabelsFailure()

        submitNew(viewModel, "deploy")

        assertThat(viewModel.editor.isWaitingForReload).isTrue()
        assertThat(viewModel.editor.canSubmit).isFalse()
        assertThat(viewModel.editor.isSaving).isFalse()
        assertThat(toasts.texts()).containsExactly(CREATE_FAILED)

        gate.complete(Unit)
        advanceUntilIdle()
        assertThat(viewModel.editor.isWaitingForReload).isFalse()
        assertThat(viewModel.editor.canSubmit).isTrue()

        act(viewModel, LabelsAction.SubmitClick)
        if (reloadSucceeds) {
            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("deploy"))
            assertThat(repository.createCalls).hasSize(1)
        } else {
            assertThat(repository.createCalls).hasSize(2)
        }
    }

    // tests.md: add-labels-ui C31
    @Test
    fun lostCreateWithoutNetworkWaitsForTheReloadThatFindsIt() =
        runTest { assertLostCreateWaits(DataError.Network.NO_INTERNET, reloadSucceeds = true) }

    // tests.md: add-labels-ui C31
    @Test
    fun lostCreateWithoutNetworkWaitsForAFailedReload() =
        runTest { assertLostCreateWaits(DataError.Network.NO_INTERNET, reloadSucceeds = false) }

    // tests.md: add-labels-ui C31
    @Test
    fun createWithAServerErrorWaitsForTheReloadThatFindsIt() =
        runTest { assertLostCreateWaits(DataError.Network.SERVER_ERROR, reloadSucceeds = true) }

    // tests.md: add-labels-ui C31
    @Test
    fun createWithAServerErrorWaitsForAFailedReload() =
        runTest { assertLostCreateWaits(DataError.Network.SERVER_ERROR, reloadSucceeds = false) }

    // tests.md: add-labels-ui C32
    @Test
    fun createThatSurelyDidNotLandDoesNotWait() =
        runTest {
            val stored =
                setOf(
                    DataError.Network.NO_INTERNET,
                    DataError.Network.REQUEST_TIMEOUT,
                    DataError.Network.SERVER_ERROR,
                    DataError.Network.SERVICE_UNAVAILABLE,
                    DataError.Network.SERIALIZATION,
                    DataError.Network.UNKNOWN,
                )
            DataError.Network.entries.filterNot { it in stored }.forEach { error ->
                repository = FakeLabelRepository()
                toasts = FakeToastController()
                val viewModel = loaded(api)
                repository.returnCreate(Result.Error(LabelSaveError.Network(error)))

                submitNew(viewModel, "deploy")

                assertThat(repository.labelsCalls, "$error").isEqualTo(1)
                assertThat(viewModel.editor.isWaitingForReload, "$error").isFalse()
                assertThat(viewModel.editor.canSubmit, "$error").isTrue()
                assertThat(toasts.texts(), "$error").containsExactly(CREATE_FAILED)
            }
        }

    private fun TestScope.assertCreatePlaced(
        start: List<Label>,
        expected: List<Label>,
        created: Label,
    ) {
        val viewModel = loaded(*start.toTypedArray())
        repository.returnCreate(Result.Success(created))

        act(
            viewModel,
            LabelsAction.NewLabelClick,
            LabelsAction.NameChange("backend"),
            LabelsAction.ColorSelect(PaletteColor.Violet),
            LabelsAction.SubmitClick,
        )

        assertThat(repository.createCalls).containsExactly(write("backend", LabelColor.Violet))
        assertThat(viewModel.state.value.dialog).isNull()
        assertThat(viewModel.state.value.labels).isEqualTo(expected.ui())
        assertThat(viewModel.state.value.loadFailed).isFalse()
        assertThat(toasts.messages).isEmpty()
    }

    // tests.md: add-labels-ui C33
    @Test
    fun createdLabelIsPlacedAmongTheLoadedOnes() =
        runTest {
            val backend = Label(Uuid.random(), "backend", LabelColor.Violet)
            assertCreatePlaced(start = listOf(api, bug), expected = listOf(api, backend, bug), created = backend)
        }

    // tests.md: add-labels-ui C33
    @Test
    fun createdLabelReplacesTheEmptyState() =
        runTest {
            val backend = Label(Uuid.random(), "backend", LabelColor.Violet)
            assertCreatePlaced(start = emptyList(), expected = listOf(backend), created = backend)
        }

    // tests.md: add-labels-ui C34
    @Test
    fun editedLabelIsReplacedWithTheServersLabel() =
        runTest {
            val viewModel = loaded(api, bug)
            val orange = bug.copy(color = LabelColor.Orange)
            repository.returnUpdate(Result.Success(orange))

            act(
                viewModel,
                LabelsAction.EditClick(bug.id),
                LabelsAction.ColorSelect(PaletteColor.Orange),
                LabelsAction.SubmitClick,
            )

            assertThat(repository.updateCalls).containsExactly(write("bug", LabelColor.Orange, bug.id))
            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui(), orange.ui()))
            assertThat(toasts.messages).isEmpty()
        }

    private val cafe = Label(Uuid.random(), "café", LabelColor.Blue)

    private fun TestScope.assertEditCalls(
        label: Label,
        actions: List<LabelsAction>,
        calls: Int,
    ) {
        repository = FakeLabelRepository()
        val viewModel = loaded(api, bug, cafe)
        act(viewModel, LabelsAction.EditClick(label.id))
        act(viewModel, *actions.toTypedArray())
        act(viewModel, LabelsAction.SubmitClick)
        assertThat(repository.updateCalls, "$actions").hasSize(calls)
        if (calls == 0) assertThat(viewModel.state.value.dialog, "$actions").isNull()
    }

    // tests.md: add-labels-ui C35
    @Test
    fun unchangedEditSendsNothing() =
        runTest {
            assertEditCalls(bug, emptyList(), calls = 0)
            assertEditCalls(bug, listOf(LabelsAction.NameChange("bug ")), calls = 0)
            assertEditCalls(cafe, listOf(LabelsAction.NameChange("café")), calls = 0)
        }

    // tests.md: add-labels-ui C35
    @Test
    fun recaseOrRecolorIsAChange() =
        runTest {
            assertEditCalls(bug, listOf(LabelsAction.NameChange("Bug")), calls = 1)
            assertEditCalls(bug, listOf(LabelsAction.ColorSelect(PaletteColor.Orange)), calls = 1)
        }

    private val noInternet = Result.Error(LabelSaveError.Network(DataError.Network.NO_INTERNET))

    // tests.md: add-labels-ui C36
    @Test
    fun failedCreateKeepsTheDialog() =
        runTest {
            val viewModel = loaded(bug)
            repository.returnCreate(noInternet)

            submitNew(viewModel, "deploy")

            assertThat(viewModel.editor.name).isEqualTo("deploy")
            assertThat(viewModel.editor.isSaving).isFalse()
            assertThat(repository.createCalls).hasSize(1)
            assertOneErrorToast()
            assertThat(toasts.texts()).containsExactly(CREATE_FAILED)
        }

    // tests.md: add-labels-ui C36
    @Test
    fun failedEditKeepsTheDialogAndNamesTheCurrentLabel() =
        runTest {
            val viewModel = loaded(bug)
            repository.returnUpdate(noInternet)

            submitEdit(viewModel, bug, "defect")

            assertThat(viewModel.editor.name).isEqualTo("defect")
            assertThat(viewModel.editor.isSaving).isFalse()
            assertThat(repository.updateCalls).hasSize(1)
            assertOneErrorToast()
            assertThat(toasts.texts()).containsExactly(saveFailed("bug"))
        }

    // tests.md: add-labels-ui C36
    @Test
    fun failedDeleteKeepsTheDialog() =
        runTest {
            val viewModel = loaded(bug)
            repository.returnDelete(Result.Error(LabelSaveError.Network(DataError.Network.NO_INTERNET)))

            act(viewModel, LabelsAction.DeleteClick(bug.id), LabelsAction.ConfirmDeleteClick)

            assertThat(viewModel.state.value.dialog).isEqualTo(LabelDialog.Delete(bug.id, "bug", isDeleting = false))
            assertThat(repository.deleteCalls).hasSize(1)
            assertOneErrorToast()
            assertThat(toasts.texts()).containsExactly(deleteFailed("bug"))
        }

    // tests.md: add-labels-ui C37
    @Test
    fun updateNotFoundClosesRemovesAndNamesTheOriginal() =
        runTest {
            val viewModel = loaded(api, bug)
            repository.returnUpdate(Result.Error(LabelSaveError.NotFound))

            submitEdit(viewModel, bug, "defect")

            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui()))
            assertOneErrorToast()
            assertThat(toasts.texts()).containsExactly(noLongerExists("bug"))
        }

    private fun TestScope.assertDeleteRemoves(
        start: List<Label>,
        result: Result<Unit, LabelSaveError>,
    ) {
        repository = FakeLabelRepository()
        toasts = FakeToastController()
        val viewModel = loaded(*start.toTypedArray())
        repository.returnDelete(result)

        act(viewModel, LabelsAction.DeleteClick(bug.id), LabelsAction.ConfirmDeleteClick)

        assertThat(viewModel.state.value.dialog).isNull()
        assertThat(viewModel.state.value.labels).isEqualTo((start - bug).ui())
        assertThat(toasts.messages).isEmpty()
    }

    // tests.md: add-labels-ui C38
    @Test
    fun deleteSuccessRemovesTheRow() =
        runTest {
            assertDeleteRemoves(listOf(api, bug), Result.Success(Unit))
            assertDeleteRemoves(listOf(bug), Result.Success(Unit))
        }

    // tests.md: add-labels-ui C38
    @Test
    fun deleteNotFoundRemovesTheRowWithoutAToast() =
        runTest {
            assertDeleteRemoves(listOf(api, bug), Result.Error(LabelSaveError.NotFound))
            assertDeleteRemoves(listOf(bug), Result.Error(LabelSaveError.NotFound))
        }

    // tests.md: add-labels-ui C39
    @Test
    fun dismissingSendsNothing() =
        runTest {
            val viewModel = loaded(bug)

            act(viewModel, LabelsAction.DeleteClick(bug.id), LabelsAction.DismissDialog)
            assertThat(viewModel.state.value.dialog).isNull()

            act(viewModel, LabelsAction.EditClick(bug.id), LabelsAction.NameChange("x"), LabelsAction.DismissDialog)
            assertThat(viewModel.state.value.dialog).isNull()

            assertThat(repository.deleteCalls).isEmpty()
            assertThat(repository.updateCalls).isEmpty()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(bug.ui()))
        }

    // tests.md: add-labels-ui C40
    @Test
    fun runningCreateCanNotBeDismissed() =
        runTest {
            val viewModel = loaded(bug)
            val deploy = label("deploy")
            val gate = repository.gateCreate(Result.Success(deploy))

            submitNew(viewModel, "deploy")
            assertThat(viewModel.editor.isSaving).isTrue()
            assertThat(viewModel.editor.canSubmit).isFalse()
            act(viewModel, LabelsAction.DismissDialog)
            assertThat(viewModel.state.value.dialog).isNotNull().isInstanceOf<LabelDialog.Editor>()

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(bug.ui(), deploy.ui()))
        }

    // tests.md: add-labels-ui C40
    @Test
    fun runningUpdateCanNotBeDismissed() =
        runTest {
            val viewModel = loaded(bug)
            val defect = Label(bug.id, "defect", LabelColor.Red)
            val gate = repository.gateUpdate(Result.Success(defect))

            submitEdit(viewModel, bug, "defect")
            assertThat(viewModel.editor.isSaving).isTrue()
            assertThat(viewModel.editor.canSubmit).isFalse()
            act(viewModel, LabelsAction.DismissDialog)
            assertThat(viewModel.state.value.dialog).isNotNull().isInstanceOf<LabelDialog.Editor>()

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(defect.ui()))
        }

    // tests.md: add-labels-ui C40
    @Test
    fun runningDeleteCanNotBeDismissed() =
        runTest {
            val viewModel = loaded(bug)
            val gate = repository.gateDelete()

            act(viewModel, LabelsAction.DeleteClick(bug.id), LabelsAction.ConfirmDeleteClick)
            assertThat((viewModel.state.value.dialog as LabelDialog.Delete).isDeleting).isTrue()
            act(viewModel, LabelsAction.DismissDialog)
            assertThat(viewModel.state.value.dialog).isNotNull().isInstanceOf<LabelDialog.Delete>()

            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isEqualTo(emptyList())
        }

    // tests.md: add-labels-ui C41
    @Test
    fun failedEditDoesNotWaitForAReload() =
        runTest {
            val viewModel = loaded(bug)
            repository.returnUpdate(Result.Error(LabelSaveError.Network(DataError.Network.REQUEST_TIMEOUT)))

            submitEdit(viewModel, bug, "defect")

            assertThat(viewModel.editor.isWaitingForReload).isFalse()
            assertThat(viewModel.editor.canSubmit).isTrue()
        }

    // tests.md: add-labels-ui C59
    @Test
    fun loadedListsKeepTheRepositoryOrder() =
        runTest {
            val zeta = label("zeta")
            val viewModel = loaded(frontend, api)
            assertThat(
                viewModel.state.value.labels
                    ?.map { it.id },
            ).isEqualTo(listOf(frontend.id, api.id))

            repository.returnLabels(zeta, bug)
            act(viewModel, LabelsAction.Refresh)
            assertThat(
                viewModel.state.value.labels
                    ?.map { it.id },
            ).isEqualTo(listOf(zeta.id, bug.id))
        }

    // tests.md: add-labels-ui C60
    @Test
    fun refreshIsIgnoredDuringTheFirstLoad() =
        runTest {
            repository.gateLabels(api)
            val viewModel = create()

            act(viewModel, LabelsAction.Refresh)

            assertThat(repository.labelsCalls).isEqualTo(1)
            assertThat(viewModel.state.value.isRefreshing).isFalse()
        }

    // tests.md: add-labels-ui C60
    @Test
    fun retryIsIgnoredDuringTheFirstLoad() =
        runTest {
            repository.gateLabels(api)
            val viewModel = create()

            act(viewModel, LabelsAction.RetryClick)

            assertThat(repository.labelsCalls).isEqualTo(1)
        }

    // tests.md: add-labels-ui C60
    @Test
    fun retryAndRefreshAreIgnoredDuringARetry() =
        runTest {
            repository.failLabels()
            repository.gateLabels(api)
            val viewModel = create()

            act(viewModel, LabelsAction.RetryClick, LabelsAction.RetryClick, LabelsAction.Refresh)

            assertThat(repository.labelsCalls).isEqualTo(2)
        }

    // tests.md: add-labels-ui C60
    @Test
    fun refreshAndRetryAreIgnoredDuringARefresh() =
        runTest {
            val viewModel = loaded(api)
            repository.gateLabels(api)

            act(viewModel, LabelsAction.Refresh, LabelsAction.Refresh, LabelsAction.RetryClick)

            assertThat(repository.labelsCalls).isEqualTo(2)
            assertThat(viewModel.state.value.isLoading).isFalse()
        }

    // tests.md: add-labels-ui C61
    @Test
    fun refreshRunsDuringABackgroundReloadAndWins() =
        runTest {
            val deploy = label("deploy")
            val zeta = label("zeta")
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            val background = repository.gateLabels(api, deploy)
            val refresh = repository.gateLabels(api, deploy, zeta)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.Refresh)
            assertThat(viewModel.state.value.isRefreshing).isTrue()
            assertThat(repository.labelsCalls).isEqualTo(3)

            background.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.isRefreshing).isTrue()

            refresh.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, deploy, zeta).ui())
            assertThat(viewModel.state.value.isRefreshing).isFalse()
        }

    // tests.md: add-labels-ui C62
    @Test
    fun secondSubmitWhileCreatingIsIgnored() =
        runTest {
            val viewModel = loaded(api)
            repository.gateCreate(Result.Success(label("deploy")))

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.SubmitClick)

            assertThat(repository.createCalls).hasSize(1)
        }

    // tests.md: add-labels-ui C62
    @Test
    fun secondSubmitWhileUpdatingIsIgnored() =
        runTest {
            val viewModel = loaded(bug)
            repository.gateUpdate(Result.Success(Label(bug.id, "defect", LabelColor.Red)))

            submitEdit(viewModel, bug, "defect")
            act(viewModel, LabelsAction.SubmitClick)

            assertThat(repository.updateCalls).hasSize(1)
        }

    // tests.md: add-labels-ui C62
    @Test
    fun secondConfirmWhileDeletingIsIgnored() =
        runTest {
            val viewModel = loaded(bug)
            repository.gateDelete()

            act(
                viewModel,
                LabelsAction.DeleteClick(bug.id),
                LabelsAction.ConfirmDeleteClick,
                LabelsAction.ConfirmDeleteClick,
            )

            assertThat(repository.deleteCalls).hasSize(1)
        }

    // tests.md: add-labels-ui C62
    @Test
    fun submitWhileTheLostCreateReloadRunsIsIgnored() =
        runTest {
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.Network(DataError.Network.REQUEST_TIMEOUT)))
            repository.gateLabels(api)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.SubmitClick)

            assertThat(repository.createCalls).hasSize(1)
        }

    // tests.md: add-labels-ui C63
    @Test
    fun serverTooLongIsReplacedByTheLocalResult() =
        runTest {
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.TooLong(25))))
            submitNew(viewModel, "release")

            act(viewModel, LabelsAction.NameChange("releases"))

            assertThat(viewModel.editor.nameError).isNull()
        }

    // tests.md: add-labels-ui C63
    @Test
    fun serverClashIsReplacedByTheClashWithTheReloadedList() =
        runTest {
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            repository.returnLabels(api, label("deploys"))
            submitNew(viewModel, "deploy")

            act(viewModel, LabelsAction.NameChange("deploys"))

            assertThat(viewModel.nameErrorText()).isEqualTo(nameTaken("deploys"))
        }

    // tests.md: add-labels-ui C63
    @Test
    fun serverClashIsClearedWhileTheListIsNotLoaded() =
        runTest {
            val viewModel = failedLoad()
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            repository.failLabels()
            submitNew(viewModel, "deploy")

            act(viewModel, LabelsAction.NameChange("deploys"))

            assertThat(viewModel.editor.nameError).isNull()
        }

    // tests.md: add-labels-ui C63
    @Test
    fun serverInvalidIsReplacedByTheLocalRequiredError() =
        runTest {
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.Invalid)))
            submitNew(viewModel, "rel")

            act(viewModel, LabelsAction.NameChange(""))

            assertThat(viewModel.nameErrorText()).isEqualTo(ENTER_A_NAME)
        }

    // tests.md: add-labels-ui C65
    @Test
    fun updateSendsTheNormalizedName() =
        runTest {
            val viewModel = loaded(bug)

            submitEdit(viewModel, bug, "  défect ")

            assertThat(repository.updateCalls).containsExactly(write("défect", LabelColor.Red, bug.id))
        }

    // tests.md: add-labels-ui C66
    @Test
    fun lateBackgroundResultAfterANewerRefreshIsDropped() =
        runTest {
            val deploy = label("deploy")
            val zeta = label("zeta")
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            val background = repository.gateLabels(api, deploy)
            val refresh = repository.gateLabels(api, zeta)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.Refresh)
            refresh.complete(Unit)
            advanceUntilIdle()
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, zeta).ui())
            assertThat(viewModel.state.value.isRefreshing).isFalse()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C66
    @Test
    fun lateBackgroundResultAfterANewerRetryIsDropped() =
        runTest {
            val deploy = label("deploy")
            val viewModel = failedLoad()
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            val background = repository.gateLabels(deploy)
            val retry = repository.gateLabels(api)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.DismissDialog, LabelsAction.RetryClick)
            retry.complete(Unit)
            advanceUntilIdle()
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui()))
            assertThat(viewModel.state.value.loadFailed).isFalse()
            assertThat(viewModel.state.value.isLoading).isFalse()
        }

    // tests.md: add-labels-ui C66
    @Test
    fun droppedLostCreateReloadStillEndsTheWait() =
        runTest {
            val deploy = label("deploy")
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.Network(DataError.Network.REQUEST_TIMEOUT)))
            val background = repository.gateLabels(api, deploy)
            val refresh = repository.gateLabels(api)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.Refresh)
            refresh.complete(Unit)
            advanceUntilIdle()
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui()))
            assertThat(viewModel.editor.isWaitingForReload).isFalse()
            assertThat(viewModel.editor.canSubmit).isTrue()

            act(viewModel, LabelsAction.SubmitClick)
            assertThat(repository.createCalls).hasSize(2)
        }

    // tests.md: add-labels-ui C67
    @Test
    fun refreshOlderThanACreateKeepsTheCreatedLabel() =
        runTest {
            val deploy = label("deploy")
            val viewModel = loaded(api)
            val refresh = repository.gateLabels(api)
            repository.returnCreate(Result.Success(deploy))

            act(viewModel, LabelsAction.Refresh)
            submitNew(viewModel, "deploy")
            refresh.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, deploy).ui())
            assertThat(viewModel.state.value.isRefreshing).isFalse()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C67
    @Test
    fun refreshOlderThanADeleteKeepsTheLabelDeleted() =
        runTest {
            val viewModel = loaded(api, bug)
            val refresh = repository.gateLabels(api, bug)

            act(viewModel, LabelsAction.Refresh, LabelsAction.DeleteClick(bug.id), LabelsAction.ConfirmDeleteClick)
            refresh.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api.ui()))
        }

    // tests.md: add-labels-ui C67
    @Test
    fun backgroundReloadOlderThanACreateKeepsTheCreatedLabel() =
        runTest {
            val deploy = label("deploy")
            val deploys = label("deploys")
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            repository.returnCreate(Result.Success(deploys))
            val background = repository.gateLabels(api, deploy)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.NameChange("deploys"), LabelsAction.SubmitClick)
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, deploys).ui())
        }

    // tests.md: add-labels-ui C67
    @Test
    fun refreshOlderThanAnEditKeepsTheEditedLabel() =
        runTest {
            val defect = Label(bug.id, "defect", LabelColor.Orange)
            val viewModel = loaded(api, bug)
            val refresh = repository.gateLabels(api, bug)
            repository.returnUpdate(Result.Success(defect))

            act(
                viewModel,
                LabelsAction.Refresh,
                LabelsAction.EditClick(bug.id),
                LabelsAction.NameChange("defect"),
                LabelsAction.ColorSelect(PaletteColor.Orange),
                LabelsAction.SubmitClick,
            )
            refresh.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, defect).ui())
            assertThat(viewModel.state.value.isRefreshing).isFalse()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C67
    @Test
    fun backgroundReloadOlderThanARefreshAndACreateIsDropped() =
        runTest {
            val deploy = label("deploy")
            val deploys = label("deploys")
            val viewModel = loaded(api)
            repository.returnCreate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            repository.returnCreate(Result.Success(deploys))
            val background = repository.gateLabels(api, deploy)
            val refresh = repository.gateLabels(api)

            submitNew(viewModel, "deploy")
            act(viewModel, LabelsAction.Refresh, LabelsAction.NameChange("deploys"), LabelsAction.SubmitClick)
            refresh.complete(Unit)
            advanceUntilIdle()
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, deploys).ui())
            assertThat(viewModel.state.value.isRefreshing).isFalse()
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: add-labels-ui C67
    @Test
    fun backgroundReloadOlderThanARefreshAndAnEditIsDropped() =
        runTest {
            val defect = Label(bug.id, "defect", LabelColor.Orange)
            val viewModel = loaded(api, bug)
            repository.returnUpdate(Result.Error(LabelSaveError.InvalidName(LabelNameFieldError.AlreadyUsed)))
            repository.returnUpdate(Result.Success(defect))
            val background = repository.gateLabels(api, bug)
            val refresh = repository.gateLabels(api, bug)

            act(viewModel, LabelsAction.EditClick(bug.id), LabelsAction.NameChange("deploy"), LabelsAction.SubmitClick)
            act(
                viewModel,
                LabelsAction.Refresh,
                LabelsAction.NameChange("defect"),
                LabelsAction.ColorSelect(PaletteColor.Orange),
                LabelsAction.SubmitClick,
            )
            refresh.complete(Unit)
            advanceUntilIdle()
            background.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, defect).ui())
            assertThat(viewModel.state.value.isRefreshing).isFalse()
            assertThat(toasts.messages).isEmpty()
        }

    private val backendLabel = Label(Uuid.random(), "backend", LabelColor.Violet)

    private fun TestScope.assertCreatedWhileUnloaded(viewModel: LabelsViewModel) {
        repository.returnCreate(Result.Success(backendLabel))
        submitNew(viewModel, "backend")

        assertThat(viewModel.state.value.dialog).isNull()
        assertThat(viewModel.state.value.labels).isNull()
        assertThat(viewModel.state.value.createdWhileUnloaded).containsExactly(backendLabel.ui())
        assertThat(repository.labelsCalls).isEqualTo(2)
        assertThat(toasts.messages).isEmpty()
    }

    // tests.md: add-labels-ui C68
    @Test
    fun createFromTheLoadErrorShowsTheLabelUntilTheReloadSucceeds() =
        runTest {
            val viewModel = failedLoad()
            val reload = repository.gateLabels(api, backendLabel)
            assertCreatedWhileUnloaded(viewModel)

            reload.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isEqualTo(listOf(api, backendLabel).ui())
            assertThat(viewModel.state.value.createdWhileUnloaded).isEmpty()
            assertThat(viewModel.state.value.loadFailed).isFalse()
        }

    // tests.md: add-labels-ui C68
    @Test
    fun createFromTheLoadErrorKeepsTheLabelWhenTheReloadFails() =
        runTest {
            val viewModel = failedLoad()
            val reload = repository.gateLabelsFailure()
            assertCreatedWhileUnloaded(viewModel)

            reload.complete(Unit)
            advanceUntilIdle()

            assertThat(viewModel.state.value.labels).isNull()
            assertThat(viewModel.state.value.createdWhileUnloaded).containsExactly(backendLabel.ui())
            assertThat(toasts.messages).isEmpty()

            val upperBackend = Label(Uuid.random(), "BACKEND", LabelColor.Red)
            repository.returnCreate(Result.Success(upperBackend))
            submitNew(viewModel, "BACKEND")
            assertThat(repository.createCalls).containsExactly(write("backend", LabelColor.Red), write("BACKEND"))

            val zeta = Label(backendLabel.id, "zeta", LabelColor.Orange)
            repository.returnUpdate(Result.Success(zeta))
            act(viewModel, LabelsAction.EditClick(backendLabel.id))
            assertThat(viewModel.editor.editingId).isEqualTo<Uuid?>(backendLabel.id)
            assertThat(viewModel.editor.name).isEqualTo("backend")
            assertThat(viewModel.editor.color).isEqualTo(PaletteColor.Violet)

            act(
                viewModel,
                LabelsAction.NameChange("zeta"),
                LabelsAction.ColorSelect(PaletteColor.Orange),
                LabelsAction.SubmitClick,
            )
            assertThat(repository.updateCalls).containsExactly(write("zeta", LabelColor.Orange, backendLabel.id))
            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isNull()
            assertThat(viewModel.state.value.createdWhileUnloaded).containsExactly(upperBackend.ui(), zeta.ui())

            act(viewModel, LabelsAction.DeleteClick(upperBackend.id))
            assertThat(viewModel.state.value.dialog).isEqualTo(LabelDialog.Delete(upperBackend.id, "BACKEND"))

            act(viewModel, LabelsAction.ConfirmDeleteClick)
            assertThat(repository.deleteCalls).containsExactly(upperBackend.id)
            assertThat(viewModel.state.value.dialog).isNull()
            assertThat(viewModel.state.value.labels).isNull()
            assertThat(viewModel.state.value.createdWhileUnloaded).containsExactly(zeta.ui())
            assertThat(toasts.messages).isEmpty()
        }
}
