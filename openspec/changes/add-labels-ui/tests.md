# Test plan: add-labels-ui

<!-- Written by the tdd-test-designer agent from the change's planning
     artifacts only. Every test states where its expected result comes from.
     A test that asserts something no artifact states is a bug in this plan. -->

Scope: the `Workflow` line in decisions.md is "Test-first" for the whole change, so every scenario gets tests.

Common setup, used by the tests below unless a test says otherwise:

- **Labels page UI (`LabelsRootUiTest` for the acceptance tests, `LabelsRootStatesUiTest` for C42–C48, `:feature:labels:presentation` commonTest).** `LabelsRoot` with a real `LabelsViewModel`, a `FakeLabelRepository` and a recording `FakeToastController` (both new in the module's test code, modeled on `feature/transfer/presentation/.../fakes/FakeToastController.kt`). Inside `AppTheme(darkTheme = false, windowClass = …)` in a `Box(Modifier.requiredSize(…))`: Phone 390×844, Tablet 834×1112, Desktop 1440×900, as in `BoardListUiTest`. `FakeLabelRepository` returns queued results per call, counts calls per method, records arguments, and can hold a call open with a gate (`CompletableDeferred`) so the "while running" states can be observed. Toasts are checked by resolving the recorded `ToastMessage` text with `UiText.asStringAsync()` and comparing with the English copy. Texts are matched literally against the copy in proposal.md "Copy" (decisions.md D20). The "Refreshing" indicator may expose that copy as text or as a content description; tests accept either. `LabelsRoot(onBack, viewModel)` is built as in design.md §4 (D20), passing the ViewModel like `BoardRootUiTest` does.
- **ViewModel unit tests (`LabelsViewModelTest`).** Same fakes, `Dispatchers.setMain(StandardTestDispatcher())` (or `UnconfinedTestDispatcher` where no intermediate state is checked), `runTest`, Turbine or `state.value`. `UiText` values are resolved by resource id against the English copy, not with `asStringAsync()`.
- **Labels used in many tests.** `api` (Blue), `bug` (Red), `frontend` (Green), each with a fixed `Uuid`. "Server order" means the order of cardigan-shared-specs `api-conventions` "Label list order", which is what the real repository returns.
- **Picker UI (`LabelPickerUiTest` for the acceptance tests, `LabelPickerContentUiTest` for C50 and C53–C58, `:core:designsystem` commonTest).** `LabelPickerContent` inside a small stateful test host that holds `options`, `selectedIds`, `query` and `loadState` in `mutableStateOf`, records every callback, and changes its state only when the test tells it to. The picker has no Root or ViewModel, so this host is its public interface (design.md §5). The host places the content in a plain `Box`; the bottom sheet and popover belong to card detail (design.md §5, review D1).
- **App flows (`:composeApp` commonTest).** Koin with `appModules()` plus test overrides, as in `AppFlowsUiTest`: `FakeRemoteBoardDataSource`, `FakeLabelRepository` (bound as `LabelRepository`), `RecordingToastController`.

## Coverage

| Spec > Requirement > Scenario | Tests |
|---|---|
| `labels` > Labels page entry > Open from the phone menu | A01 |
| `labels` > Labels page entry > Open from the sidebar | A02 |
| `labels` > Labels page entry > (promise: Back returns to the previous screen; single top) | C49 |
| `labels` > Layout follows the window class > Phone | A03 |
| `labels` > Layout follows the window class > Tablet portrait | A04 |
| `labels` > Label count > One label | A05 |
| `labels` > Label count > No labels | A06 |
| `labels` > Label count > (promise: hidden while loading and in the error state; Desktop) | C42 |
| `labels` > Label rows > Server order | A07, C59 |
| `labels` > Label rows > Placing with case folding | A08, C06, C08 |
| `labels` > Label rows > Renamed label moves | A09, C09 |
| `labels` > Loading state > First load | A10, C14 |
| `labels` > Loading state > Create while loading | C43 |
| `labels` > Empty state > No labels | A11, C44 |
| `labels` > Load error state > Load fails | A12, C15 |
| `labels` > Load error state > Try again | A13, C16 |
| `labels` > Pull to refresh > Refresh shows new labels | A14, C17 |
| `labels` > Pull to refresh > Refresh from the error state | A15, C19 |
| `labels` > Pull to refresh > Pull during a refresh | A62, C60 |
| `labels` > Pull to refresh > Pull during a background reload | A63, C61, C66 |
| `labels` > Stale loads don't undo writes > Refresh older than a write | C67 |
| `labels` > Pull to refresh > (promise: empty state too, "Refreshing" indicator, no refresh button, Retry ignored while loading) | C19, C48, C60 |
| `labels` > Failed refresh keeps the page > Refresh without network | A16, C18 |
| `labels` > New label dialog > Open | A17, C20 |
| `labels` > New label dialog > Preview follows input | A18 |
| `labels` > Edit label dialog > Open | A19, C21, C45 |
| `labels` > Unchanged edit sends nothing > Trailing space only | A20, C35 |
| `labels` > Name errors > Empty name | A21, C22, C23 |
| `labels` > Name errors > Error clears while typing | A22, C24 |
| `labels` > Name errors > Server error clears on change | A64, C63 |
| `labels` > Name errors > Normalized name sent | A65, C23, C65 |
| `labels` > Primary button state > Enabled before the first submit | A22, C31, C32 |
| `labels` > Name error texts > Too long | A23, C23 |
| `labels` > Name error texts > Unknown server code | A24, C28 |
| `labels` > Duplicate name check > Different case | A25, C07, C25 |
| `labels` > Duplicate name check > Case folding beyond lowercase | A26, C01, C02, C07 |
| `labels` > Duplicate name check > Recase own label | A27, C27 |
| `labels` > Duplicate name check > List not loaded | A28, C26 |
| `labels` > Duplicate name check > Server clash | A29, C29 |
| `labels` > Reload after a server clash > Label created elsewhere | A30, C30 |
| `labels` > Create result > Created | A31, C33 |
| `labels` > Create result > Created from the load error state | C68 |
| `labels` > Edit result > Recolored | A32, C34 |
| `labels` > Delete label dialog > Confirm | A33 |
| `labels` > Delete label dialog > Deleted | A34, C38 |
| `labels` > Delete label dialog > Last label deleted | A35, C38 |
| `labels` > Delete label dialog > (promise: Cancel sends nothing) | C39 |
| `labels` > Dialogs while saving > Back while saving | A36, C40, C46 |
| `labels` > Dialogs while saving > Busy button | A66, C46, C64 |
| `labels` > Dialogs while saving > Double submit | A67, C62 |
| `labels` > Failed writes keep the dialog open > Edit without network | A37, C36 |
| `labels` > Create retry after a lost response > Create reached the server | A38, C31 |
| `labels` > Create retry after a lost response > Create did not reach the server | A39, C10, C31, C32, C41 |
| `labels` > Label no longer exists > Edit a deleted label | A40, C37 |
| `labels` > Label no longer exists > Delete a deleted label | A41, C38 |
| `labels` > Accessibility labels > Row buttons | A42 |
| `labels` > Accessibility labels > Swatch | A43 |
| `labels` > Accessibility labels > (promise: Back, New label, Delete labels; 48 dp) | C47 |
| `label-picker` > Picker shows the host's state > Host changes the selection | A44 |
| `label-picker` > Picker shows the host's state > Toggle is reported | A45 |
| `label-picker` > Picker shows the host's state > (promise: search, Try again, close reported; no own query) | C53, C56, C57 |
| `label-picker` > Layout follows the window class > Phone | A46 |
| `label-picker` > Layout follows the window class > Tablet | A47 |
| `label-picker` > Label rows > Row content | A48 |
| `label-picker` > Label rows > (promise: tap anywhere on a row) | C54 |
| `label-picker` > Toggles apply at once > Close after toggles | A49, C56 |
| `label-picker` > Search > Contains | A50, C52 |
| `label-picker` > Search > Surrounding spaces | A51, C52 |
| `label-picker` > Search > Decomposed accent | A68, C52 |
| `label-picker` > Search > Spaces only | A52, C52 |
| `label-picker` > Search > Selection kept | A53 |
| `label-picker` > No matches > No match | A54 |
| `label-picker` > Loading state > First open | A55, C50 |
| `label-picker` > Loading state > Reopen with a cached list | A56, C50 |
| `label-picker` > Error state > Load fails without a cache | A57, C50, C53 |
| `label-picker` > Error state > Reload fails with a cache | A58, C50 |
| `label-picker` > Empty state > No labels | A59, C50 |
| `label-picker` > Host provides the container > Content in a plain box | A46 |
| `label-picker` > Links to the Labels page > Manage labels | A60, C55 |
| `label-picker` > Links to the Labels page > (promise: "Go to Labels" reported, no navigation) | C55 |
| `label-picker` > Picker accessibility > Checked row | A61 |
| `label-picker` > Picker accessibility > Search field with text | A69, C58 |
| `label-picker` > Picker accessibility > (promise: placeholder while empty; 48 dp) | C58 |
| design.md §1 Case folding (`caseFold`, `LabelOrder`) | C01–C06 |
| design.md §2 Labels domain (`findNameClash`, `LabelPlacement`, `mayHaveBeenStored`) | C07–C10 |
| design.md §3 Labels data (NotConnected, `RepositoryLabelSource`, single `LabelSource` binding) | C11–C13 |
| design.md §4 `LabelsViewModel` behavior notes, Root layout, `CardiganButton` progress | C14–C49, C59–C66 |
| design.md §5 `LabelPickerContent` state table and `filterLabelOptions` | C50, C52 |

## Acceptance tests

### A01: The phone ⋯ menu opens the Labels page
- Source: specs/labels/spec.md > Labels page entry > Open from the phone menu
- Level: UI, `:composeApp` app flow (`LabelsFlowUiTest`, crosses boards and labels)
- Arrange: Koin as in the common setup, `FakeRemoteBoardDataSource` with one board, `FakeLabelRepository` returning `[api, bug]`. `AppNavHost` with `BoardListRoute` in a Phone window.
- Act: tap the content description `boards_menu` (⋯), then the text `boards_labels` ("Labels").
- Expect: the Labels page shows the title "Labels", a control with content description "Back", and the rows `api` and `bug`.
- Must fail when: `onLabelsClick` stays the empty lambda in `App.kt`, or the route is not registered (the board list stays on screen).

### A02: The sidebar opens the Labels page; only "Labels" is selected
- Source: specs/labels/spec.md > Labels page entry > Open from the sidebar; decisions.md D20 (selected semantics)
- Level: UI, `:composeApp` app flow
- Arrange: as A01, Tablet window (834×1112).
- Act: tap `shell_labels` ("Labels") in the sidebar.
- Expect: the Labels page header shows next to the sidebar (sidebar text `shell_all_boards` still exists); the sidebar's "Labels" item `assertIsSelected()`; the "All boards" item `assertIsNotSelected()`.
- Must fail when: `AppShell` keeps "All boards" selected on every route, or never gives the Labels `NavItem` the Selected state.

### A03: Phone layout shows the app bar and no count
- Source: specs/labels/spec.md > Layout follows the window class > Phone
- Level: UI, `LabelsRootUiTest`
- Arrange: Phone window, repository returns 7 labels.
- Act: show the page and wait for the rows.
- Expect: content description "Back", the title "Labels", content description "New label" (the + button) and the hint "Labels are shared across all your boards." exist; no node has the text "7 labels".
- Must fail when: the layout is chosen by something other than `LocalWindowClass` and the tablet header shows on the phone (the count appears), or the + button is missing.

### A04: Tablet header shows the title, count and "New label"
- Source: specs/labels/spec.md > Layout follows the window class > Tablet portrait
- Level: UI, `LabelsRootUiTest`
- Arrange: Tablet window, 7 labels.
- Act: show the page.
- Expect: "Labels", "7 labels", a "New label" button with that text, and the hint exist; no node has the content description "Back".
- Must fail when: the Tablet window class gets the phone layout (no count, Back shows).

### A05: One label reads "1 label"
- Source: specs/labels/spec.md > Label count > One label
- Level: UI, `LabelsRootUiTest`
- Arrange: Tablet window, repository returns `[bug]`.
- Act: show the page.
- Expect: the text "1 label" exists and "1 labels" does not.
- Must fail when: the count uses a plain string "{n} labels" instead of the plurals `labels_count`.

### A06: No count when there are no labels
- Source: specs/labels/spec.md > Label count > No labels
- Level: UI, `LabelsRootUiTest`
- Arrange: Tablet window, repository returns `[]`.
- Act: show the page.
- Expect: "No labels yet" shows and no node has the text "0 labels".
- Must fail when: the header always renders the count, also at 0.

### A07: Rows show the server's order
- Source: specs/labels/spec.md > Label rows > Server order
- Level: UI, `LabelsRootUiTest`
- Arrange: repository returns `[api, Bug, frontend]`.
- Act: show the page.
- Expect: the rows `labels_row_<id>` are stacked top to bottom as `api`, `Bug`, `frontend` (compare the rows' top bounds).
- Must fail when: the page re-sorts the loaded list with a raw `String` compare (`Bug` before `api`) or reverses it.

### A08: A created label is placed with case folding
- Source: specs/labels/spec.md > Label rows > Placing with case folding
- Level: UI, `LabelsRootUiTest`
- Arrange: repository returns `[STRASSE2]`; `createLabel` returns `straße1` (Red).
- Act: New label, type `straße1`, tap "Create label".
- Expect: the dialog closes; the `straße1` row is above the `STRASSE2` row.
- Must fail when: `LabelPlacement` (or `LabelOrder`) still compares `lowercase()` names (`strasse2` < `straße1` because `s` < `ß`), or the new label is appended.

### A09: A renamed label moves to its place
- Source: specs/labels/spec.md > Label rows > Renamed label moves
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`, `frontend`; `updateLabel` returns `zeta` (Blue) with `api`'s id.
- Act: tap "Edit “api”", replace the name with `zeta`, tap "Save".
- Expect: the dialog closes; `zeta` is the last row; no `api` row exists.
- Must fail when: the edit replaces the row in place without re-placing it (`zeta` stays first).

### A10: Skeleton rows show during the first load
- Source: specs/labels/spec.md > Loading state > First load
- Level: UI, `LabelsRootUiTest`
- Arrange: `labels()` held open by a gate.
- Act: show the page; then release the gate with `[bug]`.
- Expect: while held, the tag `labels_skeleton` exists and no `bug` row; after release, `labels_skeleton` is gone and `bug` shows.
- Must fail when: the page shows the empty state while loading (labels default to an empty list), or keeps the skeleton after the load.

### A11: Empty state
- Source: specs/labels/spec.md > Empty state > No labels
- Level: UI, `LabelsRootUiTest`
- Arrange: Phone window, repository returns `[]`.
- Act: show the page.
- Expect: "No labels yet", "Labels work across all your boards. Create one, then add it to cards from the card detail." and a button with the text "New label" show.
- Must fail when: an empty result is shown as an empty list with no message, or as the error state.

### A12: Load error state
- Source: specs/labels/spec.md > Load error state > Load fails
- Level: UI, `LabelsRootUiTest`
- Arrange: `labels()` returns `DataError.Network.NO_INTERNET`.
- Act: show the page.
- Expect: "Couldn’t load your labels" (curly apostrophe, D20), "Check your connection and try again." and "Try again" show; no skeleton.
- Must fail when: a failed first load is shown as the empty state.

### A13: "Try again" shows the skeleton and loads again
- Source: specs/labels/spec.md > Load error state > Try again
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` fails; second is held by a gate, then returns `[bug]`.
- Act: tap "Try again"; then release the gate.
- Expect: while held, `labels_skeleton` shows and the error text is gone; after release, `bug` shows. `labels()` was called twice.
- Must fail when: "Try again" reloads without setting the loading state (error stays visible) or doesn't call the repository again.

### A14: Pull to refresh shows a label created elsewhere
- Source: specs/labels/spec.md > Pull to refresh > Refresh shows new labels
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` returns `[api, frontend]`, second returns `[api, bug, frontend]`.
- Act: swipe down on `labels_list` (as `BoardScreenUiTest` does with `swipeDown`).
- Expect: `bug` shows between `api` and `frontend`; `labels()` was called twice; no toast.
- Must fail when: the page has no pull-to-refresh, or refresh doesn't replace the list with the new result.

### A15: Pull to refresh from the error state
- Source: specs/labels/spec.md > Pull to refresh > Refresh from the error state
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` fails, second returns `[bug]`.
- Act: swipe down on the error state (the node with "Couldn’t load your labels").
- Expect: `bug` shows and "Couldn’t load your labels" is gone.
- Must fail when: the error state is outside `RefreshBox`, so the swipe does nothing.

### A16: A failed refresh keeps the list and shows the toast
- Source: specs/labels/spec.md > Failed refresh keeps the page > Refresh without network
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` returns 7 labels, second fails with `NO_INTERNET`.
- Act: swipe down on `labels_list`.
- Expect: all 7 rows still show; exactly one error toast "Couldn't refresh your labels. Check your connection and try again." was recorded.
- Must fail when: a failed refresh switches to the load error state, or shows no toast.

### A17: "New label" opens an empty dialog with Red
- Source: specs/labels/spec.md > New label dialog > Open
- Level: UI, `LabelsRootUiTest`
- Arrange: Tablet window, rows `api`, `bug`.
- Act: tap the "New label" button.
- Expect: tag `labels_editor_dialog` exists with "New label" as title, an empty Name field, the swatch with content description "Red" is selected (`assertIsSelected`), the text "Red" shows below the swatches, "Cancel" and an enabled "Create label".
- Must fail when: the dialog opens with no color selected, a random color, or a disabled "Create label".

### A18: The preview follows the typed name and color
- Source: specs/labels/spec.md > New label dialog > Preview follows input
- Level: UI, `LabelsRootUiTest`
- Arrange: New label dialog open.
- Act: type `backend` into Name; tap the swatch "Violet".
- Expect: inside `labels_editor_dialog`, three nodes have the text `backend` (field, chip, small label); the text "Violet" shows below the swatches and "Red" no longer does; the Violet swatch is selected. (The dot's color is not observable through semantics; C20/C33 check the color in state.)
- Must fail when: the preview shows a fixed placeholder, or the color name below the swatches doesn't follow the selection.

### A19: Edit opens prefilled
- Source: specs/labels/spec.md > Edit label dialog > Open
- Level: UI, `LabelsRootUiTest`
- Arrange: Phone window, rows `api` (Blue), `bug` (Red).
- Act: tap content description "Edit “bug”".
- Expect: `labels_editor_dialog` shows "Edit label", the Name field contains `bug`, swatch "Red" is selected, and "Save" and "Cancel" show; "Create label" does not.
- Must fail when: Edit opens the New label state (empty name), or the dialog opens for the wrong row.

### A20: Saving with only a trailing space sends nothing
- Source: specs/labels/spec.md > Unchanged edit sends nothing > Trailing space only
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug` (Red).
- Act: Edit `bug`, type a trailing space (`bug `), tap "Save".
- Expect: the dialog closes; `updateLabel` was called 0 times; `bug` still shows.
- Must fail when: the unchanged check compares the raw text, so `bug ` counts as a change and a request is sent.

### A21: Submitting an empty name shows "Enter a name."
- Source: specs/labels/spec.md > Name errors > Empty name
- Level: UI, `LabelsRootUiTest`
- Arrange: New label dialog open, nothing typed.
- Act: tap "Create label".
- Expect: "Enter a name." shows; `createLabel` was called 0 times; "Create label" is not enabled.
- Must fail when: validation is skipped and the empty name is sent, or the button stays enabled while the error shows.

### A22: The error clears while typing
- Source: specs/labels/spec.md > Name errors > Error clears while typing
- Level: UI, `LabelsRootUiTest`
- Arrange: as A21 after the submit, "Enter a name." showing.
- Act: type `a`.
- Expect: "Enter a name." is gone and "Create label" is enabled; `createLabel` still called 0 times.
- Must fail when: errors only update on submit, so the error stays after typing.

### A23: A name of 31 code points is too long
- Source: specs/labels/spec.md > Name error texts > Too long
- Level: UI, `LabelsRootUiTest`
- Arrange: New label dialog.
- Act: type 31 × `a`, tap "Create label".
- Expect: "Use at most 30 characters." shows; `createLabel` called 0 times.
- Must fail when: the dialog uses the board limit of 100 or another max, or doesn't check length before sending.

### A24: An unknown server code for `name` shows the invalid-character text
- Source: specs/labels/spec.md > Name error texts > Unknown server code
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`; `createLabel` returns `InvalidName(LabelNameFieldError.Invalid)`.
- Act: New label, type `release`, tap "Create label".
- Expect: "Use a single line without control characters." shows under Name; `labels_editor_dialog` still exists with `release`; no toast.
- Must fail when: `Invalid` is handled as a general failure (toast, no field error) or closes the dialog.

### A25: A name that differs only in case clashes without a request
- Source: specs/labels/spec.md > Duplicate name check > Different case; decisions.md D21 (message quotes the normalized typed name)
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `Bug`.
- Act: New label, type ` bug `, tap "Create label".
- Expect: "You already have a label named “bug”." shows; `createLabel` called 0 times.
- Must fail when: the clash check compares names exactly, the message quotes the existing label ("“Bug”"), or the raw input ("“ bug ”").

### A26: `STRASSE` clashes with `Straße`
- Source: specs/labels/spec.md > Duplicate name check > Case folding beyond lowercase
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `Straße`.
- Act: New label, type `STRASSE`, tap "Create label".
- Expect: "You already have a label named “STRASSE”." shows; `createLabel` called 0 times.
- Must fail when: the clash check uses `lowercase()` (`strasse` ≠ `straße`) instead of `caseFold`.

### A27: Recasing the label being edited is not a clash
- Source: specs/labels/spec.md > Duplicate name check > Recase own label
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`; `updateLabel` returns `Bug` with `bug`'s id.
- Act: Edit `bug`, replace the name with `Bug`, tap "Save".
- Expect: no clash text; `updateLabel` called once with `bug`'s id and name `Bug`; the dialog closes and the row reads `Bug`.
- Must fail when: `findNameClash` is called without `exceptId`, so the label clashes with itself; or the unchanged check case-folds and drops the request.

### A28: In the error state, a create goes to the server
- Source: specs/labels/spec.md > Duplicate name check > List not loaded
- Level: UI, `LabelsRootUiTest`
- Arrange: Tablet window; `labels()` fails; `createLabel` returns `bug` (Red).
- Act: tap "New label", type `bug`, tap "Create label".
- Expect: `createLabel` called once with name `bug`; the dialog closes.
- Must fail when: the clash check runs against an empty list placeholder and blocks or crashes, or "New label" is unavailable in the error state.

### A29: A server 409 `ALREADY_USED` shows the clash message
- Source: specs/labels/spec.md > Duplicate name check > Server clash
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`; `createLabel` returns `InvalidName(AlreadyUsed)`.
- Act: New label, type `deploy`, tap "Create label".
- Expect: "You already have a label named “deploy”." shows under Name; the dialog stays open; no toast.
- Must fail when: `AlreadyUsed` falls into the general failure path (toast, no field error).

### A30: After a server clash the list reloads behind the dialog
- Source: specs/labels/spec.md > Reload after a server clash > Label created elsewhere
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` returns `[api]`, second `[api, deploy]`; `createLabel` returns `InvalidName(AlreadyUsed)`.
- Act: New label, type `deploy`, tap "Create label"; then tap "Cancel".
- Expect: before Cancel, the clash text shows and `labels_skeleton` never appeared; `labels()` was called twice; after Cancel, the `deploy` row shows.
- Must fail when: no reload follows a 409, or the reload uses the first-load path and shows the skeleton.

### A31: A created label appears in its place, no toast
- Source: specs/labels/spec.md > Create result > Created
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`; `createLabel` returns `backend` (Violet).
- Act: New label, type `backend`, tap "Violet", tap "Create label".
- Expect: `labels_editor_dialog` is gone; `backend` shows between `api` and `bug`; no toast recorded; `createLabel` was called with Violet.
- Must fail when: the new label is appended at the end, or a success toast is shown.

### A32: A recolored label keeps its row, no toast
- Source: specs/labels/spec.md > Edit result > Recolored
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug` (Red); `updateLabel` returns `bug` (Orange).
- Act: Edit `bug`, tap "Orange", tap "Save".
- Expect: the dialog closes; `updateLabel` was called with Orange; `bug` still shows in the same position; no toast. Reopening Edit on `bug` shows "Orange" selected (the dot color itself is checked in C34).
- Must fail when: a color-only change counts as unchanged and is not sent, or the row keeps the old color.

### A33: The delete confirmation text
- Source: specs/labels/spec.md > Delete label dialog > Confirm
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`.
- Act: tap content description "Delete “bug”".
- Expect: `labels_delete_dialog` shows "Delete label “bug”?", "It will be removed from every card that uses it, on all boards. This can’t be undone.", "Cancel" and "Delete label"; `deleteLabel` called 0 times.
- Must fail when: Delete removes the label without confirmation, or the title names the wrong label.

### A34: A confirmed delete removes the row
- Source: specs/labels/spec.md > Delete label dialog > Deleted
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`; `deleteLabel` succeeds.
- Act: Delete `bug`, tap "Delete label".
- Expect: the dialog closes; `bug` is gone; `api` remains; no toast; `deleteLabel` called once with `bug`'s id.
- Must fail when: the row is removed but the dialog stays, or the wrong id is deleted.

### A35: Deleting the only label shows the empty state
- Source: specs/labels/spec.md > Delete label dialog > Last label deleted
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `bug` only; `deleteLabel` succeeds.
- Act: Delete `bug`, confirm.
- Expect: "No labels yet" shows.
- Must fail when: an emptied list renders as an empty list with no message.

### A36: Tapping outside while saving does not close the dialog
- Source: specs/labels/spec.md > Dialogs while saving > Back while saving
- Level: UI, `LabelsRootUiTest`. The back gesture can't be sent in `commonTest`; it is covered by C40 (`DismissDialog` ignored) and the outside tap here goes through the same dismiss path.
- Arrange: Phone window; `createLabel` held by a gate.
- Act: New label, type `deploy`, tap "Create label", then tap outside the dialog (a point of the root outside `labels_editor_dialog`'s bounds); then release the gate with `deploy`.
- Expect: while held, `labels_editor_dialog` still exists and "Create label" is not enabled; after release, the dialog closes and `deploy` shows; `createLabel` called once.
- Must fail when: the dialog's `onDismissRequest` closes it while saving, or dismissing cancels the request.

### A37: A failed edit keeps the input and toasts the current name
- Source: specs/labels/spec.md > Failed writes keep the dialog open > Edit without network
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `bug`; `updateLabel` returns `Network(NO_INTERNET)`.
- Act: Edit `bug`, replace the name with `defect`, tap "Save".
- Expect: the dialog stays with `defect` in Name; one toast "Couldn't save “bug”. Check your connection and try again."; `updateLabel` called once; the row still reads `bug`.
- Must fail when: the toast uses the typed name ("“defect”"), the dialog closes, or the write is retried.

### A38: After a lost create, the reloaded list blocks a duplicate
- Source: specs/labels/spec.md > Create retry after a lost response > Create reached the server
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` returns `[api]`; `createLabel` returns `Network(REQUEST_TIMEOUT)`; second `labels()` held by a gate, then returns `[api, deploy]`.
- Act: New label, type `deploy`, tap "Create label"; check; release the gate; tap "Create label".
- Expect: while the reload is held, "Create label" is not enabled and the create toast "Couldn't create the label. Check your connection and try again." was recorded; after release, "Create label" is enabled; after the second tap, "You already have a label named “deploy”." shows and `createLabel` was called exactly once in total.
- Must fail when: no reload follows a timed-out create, or the button is enabled before the reload ends (a duplicate request can be sent).

### A39: After a lost create that didn't land, the retry is sent
- Source: specs/labels/spec.md > Create retry after a lost response > Create did not reach the server
- Level: UI, `LabelsRootUiTest`
- Arrange: `labels()` returns `[api]` both times; `createLabel` returns `Network(NO_INTERNET)` first, then `deploy`.
- Act: New label, type `deploy`, tap "Create label"; wait until "Create label" is enabled; tap it again.
- Expect: `createLabel` called twice; the dialog closes; `deploy` shows.
- Must fail when: the button stays disabled forever after a lost create, or the retry is blocked.

### A40: Editing a label deleted elsewhere removes it
- Source: specs/labels/spec.md > Label no longer exists > Edit a deleted label
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`; `updateLabel` returns `NotFound`.
- Act: Edit `bug`, change the name to `defect`, tap "Save".
- Expect: the dialog closes; `bug` is gone; one error toast "“bug” no longer exists.".
- Must fail when: `NotFound` on edit is shown as the generic save toast with the dialog open, or the toast uses the typed name.

### A41: Deleting a label deleted elsewhere counts as success
- Source: specs/labels/spec.md > Label no longer exists > Delete a deleted label
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`; `deleteLabel` returns `NotFound`.
- Act: Delete `bug`, confirm.
- Expect: the dialog closes; `bug` is gone; no toast.
- Must fail when: `NotFound` on delete shows "Couldn't delete …" and keeps the row.

### A42: The Edit button reads "Edit “bug”"
- Source: specs/labels/spec.md > Accessibility labels > Row buttons
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`, `bug`.
- Act: find the node with content description "Edit “bug”" inside `labels_row_<bug id>`.
- Expect: exactly one such node exists, it has a click action, and it sits inside `bug`'s row (not `api`'s).
- Must fail when: the Edit button has no content description, or a fixed "Edit" without the name.

### A43: A selected swatch reads its color name and selected state
- Source: specs/labels/spec.md > Accessibility labels > Swatch
- Level: UI, `LabelsRootUiTest`
- Arrange: New label dialog open.
- Act: tap the swatch `labels_swatch_Violet`.
- Expect: `labels_swatch_Violet` has the content description "Violet" and is selected (`assertIsSelected`); `labels_swatch_Red` is not selected.
- Must fail when: swatches have no content description, or don't expose the selected state.

### A44: The picker shows the host's selection
- Source: specs/label-picker/spec.md > Picker shows the host's state > Host changes the selection
- Level: UI, `LabelPickerUiTest`
- Arrange: Phone, options `api`, `bug`, `web`, `loadState = Idle`, `selectedIds = {}`.
- Act: the host sets `selectedIds = {api.id}`.
- Expect: `LabelPickerTestTags.row(api.id)` is On (`assertIsOn`); `bug` and `web` rows are Off.
- Must fail when: the picker copies `selectedIds` into its own `remember` state on first composition and ignores later changes.

### A45: A toggle is reported and checked only once the host passes it
- Source: specs/label-picker/spec.md > Picker shows the host's state > Toggle is reported
- Level: UI, `LabelPickerUiTest`
- Arrange: as A44, `selectedIds = {}`; the host does not react to `onToggle`.
- Act: tap the `web` row; then the host sets `selectedIds = {web.id}`.
- Expect: `onToggle` recorded `[web.id]`; after the tap, `web` is still Off; after the host change, `web` is On.
- Must fail when: the picker checks the row itself on tap (keeps its own selection).

### A46: Phone layout shows title, link, search, rows and Done
- Source: specs/label-picker/spec.md > Layout follows the window class > Phone
- Level: UI, `LabelPickerUiTest`
- Arrange: Phone 390×844, options `api`, `bug`.
- Act: show.
- Expect: "Labels", "Manage labels", the `SEARCH` field reading "Find a label", both rows and "Done" exist; the footer text "Labels are shared across boards" does not.
- Must fail when: the phone window class gets the wide layout (no "Done", footer shows).

### A47: Tablet shows the wide layout
- Source: specs/label-picker/spec.md > Layout follows the window class > Tablet
- Level: UI, `LabelPickerUiTest`
- Arrange: Tablet 834×1112, options `api`, `bug`.
- Act: show.
- Expect: the `SEARCH` field, both rows and the footer "Labels are shared across boards" with "Manage labels" exist; "Done" and the title "Labels" do not.
- Must fail when: tablets get the phone layout.

### A48: Rows show checked state and name
- Source: specs/label-picker/spec.md > Label rows > Row content
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api` (Blue), `bug` (Red), `selectedIds = {api.id}`.
- Act: show.
- Expect: `row(api.id)` contains the text `api` and is On; `row(bug.id)` contains `bug` and is Off; `api` is above `bug`. (Dot colors are not observable through semantics.)
- Must fail when: rows don't show the name, or the checked state is inverted.

### A49: Closing after a toggle only reports the close
- Source: specs/label-picker/spec.md > Toggles apply at once > Close after toggles
- Level: UI, `LabelPickerUiTest`
- Arrange: Phone, options `api`, `web`, `selectedIds = {}`.
- Act: tap `web`; then tap "Done".
- Expect: the callback log is exactly `[toggle(web.id), dismiss]`, in that order.
- Must fail when: toggles are buffered and reported on close, or a close reports toggles again.

### A50: Search matches "contains", ignoring case
- Source: specs/label-picker/spec.md > Search > Contains
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `backend`, `bug`, `query = "END"`.
- Act: show.
- Expect: only `row(backend.id)` exists.
- Must fail when: the filter is case-sensitive or "starts with".

### A51: Surrounding spaces are trimmed
- Source: specs/label-picker/spec.md > Search > Surrounding spaces
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `backend`, `bug`, `query = "  bug "`.
- Act: show.
- Expect: only `row(bug.id)` exists.
- Must fail when: the query isn't trimmed (no row contains `  bug `).

### A52: A spaces-only query shows all labels
- Source: specs/label-picker/spec.md > Search > Spaces only
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `backend`, `bug`, `query = "   "`.
- Act: show.
- Expect: all three rows exist; the `NO_MATCH` tag does not.
- Must fail when: a blank query is matched literally and shows the no-match line.

### A53: Filtering keeps the selection
- Source: specs/label-picker/spec.md > Search > Selection kept
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `bug`, `selectedIds = {api.id}`, `query = "bug"`.
- Act: show; then the host sets `query = ""`.
- Expect: no `onToggle` was reported; after clearing, `row(api.id)` is On.
- Must fail when: hiding a selected row reports a toggle or deselects it.

### A54: No match shows the trimmed query
- Source: specs/label-picker/spec.md > No matches > No match
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `bug`, `query = " zzz "`.
- Act: show.
- Expect: `NO_MATCH` shows the text "No labels match “zzz”."; no row tags exist.
- Must fail when: the message uses the raw query (" zzz "), or no message shows.

### A55: First open with no labels shows the skeleton
- Source: specs/label-picker/spec.md > Loading state > First open
- Level: UI, `LabelPickerUiTest`
- Arrange: `options = null`, `loadState = Loading`.
- Act: show.
- Expect: `SKELETON` exists; `ERROR`, `EMPTY` and row tags don't.
- Must fail when: `null` options are treated as an empty list (empty state shows).

### A56: Reopen with a cached list shows the rows during the reload
- Source: specs/label-picker/spec.md > Loading state > Reopen with a cached list
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `bug`, `loadState = Loading`.
- Act: show.
- Expect: both rows exist; `SKELETON` does not.
- Must fail when: `Loading` always shows the skeleton.

### A57: A failed load without a cache shows the error
- Source: specs/label-picker/spec.md > Error state > Load fails without a cache
- Level: UI, `LabelPickerUiTest`
- Arrange: `options = null`, `loadState = Failed`.
- Act: show.
- Expect: `ERROR` shows "Couldn't load your labels" (straight apostrophe, D20) and "Try again"; no node has "Couldn’t load your labels".
- Must fail when: `Failed` without options shows the skeleton or the empty state.

### A58: A failed reload with a cache shows the rows, no error
- Source: specs/label-picker/spec.md > Error state > Reload fails with a cache
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `bug`, `loadState = Failed`.
- Act: show.
- Expect: both rows exist; `ERROR` and "Couldn't load your labels" do not.
- Must fail when: `Failed` always shows the error.

### A59: Empty list shows the empty state on a phone
- Source: specs/label-picker/spec.md > Empty state > No labels
- Level: UI, `LabelPickerUiTest`
- Arrange: Phone, `options = []`, `loadState = Idle`.
- Act: show.
- Expect: "Labels", "You don’t have any labels yet", "Create labels on the Labels page, then come back to add them to this card." and "Go to Labels" exist; `SEARCH` does not exist.
- Must fail when: the empty list shows the search field with the no-match line, or nothing.

### A60: "Manage labels" is reported to the host
- Source: specs/label-picker/spec.md > Links to the Labels page > Manage labels
- Level: UI, `LabelPickerUiTest`
- Arrange: Phone, options `api`.
- Act: tap "Manage labels".
- Expect: the callback log is exactly `[manageLabels]`.
- Must fail when: "Manage labels" calls `onGoToLabels` or `onDismiss` instead, or nothing.

### A61: A checked row reads its name and checked state
- Source: specs/label-picker/spec.md > Picker accessibility > Checked row
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `selectedIds = {api.id}`.
- Act: inspect `row(api.id)` with merged semantics.
- Expect: the merged row node has the text `api` and `ToggleableState.On` (`assertIsOn`), so a screen reader reads both in one focus stop.
- Must fail when: the checkbox is a separate focus target without the name (the row's merged node has no toggleable state).

### A62: Pulling again during a refresh starts no second load
- Source: specs/labels/spec.md > Pull to refresh > Pull during a refresh
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` returns `[api]`; the second is held by a gate.
- Act: swipe down on `labels_list`; while held, swipe down again; release with `[api, bug]`.
- Expect: `labels()` was called exactly twice; `bug` shows after release.
- Must fail when: every pull starts a new load, so a third call is made.

### A63: A pull during a background reload starts a refresh
- Source: specs/labels/spec.md > Pull to refresh > Pull during a background reload
- Level: UI, `LabelsRootUiTest`
- Arrange: first `labels()` returns `[api]`; `createLabel` returns `InvalidName(AlreadyUsed)`; the second `labels()` (background reload) and the third (refresh) are each held by their own gate.
- Act: New label, type `deploy`, tap "Create label"; tap "Cancel"; while the background reload is held, swipe down on `labels_list`.
- Expect: `labels()` was called three times; the indicator reading "Refreshing" (as text or content description) shows while the third call is held.
- Must fail when: the background reload shares the refresh's "load running" guard, so the pull is ignored.

### A64: A server name error disappears when the name changes
- Source: specs/labels/spec.md > Name errors > Server error clears on change
- Level: UI, `LabelsRootUiTest`
- Arrange: `labels()` returns `[api]` both times (first load and background reload); `createLabel` returns `InvalidName(AlreadyUsed)`.
- Act: New label, type `deploy`, tap "Create label"; wait for the clash text; type `s` (name `deploys`).
- Expect: "You already have a label named “deploy”." is gone; no name error shows; "Create label" is enabled.
- Must fail when: a server field error stays until the next submit.

### A65: The create request carries the normalized name
- Source: specs/labels/spec.md > Name errors > Normalized name sent; decisions.md D20
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`; `createLabel` returns `backend` (Red).
- Act: New label, type `  backend `, tap "Create label".
- Expect: `createLabel` was called once with name `backend`.
- Must fail when: the raw input is sent (`"  backend "`).

### A66: The busy "Delete label" button reports indeterminate progress
- Source: specs/labels/spec.md > Dialogs while saving > Busy button; design.md §4 accessibility hooks
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `bug`; `deleteLabel` held by a gate.
- Act: Delete `bug`, tap "Delete label".
- Expect: while held, the "Delete label" button node matches `hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)` (unmerged tree if needed); after release with success, the dialog is gone.
- Must fail when: the button shows a spinner without progress semantics, or `isDeleting` isn't passed to the button's loading state.

### A67: Tapping "Create label" twice sends one request
- Source: specs/labels/spec.md > Dialogs while saving > Double submit
- Level: UI, `LabelsRootUiTest`
- Arrange: rows `api`; `createLabel` held by a gate.
- Act: New label, type `deploy`, tap "Create label" twice; release with `deploy`.
- Expect: `createLabel` was called exactly once; `deploy` shows once.
- Must fail when: the button stays enabled while saving and the second tap starts a second request.

### A68: Picker search with a decomposed accent finds the composed name
- Source: specs/label-picker/spec.md > Search > Decomposed accent
- Level: UI, `LabelPickerUiTest`
- Arrange: options `Café` (composed é), `api`; `query = "cafe\u0301"`.
- Act: show.
- Expect: only `row(café.id)` exists; no `NO_MATCH`.
- Must fail when: the query isn't NFC-normalized, so `"cafe\u0301"` doesn't match `"Café"`.

### A69: The search field with text still reads "Find a label"
- Source: specs/label-picker/spec.md > Picker accessibility > Search field with text; design.md §5
- Level: UI, `LabelPickerUiTest`
- Arrange: options `api`, `bug`; `query = "bu"`.
- Act: inspect `SEARCH`.
- Expect: the node has the content description "Find a label" and the editable text `bu`.
- Must fail when: "Find a label" is only the placeholder, so it's gone once a query is set.

## Component tests

### C01: `caseFold` applies status C mappings
- Source: design.md §1 (CaseFolding.txt status C); decisions.md D8
- Level: unit, `:core:domain` commonTest (`CaseFoldTest`)
- Unit under test: `caseFold(text)`
- Technique: equivalence class (status C), break vector: unicode case folding beyond lowercase, supplementary plane
- Arrange: pairs `"ABC"→"abc"`, `"\u212A"` (Kelvin sign) `→"k"`, `"\u03C2"` (final sigma) `→"\u03C3"`, `"\u13F8"` (Cherokee small ye) `→"\u13F0"`, `"\uD801\uDC00"` (U+10400) `→"\uD801\uDC28"` (U+10428).
- Act: `caseFold` each input.
- Expect: each output equals its pair.
- Must fail when: `caseFold` is `lowercase()` (final sigma stays, Cherokee small letters stay lowercase instead of folding to uppercase), or it iterates UTF-16 units and misses the supplementary mapping.

### C02: `caseFold` applies status F (full) mappings
- Source: design.md §1; cardigan-shared-specs `domain-label` > Label names are unique per user ignoring case
- Level: unit, `CaseFoldTest`
- Unit under test: `caseFold`
- Technique: equivalence class (status F), length-changing mappings
- Arrange: `"Stra\u00DFe"→"strasse"`, `"\u1E9E"→"ss"`, `"\uFB03"` (ffi ligature) `→"ffi"`, `"\u0130"→"i\u0307"`, `"\uD83D\uDE00Stra\u00DFe"→"\uD83D\uDE00strasse"`.
- Act: `caseFold` each.
- Expect: each output equals its pair.
- Must fail when: only simple folding (C+S) is used, so `ß` stays and `ẞ` becomes `ß`; or an index bug after a surrogate pair drops or doubles characters.

### C03: `caseFold` ignores Turkic (T) mappings
- Source: design.md §1 ("S and T mappings are ignored", "locale-independent")
- Level: unit, `CaseFoldTest`
- Unit under test: `caseFold`
- Technique: break vector: locale (Turkish i)
- Arrange: inputs `"I"`, `"\u0131"` (dotless i).
- Act: `caseFold` each.
- Expect: `"I"→"i"`; `"\u0131"` stays `"\u0131"`.
- Must fail when: the table was generated with T rows (`I→ı`), or a locale-aware platform lowercasing is used.

### C04: `caseFold` leaves unmapped text unchanged
- Source: design.md §1 ("Code points without a C or F mapping stay unchanged; unpaired surrogates stay unchanged")
- Level: unit, `CaseFoldTest`
- Unit under test: `caseFold`
- Technique: equivalence class (no mapping), break vectors: empty, CJK, emoji, combining mark, unpaired surrogates
- Arrange: `""`, `"123 _-"`, `"\u770B\u677F"` (看板), `"\uD83D\uDC4D"` (👍), `"strasse"`, `"e\u0301"` (decomposed é), `"a\uD83D"` (lone high at end), `"\uDC00b"` (lone low at start).
- Act: `caseFold` each.
- Expect: each output equals its input.
- Must fail when: unpaired surrogates are replaced with U+FFFD or dropped, or combining marks are normalized (NFC is not folding's job).

### C05: The checked-in table matches the Unicode 16.0.0 data it was generated from
- Source: design.md §1 (table generated from `core/domain/unicode/CaseFolding.txt`, Unicode 16.0.0, checked in)
- Level: unit, `CaseFoldTest`
- Unit under test: `caseFold` against a fixed sample of CaseFolding.txt 16.0.0 rows
- Technique: boundary (first and last C/F rows of the file)
- Arrange: the first C row (`0041; C; 0061`) and the last C or F row of CaseFolding.txt 16.0.0 (the test writer copies both rows from the checked-in file's data into the test as literals), plus one row added in Unicode 16.0 (for example `1C89; C; 1C8A`).
- Act: `caseFold` each source code point.
- Expect: the folded target of each row.
- Must fail when: the generated table is truncated (method-size workaround drops entries) or was generated from an older Unicode version.

### C06: `LabelOrder` compares case-folded names
- Source: design.md §1 ("`LabelOrder` compares `caseFold(name)`"); specs/labels/spec.md > Label rows > Order with case folding
- Level: unit, `:core:domain` `LabelOrderTest` (new cases)
- Unit under test: `LabelOrder`, `sortedForCard()`
- Technique: break vector: case folding beyond lowercase
- Arrange: labels `STRASSE2`, `straße1`; `Straße` and `STRASSE`.
- Act: `listOf(STRASSE2, straße1).sortedForCard()`; `LabelOrder.compare(Straße, STRASSE)`.
- Expect: `[straße1, STRASSE2]`; compare result `0`.
- Must fail when: `LabelOrder` still uses `lowercase()`.

### C07: `findNameClash` decision table
- Source: design.md §2 (`findNameClash` KDoc); specs/labels/spec.md > Duplicate name check
- Level: unit, `:feature:labels:domain` commonTest (`FindNameClashTest`)
- Unit under test: `findNameClash(labels, name, exceptId)`
- Technique: decision table (folded equal? × id is `exceptId`?), boundaries empty/one/many
- Arrange / Act / Expect, one row each:
  - `[]`, `"bug"` → `null`
  - `[Bug]`, `"bug"` → `Bug`
  - `[Straße]`, `"STRASSE"` → `Straße`
  - `[Bug]`, `"bugs"` → `null` (prefix only)
  - `[bug]`, `"Bug"`, `exceptId = bug.id` → `null`
  - `[api, bug]`, `"API"`, `exceptId = bug.id` → `api`
  - `[api, Bug, frontend]`, `"FRONTEND"` → `frontend` (the matching label is returned, not the first)
- Must fail when: it compares exact strings, uses `lowercase()`, ignores `exceptId`, or returns the first list element instead of the matching one.

### C08: `LabelPlacement.insert` puts a label in its place
- Source: design.md §2 (`LabelPlacement`); specs/labels/spec.md > Label rows
- Level: unit, `LabelPlacementTest`
- Unit under test: `LabelPlacement.insert(labels, label)`
- Technique: boundary (empty, first, middle, last), break vector: case folding in order
- Arrange / Act / Expect:
  - `[]` + `bug` → `[bug]`
  - `[bug, frontend]` + `api` → `[api, bug, frontend]`
  - `[api, bug]` + `backend` → `[api, backend, bug]`
  - `[api, bug]` + `zeta` → `[api, bug, zeta]`
  - `[STRASSE2]` + `straße1` → `[straße1, STRASSE2]`
- Must fail when: it appends, or compares with raw or lowercased strings.

### C09: `LabelPlacement.replace` moves the label by id
- Source: design.md §2 ("Removes the label with [label]'s id, then inserts [label]"); specs/labels/spec.md > Label rows > Renamed label moves
- Level: unit, `LabelPlacementTest`
- Unit under test: `LabelPlacement.replace(labels, label)`
- Technique: state transition (rename, recolor), boundary (id missing)
- Arrange / Act / Expect:
  - `[api, bug, frontend]`, replace with `zeta` (api's id) → `[bug, frontend, zeta]`
  - `[api, bug]`, replace with `bug` (Orange) → `[api, bug(Orange)]`, size 2
  - `[api]`, replace with `bug` (an id not in the list) → `[api, bug]`
- Must fail when: it replaces in place without re-sorting, keeps the old entry (duplicate id), or matches by name instead of id.

### C10: `mayHaveBeenStored` decision table
- Source: design.md §2 ("true for `Network` with `NO_INTERNET`, `REQUEST_TIMEOUT`, `SERVER_ERROR`, `SERVICE_UNAVAILABLE`, `SERIALIZATION` and `UNKNOWN`, and false for 4xx statuses, `InvalidName` and `NotFound`")
- Level: unit, `MayHaveBeenStoredTest`
- Unit under test: `LabelSaveError.mayHaveBeenStored()`
- Technique: decision table over all `DataError.Network.entries`
- Arrange: `Network(e)` for every entry `e`; `InvalidName(x)` for each `LabelNameFieldError`; `NotFound`.
- Act: call `mayHaveBeenStored()`.
- Expect: true exactly for the six named entries; false for every other `DataError.Network` entry, all `InvalidName` and `NotFound`.
- Must fail when: `SERIALIZATION` or `UNKNOWN` are left out, or it returns true for every `Network` error (a 4xx like a conflict would block the button).

### C11: `NotConnectedLabelRepository` fails every call
- Source: design.md §3
- Level: unit, `:feature:labels:data` commonTest (`NotConnectedLabelRepositoryTest`)
- Unit under test: `NotConnectedLabelRepository`
- Technique: equivalence class (each operation)
- Act: `labels()`, `createLabel("bug", Red)`, `updateLabel(id, "bug", Red)`, `deleteLabel(id)`.
- Expect: `labels()` is `Result.Error(DataError.Network.UNKNOWN)`; the three writes are `Result.Error(LabelSaveError.Network(UNKNOWN))`.
- Must fail when: any call returns success (for example an empty list, which would show the empty state in the running app instead of the error state D17 expects).

### C12: `RepositoryLabelSource` passes results through
- Source: design.md §3 ("adapts `labels()`")
- Level: unit, `RepositoryLabelSourceTest`
- Unit under test: `RepositoryLabelSource(repository).labels()`
- Technique: equivalence class (success, failure)
- Arrange: fake repository returning `[api, bug]`, then one returning `NO_INTERNET`.
- Act: call `labels()` on each.
- Expect: `Success([api, bug])` in the same order; `Error(NO_INTERNET)`.
- Must fail when: it re-sorts, drops labels, or maps every failure to `UNKNOWN`.

### C13: The app binds exactly one `LabelSource`, from the labels module
- Source: design.md §3 ("`AppModulesTest` checks that exactly one `LabelSource` resolves"); Migration Plan
- Level: unit, `:composeApp` `AppModulesTest`
- Unit under test: `appModules()` Koin graph
- Technique: boundary (zero / one / two bindings)
- Arrange: start Koin with `appModules()` and the test platform bindings already used by `AppModulesTest`.
- Act: `getAll<LabelSource>()`; `get<LabelSource>()`; `get<LabelRepository>()`.
- Expect: one `LabelSource`, of type `RepositoryLabelSource`; `LabelRepository` is `NotConnectedLabelRepository`.
- Must fail when: `:feature:boards:data` still binds `NotConnectedLabelSource` next to the new binding, or `labelsDataModule` is not added to `initKoin`.

### C14: The first load starts on creation
- Source: design.md §4 ("The first load starts in `init`"); `LabelsState` defaults
- Level: unit, `LabelsViewModelTest`
- Unit under test: `LabelsViewModel` init, `state`
- Technique: state transition (loading → loaded)
- Arrange: `labels()` held by a gate.
- Act: create the ViewModel; then release with `[api, bug]`.
- Expect: before release `labels == null`, `isLoading == true`, `loadFailed == false`, `labels()` called once; after release `labels` maps to `[api, bug]` with `PaletteColor` Blue and Red, `isLoading == false`.
- Must fail when: the load waits for a first action, or `labels` starts as an empty list (the empty state would flash).

### C15: A failed first load sets `loadFailed`
- Source: specs/labels/spec.md > Load error state; design.md §4
- Level: unit, `LabelsViewModelTest`
- Unit under test: `LabelsViewModel`
- Technique: state transition (loading → failed)
- Arrange: `labels()` returns `NO_INTERNET`.
- Act: create.
- Expect: `labels == null`, `isLoading == false`, `loadFailed == true`, no toast.
- Must fail when: a load failure also shows the refresh toast, or keeps `isLoading`.

### C16: `RetryClick` goes back to loading, then to the result
- Source: specs/labels/spec.md > Load error state > Try again; design.md §4 ("`RetryClick` sets `isLoading` and loads again")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `onAction(RetryClick)`
- Technique: state transition (failed → loading → loaded / failed again)
- Arrange: first `labels()` fails; parameterized second result: `[bug]` or `NO_INTERNET`.
- Act: `RetryClick` with the second call gated; release.
- Expect: while gated `isLoading == true`, `loadFailed == false`; after release either `labels == [bug]` or `loadFailed == true` again; no toast in either case.
- Must fail when: Retry keeps `loadFailed` true while loading (error and skeleton both show), or a second failure toasts.

### C17: `Refresh` keeps the state and sets `isRefreshing`
- Source: specs/labels/spec.md > Pull to refresh; design.md §4 ("`Refresh` keeps the current state, sets `isRefreshing`")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `onAction(Refresh)`
- Technique: state transition
- Arrange: loaded `[api]`; second `labels()` gated, then `[api, bug]`.
- Act: `Refresh`; release.
- Expect: while gated `isRefreshing == true`, `isLoading == false`, `labels == [api]`; after release `isRefreshing == false`, `labels == [api, bug]`, no toast.
- Must fail when: refresh reuses the first-load path (`isLoading` true, skeleton replaces the list).

### C18: A failed refresh keeps every shown state and toasts
- Source: specs/labels/spec.md > Failed refresh keeps the page
- Level: unit, `LabelsViewModelTest`
- Unit under test: `onAction(Refresh)`
- Technique: decision table over the shown state {list `[api]`, empty `[]`, load error}
- Arrange: the first result per row; the refresh fails with `NO_INTERNET`.
- Act: `Refresh`.
- Expect: `labels` and `loadFailed` equal their values before the refresh; `isRefreshing == false`; exactly one error toast "Couldn't refresh your labels. Check your connection and try again.".
- Must fail when: a failed refresh in the empty state turns into the error state, or in the error state shows no toast.

### C19: A successful refresh replaces the empty and error states
- Source: specs/labels/spec.md > Pull to refresh > Refresh from the error state; Pull to refresh ("also in the empty and load error states")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `onAction(Refresh)`
- Technique: state transition, parameterized {empty, load error}
- Arrange: first result `[]` or `NO_INTERNET`; refresh returns `[bug]`.
- Act: `Refresh`.
- Expect: `labels == [bug]`, `loadFailed == false`.
- Must fail when: a refresh success doesn't clear `loadFailed`, so the error state stays over the list.

### C20: `NewLabelClick` opens a fresh editor every time
- Source: specs/labels/spec.md > New label dialog > Open; decisions.md D7 ("opens with an empty name and Red")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `onAction(NewLabelClick)`, `LabelDialog.Editor`
- Technique: state transition (open → edit → cancel → reopen)
- Arrange: loaded `[api]`.
- Act: `NewLabelClick`; `NameChange("x")`; `ColorSelect(Violet)`; `SubmitClick` with `createLabel` returning `InvalidName(Invalid)`; `DismissDialog`; `NewLabelClick`.
- Expect: after the first and the last `NewLabelClick`: `Editor(editingId = null, name = "", color = Red, nameError = null, isSaving = false, isWaitingForReload = false)` and `canSubmit == true`; after `ColorSelect`, `color == Violet`.
- Must fail when: the editor keeps the previous draft, color or error after it was dismissed.

### C21: `EditClick` and `DeleteClick` open dialogs for that label
- Source: specs/labels/spec.md > Edit label dialog > Open; Delete label dialog > Confirm
- Level: unit, `LabelsViewModelTest`
- Unit under test: `onAction(EditClick(id))`, `onAction(DeleteClick(id))`
- Technique: equivalence class (first, last row)
- Arrange: loaded `[api(Blue), bug(Red)]`.
- Act: `EditClick(bug.id)`; dismiss; `DeleteClick(api.id)`.
- Expect: `Editor(editingId = bug.id, name = "bug", color = Red)`; then `Delete(id = api.id, name = "api", isDeleting = false)`.
- Must fail when: dialogs are opened by index and point to the wrong label.

### C22: No errors before the first submit
- Source: specs/labels/spec.md > Name errors ("Before the first submit, the dialogs SHALL show no field errors")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `NameChange` before `SubmitClick`
- Technique: state transition
- Arrange: loaded `[Bug]`; `NewLabelClick`.
- Act: `NameChange("x")`, `NameChange("")`, `NameChange("bug")`, `NameChange("a".repeat(31))`.
- Expect: after each, `nameError == null` and `canSubmit == true`.
- Must fail when: validation runs on every change from the start.

### C23: Submit validation per `text-length` with limit 30
- Source: specs/labels/spec.md > Name errors, Name error texts; cardigan-shared-specs `text-length` (normalization, code points, invalid characters); `domain-label` > Label name
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: `SubmitClick` on a new label
- Technique: boundary values, break vectors: whitespace-only, ideographic space, emoji, control characters, unpaired surrogate
- Arrange: loaded `[]`; `createLabel` echoes the name back as a label.
- Act: `NameChange(input)`, `SubmitClick`.
- Expect, per row (`sent` = `createLabel` called once with `normalizeText(input)` and no `nameError`; otherwise not called and `nameError` is the text):
  - `""` → "Enter a name."
  - `"   "` and `" \u3000\n"` → "Enter a name."
  - `"a".repeat(30)` → sent
  - `"a".repeat(31)` → "Use at most 30 characters."
  - `"  " + "a".repeat(30) + "  "` → sent, with `"a".repeat(30)`
  - `"👍".repeat(30)` → sent
  - `"👍".repeat(31)` → "Use at most 30 characters."
  - `"a\tb"`, `"a\nb"`, `"a\u0000b"` → "Use a single line without control characters."
  - `"a\uD83D"` → "Use a single line without control characters."
- Must fail when: the ViewModel counts UTF-16 units (`"👍".repeat(30)` rejected), skips normalization (padded 30 rejected), uses another max, or allows line breaks.

### C24: After the first submit, errors follow typing
- Source: specs/labels/spec.md > Name errors ("After the first submit, typing SHALL re-run these checks and the duplicate name check"); decisions.md D21
- Level: unit, `LabelsViewModelTest`
- Unit under test: `NameChange` after `SubmitClick`
- Technique: state transition (error → clear → clash → clear)
- Arrange: loaded `[Bug]`; New label; `SubmitClick` with `""`.
- Act: `NameChange("a")`; `NameChange("bug")`; `NameChange("bugs")`.
- Expect: "Enter a name." → `null` with `canSubmit` true → "You already have a label named “bug”." with `canSubmit` false → `null`; `createLabel` never called.
- Must fail when: only length rules run live and the clash check runs only on submit.

### C25: The clash check normalizes before folding and quotes the normalized typed name
- Source: specs/labels/spec.md > Duplicate name check ("`{name}` is the typed name after normalization"); decisions.md D21; design.md §4 ("Order: `validateName(normalizeText(name), 30)`, then `findNameClash`")
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: `SubmitClick`
- Technique: break vectors: surrounding whitespace, decomposed vs composed accents
- Arrange / Act / Expect:
  - loaded `[Bug]`, submit `"  bug "` → "You already have a label named “bug”."
  - loaded `[café]` (composed é), submit `"  CAFE\u0301 "` → "You already have a label named “CAFÉ”." (composed É)
  - In both: `createLabel` called 0 times.
- Must fail when: the check folds the raw input without `normalizeText` (no clash found), the message quotes the existing label, or the raw, untrimmed or decomposed input.

### C26: The clash check is skipped while the list isn't loaded
- Source: specs/labels/spec.md > Duplicate name check > List not loaded; decisions.md D10 ("loading or load error")
- Level: unit, `LabelsViewModelTest`, parameterized {first load still running, load error}
- Unit under test: `SubmitClick`
- Technique: state transition (submit while loading / after failure)
- Arrange: `labels()` gated forever, or failing; `createLabel` returns `bug`.
- Act: `NewLabelClick`, `NameChange("bug")`, `SubmitClick`.
- Expect: `createLabel` called once with `bug`; dialog closes; `labels` stays null and `createdWhileUnloaded == [bug]` (design.md §4 "Create from the load error state", C68).
- Must fail when: submit is blocked until the list is loaded (no request while the first load runs), or the created label alone becomes the loaded list.

### C27: Editing excludes the label itself but not the others
- Source: specs/labels/spec.md > Duplicate name check ("The label being edited SHALL NOT count as a clash")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` on an `Editor` with `editingId`
- Technique: decision table (own label / other label)
- Arrange: loaded `[api, bug]`; `updateLabel` echoes.
- Act: (a) Edit `bug`, `NameChange("BUG")`, Submit; (b) Edit `bug`, `NameChange("API")`, Submit.
- Expect: (a) `updateLabel(bug.id, "BUG", Red)` called; (b) "You already have a label named “API”." and no call.
- Must fail when: `exceptId` is not passed, or excludes every label.

### C28: Server-side name errors map to the field texts
- Source: specs/labels/spec.md > Name error texts ("using the server's `max` for `{n}`"; unknown code); design.md §2 (`LabelNameFieldError`)
- Level: unit, `LabelsViewModelTest`, parameterized over create and update
- Unit under test: `SubmitClick` result handling
- Technique: equivalence classes of `LabelNameFieldError`
- Arrange: loaded `[api]`; the write returns `InvalidName(x)`.
- Act: submit `release` (create) or edit `api` to `release` (update).
- Expect: `Required` → "Enter a name."; `TooLong(25)` → "Use at most 25 characters."; `Invalid` → "Use a single line without control characters."; in each, the editor stays with `release`, `isSaving == false`, `canSubmit == false`, no toast.
- Must fail when: `TooLong` always shows 30, or a field error closes the dialog or toasts.

### C29: Server `AlreadyUsed` uses the typed, normalized name
- Source: specs/labels/spec.md > Duplicate name check ("A server 409 … SHALL show the same text"); design.md §4 ("The clash text and a server `AlreadyUsed` both use the normalized typed name")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` result handling
- Technique: break vector: surrounding whitespace
- Arrange: loaded `[api]`; `createLabel` returns `InvalidName(AlreadyUsed)`.
- Act: submit `"  deploy "`.
- Expect: `createLabel` was called with `"deploy"`; `nameError` resolves to "You already have a label named “deploy”."; no toast.
- Must fail when: the message uses the raw text (`“  deploy ”`).

### C30: A server clash reloads in the background; a failed reload is silent
- Source: specs/labels/spec.md > Reload after a server clash; design.md §4 ("a background reload runs (no `isLoading`)… a failed one is silent")
- Level: unit, `LabelsViewModelTest`, parameterized over {create, update} × {reload succeeds with `[api, deploy]`, reload fails}
- Unit under test: background reload after `InvalidName(AlreadyUsed)`
- Technique: state transition, collaborator failure
- Arrange: loaded `[api, bug]` (update case edits `bug`); the write returns `InvalidName(AlreadyUsed)`.
- Act: submit `deploy`; let the reload finish.
- Expect: `labels()` called twice; `isLoading` never true after the first load (collect all states); the editor stays open; success → `labels` contains `deploy`; failure → `labels` unchanged, `loadFailed == false`, no toast.
- Must fail when: no reload follows a clash on edit, the reload shows the skeleton, or a failed background reload toasts or sets `loadFailed`.

### C31: A lost create waits for the background reload either way
- Source: specs/labels/spec.md > Create retry after a lost response; design.md §4 (`isWaitingForReload`, "until the reload ends either way")
- Level: unit, `LabelsViewModelTest`, parameterized over the reload result {`[api, deploy]`, `NO_INTERNET`} and the create error {`NO_INTERNET`, `SERVER_ERROR`}
- Unit under test: `SubmitClick` after a create error with `mayHaveBeenStored() == true`
- Technique: state transition, collaborator failure
- Arrange: loaded `[api]`; `createLabel` returns the error; second `labels()` gated.
- Act: submit `deploy`; check; release the reload; check; `SubmitClick`.
- Expect: while gated: `isWaitingForReload == true`, `canSubmit == false`, `isSaving == false`, one create-failure toast. After release: `isWaitingForReload == false`, `canSubmit == true`. Then: with `[api, deploy]` the clash text "“deploy”" shows and `createLabel` stays at 1 call; with the failed reload `createLabel` is called a second time.
- Must fail when: the wait ends only on a successful reload (button stuck after a failed reload), or `SERVER_ERROR` doesn't trigger the reload.

### C32: A create that surely didn't land does not wait
- Source: design.md §2 (`mayHaveBeenStored` false for 4xx), §4 ("after a create whose error `mayHaveBeenStored()`"); specs/labels/spec.md > Primary button state ("disabled only while a name error shows, a request runs, or the background reload after a lost create runs")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` after a create error with `mayHaveBeenStored() == false`
- Technique: decision table (complement of C31)
- Arrange: loaded `[api]`; `createLabel` returns `Network(e)` with a `DataError.Network` entry not in the six of C10.
- Act: submit `deploy`.
- Expect: `labels()` called once (no reload); `isWaitingForReload == false`; `canSubmit == true`; the create-failure toast shows.
- Must fail when: every create failure waits for a reload.

### C33: A successful create closes and places the server's label
- Source: specs/labels/spec.md > Create result; cardigan-shared-specs `text-length` > Backend stores and returns normalized text ("Clients SHALL display the value returned by the backend")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` success
- Technique: equivalence class, parameterized over start state {`[api, bug]`, `[]`} (the load error start is C68)
- Arrange: `createLabel` returns `Label(id = new, name = "backend", color = Violet)`.
- Act: New label, `NameChange("backend")`, `ColorSelect(Violet)`, Submit.
- Expect: `dialog == null`; `labels` is `[api, backend, bug]` / `[backend]` with `backend`'s color `Violet` and the server's id; `loadFailed == false`; no toast.
- Must fail when: the ViewModel builds the row from the typed input instead of the server's label, or appends it.

### C34: A successful edit replaces the row with the server's label
- Source: specs/labels/spec.md > Edit result
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` success on edit
- Technique: equivalence class
- Arrange: loaded `[api, bug(Red)]`; `updateLabel` returns `bug` with Orange.
- Act: Edit `bug`, `ColorSelect(Orange)`, Submit.
- Expect: `updateLabel(bug.id, "bug", Orange)` called once; `dialog == null`; `labels == [api, bug(Orange)]`; no toast.
- Must fail when: the row keeps Red, or the update sends only the changed field and drops the name (design says both are sent).

### C35: Unchanged edit decision table
- Source: specs/labels/spec.md > Unchanged edit sends nothing; design.md §4 ("normalized name and color equal the original")
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: `SubmitClick` on edit
- Technique: decision table (name same after normalization? × color same?)
- Arrange: loaded `[api, bug(Red), café(Blue)]` with composed `é`; `updateLabel` echoes.
- Act / Expect:
  - Edit `bug`, Submit without changes → closes, 0 calls
  - Edit `bug`, name `"bug "` → closes, 0 calls
  - Edit `café` (stored composed, `"caf\u00E9"`), name `"cafe\u0301"` → closes, 0 calls
  - Edit `bug`, name `"Bug"` → 1 call
  - Edit `bug`, color Orange → 1 call
- Must fail when: the check compares raw strings (trailing space and NFC rows send), or compares case-folded names (`Bug` row sends nothing).

### C36: Failed writes keep the dialog, toast once and don't repeat
- Source: specs/labels/spec.md > Failed writes keep the dialog open; decisions.md D10
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: create, update, delete failure with `Network(NO_INTERNET)`
- Technique: equivalence class per write, collaborator failure
- Arrange: loaded `[bug]`.
- Act / Expect:
  - create `deploy` → editor stays with `deploy`, `isSaving == false`; toast "Couldn't create the label. Check your connection and try again."
  - edit `bug` → `defect` → editor stays with `defect`; toast "Couldn't save “bug”. Check your connection and try again."
  - delete `bug` → `Delete(bug)` stays, `isDeleting == false`; toast "Couldn't delete “bug”. Check your connection and try again."
  - In each, after `advanceUntilIdle()` the write was called exactly once and the toast is of the error type.
- Must fail when: a failure closes the dialog, the toast names the typed name, or the write is retried automatically.

### C37: Update `NotFound` closes, removes and toasts the original name
- Source: specs/labels/spec.md > Label no longer exists > Edit a deleted label; design.md §4 ("with the original name")
- Level: unit, `LabelsViewModelTest`
- Unit under test: update result `NotFound`
- Technique: collaborator failure (resource gone)
- Arrange: loaded `[api, bug]`; `updateLabel` returns `NotFound`.
- Act: Edit `bug`, name `defect`, Submit.
- Expect: `dialog == null`; `labels == [api]`; one error toast "“bug” no longer exists.".
- Must fail when: `NotFound` uses the generic save toast or the typed name, or reloads instead of removing the row (web behavior, D10).

### C38: Delete success and delete `NotFound` both remove the row
- Source: specs/labels/spec.md > Delete label dialog > Deleted, Last label deleted; Label no longer exists > Delete a deleted label
- Level: unit, `LabelsViewModelTest`, parameterized over {success, `NotFound`} × {`[api, bug]`, `[bug]`}
- Unit under test: `ConfirmDeleteClick`
- Technique: equivalence class, boundary (last label)
- Act: `DeleteClick(bug.id)`, `ConfirmDeleteClick`.
- Expect: `dialog == null`; `labels == [api]` or `[]` (not `null`); no toast.
- Must fail when: removing the last label sets `labels` to `null` (skeleton or error instead of the empty state), or `NotFound` toasts.

### C39: Dismissing a dialog sends nothing
- Source: specs/labels/spec.md > Delete label dialog ("Cancel"); New label dialog ("Cancel")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `DismissDialog`
- Technique: state transition (open → dismissed)
- Arrange: loaded `[bug]`.
- Act: `DeleteClick(bug.id)`, `DismissDialog`; `EditClick(bug.id)`, `NameChange("x")`, `DismissDialog`.
- Expect: `dialog == null` each time; `deleteLabel` and `updateLabel` called 0 times; `labels == [bug]`.
- Must fail when: dismissing the delete dialog confirms it.

### C40: Dialogs can't be dismissed while saving or deleting
- Source: specs/labels/spec.md > Dialogs while saving; design.md §4 ("`DismissDialog` is ignored while `isSaving` or `isDeleting`")
- Level: unit, `LabelsViewModelTest`, parameterized over {create, update, delete}
- Unit under test: `DismissDialog` while a write is gated
- Technique: state transition (forbidden: dismiss while running)
- Arrange: loaded `[bug]`; the write gated.
- Act: start the write; `DismissDialog`; release with success.
- Expect: while gated, `isSaving == true` (or `isDeleting == true`), `canSubmit == false`, and the dialog is still there after `DismissDialog`; after release the success result applies (dialog closed, list updated).
- Must fail when: `DismissDialog` closes a running write's dialog, or dismissal drops the result.

### C41: A failed edit does not wait for a reload
- Source: specs/labels/spec.md > Create retry after a lost response (applies to creates); Primary button state ("disabled only while a name error shows, a request runs, or the background reload after a lost create runs")
- Level: unit, `LabelsViewModelTest`
- Unit under test: update failure with `Network(REQUEST_TIMEOUT)`
- Technique: decision table (operation × may-have-been-stored)
- Arrange: loaded `[bug]`; `updateLabel` returns the error.
- Act: Edit `bug`, name `defect`, Submit.
- Expect: `isWaitingForReload == false`; `canSubmit == true` right after the failure.
- Must fail when: the lost-response wait is applied to edits, blocking "Save".

### C42: The count is hidden while loading and in the error state; Desktop shows it
- Source: specs/labels/spec.md > Label count
- Level: UI, `LabelsRootStatesUiTest`, parameterized
- Unit under test: `LabelsRoot` header
- Technique: decision table (window class × load state), boundary (2 = first plural)
- Arrange / Expect:
  - Tablet, `labels()` gated → no node with text matching `"\\d+ labels?"`
  - Tablet, `labels()` fails → no count
  - Desktop 1440, `[api, bug]` → "2 labels"
- Must fail when: the header shows "0 labels" during loading or in the error state, or Desktop falls back to the phone layout.

### C43: "New label" works during the first load
- Source: specs/labels/spec.md > Loading state ("The 'New label' button SHALL stay available")
- Level: UI, `LabelsRootStatesUiTest`, parameterized {Phone (+ icon), Tablet (button)}
- Unit under test: `LabelsRoot`
- Technique: state transition (action while loading)
- Arrange: `labels()` gated.
- Act: tap "New label" (content description on Phone, text on Tablet).
- Expect: `labels_editor_dialog` shows with "Create label"; after typing `bug` and tapping "Create label", `createLabel` was called with `bug` (no local clash check while the list is not loaded).
- Must fail when: the header button is hidden or disabled while loading, or the submit is blocked until the load ends.

### C44: The empty state's "New label" opens the dialog
- Source: specs/labels/spec.md > Empty state ("a 'New label' button that opens the New label dialog")
- Level: UI, `LabelsRootStatesUiTest`
- Unit under test: `LabelsRoot` empty state
- Technique: equivalence class
- Arrange: Phone, `[]`.
- Act: tap the button with text "New label" in the empty state (not the + icon).
- Expect: `labels_editor_dialog` shows.
- Must fail when: the empty-state button has no click handler.

### C45: Edit on phone uses the same dialog as New label
- Source: specs/labels/spec.md > Edit label dialog ("On phones it SHALL use the New label dialog's phone layout"); design.md §4
- Level: UI, `LabelsRootStatesUiTest`
- Unit under test: `LabelsRoot` editor on Phone
- Technique: equivalence class
- Arrange: Phone, `[bug]`.
- Act: open Edit `bug`.
- Expect: inside `labels_editor_dialog`: the Name field, 20 nodes whose test tag starts with `labels_swatch_` (tag `labels_swatch_<Name>`, design.md §4, D20) with `labels_swatch_Red` selected, the color name "Red" and the preview text `bug` (two preview nodes plus the field).
- Must fail when: phone Edit uses a reduced dialog without swatches or preview.

### C46: While saving, fields, swatches and Cancel are disabled
- Source: specs/labels/spec.md > Dialogs while saving
- Level: UI, `LabelsRootStatesUiTest`, parameterized {create, delete} (A66 covers the delete button's progress)
- Unit under test: `LabelsRoot` dialogs while a write is gated
- Technique: state transition
- Arrange: `[bug]`; the write gated.
- Act: start the write.
- Expect: create: the Name field, every swatch, "Cancel" and "Create label" are not enabled, and "Create label" has `ProgressBarRangeInfo.Indeterminate` (design.md §4 accessibility hooks); delete: "Cancel" and "Delete label" are not enabled.
- Must fail when: "Cancel" stays enabled during a write, or the field can still be edited.

### C47: Accessibility labels and 48 dp touch targets
- Source: specs/labels/spec.md > Accessibility labels; decisions.md D19
- Level: UI, `LabelsRootStatesUiTest`
- Unit under test: `LabelsRoot`
- Technique: equivalence class per control
- Arrange: Phone with `[bug]`; then the New label dialog.
- Act: find content descriptions "Back", "New label", "Edit “bug”", "Delete “bug”", and each swatch.
- Expect: each exists once and its touch bounds are at least 48×48 dp (`assertTouchWidthIsAtLeast(48.dp)`, `assertTouchHeightIsAtLeast(48.dp)`, or the `assertTouchTarget` helper pattern from `BoardListUiTest`).
- Must fail when: a 24 dp icon button or swatch is used without a minimum touch target, or Delete has no content description.

### C48: The refresh indicator shows while refreshing and there is no refresh button
- Source: specs/labels/spec.md > Pull to refresh ("The app SHALL NOT show a refresh button… the indicator with 'Refreshing' SHALL show"); decisions.md D6, D20
- Level: UI, `LabelsRootStatesUiTest`
- Unit under test: `LabelsRoot` in `RefreshBox`
- Technique: state transition
- Arrange: `[bug]`; the refresh call gated.
- Act: swipe down on `labels_list`.
- Expect: while gated, the indicator reading "Refreshing" (as text or content description) exists (proposal.md "Copy", D20); after release it's gone. At no point is there a node with content description or text "Refresh".
- Must fail when: `isRefreshing` isn't passed to `RefreshBox`, so no indicator shows.

### C49: Labels navigation is single top and Back returns
- Source: specs/labels/spec.md > Labels page entry ("a Back button that returns to the previous screen"); design.md §4 (`navigateToLabels`, `launchSingleTop`)
- Level: UI, `:composeApp` app flow (`LabelsNavigationUiTest`)
- Unit under test: `navigateToLabels`, `labelsDestination(onBack)`
- Technique: state transition (open twice, back)
- Arrange: as A02 (Tablet) for the single-top part; as A01 (Phone) for Back.
- Act: Tablet: tap sidebar "Labels" twice, then read the back stack; Phone: open Labels from the menu, tap "Back".
- Expect: Tablet: exactly one `LabelsRoute` entry in the back stack. Phone: the board list shows again (its board name is visible) and no Labels page title.
- Must fail when: `navigateToLabels` pushes a second copy each time, or Back is not wired to `popBackStack`.

### C50: `LabelPickerContent` state table beyond the spec scenarios
- Source: design.md §5 ("What shows": `Idle` with null options → error; `options` empty → empty state; a cached list ignores `Loading` and `Failed`)
- Level: UI, `LabelPickerContentUiTest`, parameterized
- Unit under test: `LabelPickerContent`
- Technique: decision table (`options` null / empty / non-empty × `loadState`)
- Arrange / Expect:
  - `null`, `Idle` → `ERROR`
  - `[]`, `Loading` → `EMPTY`, no `SKELETON`
  - `[]`, `Failed` → `EMPTY`, no `ERROR`
  - `[api]`, `Idle` → `SEARCH` and `row(api.id)`; no `NO_MATCH`
- Must fail when: an empty cached list under `Loading` shows the skeleton, or the `when` has no branch for `null` + `Idle` (nothing shows).

### C51: (removed)
- Removed by the artifact review (D1): `LabelPickerContent` has no `visible` or `anchor`; the container belongs to the host.

### C52: `filterLabelOptions` cases
- Source: design.md §5 (`filterLabelOptions`: trimmed, NFC-normalized query, case-insensitive contains, all for a blank query, keeps input order); specs/label-picker/spec.md > Search
- Level: unit, `:core:designsystem` commonTest (`FilterLabelOptionsTest`)
- Unit under test: `filterLabelOptions(options, query)`
- Technique: equivalence classes, boundaries (empty options, empty query), break vectors: whitespace, non-ASCII case
- Arrange: options in host order `[bug, api, backend, Äpfel, "a b"]` (deliberately not sorted).
- Act / Expect:
  - `""` and `" \t "` → all five, same order
  - `"B"` → `[bug, backend, "a b"]` (order kept)
  - `" äpf "` → `[Äpfel]`
  - `"a b"` → `["a b"]` (inner space kept)
  - `"zzz"` → `[]`
  - options `[Café]` (composed é), `"CAFE\u0301"` → `[Café]` (NFC, D21)
  - options `[]`, `"a"` → `[]`
- Must fail when: it re-sorts, trims inner spaces, is case-sensitive for non-ASCII letters, skips NFC, or treats a tab-only query as a real query.

### C53: Retry is reported
- Source: specs/label-picker/spec.md > Error state ("a 'Try again' button that is reported to the host")
- Level: UI, `LabelPickerContentUiTest`
- Unit under test: `LabelPickerContent` error state
- Technique: equivalence class
- Arrange: `options = null`, `Failed`.
- Act: tap "Try again".
- Expect: the callback log is exactly `[retry]`.
- Must fail when: "Try again" is not wired to `onRetry`.

### C54: Tapping anywhere on a row toggles it
- Source: specs/label-picker/spec.md > Label rows ("Tapping anywhere on a row SHALL report a toggle")
- Level: UI, `LabelPickerContentUiTest`, parameterized over tap points {the name text, the left edge of the row (checkbox), the right edge of the row}
- Unit under test: `LabelPickerContent` rows
- Technique: equivalence class (tap positions)
- Arrange: options `[api]`, `selectedIds = {}`.
- Act: `performTouchInput { click(…) }` on `row(api.id)` at each point.
- Expect: the log is exactly `[toggle(api.id)]` per tap.
- Must fail when: only the checkbox is clickable, or the checkbox and the row both report (two toggles per tap).

### C55: "Go to Labels" and the popover's "Manage labels" report the right callback
- Source: specs/label-picker/spec.md > Links to the Labels page; design.md §5 (`onManageLabels`, `onGoToLabels`)
- Level: UI, `LabelPickerContentUiTest`
- Unit under test: `LabelPickerContent` links
- Technique: decision table (link × window class)
- Arrange / Act / Expect:
  - Phone, `options = []`: tap "Go to Labels" → log `[goToLabels]`
  - Tablet, options `[api]`: tap footer "Manage labels" → log `[manageLabels]`
- Must fail when: both links share one callback wired to the wrong parameter, or the footer link isn't clickable.

### C56: "Done" only reports a close
- Source: specs/label-picker/spec.md > Toggles apply at once ("'Done' SHALL only report that the picker closes"); design.md §5
- Level: UI, `LabelPickerContentUiTest`
- Unit under test: `LabelPickerContent` "Done" (swipe, outside tap and back belong to the host's container)
- Technique: equivalence class per close path
- Arrange: options `[api]`, `selectedIds = {api.id}`.
- Act: Phone: tap "Done".
- Expect: the log is exactly `[dismiss]`; `row(api.id)` stays On.
- Must fail when: "Done" also reports toggles or `onManageLabels`.

### C57: The picker shows only the host's query, never its own
- Source: specs/label-picker/spec.md > Picker shows the host's state ("SHALL show only what its host passes in… the search text"; "Every… search change… SHALL be reported")
- Level: UI, `LabelPickerContentUiTest`
- Unit under test: `LabelPickerContent` search field
- Technique: state transition (typing without host update)
- Arrange: options `[api, bug]`, `query = ""`; the host does not apply `onQueryChange`.
- Act: type `b` into `SEARCH`.
- Expect: `onQueryChange` recorded `"b"`; both rows still show; the field still shows the host's empty query.
- Must fail when: the picker keeps a local query state and filters by it.

### C58: Picker accessibility: search label and 48 dp targets
- Source: specs/label-picker/spec.md > Picker accessibility; decisions.md D19, D20; design.md §5
- Level: UI, `LabelPickerContentUiTest`
- Unit under test: `LabelPickerContent`
- Technique: equivalence class per control
- Arrange: Phone with options `[api]`; Phone with `[]`; Tablet with `[api]`; `null` + `Failed`.
- Act: inspect `SEARCH`, each row, "Done", "Manage labels", "Go to Labels", "Try again".
- Expect: `SEARCH` has the content description "Find a label" with an empty query (and the placeholder text "Find a label"); each control's touch bounds are at least 48×48 dp. (The non-empty query case is A69.)
- Must fail when: the empty field has no placeholder, or a link is a 20 dp text button.

### C59: The loaded list keeps the repository's order
- Source: design.md §4 ("The loaded list keeps the repository's order; only `LabelPlacement` sorts"); decisions.md D20
- Level: unit, `LabelsViewModelTest`
- Unit under test: `LabelsViewModel` first load and refresh
- Technique: equivalence class (unsorted input)
- Arrange: first `labels()` returns `[frontend, api]`; refresh returns `[zeta, bug]`.
- Act: create; `Refresh`.
- Expect: `labels` ids are `[frontend, api]`, then `[zeta, bug]`.
- Must fail when: the ViewModel sorts the loaded list.

### C60: Retry and Refresh are ignored while a first load, retry or refresh runs
- Source: specs/labels/spec.md > Pull to refresh ("A pull to refresh or 'Try again' while the first load or a refresh runs SHALL be ignored"); design.md §4
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: `onAction(Refresh)`, `onAction(RetryClick)`
- Technique: state transition (forbidden: twice, while loading)
- Arrange / Act / Expect (the running load is held by a gate; count `labels()` calls):
  - first load running, `Refresh` → 1 call, `isRefreshing == false`
  - first load running, `RetryClick` → 1 call
  - retry running (after a failed first load), `RetryClick` and `Refresh` → 2 calls
  - refresh running, `Refresh` and `RetryClick` → 2 calls, `isLoading == false`
- Must fail when: either action starts a load unconditionally, or Retry during a refresh switches to the skeleton.

### C61: A refresh runs during a background reload and its result replaces the background one
- Source: specs/labels/spec.md > Pull to refresh ("a background reload SHALL NOT block a pull to refresh"); design.md §4 behavior notes (D20, D22)
- Level: unit, `LabelsViewModelTest`
- Unit under test: background reload after `InvalidName(AlreadyUsed)` + `Refresh`
- Technique: state transition, ordering of concurrent loads
- Arrange: first `labels()` `[api]`; create returns `InvalidName(AlreadyUsed)`; background reload gated (result `[api, deploy]`); refresh gated (result `[api, deploy, zeta]`).
- Act: submit `deploy`; `Refresh`; release the background reload; then release the refresh.
- Expect: `Refresh` sets `isRefreshing == true` and calls `labels()` a third time; after both releases `labels` is `[api, deploy, zeta]` and `isRefreshing == false`. (The order where the background reload ends last is C66.)
- Must fail when: `Refresh` is ignored during a background reload, or the background reload clears `isRefreshing`.

### C62: Submit and confirm are ignored while a request or the lost-create reload runs
- Source: specs/labels/spec.md > Dialogs while saving ("Another submit or delete while the request runs SHALL be ignored"); design.md §4 ("`SubmitClick` and `ConfirmDeleteClick` are ignored while `isSaving`, `isDeleting` or `isWaitingForReload`")
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: `onAction(SubmitClick)`, `onAction(ConfirmDeleteClick)`
- Technique: state transition (forbidden: twice)
- Arrange / Act / Expect:
  - create gated, `SubmitClick` ×2 → `createLabel` 1 call
  - update gated, `SubmitClick` ×2 → `updateLabel` 1 call
  - delete gated, `ConfirmDeleteClick` ×2 → `deleteLabel` 1 call
  - create failed with `REQUEST_TIMEOUT`, reload gated, `SubmitClick` → `createLabel` still 1 call
- Must fail when: the ViewModel relies only on the disabled button and sends every action through.

### C63: A server field error is replaced by the local result on the next change
- Source: specs/labels/spec.md > Name errors ("a server field error SHALL disappear as soon as the name changes"); decisions.md D21; design.md §4
- Level: unit, `LabelsViewModelTest`, decision table
- Unit under test: `NameChange` after a server `InvalidName`
- Technique: decision table (server error × local result of the new name × list loaded)
- Arrange / Act / Expect:
  - loaded `[api]`, create returns `InvalidName(TooLong(25))` for `release`; `NameChange("releases")` → `nameError == null`
  - loaded `[api]`, create returns `AlreadyUsed` for `deploy`, background reload returns `[api, deploys]`; `NameChange("deploys")` → "You already have a label named “deploys”."
  - load error state, create returns `AlreadyUsed` for `deploy`, background reload fails; `NameChange("deploys")` → `nameError == null` (check skipped, list not loaded)
  - loaded `[api]`, create returns `Invalid` for `rel`; `NameChange("")` → "Enter a name."
- Must fail when: server errors stick until the next submit, or the clash check runs against a list that isn't loaded.

### C64: `CardiganButton` reports indeterminate progress only while loading
- Source: design.md §4 accessibility hooks ("`CardiganButton` gains `progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate` semantics while `isLoading`")
- Level: UI, `:core:designsystem` commonTest (`CardiganButtonUiTest`)
- Unit under test: `CardiganButton(isLoading = …)`
- Technique: equivalence class (loading true / false), state transition
- Arrange: a button with text "Save" whose `isLoading` is held in `mutableStateOf(false)`.
- Act: show; set `isLoading = true`; set it back to `false`.
- Expect: no node in the button has `ProgressBarRangeInfo.Indeterminate` while false; one has it while true.
- Must fail when: the spinner is drawn without semantics, or the semantics stay after loading ends.

### C65: Update sends the normalized name
- Source: specs/labels/spec.md > Name errors ("Requests SHALL carry the normalized name"); decisions.md D20; design.md §4
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` on edit
- Technique: break vectors: surrounding whitespace, decomposed accent
- Arrange: loaded `[bug(Red)]`; `updateLabel` echoes.
- Act: Edit `bug`, `NameChange("  de\u0301fect ")`, Submit.
- Expect: `updateLabel(bug.id, "défect", Red)` with composed `é`.
- Must fail when: update passes the raw or only trimmed text.

### C66: A background result that arrives after a later refresh or retry is dropped
- Source: design.md §4 behavior notes ("A background result that arrives after a refresh started later is dropped… a background result applies only if no refresh or retry started after it"; "the editor holds `isWaitingForReload = true` until the reload ends either way"); decisions.md D22
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: background reload vs `Refresh` / `RetryClick`
- Technique: state transition, ordering of concurrent loads (late response)
- Arrange / Act / Expect (each load held by its own gate; release the newer load first, then the background reload):
  - loaded `[api]`; create `deploy` returns `InvalidName(AlreadyUsed)`; background reload gated (result `[api, deploy]`); `Refresh` gated (result `[api, zeta]`). Release refresh, then background → `labels` stays `[api, zeta]`, `isRefreshing == false`, no toast.
  - load error state; create `deploy` returns `InvalidName(AlreadyUsed)`; background reload gated (result `[deploy]`); dismiss the editor; `RetryClick` gated (result `[api]`). Release retry, then background → `labels == [api]`, `loadFailed == false`, `isLoading == false`.
  - loaded `[api]`; create `deploy` returns `Network(REQUEST_TIMEOUT)`; background reload gated (result `[api, deploy]`); `Refresh` gated (result `[api]`). Release refresh, then background → `labels == [api]`; after the background reload ends `isWaitingForReload == false` and `canSubmit == true`; a following `SubmitClick` sends a second `createLabel` (the dropped list doesn't trigger the clash check).
- Must fail when: the last response wins, so the late background result overwrites the newer list; or a dropped background result never clears `isWaitingForReload`, leaving "Create label" disabled.

### C67: A load that started before a successful write doesn't replace its result
- Source: specs/labels/spec.md > Pull to refresh > Refresh older than a write; design.md §4 behavior notes ("A successful create, edit or delete also advances the generation…")
- Level: unit, `LabelsViewModelTest`, parameterized
- Unit under test: load results vs. successful writes
- Technique: state transition, ordering of concurrent loads (stale response)
- Arrange / Act / Expect (each call held by its own gate):
  - loaded `[api]`; `Refresh` gated (result `[api]`); create `deploy` succeeds; release refresh → `labels == [api, deploy]`, `isRefreshing == false`, no toast.
  - loaded `[api, bug]`; `Refresh` gated (result `[api, bug]`); delete `bug` succeeds; release refresh → `labels == [api]`.
  - loaded `[api]`; create `deploy` returns `InvalidName(AlreadyUsed)`; background reload gated (result `[api, deploy]`); `NameChange("deploys")`, create `deploys` succeeds; release background → `labels == [api, deploys]`.
- Must fail when: a stale load overwrites a successful write, or a dropped refresh leaves the indicator running or shows the refresh toast.

### C68: A create from the load error state shows the label and reloads
- Source: specs/labels/spec.md > Create result > Created from the load error state; design.md §4 ("Create from the load error state")
- Level: unit, `LabelsViewModelTest`
- Unit under test: `SubmitClick` success while `labels == null`
- Technique: state transition (error → created → reloaded), decision table (reload succeeds / fails)
- Arrange: first load fails; `createLabel` returns `backend` (Violet); the second `labels()` gated.
- Act: New label, `NameChange("backend")`, Submit; check; release the reload with `[api, backend]` (case 1) or a failure (case 2).
- Expect: after the create: `dialog == null`, `labels == null`, `createdWhileUnloaded == [backend]`, `labels()` called twice, no toast. Case 1: `labels == [api, backend]`, `createdWhileUnloaded` empty, `loadFailed == false`. Case 2: `labels == null`, `createdWhileUnloaded == [backend]`, no toast; a following create of `BACKEND` sends the request (clash check skipped).
- Must fail when: the created label alone becomes the loaded list (count and clash check run against it), or no background reload starts.
