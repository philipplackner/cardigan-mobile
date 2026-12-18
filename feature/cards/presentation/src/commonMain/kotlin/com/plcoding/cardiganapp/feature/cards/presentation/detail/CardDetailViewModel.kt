package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_created
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_delete_failed
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_missing
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_save_failed
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_updated
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.label.sortedForCard
import com.plcoding.cardiganapp.core.domain.text.MultiLineTextError
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.text.normalizeText
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import com.plcoding.cardiganapp.core.presentation.toast.ToastType
import com.plcoding.cardiganapp.core.presentation.util.UiText
import com.plcoding.cardiganapp.feature.cards.domain.CardDeleteError
import com.plcoding.cardiganapp.feature.cards.domain.CardDetail
import com.plcoding.cardiganapp.feature.cards.domain.CardLoadError
import com.plcoding.cardiganapp.feature.cards.domain.CardRepository
import com.plcoding.cardiganapp.feature.cards.domain.CardSaveError
import com.plcoding.cardiganapp.feature.cards.domain.CardUpdate
import com.plcoding.cardiganapp.feature.cards.domain.validateCardDescription
import com.plcoding.cardiganapp.feature.cards.domain.validateCardTitle
import com.plcoding.cardiganapp.feature.cards.presentation.util.formatCardTime
import com.plcoding.cardiganapp.feature.cards.presentation.util.toCardUiText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.uuid.Uuid

/**
 * One card's detail: load, edit, validate, save, delete, the label picker's data and the leave
 * flow. The card ID comes from `savedStateHandle["cardId"]`; one instance serves one card.
 */
class CardDetailViewModel(
    private val cardRepository: CardRepository,
    private val labelSource: LabelSource,
    private val toastController: ToastController,
    private val clock: Clock,
    private val timeZone: TimeZone,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val cardIdText: String = requireNotNull(savedStateHandle.get<String>(ARG_CARD_ID))
    private val cardId: Uuid = Uuid.parse(cardIdText)

    private val _state = MutableStateFlow(CardDetailState())
    val state: StateFlow<CardDetailState> = _state.asStateFlow()

    private val _events = Channel<CardDetailEvent>(Channel.BUFFERED)
    val events: Flow<CardDetailEvent> = _events.receiveAsFlow()

    private var content: CardContent = CardContent.Loading
    private var loaded: CardDetail? = null
    private var title = ""
    private var description = ""
    private var draftLabels: List<Label> = emptyList()
    private var showErrors = false
    private var serverTitleError: NameError? = null
    private var serverDescriptionError: MultiLineTextError? = null
    private var isSaving = false
    private var dialog: CardDialog? = null
    private var leaveTarget: LeaveTarget? = null

    private var isPickerOpen = false
    private var pickerQuery = ""
    private var cachedLabels: List<Label>? = null
    private var runningLabelLoads = 0
    private var labelLoadFailed = false

    init {
        if (savedStateHandle.get<String>(KEY_DRAFT_CARD_ID).let { it != null && it != cardIdText }) removeDraft()
        load()
    }

    fun onAction(action: CardDetailAction) {
        when (action) {
            is CardDetailAction.TitleChange -> changeTitle(action.value)
            is CardDetailAction.DescriptionChange -> changeDescription(action.value)
            CardDetailAction.SaveClick -> save()
            CardDetailAction.CloseClick -> close()
            CardDetailAction.RequestLeave -> requestLeave()
            CardDetailAction.DiscardConfirm -> confirmDiscard()
            CardDetailAction.DiscardDismiss -> dismissDiscard()
            CardDetailAction.DeleteClick -> openDelete()
            CardDetailAction.DeleteConfirm -> delete()
            CardDetailAction.DeleteDismiss -> dismissDelete()
            CardDetailAction.RetryLoad -> retryLoad()
            CardDetailAction.EditLabelsClick -> openPicker()
            is CardDetailAction.PickerQueryChange -> changeQuery(action.value)
            is CardDetailAction.PickerToggle -> toggleLabel(action.labelId)
            CardDetailAction.PickerClose -> closePicker()
            CardDetailAction.PickerRetry -> retryLabels()
            CardDetailAction.ManageLabelsClick -> openLabels()
        }
    }

    private val isLoaded: Boolean get() = content == CardContent.Loaded

    private val isDeleting: Boolean get() = (dialog as? CardDialog.Delete)?.isDeleting == true

    private val isBusy: Boolean get() = isSaving || isDeleting

    private fun load() {
        viewModelScope.launch {
            when (val result = cardRepository.loadCard(cardId)) {
                is Result.Success -> {
                    applyLoaded(result.data)
                }

                is Result.Error -> {
                    when (result.error) {
                        CardLoadError.NotFound -> {
                            reportMissing()
                        }

                        is CardLoadError.Failed -> {
                            content = CardContent.LoadFailed
                            publish()
                        }
                    }
                }
            }
        }
    }

    private fun retryLoad() {
        if (content != CardContent.LoadFailed) return
        content = CardContent.Loading
        publish()
        load()
    }

    private fun applyLoaded(card: CardDetail) {
        loaded = card
        title = card.title
        description = card.description
        draftLabels = card.labels
        restoreDraft()
        content = CardContent.Loaded
        formChanged()
    }

    private fun reportMissing() {
        toastController.show(ToastMessage(UiText.Resource(Res.string.card_detail_missing), ToastType.Error))
        _events.trySend(CardDetailEvent.CardMissing(cardIdText))
    }

    private fun changeTitle(value: String) {
        if (!isLoaded || isSaving) return
        title = value
        serverTitleError = null
        formChanged()
    }

    private fun changeDescription(value: String) {
        if (!isLoaded || isSaving) return
        description = value
        serverDescriptionError = null
        formChanged()
    }

    private fun isChanged(): Boolean {
        val card = loaded ?: return false
        return normalizeText(title) != card.title ||
            normalizeText(description, multiLine = true) != card.description ||
            draftLabels.map { it.id }.toSet() !=
            card.labels
                .map { it.id }
                .toSet()
    }

    private fun titleError(): UiText? =
        serverTitleError?.toCardUiText() ?: if (showErrors) validateCardTitle(title)?.toCardUiText() else null

    private fun descriptionError(): UiText? =
        serverDescriptionError?.toCardUiText()
            ?: if (showErrors) validateCardDescription(description)?.toCardUiText() else null

    private fun save() {
        if (!isLoaded || isBusy) return
        showErrors = true
        publish()
        if (titleError() != null || descriptionError() != null) return
        if (!isChanged()) {
            _events.trySend(CardDetailEvent.Close)
            return
        }
        isSaving = true
        isPickerOpen = false
        publish()
        val update =
            CardUpdate(
                title = normalizeText(title),
                description = normalizeText(description, multiLine = true),
                labelIds = draftLabels.map { it.id }.toSet(),
            )
        viewModelScope.launch {
            val result = cardRepository.updateCard(cardId, update)
            isSaving = false
            when (result) {
                is Result.Success -> {
                    loaded = result.data
                    removeDraft()
                    publish()
                    _events.trySend(CardDetailEvent.Close)
                }

                is Result.Error -> {
                    handleSaveError(result.error)
                }
            }
        }
    }

    private fun handleSaveError(error: CardSaveError) {
        when (error) {
            CardSaveError.NotFound -> {
                publish()
                reportMissing()
            }

            is CardSaveError.InvalidFields -> {
                serverTitleError = error.title
                serverDescriptionError = error.description
                publish()
                if (error.hasUnknownRule) showSaveFailed()
            }

            is CardSaveError.Failed -> {
                publish()
                showSaveFailed()
            }
        }
    }

    private fun showSaveFailed() {
        val displayId = loaded?.displayId.orEmpty()
        toastController.show(
            ToastMessage(UiText.Resource(Res.string.card_detail_save_failed, arrayOf(displayId)), ToastType.Error),
        )
    }

    private fun close() {
        if (!isLoaded) {
            _events.trySend(CardDetailEvent.Close)
            return
        }
        if (isBusy) return
        when {
            isPickerOpen -> {
                isPickerOpen = false
                publish()
            }

            dialog != null -> {
                dialog = null
                leaveTarget = null
                publish()
            }

            else -> {
                leave(LeaveTarget.Close)
            }
        }
    }

    private fun requestLeave() {
        if (!isLoaded) {
            _events.trySend(CardDetailEvent.LeaveAllowed)
            return
        }
        if (isBusy) return
        isPickerOpen = false
        dialog = null
        leave(LeaveTarget.Host)
    }

    private fun leave(target: LeaveTarget) {
        if (isChanged()) {
            dialog = CardDialog.Discard
            leaveTarget = target
            publish()
        } else {
            dialog = null
            leaveTarget = null
            publish()
            _events.trySend(target.event)
        }
    }

    private fun confirmDiscard() {
        if (dialog != CardDialog.Discard) return
        val target = leaveTarget ?: LeaveTarget.Close
        dialog = null
        leaveTarget = null
        publish()
        _events.trySend(target.event)
    }

    private fun dismissDiscard() {
        if (dialog != CardDialog.Discard) return
        dialog = null
        leaveTarget = null
        publish()
    }

    private fun openDelete() {
        val card = loaded
        if (!isLoaded || card == null || isBusy) return
        isPickerOpen = false
        dialog = CardDialog.Delete(title = card.title)
        publish()
    }

    private fun delete() {
        val current = dialog as? CardDialog.Delete ?: return
        if (current.isDeleting) return
        dialog = current.copy(isDeleting = true)
        publish()
        viewModelScope.launch {
            val result = cardRepository.deleteCard(cardId)
            val failed = result is Result.Error && result.error is CardDeleteError.Failed
            if (failed) {
                dialog = current.copy(isDeleting = false)
                publish()
                val displayId = loaded?.displayId.orEmpty()
                toastController.show(
                    ToastMessage(
                        UiText.Resource(Res.string.card_detail_delete_failed, arrayOf(displayId)),
                        ToastType.Error,
                    ),
                )
            } else {
                removeDraft()
                _events.trySend(CardDetailEvent.CardDeleted(cardIdText))
            }
        }
    }

    private fun dismissDelete() {
        val current = dialog as? CardDialog.Delete ?: return
        if (current.isDeleting) return
        dialog = null
        publish()
    }

    private fun openPicker() {
        if (!isLoaded || isBusy) return
        isPickerOpen = true
        pickerQuery = ""
        publish()
        loadLabels()
    }

    private fun retryLabels() {
        if (!isPickerOpen) return
        loadLabels()
    }

    private fun loadLabels() {
        runningLabelLoads++
        publish()
        viewModelScope.launch {
            val result = labelSource.labels()
            runningLabelLoads--
            when (result) {
                is Result.Success -> {
                    val labels = result.data.sortedForCard()
                    cachedLabels = labels
                    labelLoadFailed = false
                    val ids = labels.map { it.id }.toSet()
                    draftLabels = draftLabels.filter { it.id in ids }
                    formChanged()
                }

                is Result.Error -> {
                    labelLoadFailed = true
                    publish()
                }
            }
        }
    }

    private fun changeQuery(value: String) {
        if (!isPickerOpen) return
        pickerQuery = value
        publish()
    }

    private fun toggleLabel(labelId: Uuid) {
        if (!isPickerOpen || isSaving) return
        draftLabels =
            if (draftLabels.any { it.id == labelId }) {
                draftLabels.filterNot { it.id == labelId }
            } else {
                val label = cachedLabels?.firstOrNull { it.id == labelId } ?: return
                draftLabels + label
            }
        formChanged()
    }

    private fun closePicker() {
        if (!isPickerOpen) return
        isPickerOpen = false
        publish()
    }

    private fun openLabels() {
        isPickerOpen = false
        dialog = null
        leaveTarget = null
        publish()
        _events.trySend(CardDetailEvent.OpenLabels)
    }

    private fun formChanged() {
        if (isLoaded) saveDraft()
        publish()
    }

    private fun publish() {
        val card = loaded
        val now = clock.now()
        _state.value =
            CardDetailState(
                content = content,
                displayId = card?.displayId.orEmpty(),
                columnName = card?.columnName.orEmpty(),
                boardName = card?.boardName.orEmpty(),
                createdText =
                    card?.let {
                        UiText.Resource(
                            Res.string.card_detail_created,
                            arrayOf(formatCardTime(it.createdAt, now, timeZone)),
                        )
                    },
                updatedText =
                    card?.let {
                        UiText.Resource(
                            Res.string.card_detail_updated,
                            arrayOf(formatCardTime(it.updatedAt, now, timeZone)),
                        )
                    },
                title = title,
                description = description,
                labels = draftLabels.sortedForCard().map { it.toUi() },
                titleError = if (isLoaded) titleError() else null,
                descriptionError = if (isLoaded) descriptionError() else null,
                isChanged = isChanged(),
                isSaving = isSaving,
                dialog = dialog,
                picker = if (isPickerOpen) pickerState() else null,
            )
    }

    private fun pickerState(): LabelPickerState {
        val cache = cachedLabels
        val selected = draftLabels.map { it.id }.toSet()
        val status =
            when {
                cache != null -> PickerStatus.Ready
                runningLabelLoads > 0 -> PickerStatus.Loading
                labelLoadFailed -> PickerStatus.Failed
                else -> PickerStatus.Loading
            }
        return LabelPickerState(
            query = pickerQuery,
            status = status,
            options = cache.orEmpty().map { LabelOptionUi(it.toUi(), it.id in selected) },
        )
    }

    private fun saveDraft() {
        if (!isChanged()) {
            removeDraft()
            return
        }
        savedStateHandle[KEY_DRAFT_CARD_ID] = cardIdText
        savedStateHandle[KEY_DRAFT_TITLE] = title
        savedStateHandle[KEY_DRAFT_DESCRIPTION] = description
        savedStateHandle[KEY_DRAFT_LABELS] =
            draftJson.encodeToString(draftLabels.map { DraftLabel(it.id.toString(), it.name, it.color.name) })
    }

    private fun restoreDraft() {
        if (savedStateHandle.get<String>(KEY_DRAFT_CARD_ID) != cardIdText) return
        savedStateHandle.get<String>(KEY_DRAFT_TITLE)?.let { title = it }
        savedStateHandle.get<String>(KEY_DRAFT_DESCRIPTION)?.let { description = it }
        savedStateHandle.get<String>(KEY_DRAFT_LABELS)?.let { json ->
            decodeDraftLabels(json)
                ?.mapNotNull { it.toLabel() }
                ?.let { draftLabels = it }
        }
    }

    private fun decodeDraftLabels(json: String): List<DraftLabel>? =
        try {
            draftJson.decodeFromString<List<DraftLabel>>(json)
        } catch (ignored: SerializationException) {
            null
        } catch (ignored: IllegalArgumentException) {
            null
        }

    private fun removeDraft() {
        DRAFT_KEYS.forEach { savedStateHandle.remove<Any?>(it) }
    }

    private enum class LeaveTarget(
        val event: CardDetailEvent,
    ) {
        Close(CardDetailEvent.Close),
        Host(CardDetailEvent.LeaveAllowed),
    }

    @Serializable
    private data class DraftLabel(
        val id: String,
        val name: String,
        val color: String,
    ) {
        fun toLabel(): Label? {
            val uuid = Uuid.parseOrNull(id) ?: return null
            val labelColor = LabelColor.entries.firstOrNull { it.name == color } ?: return null
            return Label(uuid, name, labelColor)
        }
    }

    private companion object {
        const val ARG_CARD_ID = "cardId"
        const val KEY_DRAFT_CARD_ID = "draftCardId"
        const val KEY_DRAFT_TITLE = "draftTitle"
        const val KEY_DRAFT_DESCRIPTION = "draftDescription"
        const val KEY_DRAFT_LABELS = "draftLabels"
        val DRAFT_KEYS = listOf(KEY_DRAFT_CARD_ID, KEY_DRAFT_TITLE, KEY_DRAFT_DESCRIPTION, KEY_DRAFT_LABELS)
        val draftJson = Json { ignoreUnknownKeys = true }
    }
}

private fun Label.toUi() = LabelUi(id, name, color)
