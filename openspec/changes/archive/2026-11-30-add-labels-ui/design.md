# Design

## Context

See proposal.md for the motivation and decisions.md for the settled choices (D-numbers below).

Current state:
- `:core:domain` has `Label(id: Uuid, name, color: LabelColor)`, the domain `LabelColor` (20 entries, Figma order), `fun interface LabelSource { suspend fun labels(): Result<List<Label>, DataError> }` and `LabelOrder` / `sortedForCard()`, which compare `lowercase()` names by code points.
- `:core:domain` text helpers: `normalizeText`, `validateName(normalized, max): NameError?`, `NameError` (Required, InvalidCharacter, TooLong(max)). `:core:presentation` has `NameError.toUiText()`, `UiText`, `ToastController` / `ToastMessage` / `ToastType`.
- `:core:designsystem` has `LabelColor` (with `displayName` and `.color`), `LabelDot`, `Label`, `LabelChip`, `Swatch`, `LabelRow`, `Popover`, `BottomSheet`, `Option`, `CardiganCheckbox`, `CardiganDialog`, `EmptyState`, `Skeleton`, `RefreshBox`, `AppBar`, and `LocalWindowClass`. Compose resources of the design system are internal to that module.
- `:feature:boards:data` binds `NotConnectedLabelSource` for the board view. `:feature:labels:*` contain only build files.
- `App.kt` passes an empty `onLabelsClick` to `AppNavHost` and `AppShell`; the sidebar's Labels `NavItem` has no selected state.
- The board list keeps its boards in a `BoardRepository` store with separate dialog routes. The labels page has no other reader of its list (D18), so it doesn't need a store.

## Goals / Non-Goals

**Goals:**
- One ViewModel that owns the list, refresh and all three dialogs, so the clash check and the background reloads (D10) work on the same list.
- A picker in `:core:designsystem` with a small, plain contract that card detail can drive and test without knowing the labels feature (D12).
- Case folding as one pure function in `:core:domain` with a generated table, tested against the Unicode data (D8).

**Non-Goals:**
- No Ktor data source, DTO mapper or OpenAPI sync (`mob-labels-connect`).
- No shared label store across screens (D18).
- No changes to the board list's own create/retry behavior.
- Card detail's picker state, label draft and navigation (mobile-card).

## Decisions

### 1. Case folding in `:core:domain` (D8)

```kotlin
package com.plcoding.cardiganapp.core.domain.text

/** Full Unicode default case folding (CaseFolding.txt status C and F), locale-independent. */
fun caseFold(text: String): String
```

- Code points without a C or F mapping stay unchanged; unpaired surrogates stay unchanged. S and T mappings are ignored.
- The table lives in `core/domain/src/commonMain/.../text/CaseFoldingTable.kt` (`internal`), generated from `core/domain/unicode/CaseFolding.txt` (Unicode 16.0.0, checked in with its header) by a Gradle task `generateCaseFoldingTable` registered in `core/domain/build.gradle.kts`. The task is plain Kotlin in the build script, run by hand when the Unicode version changes, and its output is committed. Not part of the build graph, so builds don't depend on it.
- Table shape: a sorted `IntArray` of source code points and a parallel array of target strings, searched by binary search. Avoids a 1,500-entry `Map` initializer, which hits JVM method-size limits.
- `LabelOrder` compares `caseFold(name)` instead of `name.lowercase()`; its KDoc drops the approximation note. `sortedForCard()` keeps its signature.

Alternatives: keep `lowercase()` (rejected in D8); a platform API (`expect`/`actual`) — Android has no full case folding before ICU4J and iOS `folding(options:)` is locale-aware, so results would differ per platform.

### 2. Labels domain (`:feature:labels:domain`) (D17)

```kotlin
package com.plcoding.cardiganapp.feature.labels.domain

interface LabelRepository {
    /** All labels of the user, in the server's order. */
    suspend fun labels(): Result<List<Label>, DataError.Network>
    suspend fun createLabel(name: String, color: LabelColor): Result<Label, LabelSaveError>
    suspend fun updateLabel(id: Uuid, name: String, color: LabelColor): Result<Label, LabelSaveError>
    suspend fun deleteLabel(id: Uuid): EmptyResult<LabelSaveError>
}

sealed interface LabelSaveError : Error {
    /** No network, a 5xx response, a response that couldn't be read, an error without a field, or a field error for a field other than `name`. */
    data class Network(val error: DataError.Network) : LabelSaveError
    data class InvalidName(val error: LabelNameFieldError) : LabelSaveError
    data object NotFound : LabelSaveError
}

/** A server field error for `name`. [Invalid] covers `INVALID_CHARACTER` and unknown codes. */
sealed interface LabelNameFieldError {
    data object Required : LabelNameFieldError
    data class TooLong(val max: Int) : LabelNameFieldError
    data object AlreadyUsed : LabelNameFieldError
    data object Invalid : LabelNameFieldError
}

object LabelNameRules {
    const val MAX_LENGTH = 30
}

/** Places one label into a list sorted by [LabelOrder]. A label whose case-folded name equals an existing label's goes directly after that label. */
object LabelPlacement {
    fun insert(labels: List<Label>, label: Label): List<Label>
    /** Removes the label with [label]'s id, then inserts [label]. */
    fun replace(labels: List<Label>, label: Label): List<Label>
}

/** The loaded label in [labels], other than [exceptId], whose folded name equals [name]'s, or null. */
fun findNameClash(labels: List<Label>, name: String, exceptId: Uuid? = null): Label?

/** True when a create that failed with [error] may have reached the server (D10). */
fun LabelSaveError.mayHaveBeenStored(): Boolean
```

- `findNameClash` folds the already normalized name with `caseFold`.
- `mayHaveBeenStored()` is true for `Network` with `NO_INTERNET`, `REQUEST_TIMEOUT`, `SERVER_ERROR`, `SERVICE_UNAVAILABLE`, `SERIALIZATION` and `UNKNOWN`, and false for 4xx statuses, `InvalidName` and `NotFound`. `SERIALIZATION` and `UNKNOWN` count because a response that couldn't be read may follow a stored write, so this applies the spec's "no response" in the safe direction.
- Update always sends both name and color (the PATCH body allows both); mapping is `mob-labels-connect`'s job.

### 3. Labels data (`:feature:labels:data`) (D17)

- `NotConnectedLabelRepository : LabelRepository`: every call returns `Result.Error` (`DataError.Network.UNKNOWN` / `LabelSaveError.Network(UNKNOWN)`).
- `RepositoryLabelSource(repository: LabelRepository) : LabelSource` adapts `labels()`; this is the only `LabelSource` binding.
- `labelsDataModule` binds both. `:feature:boards:data` drops `NotConnectedLabelSource` and its binding; its test moves to the labels data module as a `NotConnectedLabelRepository` test. `:composeApp` adds `labelsDataModule` and `labelsPresentationModule` to `initKoin`; `AppModulesTest` checks that exactly one `LabelSource` resolves.

### 4. Labels page (`:feature:labels:presentation`) (D2–D11, D19)

One `LabelsViewModel` and one `LabelsRoot` / `LabelsScreen`. Dialogs are state in the ViewModel, not routes, so the clash check and background reloads always see the current list.

```kotlin
class LabelsViewModel(
    private val repository: LabelRepository,
    private val toastController: ToastController,
) : ViewModel() {
    val state: StateFlow<LabelsState>
    fun onAction(action: LabelsAction)
}

data class LabelsState(
    /** Null until the first successful load. */
    val labels: List<LabelUi>? = null,
    /** Labels created while [labels] is null, shown as the list until a load succeeds. */
    val createdWhileUnloaded: List<LabelUi> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isRefreshing: Boolean = false,
    val dialog: LabelDialog? = null,
)

data class LabelUi(val id: Uuid, val name: String, val color: PaletteColor)

sealed interface LabelDialog {
    data class Editor(
        /** Null for New label. */
        val editingId: Uuid?,
        val name: String,
        val color: PaletteColor,
        val nameError: UiText? = null,
        val isSaving: Boolean = false,
        /** True while the background reload after a lost create runs (D10). */
        val isWaitingForReload: Boolean = false,
    ) : LabelDialog {
        val canSubmit: Boolean // false while nameError, isSaving or isWaitingForReload
    }
    data class Delete(val id: Uuid, val name: String, val isDeleting: Boolean = false) : LabelDialog
}

sealed interface LabelsAction {
    data object RetryClick : LabelsAction
    data object Refresh : LabelsAction
    data object NewLabelClick : LabelsAction
    data class EditClick(val id: Uuid) : LabelsAction
    data class DeleteClick(val id: Uuid) : LabelsAction
    data class NameChange(val name: String) : LabelsAction
    data class ColorSelect(val color: PaletteColor) : LabelsAction
    data object SubmitClick : LabelsAction
    data object ConfirmDeleteClick : LabelsAction
    data object DismissDialog : LabelsAction
}
```

`PaletteColor` is the design-system `LabelColor`, mapped by name from the domain enum (`toPalette()` / `toDomain()` in the feature, same as the board view). `ToastController` shows every toast; there is no `LabelsEvent`. Back is a Root callback.

```kotlin
@Composable
fun LabelsRoot(
    onBack: () -> Unit,
    viewModel: LabelsViewModel = koinViewModel(),
)
```

Behavior notes the tests rely on:
- The first load starts in `init`. `RetryClick` sets `isLoading` and loads again. `Refresh` keeps the current state, sets `isRefreshing`, and on failure shows the refresh toast. Both are ignored while the first load, a retry or a refresh runs. A background reload is tracked separately and doesn't block them (D20). A background result that arrives after a refresh started later is dropped, so the list never goes back to data fetched before the user's refresh (D22). Implemented with a load generation counter: each load records the generation at its start, and a background result applies only if no refresh or retry started after it. A successful create, edit or delete also advances the generation, and any load result (first load, retry, refresh or background) applies only if no write succeeded and no refresh or retry started after that load began. A dropped refresh still stops the indicator and shows no toast.
- The loaded list keeps the repository's order; only `LabelPlacement` sorts (D20).
- Validation runs on `SubmitClick`; after the first submit it runs on every `NameChange`, including the clash check. Order: `validateName(normalizeText(name), 30)`, then `findNameClash` only when `labels != null`. The clash text and a server `AlreadyUsed` both use the normalized typed name. Any server field error is cleared by the next `NameChange` and replaced by the local result (D21).
- Create and update pass `normalizeText(name)` to the repository (D20).
- `SubmitClick` and `ConfirmDeleteClick` are ignored while `isSaving`, `isDeleting` or `isWaitingForReload` (D20).
- Unchanged edit (normalized name and color equal the original) closes without a call.
- Create from the load error state: `labels` stays null, the server's label goes into `createdWhileUnloaded` (placed with `LabelPlacement`), a background reload starts, and the screen shows `createdWhileUnloaded` as the list without a count. The clash check stays skipped. A successful load replaces `labels` and clears `createdWhileUnloaded`. Edit and delete on these rows work on `createdWhileUnloaded`.
- Success: `LabelPlacement.insert` / `replace` with the server's label; delete removes by id. Delete `NotFound` = success. Update `NotFound` closes, removes the row, toasts "“{name}” no longer exists." with the original name.
- After `InvalidName(AlreadyUsed)`, and after a create whose error `mayHaveBeenStored()`, a background reload runs (no `isLoading`); for the lost create the editor holds `isWaitingForReload = true` until the reload ends either way. A successful background reload replaces `labels` and re-runs the clash check on the next submit; a failed one is silent.
- `DismissDialog` is ignored while `isSaving` or `isDeleting`.
- Write toasts use the label's current (original) name for Save and Delete.
- Nothing is saved in `SavedStateHandle`. After process death the page reloads, and open dialogs and their input are lost.

Routes and wiring:

```kotlin
@Serializable data object LabelsRoute
fun NavGraphBuilder.labelsDestination(onBack: () -> Unit)
fun NavController.navigateToLabels() // launchSingleTop
```

`App.kt` sets `onLabelsClick = navController::navigateToLabels`. `AppShell` gives the Labels `NavItem` `NavItemState.Selected` while `LabelsRoute` is the current non-dialog destination, and "All boards" is no longer selected there. Card detail's "Manage labels" / "Go to Labels" are wired to the same function by mobile-card.

Layout: `LocalWindowClass` picks the phone app bar (Back, title, + with "New label") or the header (title, count via plurals `labels_count`, "New label" button). Both put the list, empty and error states inside `RefreshBox`. Dialogs use `CardiganDialog` with `Swatch` in a grid and `LabelChip` + `Label` for the preview; Edit on phone uses the same composable as New label. Loading on Phone uses the same skeleton rows as "Loading · Desktop 1440" inside the phone layout (app bar with Back and +, rows full width) (D27).

Test tags (`LabelsTestTags`): `labels_skeleton`, `labels_list`, `labels_row_<id>`, `labels_editor_dialog`, `labels_delete_dialog`, `labels_swatch_<Name>` with the design-system `LabelColor` entry name as in code, e.g. `labels_swatch_Red` (D20).

Accessibility hooks (D20): the sidebar's `NavItem` already sets `selected` semantics from `NavItemState`. `CardiganButton` gains `progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate` semantics while `isLoading`, so every busy button in the app reports progress. The refresh indicator uses the existing `RefreshBox` with "Refreshing".

### 5. Label picker (`:core:designsystem`, package `components.labelpicker`) (D12–D15, D19)

```kotlin
@Immutable
data class LabelPickerOption(val id: String, val name: String, val color: LabelColor)

enum class LabelPickerLoadState { Idle, Loading, Failed }

/**
 * The picker's content without a container: the phone layout in the Phone window class, the wide
 * layout otherwise. The host shows it in a `BottomSheet` (Phone) or `Popover` (Tablet, Desktop).
 * [options] is null when nothing is cached yet; otherwise it is the full, unfiltered list.
 */
@Composable
fun LabelPickerContent(
    options: List<LabelPickerOption>?,
    selectedIds: Set<String>,
    query: String,
    loadState: LabelPickerLoadState,
    onQueryChange: (String) -> Unit,
    onToggle: (id: String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onManageLabels: () -> Unit,
    onGoToLabels: () -> Unit,
    modifier: Modifier = Modifier,
)

/** The options whose name contains the trimmed, NFC-normalized [query], case-insensitively; all for a blank query. */
fun filterLabelOptions(options: List<LabelPickerOption>, query: String): List<LabelPickerOption>

object LabelPickerTestTags {
    const val SKELETON = "label_picker_skeleton"
    const val SEARCH = "label_picker_search"
    const val ERROR = "label_picker_error"
    const val EMPTY = "label_picker_empty"
    const val NO_MATCH = "label_picker_no_match"
    fun row(id: String): String = "label_picker_row_$id"
}
```

- What shows: `options == null` → skeleton when `loadState == Loading`, error when `Failed` (also for `Idle`, which a host should not pass without options); `options` empty → empty state; otherwise the search field and either the filtered rows or the no-match line. A cached list ignores `Loading` and `Failed` (D13, Q18).
- States without a Figma frame (D23–D26): loading shows the design-system `Skeleton` shaped like `Option` rows in place of the list, with title, search, "Manage labels" and footer as in the loaded frames; the error state reuses the board list's load-error layout (title, body text, "Try again" button) where the rows go, with search and footer kept; the no-match line uses the body text style of the phone empty-state frame 40:13463 where the rows would be; the empty state in the wide layout shows only the same title, body and "Go to Labels" button as 40:13463 inside the popover's width, with no search field and no footer. All apply to both layouts.
- "Done" (phone layout only) calls `onDismiss` (D14). Swipe-down, outside tap and back belong to the host's `BottomSheet` or `Popover`; the host closes the picker through them without the content's help.
- Hosts pass the full cached list and never filter it themselves; `LabelPickerContent` filters with `filterLabelOptions`. A pre-filtered empty list would show the empty state instead of the no-match line.
- Content only, so a host that already places the picker in its own `BottomSheet`/`Popover` (card detail, with its own test tags) doesn't get a container inside a container. Alternative: `LabelPicker` with `visible` and `anchor` that owns the container — rejected because card detail already owns the container, its tags and back handling.
- `filterLabelOptions` trims the query, NFC-normalizes it with `toNfc()` from `:core:domain`, and matches with `contains(ignoreCase = true)`. It is not case folding; the spec asks only for a case-insensitive match. It keeps input order. The no-match line shows the trimmed query (D21).
- `:core:designsystem` gets `implementation(projects.core.domain)` for `toNfc()`. It is a module edge inside `core`, not a new library; `:core:domain` has no UI or platform dependencies, so the design system stays free of feature code. Alternative: an own `expect`/`actual` NFC in the design system — rejected as a duplicate of the existing one.
- The search field sets `contentDescription = "Find a label"` permanently and shows the same text as placeholder while empty (D20).
- The picker error title is "Couldn't load your labels" with a straight apostrophe, a different resource from the page's "Couldn’t load your labels" (D20).
- Strings live in the design system's resources (`label_picker_title`, `_manage`, `_search`, `_done`, `_footer`, `_load_failed`, `_retry`, `_no_match`, `_empty_title`, `_empty_body`, `_go_to_labels`), because the picker is a single component and card detail can't reach internal resources anyway. Card tests find them by their English text.
- `id` is a `String` so the design system stays free of `Uuid` mapping rules; card detail passes `uuid.toString()`.

Alternatives: picker in `:core:presentation` or with its own ViewModel (rejected in D12); strings passed in by the caller — rejected because it would push 11 parameters onto every host for one fixed component.

## Risks / Trade-offs

- [The running app shows only the Labels page's load error until `mob-labels-connect`] → All states are covered by `*UiTest`s and previews; accepted in D17.
- [Case folding table drifts from the backend's Unicode version] → Table is pinned to Unicode 16.0.0 with its header; mob-labels-connect checks against the backend's version.
- [Changing `LabelOrder` changes board view chip order for names like `ß`] → Only for names where folding and lowercasing differ; it moves toward the shared spec. Existing `LabelOrderTest` gets folding cases.
- [Picker strings in the design system mean card detail can't change them] → Copy is from Figma and shared with web; changes go through this component.
- [`SERIALIZATION`/`UNKNOWN` counted as "may have been stored" triggers extra reloads] → One extra GET at most, only after a failed create.

## Migration Plan

No data migration. The `NotConnectedLabelSource` binding moves from `:feature:boards:data` to `:feature:labels:data` in the same commit that adds the labels data module, so Koin never has zero or two bindings.
