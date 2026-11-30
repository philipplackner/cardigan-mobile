package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cardiganapp.feature.labels.presentation.generated.resources.Res
import cardiganapp.feature.labels.presentation.generated.resources.labels_create_failed
import cardiganapp.feature.labels.presentation.generated.resources.labels_delete_failed
import cardiganapp.feature.labels.presentation.generated.resources.labels_name_taken
import cardiganapp.feature.labels.presentation.generated.resources.labels_no_longer_exists
import cardiganapp.feature.labels.presentation.generated.resources.labels_refresh_failed
import cardiganapp.feature.labels.presentation.generated.resources.labels_save_failed
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.text.normalizeText
import com.plcoding.cardiganapp.core.domain.text.validateName
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.text.toUiText
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.feature.labels.domain.LabelNameFieldError
import com.plcoding.cardiganapp.feature.labels.domain.LabelNameRules
import com.plcoding.cardiganapp.feature.labels.domain.LabelPlacement
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import com.plcoding.cardiganapp.feature.labels.domain.findNameClash
import com.plcoding.cardiganapp.feature.labels.domain.mayHaveBeenStored
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

/**
 * Owns the Labels page: the list, refresh and the New, Edit and Delete label dialogs.
 *
 * Loads are ordered by a generation counter. A retry, a refresh and every successful write advance
 * it; a load result is applied only while the generation is still the one the load started with, so
 * the list never goes back to data fetched before a newer refresh, retry or write (D22).
 */
class LabelsViewModel(
    private val repository: LabelRepository,
    private val toastController: ToastController,
) : ViewModel() {
    private val _state = MutableStateFlow(LabelsState())
    val state: StateFlow<LabelsState> = _state.asStateFlow()

    private var generation = 0
    private var isForegroundLoadRunning = false
    private var hasSubmitted = false

    init {
        startForegroundLoad(LoadKind.First)
    }

    fun onAction(action: LabelsAction) {
        when (action) {
            LabelsAction.RetryClick -> retry()
            LabelsAction.Refresh -> refresh()
            LabelsAction.NewLabelClick -> openEditor(LabelDialog.Editor(editingId = null, name = "", color = PaletteColor.Red))
            is LabelsAction.EditClick -> findLabel(action.id)?.let { openEditor(LabelDialog.Editor(it.id, it.name, it.color)) }
            is LabelsAction.DeleteClick -> findLabel(action.id)?.let { openDialog(LabelDialog.Delete(it.id, it.name)) }
            is LabelsAction.NameChange -> changeName(action.name)
            is LabelsAction.ColorSelect -> updateEditor { if (it.isSaving) it else it.copy(color = action.color) }
            LabelsAction.SubmitClick -> submit()
            LabelsAction.ConfirmDeleteClick -> confirmDelete()
            LabelsAction.DismissDialog -> dismissDialog()
        }
    }

    private enum class LoadKind { First, Retry, Refresh }

    private fun retry() {
        if (isForegroundLoadRunning) return
        _state.update { it.copy(isLoading = true, loadFailed = false) }
        startForegroundLoad(LoadKind.Retry)
    }

    private fun refresh() {
        if (isForegroundLoadRunning) return
        _state.update { it.copy(isRefreshing = true) }
        startForegroundLoad(LoadKind.Refresh)
    }

    private fun startForegroundLoad(kind: LoadKind) {
        isForegroundLoadRunning = true
        if (kind != LoadKind.First) generation++
        val startedAt = generation
        viewModelScope.launch {
            val result = repository.labels()
            isForegroundLoadRunning = false
            val isCurrent = startedAt == generation
            if (isCurrent && result is Result.Success) {
                _state.update { it.withLoaded(result.data).copy(isLoading = false, isRefreshing = false) }
                return@launch
            }
            when (kind) {
                LoadKind.First, LoadKind.Retry -> {
                    // A failed load is shown even when a write made it stale: the list is still unknown.
                    _state.update {
                        it.copy(isLoading = false, loadFailed = it.loadFailed || (result is Result.Error && it.labels == null))
                    }
                }

                LoadKind.Refresh -> {
                    _state.update { it.copy(isRefreshing = false) }
                    if (isCurrent) toastController.show(errorToast(UiText.Resource(Res.string.labels_refresh_failed)))
                }
            }
        }
    }

    /** Reloads without a loading state. [endsWait] clears the editor's wait after a lost create either way. */
    private fun startBackgroundReload(endsWait: Boolean = false) {
        val startedAt = generation
        viewModelScope.launch {
            val result = repository.labels()
            _state.update { current ->
                val loaded =
                    if (startedAt == generation && result is Result.Success) current.withLoaded(result.data) else current
                val dialog = loaded.dialog
                if (endsWait && dialog is LabelDialog.Editor && dialog.isWaitingForReload) {
                    loaded.copy(dialog = dialog.copy(isWaitingForReload = false))
                } else {
                    loaded
                }
            }
        }
    }

    private fun LabelsState.withLoaded(labels: List<Label>): LabelsState =
        copy(labels = labels.map { it.toUi() }, createdWhileUnloaded = emptyList(), loadFailed = false)

    private fun openEditor(editor: LabelDialog.Editor) {
        hasSubmitted = false
        openDialog(editor)
    }

    private fun openDialog(dialog: LabelDialog) {
        _state.update { it.copy(dialog = dialog) }
    }

    private fun dismissDialog() {
        when (val dialog = _state.value.dialog) {
            is LabelDialog.Editor -> if (dialog.isSaving) return
            is LabelDialog.Delete -> if (dialog.isDeleting) return
            null -> return
        }
        _state.update { it.copy(dialog = null) }
    }

    private fun changeName(name: String) {
        updateEditor { editor ->
            if (editor.isSaving) {
                editor
            } else {
                editor.copy(name = name, nameError = if (hasSubmitted) validate(name, editor.editingId) else null)
            }
        }
    }

    private fun validate(
        name: String,
        editingId: Uuid?,
    ): UiText? {
        val normalized = normalizeText(name)
        validateName(normalized, LabelNameRules.MAX_LENGTH)?.let { return it.toUiText() }
        val labels = _state.value.labels ?: return null
        return findNameClash(labels.map { it.toDomain() }, normalized, editingId)?.let { nameTaken(normalized) }
    }

    private fun submit() {
        val editor = _state.value.dialog as? LabelDialog.Editor ?: return
        if (editor.isSaving || editor.isWaitingForReload) return
        hasSubmitted = true
        val error = validate(editor.name, editor.editingId)
        if (error != null) {
            updateEditor { it.copy(nameError = error) }
            return
        }
        val name = normalizeText(editor.name)
        val editingId = editor.editingId
        if (editingId == null) {
            create(name, editor.color)
            return
        }
        val original = findLabel(editingId)
        if (original == null || (original.name == name && original.color == editor.color)) {
            _state.update { it.copy(dialog = null) }
            return
        }
        update(original, name, editor.color)
    }

    private fun create(
        name: String,
        color: PaletteColor,
    ) {
        updateEditor { it.copy(isSaving = true, nameError = null) }
        viewModelScope.launch {
            when (val result = repository.createLabel(name, color.toDomain())) {
                is Result.Success -> {
                    generation++
                    val wasUnloaded = _state.value.labels == null
                    _state.update { state ->
                        if (state.labels != null) {
                            state.copy(labels = state.labels.place(result.data), dialog = null)
                        } else {
                            state.copy(createdWhileUnloaded = state.createdWhileUnloaded.place(result.data), dialog = null)
                        }
                    }
                    if (wasUnloaded) startBackgroundReload()
                }

                is Result.Error -> {
                    onCreateFailed(result.error, name)
                }
            }
        }
    }

    private fun onCreateFailed(
        error: LabelSaveError,
        name: String,
    ) {
        if (error is LabelSaveError.InvalidName) {
            onInvalidName(error.error, name)
            return
        }
        toastController.show(errorToast(UiText.Resource(Res.string.labels_create_failed)))
        val waits = error.mayHaveBeenStored()
        updateEditor { it.copy(isSaving = false, isWaitingForReload = waits) }
        if (waits) startBackgroundReload(endsWait = true)
    }

    private fun update(
        original: LabelUi,
        name: String,
        color: PaletteColor,
    ) {
        updateEditor { it.copy(isSaving = true, nameError = null) }
        viewModelScope.launch {
            when (val result = repository.updateLabel(original.id, name, color.toDomain())) {
                is Result.Success -> {
                    generation++
                    _state.update { state -> state.replacing(result.data.toUi()).copy(dialog = null) }
                }

                is Result.Error -> {
                    when (val error = result.error) {
                        is LabelSaveError.InvalidName -> {
                            onInvalidName(error.error, name)
                        }

                        LabelSaveError.NotFound -> {
                            _state.update { it.removing(original.id).copy(dialog = null) }
                            toastController.show(
                                errorToast(UiText.Resource(Res.string.labels_no_longer_exists, arrayOf(original.name))),
                            )
                        }

                        is LabelSaveError.Network -> {
                            updateEditor { it.copy(isSaving = false) }
                            toastController.show(
                                errorToast(UiText.Resource(Res.string.labels_save_failed, arrayOf(original.name))),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun onInvalidName(
        error: LabelNameFieldError,
        name: String,
    ) {
        updateEditor { it.copy(isSaving = false, nameError = error.toUiText(name)) }
        if (error == LabelNameFieldError.AlreadyUsed) startBackgroundReload()
    }

    private fun confirmDelete() {
        val dialog = _state.value.dialog as? LabelDialog.Delete ?: return
        if (dialog.isDeleting) return
        _state.update { it.copy(dialog = dialog.copy(isDeleting = true)) }
        viewModelScope.launch {
            val result = repository.deleteLabel(dialog.id)
            if (result is Result.Error && result.error != LabelSaveError.NotFound) {
                _state.update { it.copy(dialog = dialog.copy(isDeleting = false)) }
                toastController.show(errorToast(UiText.Resource(Res.string.labels_delete_failed, arrayOf(dialog.name))))
                return@launch
            }
            generation++
            _state.update { it.removing(dialog.id).copy(dialog = null) }
        }
    }

    private fun findLabel(id: Uuid): LabelUi? {
        val state = _state.value
        return state.labels?.firstOrNull { it.id == id } ?: state.createdWhileUnloaded.firstOrNull { it.id == id }
    }

    private inline fun updateEditor(crossinline transform: (LabelDialog.Editor) -> LabelDialog.Editor) {
        _state.update { state ->
            val editor = state.dialog as? LabelDialog.Editor ?: return@update state
            state.copy(dialog = transform(editor))
        }
    }

    private fun LabelsState.replacing(label: LabelUi): LabelsState =
        copy(
            labels = labels?.let { list -> if (list.any { it.id == label.id }) list.place(label, replace = true) else list },
            createdWhileUnloaded =
                if (createdWhileUnloaded.any { it.id == label.id }) {
                    createdWhileUnloaded.place(label, replace = true)
                } else {
                    createdWhileUnloaded
                },
        )

    private fun LabelsState.removing(id: Uuid): LabelsState =
        copy(
            labels = labels?.filterNot { it.id == id },
            createdWhileUnloaded = createdWhileUnloaded.filterNot { it.id == id },
        )

    private fun List<LabelUi>.place(label: Label): List<LabelUi> = place(label.toUi(), replace = false)

    private fun List<LabelUi>.place(
        label: LabelUi,
        replace: Boolean,
    ): List<LabelUi> {
        val domain = map { it.toDomain() }
        val placed =
            if (replace) LabelPlacement.replace(domain, label.toDomain()) else LabelPlacement.insert(domain, label.toDomain())
        return placed.map { it.toUi() }
    }
}

private fun Label.toUi(): LabelUi = LabelUi(id, name, color.toPalette())

private fun LabelUi.toDomain(): Label = Label(id, name, color.toDomain())

private fun nameTaken(name: String): UiText = UiText.Resource(Res.string.labels_name_taken, arrayOf(name))

private fun LabelNameFieldError.toUiText(name: String): UiText =
    when (this) {
        LabelNameFieldError.Required -> NameError.Required.toUiText()
        is LabelNameFieldError.TooLong -> NameError.TooLong(max).toUiText()
        LabelNameFieldError.Invalid -> NameError.InvalidCharacter.toUiText()
        LabelNameFieldError.AlreadyUsed -> nameTaken(name)
    }

private fun errorToast(text: UiText): ToastMessage = ToastMessage(text, ToastType.Error)
