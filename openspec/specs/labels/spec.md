# labels Specification

## Purpose

Defines how the Android and iOS app shows the user's labels and lets them create, edit and delete them: entry points, layouts per window class, list states, refresh, the label dialogs, name validation, and how writes and failures behave. Label, text and error rules are in cardigan-shared-specs `domain-label`, `text-length`, `api-conventions` and `api-errors`.

## Requirements

### Requirement: Labels page entry
The "Labels" item in the phone ⋯ menu and the "Labels" entry in the tablet and desktop sidebar SHALL open the Labels page. On the Labels page, the sidebar SHALL show "Labels" as selected, and only that item SHALL report the selected state to screen readers. On phones, the app bar SHALL have a Back button that returns to the previous screen.

#### Scenario: Open from the phone menu
- **WHEN** the user taps ⋯ in the phone board list bar and chooses "Labels"
- **THEN** the Labels page opens with the title "Labels" and a Back button

#### Scenario: Open from the sidebar
- **WHEN** the user taps "Labels" in the sidebar on a tablet
- **THEN** the Labels page opens next to the sidebar, "Labels" is selected in it and "All boards" is not

### Requirement: Layout follows the window class
In the Phone window class, the page SHALL show an app bar with "Labels", Back and a "New label" icon button, then the hint "Labels are shared across all your boards." and the list. In the Tablet and Desktop window classes, it SHALL show a page header with "Labels", the label count and a "New label" button next to the sidebar, then the hint and the list. The layout SHALL depend only on the window class.

#### Scenario: Phone
- **WHEN** the window is 390 dp wide and the user has 7 labels
- **THEN** the app bar shows Back, "Labels" and the + button, and no count shows

#### Scenario: Tablet portrait
- **WHEN** the window is 834 dp wide and the user has 7 labels
- **THEN** the header shows "Labels", "7 labels" and "New label" next to the sidebar

### Requirement: Label count
In the Tablet and Desktop window classes, the header SHALL show "1 label" or "{n} labels" for the loaded labels. The count SHALL be hidden while the first load runs, in the load error state and when there are no labels.

#### Scenario: One label
- **WHEN** the user has exactly one label
- **THEN** the header reads "1 label"

#### Scenario: No labels
- **WHEN** the load returns no labels
- **THEN** the header shows no count

### Requirement: Label rows
Each row SHALL show the label's color dot and its name as returned by the server, an Edit button and a Delete button. A loaded list SHALL show in the order the server returns, which follows cardigan-shared-specs `api-conventions` "Label list order". After a create or an edit, the app SHALL place that label in this order itself, comparing names after full Unicode default case folding.

#### Scenario: Server order
- **WHEN** the server returns the labels `api`, `Bug`, `frontend`
- **THEN** the rows read `api`, `Bug`, `frontend`

#### Scenario: Placing with case folding
- **WHEN** the user has `STRASSE2` and creates `straße1`
- **THEN** `straße1` shows before `STRASSE2`

#### Scenario: Renamed label moves
- **WHEN** the user renames `api` to `zeta` and the server accepts it
- **THEN** `zeta` shows as the last row

### Requirement: Loading state
While the first load runs, the page SHALL show the loading skeleton rows. The "New label" button SHALL stay available. When a create finishes while the first load runs, that load's result SHALL be dropped; if the background reload then fails, the list SHALL stay not loaded (count hidden, local clash check skipped).

#### Scenario: First load
- **WHEN** the Labels page opens
- **THEN** skeleton rows show until the load ends

#### Scenario: Create while loading
- **WHEN** the first load runs and the user taps "New label"
- **THEN** the New label dialog opens and a submitted name is sent without a local clash check

#### Scenario: Create finishes while the first load runs
- **WHEN** a create succeeds while the first load still runs, and the background reload that follows fails
- **THEN** the first load's result is dropped and the list stays not loaded: the created label shows, the count stays hidden and the local clash check stays skipped

### Requirement: Empty state
When the load returns no labels, the page SHALL show "No labels yet" with "Labels work across all your boards. Create one, then add it to cards from the card detail." and a "New label" button that opens the New label dialog.

#### Scenario: No labels
- **WHEN** the load returns an empty list
- **THEN** "No labels yet" shows with its text and "New label"

### Requirement: Load error state
When the first load fails, the page SHALL show "Couldn’t load your labels" with "Check your connection and try again." and a "Try again" button. "Try again" SHALL start a new load and show the loading state.

#### Scenario: Load fails
- **WHEN** the first load fails because there is no network
- **THEN** the error state shows with "Try again"

#### Scenario: Try again
- **WHEN** the user taps "Try again"
- **THEN** the skeleton shows and the labels load again

### Requirement: Pull to refresh
On every window class, the user SHALL refresh the list by pulling it down, also in the empty and load error states. The app SHALL NOT show a refresh button. While a refresh runs, the indicator with "Refreshing" SHALL show above the list. A pull to refresh or "Try again" while the first load or a refresh runs SHALL be ignored; a background reload SHALL NOT block a pull to refresh.

#### Scenario: Refresh shows new labels
- **WHEN** a label was created on another device and the user pulls to refresh
- **THEN** the list reloads and shows the new label in its place

#### Scenario: Refresh from the error state
- **WHEN** the load error state shows and a pull to refresh succeeds
- **THEN** the list replaces the error state

#### Scenario: Pull during a refresh
- **WHEN** a refresh runs and the user pulls again
- **THEN** no second load starts

#### Scenario: Pull during a background reload
- **WHEN** a background reload after a 409 runs and the user pulls to refresh
- **THEN** the refresh starts and "Refreshing" shows

### Requirement: Stale loads don't undo writes
A refresh or reload that started before a create, edit or delete succeeded SHALL NOT replace the list; the write's result stays.

#### Scenario: Refresh older than a write
- **WHEN** a refresh runs, the user creates `deploy`, and the create succeeds before the refresh returns a list without `deploy`
- **THEN** `deploy` stays in the list and the indicator stops without a toast

### Requirement: Failed refresh keeps the page
When a refresh fails, the page SHALL keep what it shows (list, empty state or load error state), stop the indicator and show the error toast "Couldn't refresh your labels. Check your connection and try again.".

#### Scenario: Refresh without network
- **WHEN** 7 labels show and a refresh fails
- **THEN** the 7 labels stay and the error toast shows

### Requirement: New label dialog
"New label" SHALL open the New label dialog with an empty Name field, the Color swatches with Red selected and its color name shown below them, a Preview of the label as a chip and as a small label, and "Cancel" and "Create label". The preview SHALL follow the typed name and the selected color.

#### Scenario: Open
- **WHEN** the user taps "New label"
- **THEN** the dialog opens with an empty name, Red selected, "Red" below the swatches and "Create label" enabled

#### Scenario: Preview follows input
- **WHEN** the user types `backend` and selects Violet
- **THEN** the preview shows `backend` with a violet dot as a chip and as a label, and "Violet" shows below the swatches

### Requirement: Edit label dialog
"Edit" on a row SHALL open the Edit label dialog with the label's name and color filled in, the same fields and preview as New label, and "Cancel" and "Save". On phones it SHALL use the New label dialog's phone layout.

#### Scenario: Open
- **WHEN** the user taps Edit on `bug` with the color Red
- **THEN** the dialog "Edit label" opens with `bug`, Red selected and "Save"

### Requirement: Unchanged edit sends nothing
If the normalized name equals the current name and the color is unchanged, "Save" SHALL close the Edit label dialog without a request.

#### Scenario: Trailing space only
- **WHEN** the user adds a trailing space to `bug` and taps Save without changing the color
- **THEN** the dialog closes and no request is sent

### Requirement: Name errors
Before the first submit, the dialogs SHALL show no field errors. On submit, the app SHALL check the name per cardigan-shared-specs `text-length` with the limit 30 and SHALL NOT send the request if a check fails. After the first submit, typing SHALL re-run these checks and the duplicate name check, and a server field error SHALL disappear as soon as the name changes. Requests SHALL carry the normalized name.

#### Scenario: Empty name
- **WHEN** the user submits an empty name
- **THEN** "Enter a name." shows under Name, no request is sent and "Create label" is disabled

#### Scenario: Error clears while typing
- **WHEN** "Enter a name." shows and the user types `a`
- **THEN** the error disappears and "Create label" is enabled

#### Scenario: Server error clears on change
- **WHEN** the loaded list has no `deploys`, the server answered `ALREADY_USED` for `deploy`, and the user types `s`
- **THEN** the clash message disappears and "Create label" is enabled

#### Scenario: Normalized name sent
- **WHEN** the user creates `  backend ` and the check passes
- **THEN** the create request carries `backend`

### Requirement: Primary button state
The dialog's primary button SHALL be disabled only while a name error shows, a request runs, or the background reload after a lost create runs.

#### Scenario: Enabled before the first submit
- **WHEN** the New label dialog is open, no name error shows and no request runs
- **THEN** "Create label" is enabled

### Requirement: Name error texts
Name errors SHALL read: required "Enter a name."; over the limit "Use at most {n} characters." with `{n}` = 30; a forbidden character "Use a single line without control characters.". A server field error for `name` SHALL show the same text, using the server's `max` for `{n}`. An unknown server code for `name` SHALL show "Use a single line without control characters.".

#### Scenario: Too long
- **WHEN** the user submits a name with a normalized length of 31
- **THEN** "Use at most 30 characters." shows and no request is sent

#### Scenario: Unknown server code
- **WHEN** the server answers 400 with an unknown code for `name`
- **THEN** "Use a single line without control characters." shows under Name and the dialog stays open

### Requirement: Duplicate name check
While the list is loaded, a name whose full Unicode default case folding equals that of another loaded label SHALL show "You already have a label named “{name}”." without a request, where `{name}` is the typed name after normalization. The label being edited SHALL NOT count as a clash. While the list is not loaded, the check SHALL be skipped. A server 409 with `name` `ALREADY_USED` SHALL show the same text.

#### Scenario: Different case
- **WHEN** the user has `Bug` and submits a new label named ` bug `
- **THEN** "You already have a label named “bug”." shows and no request is sent

#### Scenario: Case folding beyond lowercase
- **WHEN** the user has `Straße` and submits a new label named `STRASSE`
- **THEN** the clash message shows and no request is sent

#### Scenario: Recase own label
- **WHEN** the user edits `bug` and saves it as `Bug`
- **THEN** no clash shows and the request is sent

#### Scenario: List not loaded
- **WHEN** the load error state shows and the user creates `bug`
- **THEN** the request is sent and the server decides

#### Scenario: Server clash
- **WHEN** the name isn't in the loaded list but the server answers 409 with `name` `ALREADY_USED`
- **THEN** the clash message shows under Name and the dialog stays open

### Requirement: Reload after a server clash
After a 409 `ALREADY_USED`, the list SHALL reload in the background without showing the loading state. The dialog SHALL stay open.

#### Scenario: Label created elsewhere
- **WHEN** `deploy` was created on another device and the user's create of `deploy` gets 409
- **THEN** the dialog shows the clash message and the list behind it reloads and shows `deploy`

### Requirement: Create result
After a successful create, the dialog SHALL close and the new label SHALL appear in the list in its place, as returned by the server. No toast SHALL show. If the page showed the empty state, the list SHALL replace it. If the page showed the load error state, the app SHALL show the new label and start a background reload; the count SHALL stay hidden and the local clash check SHALL stay skipped until a load succeeds.

#### Scenario: Created
- **WHEN** the user creates `backend` with Violet and the server answers 201
- **THEN** the dialog closes and `backend` shows with a violet dot between `api` and `bug`

#### Scenario: Created from the load error state
- **WHEN** the load error state shows, the user creates `backend`, and the background reload returns `api`, `backend`
- **THEN** only `backend` shows with no count until the reload ends, then `api` and `backend` show with the count

### Requirement: Edit result
After a successful edit, the dialog SHALL close and the row SHALL show the name and color as returned by the server. No toast SHALL show.

#### Scenario: Recolored
- **WHEN** the user changes `bug` from Red to Orange and the server accepts it
- **THEN** the dialog closes and `bug` shows with an orange dot

### Requirement: Delete label dialog
"Delete" on a row SHALL open the confirmation "Delete label “{name}”?" with "It will be removed from every card that uses it, on all boards. This can’t be undone.", "Cancel" and "Delete label". A successful delete SHALL close the dialog, remove the row and show no toast.

#### Scenario: Confirm
- **WHEN** the user taps Delete on `bug`
- **THEN** the dialog reads "Delete label “bug”?" with its body text

#### Scenario: Deleted
- **WHEN** the user confirms and the server answers 204
- **THEN** the dialog closes and `bug` is gone from the list

#### Scenario: Last label deleted
- **WHEN** the user deletes the only label
- **THEN** the empty state shows

### Requirement: Dialogs while saving
While a create, edit or delete request runs, the primary button SHALL show its spinner and report indeterminate progress to screen readers, the fields, swatches and "Cancel" SHALL be disabled, and the dialog SHALL NOT close by back, tapping outside or any other dismiss. Another submit or delete while the request runs SHALL be ignored, so exactly one request is sent.

#### Scenario: Back while saving
- **WHEN** "Create label" is saving and the user does the back gesture
- **THEN** the dialog stays open and the request continues

#### Scenario: Busy button
- **WHEN** "Delete label" is deleting
- **THEN** the button reports indeterminate progress

#### Scenario: Double submit
- **WHEN** the user submits "Create label" twice before the first request ends
- **THEN** exactly one create request is sent

### Requirement: Failed writes keep the dialog open
When a write fails because of the network, a 5xx response, an error without a field, or a field error for a field other than `name`, the dialog SHALL stay open with its input and show the error toast "Couldn't create the label. Check your connection and try again.", "Couldn't save “{name}”. Check your connection and try again." or "Couldn't delete “{name}”. Check your connection and try again.", with the label's current name. A failed write SHALL NOT be repeated automatically.

#### Scenario: Edit without network
- **WHEN** saving `bug` as `defect` fails because there is no network
- **THEN** the dialog stays open with `defect` and the toast "Couldn't save “bug”. Check your connection and try again." shows

### Requirement: Create retry after a lost response
After a create fails without a response or with a 5xx response, the list SHALL reload in the background and "Create label" SHALL stay disabled until that reload ends, whether it succeeds or fails. If the create had reached the server, the reloaded list SHALL make a retry show the clash message instead of sending a duplicate request.

#### Scenario: Create reached the server
- **WHEN** creating `deploy` times out, the server had stored it, and the background reload returns `deploy`
- **THEN** "Create label" is disabled until the reload ends, and tapping it then shows "You already have a label named “deploy”." without a request

#### Scenario: Create did not reach the server
- **WHEN** creating `deploy` fails without a response and the reload doesn't contain `deploy`
- **THEN** "Create label" is enabled again after the reload and a retry sends the request

### Requirement: Label no longer exists
An edit that gets 404 `NOT_FOUND` SHALL close the dialog, remove the row and show the error toast "“{name}” no longer exists.". A delete that gets 404 `NOT_FOUND` SHALL be handled as a successful delete. Saving an edit whose label is no longer in the shown list SHALL close the dialog silently, with no request and no toast.

#### Scenario: Edit a deleted label
- **WHEN** the user edits `bug`, which was deleted on another device
- **THEN** the dialog closes, `bug` disappears and the toast "“bug” no longer exists." shows

#### Scenario: Edited label left the list
- **WHEN** the Edit label dialog is open for `bug`, a reload removes `bug` from the list, and the user taps "Save"
- **THEN** the dialog closes with no request and no toast

#### Scenario: Delete a deleted label
- **WHEN** the user deletes `bug` and the server answers 404
- **THEN** the dialog closes and `bug` disappears without an error

### Requirement: Accessibility labels
Controls without visible text SHALL have accessibility labels from string resources: "Back", "New label", "Edit “{name}”" and "Delete “{name}”". Each color swatch SHALL read its color name and whether it is selected. Every interactive element SHALL have a touch target of at least 48 dp.

#### Scenario: Row buttons
- **WHEN** a screen reader focuses the Edit button of `bug`
- **THEN** it reads "Edit “bug”"

#### Scenario: Swatch
- **WHEN** a screen reader focuses the selected Violet swatch
- **THEN** it reads "Violet" and that it is selected
