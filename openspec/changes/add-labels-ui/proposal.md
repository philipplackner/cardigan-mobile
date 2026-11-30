# Proposal

## Why

Users can see labels on cards but can't manage them, and card detail needs a way to pick labels. Chunk `mob-labels-ui` builds the Labels page and a reusable label picker against repository interfaces now, so `mob-card-detail-ui` can use the picker, `mob-search-filter` can use the labels, and `mob-labels-connect` only has to add the HTTP calls (D17).

## What Changes

- **Labels page** in `:feature:labels:presentation`, opened from the existing "Labels" item in the phone ⋯ menu and the tablet/desktop sidebar (D2):
  - Phone: app bar with Back and +. Tablet and desktop: sidebar with "Labels" selected, header "Labels" with "{n} labels" and "New label" (D2).
  - Rows with color dot, name, Edit and Delete, sorted by case-folded name (D3).
  - States: loading skeleton, "No labels yet", load error "Couldn’t load your labels" with "Try again" (D5). Pull to refresh with the board list's failure toast pattern (D6).
- **New label / Edit label dialogs**: name, 20 swatches (Red preselected for new labels), preview. Edit reuses the New label layout on phone (D7).
- **Name validation**: shared `text-length` rules (1–30), local duplicate check with full case folding, server `ALREADY_USED` and unknown codes (D9).
- **Stale loads**: a refresh or reload that started before a successful write never replaces the list. A create from the load error state shows the new label and reloads in the background.
- **Writes wait for the server**: dialogs stay open with toasts on failure, edit 404 removes the row, delete 404 counts as success, unchanged edit sends nothing, background reload after 409 and after a create without a response or with 5xx (D10). **Delete label** confirmation from Figma (D11).
- **Label picker** in `:core:designsystem`: stateless content without a container (card detail shows it in a bottom sheet on phone and a popover on tablet and desktop), phone and wide layouts, search "Find a label" over the host's unfiltered list, skeleton, error, empty and no-match states, "Manage labels" / "Go to Labels". Card detail owns its state (D12–D15).
- **`:core:domain`**: full Unicode case folding from a generated CaseFolding.txt table; `LabelOrder` uses it instead of `lowercase()` (D8).
- **`:feature:labels:domain`**: `LabelRepository` (list, create, update, delete) and its error types. **`:feature:labels:data`**: NotConnected implementations of `LabelRepository` and `LabelSource`, replacing the boards module's `NotConnectedLabelSource` binding (D17).
- **`:composeApp`**: the Labels route and the `onLabelsClick` wiring.

### Copy

From Figma, unchanged: "Labels", "Labels are shared across all your boards.", "New label", "{n} labels" (plurals), "No labels yet", "Labels work across all your boards. Create one, then add it to cards from the card detail.", "Name", "Color", "Preview", "Cancel", "Create label", "Edit label", "Save", "Delete label “{name}”?", "It will be removed from every card that uses it, on all boards. This can’t be undone.", "Delete label", "Find a label", "Manage labels", "Labels are shared across boards", "Done", "You don’t have any labels yet", "Create labels on the Labels page, then come back to add them to this card.", "Go to Labels".

Confirmed via the orchestrator (D5, D6, D9, D10, D13, D15, D20):
- Labels page: "Couldn’t load your labels" / "Check your connection and try again." / "Try again"
- Picker: "Couldn't load your labels" (straight apostrophe) / "Check your connection and try again." (`label_picker_load_failed_body`) / "Try again"
- "Refreshing" (pull-to-refresh indicator)
- "Couldn't refresh your labels. Check your connection and try again."
- "Enter a name." / "Use at most {n} characters." / "Use a single line without control characters."
- "You already have a label named “{name}”."
- "Couldn't create the label. Check your connection and try again."
- "Couldn't save “{name}”. Check your connection and try again."
- "Couldn't delete “{name}”. Check your connection and try again."
- "“{name}” no longer exists."
- "No labels match “{query}”."

Accessibility labels (D19, D20): "Back", "New label", "Edit “{name}”", "Delete “{name}”", color names on swatches, "Find a label" on the picker's search field.

## Capabilities

### New Capabilities
- `labels`: the Labels page on Android and iOS: entry points, layouts per window class, list states, refresh, the New, Edit and Delete label dialogs, name validation, and how writes and failures behave.
- `label-picker`: the reusable picker card detail uses to choose a card's labels: sheet and popover layouts, search, loading, error, empty and no-match states, and what it reports to its host.

### Modified Capabilities
- (none) `board-list` already lists the "Labels" entry; this change only gives it a destination, specified in `labels`. `design-system` keeps its requirements.

### Shared-spec requirements

This change implements or depends on:
- cardigan-shared-specs `domain-label`: "Labels have a backend-assigned identifier", "Labels are shared across a user's boards", "Label name", "Label names are unique per user ignoring case", "Label color is a palette name", "Deleting a label removes it from cards".
- cardigan-shared-specs `domain-card`: "Card labels are a set sorted by name" (picker order, `LabelOrder`).
- cardigan-shared-specs `api-conventions`: "Label list order", "Retries after a lost response".
- cardigan-shared-specs `api-errors`: "Field errors identify the field and rule", "Uniqueness clashes are conflicts", "Other users' data is not found, never forbidden", "Deleting a missing resource is not found", "Clients handle unknown error codes by status".
- cardigan-shared-specs `text-length`: "Text is normalized before validation", "Length is counted in Unicode code points", "Invalid characters are rejected", "Clients validate with the same rule".

## Impact

- **New code** in `feature/labels/{domain,data,presentation}`, `core/designsystem` (picker), `core/domain` (case folding, generated table) and `composeApp` (route, navigation).
- **Changed code**: `LabelOrder` in `:core:domain` now case-folds fully, which changes the board view's chip order only for names where folding differs from lowercasing. The boards data module no longer binds `NotConnectedLabelSource`.
- **Card detail** (`mob-card-detail-ui`, same branch) uses the picker and its strings and test tags; it owns loading via `LabelSource`, query, selection and dropping gone labels (D12, D16).
- **Running app**: with only NotConnected repositories, the Labels page shows its load error state until `mob-labels-connect` (D17).
- **Dependencies**: none new. The case-folding table is generated once from Unicode data and checked in.
- **Backend**: `/labels` endpoints exist; mapping them is `mob-labels-connect`.
- **Tests**: unit tests for the ViewModel, validation, case folding and picker filtering; `*UiTest`s for the Labels screen, Root + real ViewModel with fakes, and the picker. Android host and iOS simulator.
