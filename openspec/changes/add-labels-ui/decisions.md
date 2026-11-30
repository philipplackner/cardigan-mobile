# Decisions: add-labels-ui

Confirmed with the user via the orchestrator session (cardiganapp-01) on 2026-11-30. The questions (Q1 to Q19) were sent to that session, which merged them with the questions of the mobile-card, web-labels and web-card sessions and relayed the user's answers. The D-numbers below are this change's own.

**Workflow**: Test-first (careful-planning-tdd) — the change adds ViewModels, validation, case folding and screens whose behavior tests can observe (list states, create/edit/delete results, picker states and search).

## Summary

This change builds chunk `mob-labels-ui`: the Labels page in `:feature:labels` (list, New label, Edit label and Delete label dialogs, loading, empty and error states, pull to refresh), a stateless label picker in `:core:designsystem` that card detail drives, the labels repository interface, and full Unicode case folding in `:core:domain`. Everything runs against repository interfaces bound to NotConnected implementations, so the real backend is wired in `mob-labels-connect`.

## Decisions

### D1 — Workflow
- **Question**: Should the change use test-first?
- **Decision**: Test-first.
- **Alternatives**: Plain.
- **Why**: Decided once for all four label/card sessions.
- **Depends on**: —

### D2 — Entry and layout
- **Question**: Where does label management live in navigation? (chunk open question)
- **Decision**: The Labels page opens from the existing "Labels" item in the phone ⋯ menu and the "Labels" entry in the tablet/desktop sidebar (`onLabelsClick`, wired but empty today). Phone shows the app bar with Back and a + button. Tablet and desktop show the sidebar with "Labels" selected, a page header "Labels" with the count ("1 label" / "{n} labels") and "New label". The count is hidden while loading and at 0. The hint "Labels are shared across all your boards." shows above the list. Layout follows the window class (Tablet uses the desktop layout).
- **Alternatives**: — (settled from code and Figma)
- **Why**: The board list change already built both entries.
- **Depends on**: —

### D3 — List content and order
- **Question**: How is the list shown?
- **Decision**: One row per label: color dot, name, Edit and Delete icon buttons. Order follows cardigan-shared-specs `api-conventions` "Label list order" (case-folded name), not the sample order in Figma. After a create or edit, the label is placed by that order.
- **Alternatives**: —
- **Why**: Shared spec wins for API behavior.
- **Depends on**: D8

### D4 — Inline create from the picker
- **Question**: Can a label be created inline from the picker? (chunk open question)
- **Decision**: No. Only existing labels can be picked; the picker links to the Labels page with "Manage labels" and, in its empty state, "Go to Labels".
- **Alternatives**: —
- **Why**: Figma annotation on the picker: "Only existing labels can be picked. New labels are created on the Labels page."
- **Depends on**: —

### D5 — Page states
- **Question**: Which states does the Labels page show? (Q6)
- **Decision**: Loading skeleton (Figma). Empty: "No labels yet" / "Labels work across all your boards. Create one, then add it to cards from the card detail." with "New label" (Figma). Load error (not in Figma, board list pattern): "Couldn’t load your labels" / "Check your connection and try again." / "Try again", which starts a new load and shows the loading state.
- **Alternatives**: Wait for a design of the error state.
- **Depends on**: —

### D6 — Pull to refresh
- **Question**: Does the Labels page support pull to refresh? (Q7)
- **Decision**: Yes, as on the board list: on every window class, also in the empty and error states, with the "Refreshing" indicator. A failed refresh keeps the shown state and shows the toast "Couldn't refresh your labels. Check your connection and try again.".
- **Alternatives**: No refresh.
- **Depends on**: D5

### D7 — New and Edit label dialogs
- **Question**: How do the dialogs look and start? (Q10, Q11)
- **Decision**: New label: Name, Color with the 20 swatches and the selected color's name, Preview (chip and small label), "Cancel" / "Create label". The dialog opens with an empty name and Red (the first palette color) selected. Edit label: same layout, titled "Edit label", prefilled with the label's name and color, "Cancel" / "Save". Phone uses the New label phone layout for Edit too.
- **Alternatives**: Random color; no color until picked. Wait for a phone Edit design.
- **Depends on**: —

### D8 — Case folding
- **Question**: How does the app case-fold names? (Q15)
- **Decision**: Full Unicode default case folding (CaseFolding.txt status C and F) in `:core:domain`, from a generated table that is checked in. It is used by the local clash check and replaces `lowercase()` in the existing `LabelOrder`.
- **Alternatives**: Keep the `lowercase()` approximation.
- **Why**: Must match the backend's `domain-label` rule (Straße = STRASSE). Web uses an npm package; mobile keeps the generated table.
- **Depends on**: —

### D9 — Name validation
- **Question**: Which name errors show? (Q9 and the round 4 additions)
- **Decision**: Board list pattern: no errors before the first submit; on submit the name is checked per `text-length` (1 to 30) and no request is sent if it fails; after that errors update live; the primary button is disabled only while an error shows or a save runs. Texts: "Enter a name.", "Use at most {n} characters." ({n} = 30, or the server's `max`), "Use a single line without control characters.". A name that case-folds equal to another loaded label (excluding the label being edited) shows "You already have a label named “{name}”." without a request, where `{name}` is the typed name after normalization (D21). A server 409 `ALREADY_USED` for `name` shows the same text. An unknown server code for `name` shows "Use a single line without control characters.". After the first submit, typing re-runs the length, character and clash checks, and a server field error disappears as soon as the name changes (D21).
- **Alternatives**: Server-only clash check.
- **Why**: Decided once for mobile-labels and web-labels.
- **Depends on**: D8

### D10 — Write behavior
- **Question**: How do create, edit and delete behave? (Q8 and the round 4 additions)
- **Decision**:
  - Writes wait for the server. Success closes the dialog, applies the server's label to the list and shows no toast.
  - While a write runs, the primary button shows its spinner, fields and "Cancel" are disabled and the dialog cannot be dismissed.
  - Network, 5xx or an error without a field: the dialog stays open with its input and shows a toast: "Couldn't create the label. Check your connection and try again.", "Couldn't save “{name}”. Check your connection and try again.", "Couldn't delete “{name}”. Check your connection and try again.". Failed writes are not repeated automatically.
  - Edit with a name (normalized) and color equal to the current ones closes without a request.
  - Edit that gets 404: the dialog closes, the row is removed, toast "“{name}” no longer exists.". Delete that gets 404 counts as a success.
  - After a 409 `ALREADY_USED`, the list reloads in the background.
  - After a create fails without a response or with 5xx, the list reloads in the background and "Create label" stays disabled until that reload finishes, so a create that reached the server is caught by the local clash check on retry.
  - While the list is not loaded (loading or load error), the local clash check is skipped and the server decides.
- **Alternatives**: —
- **Why**: Decided once for mobile-labels and web-labels. Platform difference: web reloads the list on edit 404 instead of removing the row.
- **Depends on**: D9

### D11 — Delete dialog
- **Question**: What does delete confirm?
- **Decision**: Figma: "Delete label “{name}”?" / "It will be removed from every card that uses it, on all boards. This can’t be undone." / "Cancel" / "Delete label". The same text regardless of how many cards use it.
- **Alternatives**: —
- **Depends on**: D10

### D12 — Picker home and contract
- **Question**: Where does the picker live and who owns its state? (Q2)
- **Decision**: A stateless picker in `:core:designsystem` on design-system types (name, `LabelColor` of the design system, id as a key). Card detail maps domain labels to them. Card detail's ViewModel (mobile-card) loads via `LabelSource` and owns the query, the selection, the load state, dropping gone labels and navigation. The picker reports toggles, query changes, "Try again", "Done"/dismiss, "Manage labels" and "Go to Labels". Phone: bottom sheet with "Labels", "Manage labels", "Find a label", checkbox rows and "Done". Tablet and desktop: popover with "Find a label", checkbox rows and the footer "Labels are shared across boards" / "Manage labels". This change provides the picker's strings ("Couldn't load your labels", "Try again", "No labels match “{query}”.", "Done", "Manage labels", …) and its skeleton test tag, named in the scaffold.
- **Alternatives**: Picker in `:core:presentation`; picker with its own ViewModel.
- **Why**: Agreed with mobile-card.
- **Depends on**: —

### D13 — Picker states
- **Question**: How does the picker load and fail? (Q3, Q16, Q18)
- **Decision**: Card detail reloads labels every time the picker opens. With no cached list, the picker shows skeleton option rows, and on failure "Couldn't load your labels" with "Try again". With a cached list, the picker shows it during the reload, and a failed reload keeps it without an error. Empty list: "You don’t have any labels yet" / "Create labels on the Labels page, then come back to add them to this card." / "Go to Labels" (Figma).
- **Alternatives**: Card detail loads labels with the card; load once per visit; inline error or error state on failed reload.
- **Depends on**: D12

### D14 — Picker selection
- **Question**: When does a toggle take effect? (Q4)
- **Decision**: Each toggle reports at once on all sizes; "Done", swipe-down and tapping outside only close. Toggles go into card detail's unsaved draft (saved with card Save, reverted by Cancel/Discard; mobile-card).
- **Alternatives**: Phone applies on Done only.
- **Depends on**: D12

### D15 — Picker search
- **Question**: How does "Find a label" filter? (Q5 and the round 4 addition)
- **Decision**: The query is trimmed, then matched case-insensitively as "contains" against the name. A blank or spaces-only query shows all labels. With no match: "No labels match “{query}”.". The filtered list keeps the shared name order.
- **Alternatives**: "Starts with"; no empty text.
- **Depends on**: D12

### D16 — Gone labels in the card draft
- **Question**: What happens to draft labels missing from a fresh load? (Q17)
- **Decision**: Card detail drops them after a successful picker load. Implemented in the card change, not here.
- **Alternatives**: Leave them and let Save fail with 404.
- **Depends on**: D13

### D17 — Data layer
- **Question**: What backs the repository? (Q12)
- **Decision**: `LabelRepository` in `:feature:labels:domain` (list, create, update name and color, delete) with feature error types. The labels feature also provides the core `LabelSource`, replacing the board view's `NotConnectedLabelSource` binding. Only NotConnected implementations (every call fails), no fixture and no debug entry. HTTP comes in `mob-labels-connect`.
- **Alternatives**: NotConnected plus a temporary fixture; connect the real endpoints now.
- **Why**: Decided once for mobile-labels and mobile-card. Consequence: in the running app the Labels page shows only its load error state until `mob-labels-connect`; the other states are verified by tests.
- **Depends on**: —

### D18 — Freshness across screens
- **Question**: Do other screens see label edits without a refresh? (Q13)
- **Decision**: No shared in-memory store. Board view and card detail show changes after an intentional refresh or reopen.
- **Alternatives**: Shared in-memory label store.
- **Depends on**: —

### D19 — Accessibility
- **Question**: Which accessibility labels? (Q14)
- **Decision**: "Back", "New label" (phone + button), "Edit “{name}”", "Delete “{name}”"; swatches read the color name with selected state; picker rows read the label name with checked state. Every interactive element has a 48 dp touch target.
- **Alternatives**: —
- **Depends on**: —

### D20 — Test-plan contracts
- **Question**: Points the blind test plan found undecided (Q20–Q30, round 5).
- **Decision**:
  - `LabelsRoot(onBack: () -> Unit, viewModel: LabelsViewModel = koinViewModel())`, as `BoardRoot` (Q20).
  - The pull-to-refresh indicator reads "Refreshing"; tests use the proposal's literal copy (Q21).
  - The selected sidebar item exposes the accessibility "selected" state, the others don't (Q22).
  - A dialog's primary button exposes indeterminate progress while its request runs (Q23).
  - Create and update send the normalized name (Q24).
  - A second submit or delete tap while a request runs is ignored: the button is disabled and the ViewModel guards too; exactly one request is sent (Q25).
  - "Try again" and pull to refresh are ignored while a first load or refresh runs; a background reload doesn't block pull to refresh (Q26).
  - Swatch test tag `labels_swatch_<Name>` with the design-system entry name as in code, e.g. `labels_swatch_Red` (Q27).
  - The page shows the repository's (server) order and sorts only when placing one label (Q28).
  - The picker's search field always has the accessible name "Find a label", with the same placeholder when empty (Q29).
  - The picker error reads "Couldn't load your labels" (straight apostrophe); the page title keeps "Couldn’t load your labels" (Q30).
- **Alternatives**: as offered in round 5; Q30 recommendation was the curly apostrophe.
- **Why**: Q24, Q28, Q29, Q30 decided once for mobile-labels and web-labels.
- **Depends on**: D5, D6, D9, D10, D12, D15

### D21 — Normalizing and live errors
- **Question**: Additions from the web-labels session's questions, decided once for both labels sessions.
- **Decision**: After the first submit, typing re-runs the length, character and local clash checks against the loaded list; a server field error (`ALREADY_USED`, `TOO_LONG`, …) disappears as soon as the name changes. The clash message quotes the normalized typed name ("Café", not "  Café "). An Edit that only adds spaces closes without a request. "No labels match “{query}”." shows the trimmed query. Picker search NFC-normalizes the query, so a decomposed "é" finds "Café".
- **Alternatives**: —
- **Depends on**: D9, D10, D15

### D22 — Late background reload
- **Question**: If a background reload finishes after a pull to refresh that started later, which list stays? (Q31)
- **Decision**: The newer refresh wins; the late background result is dropped. The list never goes back to data fetched before the user's refresh.
- **Alternatives**: Last response wins.
- **Depends on**: D10, D20

### D23 — Picker loading state
- **Question**: How does the picker's loading state look? It has no Figma frame.
- **Decision**: The design-system `Skeleton`, shaped like `Option` rows, replaces the list. Title, search, "Manage labels" and the footer stay as in the loaded frames (phone sheet and tablet/desktop popover).
- **Alternatives**: Wait for a design.
- **Why**: Answered by the user during implementation.
- **Depends on**: D13

### D24 — Picker error state
- **Question**: How does the picker's error state ("Couldn't load your labels" + "Try again") look? It has no Figma frame.
- **Decision**: The board list's load-error layout (title, body text, "Try again" button), placed where the rows go. Search and footer stay. Both layouts.
- **Alternatives**: Wait for a design.
- **Why**: Answered by the user during implementation.
- **Depends on**: D13

### D25 — Picker no-match line
- **Question**: How does "No labels match “{query}”." look? It has no Figma frame.
- **Decision**: The body text style of the phone empty-state frame 40:13463, placed where the rows would be. Both layouts.
- **Alternatives**: Wait for a design.
- **Why**: Answered by the user during implementation.
- **Depends on**: D15

### D26 — Picker empty state in the wide layout
- **Question**: How does the empty state look in the tablet/desktop popover? Figma has only the phone frame.
- **Decision**: Only the same title, body and "Go to Labels" button as frame 40:13463, inside the popover's width. No search field and no footer.
- **Alternatives**: Wait for a design.
- **Why**: Answered by the user during implementation.
- **Depends on**: D13

### D27 — Labels page loading on phone
- **Question**: How does the Labels page's loading state look at Phone 390? Figma has only "Loading · Desktop 1440" (47:14485).
- **Decision**: The same skeleton rows as "Loading · Desktop 1440", inside the phone layout (app bar with Back and +, rows full width).
- **Alternatives**: Wait for a design.
- **Why**: Answered by the user during implementation.
- **Depends on**: D5

## Facts

- The board list has "Labels" in the phone menu and the sidebar, with an empty `onLabelsClick` in `App.kt` — source: `composeApp/src/commonMain/kotlin/com/plcoding/cardiganapp/App.kt`, `openspec/specs/board-list/spec.md` "Phone menu".
- `Label`, `LabelColor`, `LabelSource` and `LabelOrder` (with `lowercase()`) exist in `:core:domain` — source: `core/domain/.../label/Label.kt`.
- Design system has `LabelDot`, `Label`, `LabelChip`, `Swatch`, `LabelRow`, `Popover`, `BottomSheet`, `CardiganCheckbox`, `CardiganDialog` — source: `core/designsystem/.../components/`.
- `NotConnectedLabelSource` is bound in the boards data module — source: `feature/boards/data/.../detail/NotConnectedBoardDetail.kt`.
- `:feature:labels` modules contain only build files.
- Figma Labels page (9:8): list at three sizes, loading, "No labels yet", New label (phone, desktop), Edit label (desktop), Delete label (phone, desktop). Card detail page (9:7): picker popover (desktop), picker sheet (phone), picker empty state — source: Figma file MALwbOph7Uj2QtiTy21JaQ.
- Label name 1–30, unique per user under full case folding, 20 palette colors — source: cardigan-shared-specs `domain-label`.
- Label list sorted by case-folded name — source: cardigan-shared-specs `api-conventions` "Label list order".
- Uniqueness clash is 409 `CONFLICT` with field error `ALREADY_USED` — source: cardigan-shared-specs `api-errors`.
- Backend has GET/POST `/labels` and PATCH/DELETE `/labels/{labelId}`; `UpdateLabelRequest` has optional `name` and `color` — source: backend `app/src/test/resources/openapi/openapi.json`. This repo has no `api/openapi.json` yet.
- The mobile board list spec has no background reload after a 409 or a failed create; D10's reload rules are new for this page and the board list is not changed here — source: `openspec/specs/board-list/spec.md`.

## Out of scope

- Filtering by label (`mob-search-filter`).
- Persisting card labels and card detail's draft handling (`mob-card-detail-ui`, `mob-cards-connect`).
- Ktor data source, DTO mapping, OpenAPI sync (`mob-labels-connect`).
- Inline label create from the picker.
- Designs for rate limit (429), network error and offline.
- Changing the board list's create/retry behavior to match D10.

## Deferred

- None.
