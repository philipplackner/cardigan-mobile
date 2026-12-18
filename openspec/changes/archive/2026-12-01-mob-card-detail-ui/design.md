# Design

## Context

See proposal.md for the why, decisions.md for every settled choice and `specs/card-detail/spec.md` for the behavior. Relevant current state:

- `feature/cards/{domain,data,presentation}` hold only build files. The presentation module applies `convention.cmp.feature` (Koin, navigation-compose, lifecycle, savedstate); data has Ktor and Koin.
- `:core:domain` has `Label`, `LabelColor`, `LabelSource`, `List<Label>.sortedForCard()`, `Result`/`EmptyResult`, `DataError.Network`, and the text rules in `text/TextRules.kt` (`normalizeText`, `codePointLength`, `hasInvalidCharacter`, `validateName`, `NameError`). There is no multi-line validator.
- `:core:presentation` has `UiText`, `ObserveAsEvents`, `ToastController` / `ToastMessage` / `ToastType`, and `NameError.toUiText()` (board/column/label copy, "Enter a name.").
- `:core:designsystem` has `Panel` (`cardId`, `columnText`, `onCloseClick`, `closeContentDescription`, `footer`, `body`), `CardiganDialog`, `CardiganButton` (`isLoading`, `ButtonStyle.Primary/Secondary/Danger/DangerGhost`), `TextArea`, `Field`, `ErrorMessage`, `LabelChip`, `Skeleton`, `EmptyState`, `CenteredAppBar`, `BottomSheet`, `Popover`, `LocalWindowClass` / `WindowClass`, and `AppTheme.width.panelTablet` (420 dp) / `panelDesktop` (452 dp).
- `LabelSource` is bound to `NotConnectedLabelSource` in `boardsDataModule` today; `mob-labels-ui` replaces that binding. `Clock` and `TimeZone` are bound in `boardsPresentationModule`.
- The stateless label picker comes from `mob-labels-ui` (the change `add-labels-ui`, merged) in `:core:designsystem`, on design-system types: `LabelPickerContent(options, selectedIds, query, loadState, onQueryChange, onToggle, onRetry, onDismiss, onManageLabels, onGoToLabels, modifier)` in `components/labelpicker/`, with `LabelPickerOption`, `LabelPickerLoadState` and `LabelPickerTestTags`. It is content only, without a container: the host shows it in its own `BottomSheet` (Phone) or `Popover` (Tablet, Desktop), as the `label-picker` spec requires.

## Goals / Non-Goals

**Goals:**
- One ViewModel owns the whole card detail: load, form, validation, save, delete, dialogs, picker data and the leave flow, so all behavior is testable without UI.
- A Root that a host can place as a phone route or a wide-window overlay without changes (`mob-cards-connect`).

**Non-Goals:**
- Registering a destination in `AppNavHost` or changing the board view. `onCardClick` stays a TODO.
- HTTP data sources, DTOs, ProblemDetail code mapping.
- Building the label picker component.

## Decisions

### Module and package layout

```
:core:domain                 text/      MultiLineTextError, validateMultiLineText()
:feature:cards:domain        CardDetail, CardUpdate, CardRepository, CardLoadError, CardSaveError,
                             CardDeleteError, CardRules (limits + validateCardTitle/validateCardDescription)
:feature:cards:data          NotConnectedCardRepository, di/cardsDataModule
:feature:cards:presentation  detail/    CardDetailViewModel, CardDetailState/Action/Event, CardDetailRoot,
                                        CardDetailScreen (phone + panel), dialogs, label field
                             detail/    CardDetailLeaveHandle, rememberCardDetailLeaveHandle()
                             util/      formatCardTime()
                             di/        cardsPresentationModule
:composeApp                  loads cardsDataModule + cardsPresentationModule; Clock/TimeZone move to appModule
```

`Clock` and `TimeZone` move from `boardsPresentationModule` to `appModule` in `:composeApp`, because two feature modules now need them and features must not depend on each other. Alternative: a second binding in the cards module, rejected because Koin overrides would hide which one wins.

### Domain model (D4, D5)

```kotlin
data class CardDetail(
    val id: Uuid,
    val number: Long,
    val boardKey: String,
    val boardName: String,
    val columnName: String,
    val title: String,
    val description: String,
    val labels: List<Label>,
    val createdAt: Instant,
    val updatedAt: Instant,
) { val displayId: String get() = "$boardKey-$number" }

data class CardUpdate(val title: String, val description: String, val labelIds: Set<Uuid>)
```

`labels` keeps the repository's order; presentation sorts with `sortedForCard()`. The display ID string matches core `Card.displayId()`.

### Repository and errors (D2, D3, D13, D14)

```kotlin
interface CardRepository {
    suspend fun loadCard(cardId: Uuid): Result<CardDetail, CardLoadError>
    suspend fun updateCard(cardId: Uuid, update: CardUpdate): Result<CardDetail, CardSaveError>
    suspend fun deleteCard(cardId: Uuid): EmptyResult<CardDeleteError>
}

sealed interface CardLoadError : Error {
    data object NotFound : CardLoadError
    data class Failed(val error: DataError.Network) : CardLoadError
}
sealed interface CardSaveError : Error {
    data object NotFound : CardSaveError
    data class InvalidFields(
        val title: NameError?,                 // server max carried in NameError.TooLong(max)
        val description: MultiLineTextError?,  // server max carried in MultiLineTextError.TooLong(max)
        val hasUnknownRule: Boolean = false,   // a field error whose rule the app doesn't know
    ) : CardSaveError
    data class Failed(val error: DataError.Network) : CardSaveError
}
sealed interface CardDeleteError : Error {
    data object NotFound : CardDeleteError
    data class Failed(val error: DataError.Network) : CardDeleteError
}
```

The repository reports `NotFound` honestly; the ViewModel treats `CardDeleteError.NotFound` as success (spec "Delete", scenario "Already gone"). `updateCard` sends normalized text; the ViewModel normalizes before calling. `NotConnectedCardRepository` returns `Failed(DataError.Network.UNKNOWN)` from every call and is bound with `// TODO(mob-cards-connect): bind the Ktor card repository.` Alternative: a debug fixture, rejected in D3.

### Validation (D10, D11)

`:core:domain` gets, next to `validateName`:

```kotlin
sealed interface MultiLineTextError : Error {
    data object InvalidCharacter : MultiLineTextError
    data class TooLong(val max: Int) : MultiLineTextError
}
fun validateMultiLineText(normalized: String, max: Int): MultiLineTextError?   // invalid char first, then length
```

`:feature:cards:domain`:

```kotlin
object CardRules { const val TITLE_MAX = 200; const val DESCRIPTION_MAX = 10_000 }
fun validateCardTitle(raw: String): NameError?            // normalizeText(raw) then validateName(.., TITLE_MAX)
fun validateCardDescription(raw: String): MultiLineTextError?  // normalizeText(raw, multiLine = true) then validateMultiLineText
```

Presentation maps `NameError` to card copy with its own function (`Required` → "Enter a title.", others reuse the shared strings) instead of `NameError.toUiText()`, because the shared one says "Enter a name.". `MultiLineTextError` maps to "Use at most 10,000 characters." (formatted with a comma every three digits, independent of the device locale since the copy is English-only, for both the client max and a server max) and "Remove control characters.".

Enter in the title is consumed by an `onPreviewKeyEvent` handler and the `TextArea`'s IME action is set to none, so neither keyboard adds a line break. Pasted line breaks stay in the value (D11).

### ViewModel (MVI)

`CardDetailViewModel(cardRepository, labelSource, toastController, clock, timeZone, savedStateHandle)`. The card ID comes from `savedStateHandle["cardId"]` so it works with a nav route (`CardDetailRoute(cardId: String)`, provided here) or a `SavedStateHandle` created by an overlay host.

```kotlin
data class CardDetailState(
    val content: CardContent = CardContent.Loading,      // Loading | LoadFailed | Loaded
    val displayId: String = "",
    val columnName: String = "",
    val boardName: String = "",
    val createdText: UiText? = null,
    val updatedText: UiText? = null,
    val title: String = "",
    val description: String = "",
    val labels: List<LabelUi> = emptyList(),              // sorted for display
    val titleError: UiText? = null,
    val descriptionError: UiText? = null,
    val isChanged: Boolean = false,                       // drives "Save" / "Save changes"
    val isSaving: Boolean = false,
    val dialog: CardDialog? = null,                       // Discard | Delete(title = loaded title, isDeleting)
    val picker: LabelPickerState? = null,                 // null = closed
)
data class LabelUi(val id: Uuid, val name: String, val color: LabelColor)
data class LabelPickerState(
    val query: String,
    val status: PickerStatus,                             // Loading (no cache) | Failed (no cache) | Ready
    val options: List<LabelOptionUi>,                     // unfiltered cached labels, sorted, with checked flag; filtering happens in LabelPickerContent (filterLabelOptions)
)
data class LabelOptionUi(val label: LabelUi, val isChecked: Boolean)

sealed interface CardDetailAction {
    data class TitleChange(val value: String); data class DescriptionChange(val value: String)
    data object SaveClick; data object CloseClick          // ×, back, swipe back, Cancel, tap outside
    data object RequestLeave                              // from the host via CardDetailLeaveHandle
    data object DiscardConfirm; data object DiscardDismiss
    data object DeleteClick; data object DeleteConfirm; data object DeleteDismiss
    data object RetryLoad
    data object EditLabelsClick; data class PickerQueryChange(val value: String)
    data class PickerToggle(val labelId: Uuid); data object PickerClose; data object PickerRetry
    data object ManageLabelsClick                         // "Manage labels" and "Go to Labels"
}
sealed interface CardDetailEvent {
    data object Close; data object LeaveAllowed
    data class CardDeleted(val cardId: String); data class CardMissing(val cardId: String)
    data object OpenLabels
}
```

Rules the ViewModel follows (all from the spec):

- **Changed** = `normalizeText(title) != loaded.title || normalizeText(description, multiLine = true) != loaded.description || labelIds != loaded label IDs`, recomputed on every form change.
- **Validation**: a `showErrors` flag turns on at the first `SaveClick`; after that, errors are recomputed on every change. Save is disabled while `titleError` or `descriptionError` is set.
- **Before load**: while `content` is not `Loaded`, `CloseClick` → `Close` and `RequestLeave` → `LeaveAllowed` without a dialog; `SaveClick`, `DeleteClick` and `EditLabelsClick` are ignored, and the Screen hides Save, Delete and Edit labels.
- **Save**: ignored while `isSaving` (the button is also disabled). Unchanged → `Close`. Changed and valid → `isSaving`, `updateCard`; success → `Close`; `NotFound` → toast "This card no longer exists." + `CardMissing`; `InvalidFields` → known errors become server field errors under their field (copy from the same mappers, with the server's max), and `hasUnknownRule` also shows the "Couldn't save {displayId}…" toast; `Failed` → error toast with the display ID, form kept.
- **Server field errors**: held separately from client errors and shown in their place. Save is disabled while a server field error shows, as for client errors. The next `TitleChange` clears the title's server error (same for the description); from then on the client rules decide.
- **Saving**: while `isSaving`, Save, Edit labels, Delete, Cancel, × and back are disabled or ignored; the fields are read-only.
- **Leave**: `CloseClick` while `isSaving` or while a delete runs does nothing. `RequestLeave` while a save or delete runs is ignored, and the Root drops the stored continuation; the host gets no callback. `RequestLeave` while the picker is open closes the picker, then follows the rules below. `RequestLeave` while the delete or discard dialog is open (and no delete runs) replaces that dialog with `Discard` targeting the host when the form is changed, or emits `LeaveAllowed` and clears the dialog when it is unchanged. Unchanged → `Close`/`LeaveAllowed`. Changed → `dialog = Discard` and the pending target (close or host) is remembered; `DiscardConfirm` emits that target's event; `DiscardDismiss` clears both.
- **Picker open**: `CloseClick` while `picker != null` closes the picker only (back closes the picker first).
- **Delete**: the dialog quotes the loaded card's title, not the draft. `DeleteConfirm` → `Delete(isDeleting = true)`; `DeleteConfirm` and `DeleteDismiss` are ignored while deleting (the button is also disabled); success or `NotFound` → `CardDeleted`; `Failed` → dialog back to `isDeleting = false` + error toast.
- **Load**: `NotFound` → toast + `CardMissing`; `Failed` → `LoadFailed`; `RetryLoad` loads again.
- **Picker data (D15)**: `EditLabelsClick` opens the picker with the cached list (or `Loading` when there is none) and starts `labelSource.labels()`. On success the cache is replaced and draft labels missing from it are removed. On failure with a cache nothing changes; without a cache the status is `Failed`. `PickerRetry` loads again. Search stores the raw query in `LabelPickerState.query`; filtering, trimming and the no-match copy come from `filterLabelOptions` and the picker, so `options` stay unfiltered. A load that finishes after the picker closed still updates the cache and the draft.
- **ManageLabelsClick** → `OpenLabels`, no dialog (D8).

Toasts go through the injected `ToastController`, as in boards, so the host's toast host shows them after the detail closes.

### Restore after process death (D18)

While the form is changed, the ViewModel writes the draft to `SavedStateHandle`: `draftCardId`, `draftTitle`, `draftDescription` and `draftLabels` (a JSON string of `{id, name, color}` via kotlinx.serialization, so restored chips have names before the picker loads). On creation it loads the card and, when a draft exists and `draftCardId` equals the loaded card's ID, applies it over the loaded values; a draft for another ID is ignored and removed. One `CardDetailViewModel` instance serves exactly one card ID: hosts must key it by card ID (`key = cardId`), and the ViewModel never changes its card ID. Dialogs, the picker, `showErrors` and the label cache are not saved. Alternative: save only label IDs, rejected because chips for labels added in the picker would have no name until the picker opens.

### Timestamps (D17)

```kotlin
fun formatCardTime(instant: Instant, now: Instant, timeZone: TimeZone): UiText
```

Converts both to `LocalDateTime` in `timeZone`; same date → "today, HH:mm", previous date → "yesterday, HH:mm", any other date, future dates included, → "MMM d, yyyy, HH:mm" with the month abbreviations Jan … Dec from string resources. The ViewModel wraps it in "Created {date}" / "Updated {date}". The text is computed at load time with the injected `Clock`; it does not tick while the detail is open.

### Layout (D6)

`CardDetailScreen(state, onAction)` branches once on `LocalWindowClass.current`; tests set the window class through `LocalWindowClass`:

- **Phone**: a full-size `Column` with `CenteredAppBar` (× left with "Close card", display ID title in mono), the "{column} · {board}" line, the scrolling body and a footer with Delete (`DangerGhost`) and Save (`Primary`).
- **Tablet / Desktop**: `Panel(cardId = displayId, columnText = "in {column}")` with width `panelTablet` or `panelDesktop`, footer Delete · Cancel · Save. The host draws the scrim/board behind it and reports a tap outside through `leaveHandle.outsideClick()`.

The body is shared: title `TextArea` (type Title, placeholder "Card title"), labels `Field` (chips via `LabelChip` with content description "Label {name}", "No labels", "Edit labels" ghost button), description `TextArea` with "Plain text" helper, and the two timestamp lines. Loading shows `Skeleton` blocks in the same slots; `LoadFailed` shows `EmptyState` with "Try again". Dialogs use `CardiganDialog`. While `state.picker != null`, the Screen wraps `LabelPickerContent` from `mob-labels-ui` in its own container, chosen from `LocalWindowClass`: a `BottomSheet` on Phone, and a `Popover` anchored on the "Edit labels" button on Tablet and Desktop. The container's dismiss (swipe down, tap outside, back) sends `PickerClose`, like the picker's "Done". The Screen passes the full, unfiltered cached list as `List<LabelPickerOption>?` (`null` when nothing is cached), `selectedIds` from the draft (`uuid.toString()`), the raw `query`, and `loadState` mapped from `PickerStatus`; the picker filters. The test tag `card_detail_picker_sheet` goes on the `BottomSheet`'s `modifier` and `card_detail_picker_popover` on the `Popover`'s `modifier`.

### Root and host contract (D9)

```kotlin
@Composable
fun CardDetailRoot(
    viewModel: CardDetailViewModel,
    onClose: () -> Unit,
    onCardDeleted: (cardId: String) -> Unit,
    onCardMissing: (cardId: String) -> Unit,
    onOpenLabels: () -> Unit,
    leaveHandle: CardDetailLeaveHandle = rememberCardDetailLeaveHandle(),
    modifier: Modifier = Modifier,
)

@Stable
class CardDetailLeaveHandle {
    /** Runs [onLeave] now when nothing is unsaved, or after the user confirms "Discard". */
    fun requestLeave(onLeave: () -> Unit)

    /** Reports a tap outside the side panel; behaves like the close button. */
    fun outsideClick()
}
```

`outsideClick()` sends `CloseClick`. On `CardDeleted`, `CardMissing` and `OpenLabels` the Root calls only `onCardDeleted` / `onCardMissing` / `onOpenLabels`, never `onClose` as well; the host closes the detail in those callbacks. `onClose` is called only for `Close`. `modifier` goes on the outermost container (the phone `Column` or the `Panel`).

The Root connects the handle to the ViewModel: `requestLeave` stores the continuation and sends `RequestLeave`; `LeaveAllowed` runs and clears it; `DiscardDismiss` clears it. A second `requestLeave` replaces the stored continuation. A `requestLeave` while a save or delete runs drops the continuation without running it. The continuation stays in the Root, not the ViewModel, so the ViewModel holds no host lambdas. Alternative: a `hasUnsavedChanges` flag for the host, rejected in D9.

`BackHandler` (Compose Multiplatform `PredictiveBackHandler`/`BackHandler` from navigation-compose) sends `CloseClick` while the detail is shown.

### Test hooks

Test tags: `card_detail_skeleton` on the loading skeleton, `card_detail_picker_sheet` on the phone `BottomSheet` and `card_detail_picker_popover` on the wide `Popover`. The picker's own strings and its skeleton-row tag come from `mob-labels-ui` and are named in the scaffold. System back and swipe back are tested in `androidDeviceTest` only, as in boards; common tests cover the same paths through `CloseClick`.

### Koin

`cardsDataModule`: `single<CardRepository> { NotConnectedCardRepository() }`. `cardsPresentationModule`: `viewModelOf(::CardDetailViewModel)`. Both are added to `appModules()`.

## Risks / Trade-offs

- [The label picker from `mob-labels-ui` is content only] → Card detail owns the `BottomSheet` / `Popover` around `LabelPickerContent` (user decision). The ViewModel exposes its own `LabelPickerState`; only the Screen maps it to the picker's inputs and picks the container.
- [Picker search is `filterLabelOptions` from `mob-labels-ui` (trim, NFC, `contains(ignoreCase = true)`), not full case folding] → The card detail spec asks only for a case-insensitive match; one filter for every host keeps the results the same.
- [Chip order uses `sortedForCard()`, which uses `lowercase()` today] → Same as above.
- [Clock/TimeZone move to `appModule` touches the boards Koin module] → Covered by the existing Koin check test and the boards UI tests.
- [The NotConnected repository makes the detail unusable in the app until `mob-cards-connect`] → Accepted in D3; previews and UI tests cover every state.
- [Saving a draft to `SavedStateHandle` with a 10,000-character description] → Well below Android's bundle limits; acceptable.

## Migration Plan

New code only. No data migration. Rollback is removing the cards modules from `appModules()` and reverting the `Clock`/`TimeZone` move.

## Open Questions

- (resolved) Label picker API: `LabelPickerContent` without a container; card detail wraps it in its own `BottomSheet` / `Popover`.
