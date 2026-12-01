# Decisions: mob-card-detail-ui

Confirmed with Philipp Lackner on 2026-11-30 (through the orchestrator session cardiganapp-01).

**Workflow**: Test-first (careful-planning-tdd) — the card detail ViewModel (load, edit, validate, save, discard, delete, label picker state) and the screens have behavior tests can observe.

## Summary

Adds the card detail to the mobile app: view, edit and delete one card, loaded by ID through a new cards repository. The Root shows it full screen on phones and as a side panel on tablet and desktop widths. Labels are edited through the stateless label picker from mob-labels-ui; title, description and labels are saved together with an explicit Save that closes the detail. The repository is bound to an always-failing stand-in until mob-cards-connect, and hosting in the board view also comes with that change.

## Decisions

### D1 — Scope of card creation
- **Question**: Does the card detail handle creating cards, or only view, edit and delete?
- **Decision**: View, edit and delete only. Creating stays quick add in the board view.
- **Alternatives**: Also a full "new card" editor (needs a design first).
- **Why**: Figma Card detail has no create state; quick add already exists and is owned by boards (board view D7).
- **Depends on**: —

### D2 — Where the card data comes from
- **Question**: Where does the card detail get the full card?
- **Decision**: It loads the card by ID through a new cards repository in `:feature:cards:domain` (load, update, delete).
- **Alternatives**: Passed in from the board view's loaded data.
- **Why**: Keeps the cards feature independent of the board model.
- **Depends on**: D1

### D3 — Stand-in binding
- **Question**: What is the cards repository bound to until mob-cards-connect?
- **Decision**: A NotConnected stand-in that always fails, with a TODO(mob-cards-connect) comment, as in boards.
- **Alternatives**: A debug fixture removed before archive.
- **Depends on**: D2

### D4 — Card model
- **Question**: Where does the full card model live?
- **Decision**: A new `CardDetail` model in `:feature:cards:domain`: ID, number, board key (for the display ID), title, description, column name, board name, full labels (`Label` with name and color), created and updated time. Core `Card` stays unchanged.
- **Alternatives**: Extend core `Card`.
- **Depends on**: D2

### D5 — Labels come with the card
- **Question**: Where do the names and colors of the card's label chips come from?
- **Decision**: The cards repository returns the card with full labels. No second request on open.
- **Alternatives**: Join labelIds with LabelSource on load.
- **Depends on**: D2, D4

### D6 — Adaptive layout
- **Question**: How is the adaptive presentation split between the card detail and the host?
- **Decision**: The card detail Root picks the layout by window class: full screen on Phone (× left, display ID centered, column · board line, Delete + Save footer, no Cancel), the design-system Panel on Tablet (420 dp) and Desktop (452 dp) with Delete, Cancel and Save. Tablet uses the desktop variant of every state that has no tablet frame. The host only places it.
- **Alternatives**: The host picks and the card detail provides two screens.
- **Depends on**: —

### D7 — Editing and Save
- **Question**: How does editing work, and what does Save do?
- **Decision**: Title and description are always editable, with an explicit Save and no autosave. The button reads "Save" while the form equals the loaded card and "Save changes" once anything differs. Save with no changes closes the detail without a request. A successful save closes the detail, with no toast.
- **Alternatives**: Stay open with the saved values (recommended, not chosen); stay open with a success toast; disable Save until something changes.
- **Depends on**: D6

### D8 — Unsaved changes
- **Question**: Which ways of leaving ask "Discard changes?"?
- **Decision**: The form is unsaved when the normalized title, normalized description or the label set differs from the loaded card. Then ×, system back or swipe back, Cancel, and a tap outside the panel ask first with "Discard changes?" / "Your changes to {displayId} haven't been saved." / "Keep editing" (secondary) / "Discard" (danger). Back or a tap outside the dialog counts as "Keep editing". "Manage labels" and "Go to Labels" discard silently. Back while the label picker is open closes the picker first.
- **Alternatives**: —
- **Depends on**: D7

### D9 — Host leave contract
- **Question**: How does the host ask before opening another card or leaving the board?
- **Decision**: The card detail exposes a "request leave" call with a continuation. It shows the discard dialog itself when there are unsaved changes and runs the continuation on "Discard", or right away when there are none.
- **Alternatives**: Expose a hasUnsavedChanges flag and let the host show the dialog.
- **Depends on**: D8

### D10 — Validation
- **Question**: Which validation messages show, and when?
- **Decision**: Title: "Enter a title." / "Use at most 200 characters." / "Use a single line without control characters." Description: "Use at most 10,000 characters." / "Remove control characters." Errors show after the first Save, then update live. Save is disabled while an error shows. Server field errors, if the API returns them, show under the field.
- **Alternatives**: Same messages with Save never disabled.
- **Depends on**: D7

### D11 — Enter in the title
- **Question**: What does Enter do in the title field?
- **Decision**: Nothing. Pasted line breaks stay and show the single-line error.
- **Alternatives**: Move focus to the description; save.
- **Why**: The app never changes the user's text silently (board view D33).
- **Depends on**: D10

### D12 — Saving and save failure
- **Question**: How do saving and save failure look?
- **Decision**: The same on every size: Save shows "Saving…" with a spinner; fields, Delete, Cancel, × and back are disabled. On failure the toast "Couldn't save {displayId}. Check your connection and try again." shows on every size and the edits stay in the form.
- **Alternatives**: Keep Cancel and Delete active while saving.
- **Depends on**: D7

### D13 — Delete
- **Question**: How does delete behave?
- **Decision**: "Delete" opens the Figma confirm dialog: "Delete card {displayId}?" / "“{title}” will be deleted. This can't be undone." / "Cancel" / "Delete card". While deleting, "Delete card" shows a spinner and the dialog can't be dismissed. On failure the dialog stays and the toast "Couldn't delete {displayId}. Check your connection and try again." shows. On success or 404 the detail closes and reports the deleted card ID to the host, with no toast.
- **Alternatives**: Close the dialog first and toast on failure.
- **Depends on**: —

### D14 — Loading and missing card
- **Question**: What shows while the card loads, when loading fails, and when the card no longer exists?
- **Decision**: Skeleton fields while loading. On failure: "Couldn't load this card" / "Check your connection and try again." / "Try again". A 404 on load or save closes the detail with the toast "This card no longer exists.", and the host refreshes the board.
- **Alternatives**: —
- **Why**: Mirrors the board view; decided once for both card sessions.
- **Depends on**: D2

### D15 — Label picker data
- **Question**: How does the card detail feed the stateless label picker from mob-labels-ui?
- **Decision**: "Edit labels" opens the picker in `:core:designsystem` (popover on Tablet/Desktop, bottom sheet on Phone). The card detail ViewModel loads all labels through `LabelSource` on every open and owns the search query and the selection. While reloading it passes the cached list; a skeleton shows only when nothing is cached. With no cache, a failed load shows "Couldn't load your labels" + "Try again", which calls `LabelSource` again. With a cache, a failed reload keeps the cached list with no error and drops nothing. After a successful load, labels on the draft that are missing from the list are dropped from the draft and their chips. Toggles change the draft; "Done" and dismissing only close the picker. Search is case-insensitive "contains", with "No labels match “{query}”." when nothing matches.
- **Alternatives**: A separate picker ViewModel in the labels feature, injected through a slot.
- **Depends on**: D5, D8

### D16 — Labels on the card
- **Question**: When do label changes apply, and can a chip be removed directly?
- **Decision**: Label changes apply with Save, together with title and description, and count as unsaved changes. Chips are sorted by name as in `domain-card` and have no remove control; labels change only through the picker. With no labels the field shows "No labels".
- **Alternatives**: Save each toggle immediately; × on each chip.
- **Depends on**: D15

### D17 — Timestamps
- **Question**: How are the created and updated times formatted?
- **Decision**: Device time zone, 24-hour clock, "MMM d, yyyy, HH:mm", with the date replaced by "today" or "yesterday" when it matches: "Created Oct 12, 2026, 14:03", "Updated today, 11:20".
- **Alternatives**: Always absolute.
- **Depends on**: —

### D18 — Process death
- **Question**: What survives process death?
- **Decision**: The edited title, description and label selection. The card is reloaded. Dialogs and the picker are not restored.
- **Alternatives**: Nothing; reload fresh.
- **Depends on**: D7

### D19 — Accessibility labels
- **Question**: Which content descriptions are used where Figma has none?
- **Decision**: "Close card", "Edit labels", "Delete card {displayId}", and chips read as "Label {name}", all from string resources.
- **Depends on**: —

### D20 — Edge rules from the test plan (round 4, 2026-11-30)
- **Question**: Which edge behaviors that the test designer found open apply?
- **Decision**:
  - The delete dialog quotes the loaded (saved) title, not the draft.
  - Save and "Delete card" are disabled while their request runs, so a second tap sends nothing.
  - Before the card has loaded: ×, back and Cancel close without a dialog, a host leave request continues at once, and Save, Delete and Edit labels are hidden.
  - A server field error clears on the next edit of that field; then the client rules decide. Known rules show under their field, with the server's max if given; an unknown rule also shows the "Couldn't save {displayId}…" toast.
  - "Edit labels" is disabled while saving.
  - Picker search trims the query; a blank query shows all labels.
  - Month abbreviations: Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec. Any day other than today or yesterday, future days included, shows the full date.
  - The host reports a tap outside the panel through `outsideClick()` on the leave handle. On delete or a missing card the Root calls only `onCardDeleted` / `onCardMissing`, and the host closes.
  - Test hooks: Root modifier on the outer container; test tags `card_detail_skeleton`, `card_detail_picker_sheet`, `card_detail_picker_popover`. System back is tested in `androidDeviceTest` only, as in boards.
- **Alternatives**: Search without trimming (recommended, not chosen).
- **Depends on**: D7, D8, D9, D10, D13, D14, D15, D17

## Facts

- Description is plain text, 0–10,000; title is single-line, 1–200; labels are a set sorted by case-folded name — source: shared spec `domain-card`.
- Normalization, code-point counting and control-character rules — source: shared spec `text-length`; implemented in `core/domain/.../text/TextRules.kt` (`normalizeText`, `codePointLength`, `hasInvalidCharacter`, `validateName`). There is no multi-line validator yet.
- Core `Card(id, number, title, labelIds)` and `Card.displayId(boardKey)`; `Label`, `LabelSource`, `sortedForCard()` — source: `core/domain/.../board/BoardContent.kt`, `core/domain/.../label/Label.kt`.
- Board view D7: boards owns card create, cards owns edit and delete — source: `openspec/changes/archive/2026-11-23-add-board-view-ui/decisions.md`.
- Koin binds `NotConnected*` stand-ins with TODO(connect) comments — source: `feature/boards/data/.../di/BoardsDataModule.kt`.
- `AppNavHost.kt` has `// TODO(card-detail)` with an empty `onCardClick` — source: `composeApp/.../navigation/AppNavHost.kt:71`.
- Design system has `Panel` (side panel, 420/452 dp from `AppTheme.width`), `CardiganDialog`, `BottomSheet`, `Popover`, `TextArea`, `LabelChip`, `Toast`, `Skeleton`, `WindowClass` — source: `core/designsystem/`.
- Figma Card detail (9:7) frames: All sizes (phone, tablet, desktop), Labels on a card, Editing (empty title, saving desktop-only, unsaved changes, delete card, save failed phone-only). No create, loading, load error, not found or delete progress/failure states — source: Figma 9:7.
- Figma annotations: "Close (×) with unsaved changes asks first."; "Only existing labels can be picked. New labels are created on the Labels page."; "Edits stay in the form so the user can try again." — source: Figma 9:7 via Plugin API.
- The Figma Overview page has no "UI decisions" list, although CLAUDE.md points to one — source: Figma 0:1.
- No `api/openapi.json` in this repo; cards endpoints (`be-cards`) don't exist yet — source: repo, board view decisions.

## Out of scope

- Creating cards (stays quick add in the board view).
- Hosting the card detail inside the board view, navigation wiring and persisting (`mob-cards-connect`).
- The label picker component itself (`mob-labels-ui`).
- Ktor data sources, DTO mappers and error-code mapping for cards (`mob-cards-connect`).
- Moving a card between columns from the detail.

## Deferred

- Cards endpoints, DTO mapping and how ProblemDetail codes map to card errors — settle before: implementation of `mob-cards-connect`.
- How the host places the detail (route on phone, overlay on wider windows) and refreshes the board after 404 or delete — settle before: `mob-cards-connect`.
