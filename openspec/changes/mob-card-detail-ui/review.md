# Artifact review (light): mob-card-detail-ui

**Verdict:** Ready
**Reviewed:** 2026-11-30, schema `careful-planning-tdd`, repo kind `code`

| Pass | Blocker | Major | Minor |
|---|---|---|---|
| Testability | 0 | 1 | 1 |
| Security | 0 | 0 | 0 |
| Hidden assumptions | 0 | 3 | 1 |
| Design contract | 1 | 0 | 2 |

## Findings

### D1: Card detail's picker plan doesn't match the `LabelPicker` contract in add-labels-ui
**Severity:** blocker · **Status:** applied
**Location:** design.md > Layout (D6) and ViewModel (`LabelPickerState.options`); tasks.md > 8.3
**Current text:** "The picker renders the `mob-labels-ui` component inside `Popover` (wide) or `BottomSheet` (phone), fed from `LabelPickerState`." and "`options: List<LabelOptionUi>, // filtered by query, sorted, with checked flag`"
**Failure scenario:** add-labels-ui's `LabelPicker(visible, options, selectedIds, query, loadState, …, anchor)` already picks the bottom sheet or popover itself and filters with `filterLabelOptions`. Wrapping it in another `Popover`/`BottomSheet` nests two overlays. Passing the ViewModel's already filtered list means a search with no match passes an empty list, and the picker then shows its "no labels yet" empty state instead of "No labels match “zzz”." (A49 fails). The ViewModel's `lowercase()` filter and the picker's NFC + `ignoreCase` filter also disagree on some names.
**Fix:** In design.md > Layout, replace the picker sentence with: "The Screen renders `LabelPicker` from `mob-labels-ui` once, with `anchor` = the "Edit labels" button. It chooses the bottom sheet (phone) or popover (wide) itself. The Screen passes `visible = state.picker != null`, the full, unfiltered cached list as `List<LabelPickerOption>?` (`null` when nothing is cached), `selectedIds` from the draft, `query`, and `loadState` mapped from `PickerStatus`. The test tag `card_detail_picker_sheet` or `card_detail_picker_popover` goes on `LabelPicker`'s `modifier`, chosen by window class." In the ViewModel block, change `options` to "the unfiltered cached labels, sorted, with checked flag; filtering happens in `LabelPicker` (`filterLabelOptions`)", and in Rules > Picker data replace the search sentence with "Search stores the raw query; filtering, trimming and the no-match copy come from `filterLabelOptions` and the picker." Ask add-labels-ui to state in its design that `LabelPicker`'s `modifier` goes on the sheet or popover container. Carry the same wording into tasks.md 8.3.

### A1: A draft can be applied to the wrong card
**Severity:** major · **Status:** applied
**Location:** design.md > Restore after process death (D18); ViewModel (card ID source)
**Current text:** "On creation it loads the card and, when a draft exists, applies it over the loaded values." and "a `SavedStateHandle` created by an overlay host"
**Failure scenario:** An overlay host in mob-cards-connect gets the ViewModel with `koinViewModel()` scoped to the board's back stack entry and no key. The user edits card A, discards via the host's leave flow, opens card B, and the same ViewModel and `SavedStateHandle` are reused, or a restored draft from A is applied over B. A's title can then be saved onto B.
**Fix:** Add to design.md > Restore: "The draft is saved with `draftCardId` and applied only when it equals the loaded card's ID. One `CardDetailViewModel` instance serves exactly one card ID: hosts must key it by card ID (`key = cardId`), and the ViewModel never changes its card ID." Add a C-test to tests.md: "draft saved for card A is ignored when the handle's `cardId` is B".

### A2: Leave requests during saving, deleting, the picker or an open dialog are undefined
**Severity:** major · **Status:** applied
**Location:** specs/card-detail/spec.md > Leave requests from the host; design.md > Root and host contract
**Current text:** "With a changed form it SHALL show the "Discard changes?" dialog and let the host continue only after "Discard". With an unchanged form it SHALL let the host continue right away." / design: "`CloseClick`/`RequestLeave` while `isSaving` do nothing."
**Failure scenario:** The user taps another card on the board while a save runs. The ViewModel ignores `RequestLeave`, the Root keeps the continuation, and the host's tap is lost; after the save succeeds the detail closes and the other card never opens. Two implementers will also differ on what a leave request does while the delete dialog or the picker is open.
**Fix:** Add to the spec requirement: "While a save or delete runs, a leave request SHALL be ignored and its continuation dropped; the host gets no callback. While the picker is open, a leave request SHALL close the picker and then follow the changed/unchanged rule. While the delete or discard dialog is open, a leave request SHALL replace that dialog with the discard dialog when the form is changed, or continue at once when it isn't." Add one scenario per case and mirror the wording in design.md > Rules > Leave.

### A3: Whether a server field error disables Save is not stated
**Severity:** major · **Status:** applied with edits
**Location:** specs/card-detail/spec.md > Server field errors and Field validation
**Current text:** "Save SHALL be disabled while an error shows." (Field validation) and "Server field errors: held separately from client errors and shown in their place." (design.md)
**Failure scenario:** One implementer disables Save while a server title error shows (it is "an error"); another keeps Save enabled because only client errors count. Tests written from the spec can't tell which is right.
**Fix:** Add to Server field errors: "While a server field error shows, Save SHALL be disabled, as for client errors." (or "SHALL stay enabled", if the user prefers), plus a scenario: "WHEN the server rejects the title and the user hasn't edited yet THEN Save is disabled."

### T1: "Server rejects the title" can pass with any error text
**Severity:** major · **Status:** applied
**Location:** specs/card-detail/spec.md > Server field errors > Scenario: Server rejects the title
**Current text:** "**WHEN** the server answers the save with a field error for the title / **THEN** the card detail stays open and the title error shows under the title"
**Failure scenario:** An implementation that ignores the server's max and shows "Use at most 200 characters.", or shows a generic message, passes this scenario.
**Fix:** "**WHEN** the server answers the save with a field error for the title with the length rule and a maximum of 150 / **THEN** the card detail stays open, "Use at most 150 characters." shows under the title, and no toast shows." Catches: an implementation that uses `CardRules.TITLE_MAX` instead of the server's max.

### A4: Number grouping for "Use at most 10,000 characters." depends on locale
**Severity:** minor · **Status:** applied
**Location:** design.md > Validation (D10, D11)
**Current text:** "`MultiLineTextError` maps to "Use at most 10,000 characters." (formatted with a grouping separator, as in Figma copy)"
**Failure scenario:** A platform number formatter on a German device gives "10.000", or a server max of 5000 shows without a separator. Common Kotlin has no shared formatter, so Android and iOS can differ.
**Fix:** "…formatted with a comma every three digits, independent of the device locale (English-only copy), for both the client max and a server max."

### T2: "Day boundary" scenario doesn't fix the current time
**Severity:** minor · **Status:** applied
**Location:** specs/card-detail/spec.md > Timestamps > Scenario: Day boundary in the device time zone
**Current text:** "**WHEN** the card was updated at 23:30 UTC yesterday and the device time zone is UTC+2"
**Failure scenario:** "Yesterday" in UTC vs local is unclear, and with "now" at 2026-11-30 00:30 UTC (02:30 local) the expected "today" holds, but at 23:00 UTC it would be "yesterday". The test writer has to guess the clock.
**Fix:** "**WHEN** now is 2026-11-30 10:00 in UTC+2, the card was updated at 2026-11-29 23:30 UTC, and the device time zone is UTC+2 / **THEN** "Updated today, 01:30" shows". Catches: an implementation that compares dates in UTC.

### D2: `CardDetailScreen` signature differs between design and tasks
**Severity:** minor · **Status:** applied
**Location:** design.md > Layout (D6)
**Current text:** "`CardDetailScreen(state, onAction, windowClass)` branches once on `LocalWindowClass.current`"
**Failure scenario:** tasks.md 8.1 scaffolds `CardDetailScreen(state, onAction)`; a test writer working from the design passes `windowClass` and the scaffold doesn't compile against the tests.
**Fix:** "`CardDetailScreen(state, onAction)` branches once on `LocalWindowClass.current`; tests set the window class through `LocalWindowClass`."

### D3: Whether "Manage labels" also calls `onClose` is open
**Severity:** minor · **Status:** applied
**Location:** design.md > Root and host contract
**Current text:** "On `CardDeleted` and `CardMissing` the Root calls only `onCardDeleted` / `onCardMissing`, never `onClose` as well; … `onClose` is called only for `Close`."
**Failure scenario:** The spec says Manage labels "SHALL close the card detail … and tell the host". An implementer may call both `onClose` and `onOpenLabels`, and the host pops twice.
**Fix:** "On `CardDeleted`, `CardMissing` and `OpenLabels` the Root calls only `onCardDeleted` / `onCardMissing` / `onOpenLabels`, never `onClose` as well; the host closes the detail in those callbacks."

## Trust boundaries
- Network (cards repository): not connected yet; server text is shown as plain text in Compose, no markup or links. No gap.
- Server field errors: only known rules map to copy; the server's max is a number put into a fixed string. No gap.
- Card ID from the route / host `SavedStateHandle`: no deep links, so only app code supplies it. No gap (see A1 for the correctness risk of a reused handle).
- `SavedStateHandle` draft (local, process-owned): written and read by the app only. No gap.
- Toasts and logging: copy holds only the display ID; Kermit is debug-only. No gap.

## Coverage
Read all of decisions.md, proposal.md, specs/card-detail/spec.md, design.md and tasks.md; tests.md by headings only (A01–A64, C01–C52; the gaps C19, C20, C25, C29, C33 match tasks.md 7.2). Checked against `TextRules.kt`, `Label.kt`, `Panel.kt`, `BoardsPresentationModule.kt`, `ToastController.kt` and the add-labels-ui proposal, design (label picker section) and label-picker spec headings. Not read: shared specs in cardigan-shared-specs, tests.md bodies, the boards back-test pattern.

## Applied changes
All nine findings applied on 2026-11-30.

- **design.md**: picker rendered through `LabelPicker` with the unfiltered list and test tags on its `modifier`; `options` unfiltered and search stores the raw query; leave rules while saving, deleting, with the picker or a dialog open; Save disabled by server field errors; `draftCardId` and one ViewModel per card ID; locale-independent comma grouping; `CardDetailScreen(state, onAction)`; `OpenLabels` calls only `onOpenLabels`; continuation dropped during save/delete; the search risk now names `filterLabelOptions`.
- **specs/card-detail/spec.md**: T1 scenario now uses a server max of 150 and expects no toast; new requirement "Save disabled by server field errors" (A3, chosen as "disabled", matching client errors; split out to keep requirement text under the validator's length limit); new requirement "Leave requests while busy or with an overlay open" with four scenarios (A2); "Day boundary" scenario fixes now (T2).
- **tests.md**: A17 uses max 150 and checks Save is disabled; C40 checks the ViewModel keeps the raw query and unfiltered options; C47 gets a leave-during-save row; new C53 (leave while busy or with an overlay open) and C54 (draft for another card ignored); coverage rows added.
- **tasks.md**: 7.2 lists C53 and C54; 7.5, 7.7, 8.3 and 8.4 carry the new rules.
- **Not edited here**: `add-labels-ui` design.md should state that `LabelPicker`'s `modifier` goes on the sheet or popover container (part of D1). decisions.md unchanged; no fix contradicts it.
- `openspec validate mob-card-detail-ui --strict` passes.

