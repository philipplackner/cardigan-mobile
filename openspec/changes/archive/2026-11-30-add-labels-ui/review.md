# Artifact review (light): add-labels-ui

**Verdict:** Ready
**Reviewed:** 2026-11-30, schema `careful-planning-tdd`, repo kind `code`

The review was requested as `mobile-labels`. No change has that name; `add-labels-ui` builds chunk `mob-labels-ui` and is the only labels change, so it was reviewed.

| Pass | Blocker | Major | Minor |
|---|---|---|---|
| Testability | 0 | 0 | 3 |
| Security | 0 | 0 | 0 |
| Hidden assumptions | 0 | 2 | 2 |
| Design contract | 2 | 0 | 0 |

## Conflicts

D1 and D2 are conflicts with the active change `mob-card-detail-ui`, which plans against this picker. D1 was resolved with Option A (content-only picker), which matches card detail's existing plan to own the `BottomSheet`/`Popover`. D2 was fixed here; `mob-card-detail-ui` still needs its own search filter removed (see Applied changes).

## Findings

### D1: Picker and card detail both own the sheet and popover
**Severity:** blocker · **Status:** applied
**Location:** design.md > 5. Label picker; specs/label-picker/spec.md > Layout follows the window class
**Current text:** "Shows [anchor] and, while [visible], the picker: a bottom sheet in the Phone window class, a popover below [anchor] otherwise." (this change) vs. "The picker renders the `mob-labels-ui` component inside `Popover` (wide) or `BottomSheet` (phone), fed from `LabelPickerState`." and test tags `card_detail_picker_sheet` / `card_detail_picker_popover` (mob-card-detail-ui design.md)
**Failure scenario:** Card detail wraps `LabelPicker` in its own `BottomSheet`, and `LabelPicker` opens another one inside it: a sheet in a sheet on phone, a popover in a popover on tablet. Card detail's sheet and popover test tags then sit on the wrong container, and its back-closes-picker-first rule competes with the picker's own dismiss handling.
**Fix:** Option A (change here): split the component. Add to design.md §5: "`LabelPickerContent(...)` renders the search field, rows, states, title/'Done' (phone) and footer (wide), without a container. Hosts place it in `BottomSheet` (Phone) or `Popover` (Tablet, Desktop). `LabelPicker` is not provided." and reword the spec requirement to "The picker content SHALL use the phone layout (title, 'Manage labels', search, rows, 'Done') in the Phone window class and the wide layout (search, rows, footer) otherwise; the host shows it in a bottom sheet or a popover." Option B (change in mob-card-detail-ui): card detail drops its own `BottomSheet`/`Popover`, renders `LabelPicker` with `visible` and `anchor`, and moves its test tags to `LabelPicker`'s `modifier`.

### D2: Search filtering is done twice, with different rules
**Severity:** blocker · **Status:** applied
**Location:** specs/label-picker/spec.md > Search; design.md > 5 (`filterLabelOptions`)
**Current text:** "The picker SHALL show only labels whose name contains the search text after trimming and NFC normalization, compared case-insensitively." vs. mob-card-detail-ui design.md: "Search trims the query, then does a case-insensitive 'contains' on the name (`lowercase()` on both sides) … the empty-result copy quotes the trimmed query."
**Failure scenario:** Card detail filters with `lowercase()` and no NFC, then passes the filtered list. For the query `cafe` + U+0301, its filter returns no labels, so the picker gets `options = []` and shows "You don’t have any labels yet" with "Go to Labels" instead of "No labels match …". The same happens for any query without a match. The picker's no-match state is never reached from card detail.
**Fix:** Add to the label-picker spec, requirement "Picker shows the host's state": "The host SHALL pass all loaded labels, unfiltered, with the search text. The picker alone SHALL filter them." Add a matching line to design.md §5 ("`options` is the full cached list; hosts never filter"). mob-card-detail-ui must drop its own search filter and the `lowercase()` rule (not edited here).

### A1: A load that started before a write can undo that write
**Severity:** major · **Status:** applied
**Location:** design.md > 4. Behavior notes (load generation counter); decisions.md D22 scope
**Current text:** "A background result that arrives after a refresh started later is dropped … a background result applies only if no refresh or retry started after it."
**Failure scenario:** On a slow network the user pulls to refresh, then opens New label and creates `deploy`. The create succeeds and `deploy` is placed in the list. The refresh, fetched before the create, then returns and replaces the list, so `deploy` disappears. The same happens with a background reload after a 409 that lands after a later successful create, edit or delete (a deleted row comes back). The generation counter only orders loads against loads.
**Fix:** Add to design.md §4 behavior notes: "A successful create, edit or delete also advances the generation. A load result (first load, retry, refresh or background) applies only if no write succeeded and no refresh or retry started after that load began. A dropped refresh still stops the indicator and shows no toast." Add to specs/labels/spec.md > Pull to refresh: "A refresh or reload that started before a create, edit or delete succeeded SHALL NOT replace the list; the write's result stays." with the scenario "WHEN a refresh runs, the user creates `deploy` and the create succeeds before the refresh returns without `deploy` THEN `deploy` stays in the list."

### A2: Creating from the load error state shows an incomplete list
**Severity:** major · **Status:** applied
**Location:** specs/labels/spec.md > Create result
**Current text:** "If the page showed the empty or load error state, the list SHALL replace it."
**Failure scenario:** The first load fails, the user creates `deploy`, and the list now shows only `deploy` with the count "1 label", although the user has 12 labels. From then on the local clash check runs against this one-item list, as if the list were loaded. The empty-state case is fine; the load-error case is not.
**Fix:** This is a product behavior, so confirm it with the user before applying. Proposed text: "If the page showed the load error state, the app SHALL show the new label and start a background reload; the count stays hidden and the local clash check stays skipped until a load succeeds." Matching design.md §4 note: "`labels` stays null after a create from the load error state; the created label is held separately until the background reload succeeds."

### T1: "Disabled only while …" contradicts the lost-create wait
**Severity:** minor · **Status:** applied
**Location:** specs/labels/spec.md > Name errors
**Current text:** "The primary button SHALL be disabled only while an error shows or a request runs."
**Failure scenario:** A test of the "Create retry after a lost response" scenario expects "Create label" disabled while the background reload runs, with no error and no request running. Both requirements cannot hold, so one of the two tests fails.
**Fix:** "The primary button SHALL be disabled only while an error shows, a request runs, or the background reload after a lost create runs." Wrong implementation caught: a button that re-enables as soon as the failed create returns.

### T2: Scenario with a condition inside the outcome
**Severity:** minor · **Status:** applied
**Location:** specs/labels/spec.md > Name errors > Server error clears on change
**Current text:** "**THEN** the clash message disappears unless `deploys` clashes with a loaded label"
**Failure scenario:** The outcome depends on an unstated fixture, so a test can pass by picking whichever branch the implementation happens to take.
**Fix:** "**WHEN** the loaded list has no `deploys`, the server answered `ALREADY_USED` for `deploy`, and the user types `s` **THEN** the clash message disappears and "Create label" is enabled". Wrong implementation caught: one that keeps the server error until the next submit.

### T3: "New label stays available" has no scenario
**Severity:** minor · **Status:** applied
**Location:** specs/labels/spec.md > Loading state
**Current text:** "The \"New label\" button SHALL stay available."
**Failure scenario:** No test covers it, so an implementation that hides or disables "New label" during the skeleton passes.
**Fix:** Add "#### Scenario: Create while loading — **WHEN** the first load runs and the user taps "New label" **THEN** the New label dialog opens and a submitted name is sent without a local clash check". Wrong implementation caught: a disabled + button during loading.

### A3: Server field errors for fields other than `name` are undefined
**Severity:** minor · **Status:** applied
**Location:** design.md > 2. Labels domain (`LabelSaveError`); specs/labels/spec.md > Failed writes keep the dialog open
**Current text:** "No network, a 5xx response, a response that couldn't be read, or an error without a field."
**Failure scenario:** A 400 with a field error on `color` (for example an unknown palette name after a palette change) fits neither `InvalidName` nor "an error without a field". One implementer shows the network toast, another shows nothing, and `mob-labels-connect` has to guess.
**Fix:** In design.md §2: "`Network` also covers a field error for a field other than `name`." In the spec requirement: "…because of the network, a 5xx response, an error without a field, or a field error for a field other than `name`, …".

### A4: Process death is not addressed
**Severity:** minor · **Status:** applied
**Location:** design.md > 4. Labels page
**Current text:** "Dialogs are state in the ViewModel, not routes, so the clash check and background reloads always see the current list."
**Failure scenario:** The project's MVI skill restores input through `SavedStateHandle`. One implementer saves the editor's name and color, another doesn't, and tests differ.
**Fix:** Add to design.md §4: "Nothing is saved in `SavedStateHandle`. After process death the page reloads and open dialogs and their input are lost." If the user wants restore instead, it needs a decision first.

## Trust boundaries

- Network responses (label list, write results): names are shown as plain `Text`, never parsed or used as markup or routes. Color mapping and unknown values belong to `mob-labels-connect`. Nothing to stop here.
- User input (name, search): names go through `normalizeText`, `validateName` and the server's own validation. The search text only filters locally. Stopped.
- Auth: writes go through the shared `HttpClient`, unchanged here. No new token handling.
- Local storage, files, deep links, IPC, third-party services: none in this change.
- Test-vs-production gaps: everything runs against fakes and `NotConnectedLabelRepository`, but no security invariant depends on them.

## Coverage

Read: decisions.md, proposal.md, both delta specs, design.md, tasks.md, `openspec/config.yaml`, CLAUDE.md, and the code the artifacts name (`TextRules.kt`, `UnicodeNormalization`, `DataError`, `Label.kt`/`LabelSource`, `BoardsDataModule`, `NotConnectedBoardDetail`, `App.kt`, `core/designsystem/build.gradle.kts`, the Konsist domain rule). Checked against mob-card-detail-ui (decisions, design, tasks) for the picker contract and against shared specs `api-conventions` "Label list order" and `domain-label` "Label names are unique per user ignoring case". All 21 labels requirements and 13 label-picker requirements were checked.

Not read in a light review: tests.md (1,360 lines) beyond its task references, the Figma frames, the other shared specs the proposal lists, and the backend OpenAPI snapshot.

## Applied changes

All findings were applied on 2026-11-30 at the user's request ("Apply the recommendations"). D1 used Option A. A2 was a product decision, approved by that request.

Files changed:
- `specs/labels/spec.md`: new requirements "Stale loads don't undo writes" and "Primary button state"; Loading state (new scenario "Create while loading"), Pull to refresh (stale loads, new scenario "Refresh older than a write"), Name errors (disabled-button rule, rewritten "Server error clears on change"), Create result (load error case, new scenario "Created from the load error state"), Failed writes keep the dialog open (non-`name` field errors).
- `specs/label-picker/spec.md`: new requirement "Host provides the container"; Purpose, Picker shows the host's state (unfiltered list, "Done"), Layout follows the window class (content only, host owns the container), Toggles apply at once ("Done" only), Empty state scenario wording.
- `design.md`: §2 `LabelSaveError.Network` KDoc; §4 `createdWhileUnloaded`, write-aware generation counter, create from the load error state, no `SavedStateHandle`; §5 `LabelPickerContent` replaces `LabelPicker` (no `visible`/`anchor`), "Done" only, hosts never filter.
- `proposal.md`: picker bullet, stale loads bullet.
- `tasks.md`: 5.1, 5.2, 5.4 (`LabelPickerContent`, C51 dropped), 7.2 (C67, C68), 7.3, 7.4, workflow follow-up. No checkbox changed.
- `tests.md`: picker host setup, A44–A49 arranges, A46, A47, A49, C43, C33, C32/C41 sources, C51 removed, C56, new C67 and C68, coverage table.

Contradictions with decisions.md: none. D12 and D14 still hold; the bottom sheet, popover and their close gestures now come from the host.

Outside this change (not edited): `mob-card-detail-ui` filters picker search in its ViewModel (design.md D15 notes, task 7.6, tests C34–C41). After D2 it must pass the full list with the query and drop its own filter, and its Screen must use `LabelPickerContent`.

The added text made three requirements too long for `--strict`, so they were split: new requirements "Stale loads don't undo writes" and "Primary button state" in `labels`, and "Host provides the container" in `label-picker`, with the tests.md coverage rows updated. `openspec validate add-labels-ui --strict` passes.
