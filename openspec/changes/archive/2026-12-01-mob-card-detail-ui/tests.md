# Test plan: mob-card-detail-ui

<!-- Written by the tdd-test-designer agent from the change's planning
     artifacts only. Every test states where its expected result comes from.
     A test that asserts something no artifact states is a bug in this plan. -->

Workflow line (decisions.md): test-first for the whole change. Every scenario is in scope.

Shared fixture used below ("the sample card"), all values from the spec scenarios:

- `CardDetail` with a fixed UUID (`sampleCardId`), number 109, board key `CRD`, board name "Cardigan v1", column "In progress", title "Single-flight token refresh in the Ktor client", description "Rotate once.", labels `frontend`, `Bug`, `api` (in this order), created `2026-10-12T12:03:00Z`, updated `2026-11-30T09:20:00Z`.
- Fake `Clock` at `2026-11-30T10:00:00Z`, time zone fixed at UTC+2 (pinned non-UTC, as AGENTS.md requires).
- `SavedStateHandle(mapOf("cardId" to sampleCardId.toString()))` (design > ViewModel).
- Fakes in `feature/cards/presentation/src/commonTest/.../fakes/` (written by the test writer, no existing helper in this module): `FakeCardRepository` (records calls with arguments, scripted results per call, optional `CompletableDeferred` gate per call), `FakeLabelSource` (same shape as the one in boards: queued results, call count, optional gate), `FakeToastController` (same as boards), `FakeClock`. Root UI tests use `AppTheme(darkTheme = false, windowClass = ...)` as in `BoardRootUiTest`.
- "Toast X shows" is asserted through `FakeToastController.messages` (toasts go through the injected controller, design > ViewModel), comparing the resolved English text.
- Back-press checks run only on Android in `androidDeviceTest`, as in `BoardsGraphBackUiTest` (design > Test hooks, D20). Common tests cover the same paths through `CloseClick` (the visible close controls and ViewModel unit tests).

## Coverage

| Spec > Requirement > Scenario | Tests |
|---|---|
| `card-detail` > Card detail content > Card loaded | A01, C12 |
| `card-detail` > Card detail content > Empty description | A02 |
| `card-detail` > Layout per window class > Phone | A03 |
| `card-detail` > Layout per window class > Desktop | A04 |
| `card-detail` > Layout per window class > Tablet | A05 |
| `card-detail` > Loading and load failure > Load fails | A06, C13 |
| `card-detail` > Loading and load failure > Try again | A07, C13 |
| `card-detail` > Loading and load failure (skeleton promise) | C45 |
| `card-detail` > Before the card loads > Close while loading | A54, C52 |
| `card-detail` > Before the card loads > Actions hidden before load | A55, C52 |
| `card-detail` > Before the card loads (back, Cancel, tap outside, host leave) | C52 |
| `card-detail` > Missing card > Deleted elsewhere before opening | A08, C14 |
| `card-detail` > Missing card > Deleted elsewhere while editing | A09, C23 |
| `card-detail` > Unsaved changes > Edit then revert | A10, C16 |
| `card-detail` > Unsaved changes > Whitespace only | A11, C16 |
| `card-detail` > Unsaved changes > Label toggled | A12, C16 |
| `card-detail` > Save > Nothing changed | A13, C21 |
| `card-detail` > Save > Saved | A14, C22 |
| `card-detail` > Saving state > Save tapped twice | A56, C24 |
| `card-detail` > Saving state > Edit labels while saving | A57, C24, C46 |
| `card-detail` > Saving state > Back while saving | A15, A15b, C24 |
| `card-detail` > Saving state (spinner, disabled controls on every window class) | C46 |
| `card-detail` > Save failure > Network failure | A16, C23 |
| `card-detail` > Server field errors > Server rejects the title | A17, C23 |
| `card-detail` > Save disabled by server field errors > Save disabled by a server error | A17 |
| `card-detail` > Server field errors > Server error cleared by editing | A58, C51 |
| `card-detail` > Server field errors > Unknown field rule | A59, C23 |
| `card-detail` > Server field errors (server maximum in the copy) | C23 |
| `card-detail` > Field validation > Empty title | A18, C05, C17 |
| `card-detail` > Field validation > Error clears live | A19, C17 |
| `card-detail` > Field validation > Title too long | A20, C05 |
| `card-detail` > Field validation > Line break in the title | A21, C06 |
| `card-detail` > Field validation > Description too long | A22, C07 |
| `card-detail` > Field validation > Control character in the description | A23, C02, C07 |
| `card-detail` > Field validation > Line breaks in the description | A24, C02, C07 |
| `card-detail` > Field validation > Before the first Save | A25, C17 |
| `card-detail` > Field validation (both fields, no silent text change) | C18, C22 |
| `card-detail` > Timestamps (injected clock and device time zone) | C15 |
| `card-detail` > Label picker selection (search keeps hidden selections) | C41 |
| `card-detail` > Enter in the title > Enter pressed | A26 |
| `card-detail` > Discard changes > Close with edits | A27, C26 |
| `card-detail` > Discard changes > Discard | A28, C26 |
| `card-detail` > Discard changes > Keep editing | A29, A29b, C26 |
| `card-detail` > Discard changes > Close without edits | A30, C26 |
| design > Root and host contract (`outsideClick()`, continuation lifecycle) | A27, A30, C47 |
| `card-detail` > Leave requests from the host > Another card with edits | A31, C27, C47 |
| `card-detail` > Leave requests from the host > Another card without edits | A32, C27, C47 |
| `card-detail` > Leave requests while busy or with an overlay open > Leave while saving | C24, C47, C53 |
| `card-detail` > Leave requests while busy or with an overlay open > Leave while deleting | C53 |
| `card-detail` > Leave requests while busy or with an overlay open > Leave with the picker open | C53 |
| `card-detail` > Leave requests while busy or with an overlay open > Leave with the delete dialog open | C53 |
| design > Restore after process death (`draftCardId`) | C54 |
| `card-detail` > Delete > Confirm dialog | A33 |
| `card-detail` > Delete > Edited title not quoted | A60, C31 |
| `card-detail` > Delete > Delete card tapped twice | A61, C31 |
| `card-detail` > Delete > Deleted | A34, C31 |
| `card-detail` > Delete > Already gone | A35, C32 |
| `card-detail` > Delete > Back while deleting | A36, A36b, C31 |
| `card-detail` > Delete failure > Network failure | A37, C32 |
| `card-detail` > Label field > Sorted chips | A38, C12 |
| `card-detail` > Label field > No labels | A39 |
| `card-detail` > Label field > Picker on phone | A40 |
| `card-detail` > Label field (popover on tablet and desktop, changes apply only with Save) | C48, C39 |
| `card-detail` > Label picker data > First open | A41, C34 |
| `card-detail` > Label picker data > Reopen | A42, C35 |
| `card-detail` > Label picker data > First load fails | A43, C36 |
| `card-detail` > Label picker data > Reload fails | A44, C37 |
| `card-detail` > Label picker selection > Toggle | A45, C39 |
| `card-detail` > Label picker selection > Back closes the picker | A46, C28 |
| `card-detail` > Label picker selection > Label deleted elsewhere | A47, C38 |
| `card-detail` > Label picker search > Surrounding spaces | A62, C40 |
| `card-detail` > Label picker search > Blank search | A63, C40 |
| `card-detail` > Label picker search > Match ignoring case | A48, C40 |
| `card-detail` > Label picker search > No match | A49, C40 |
| `card-detail` > Label picker search (empty message quotes the trimmed query) | A49 |
| `card-detail` > Leaving for the labels page > Manage labels with edits | A50, C30 |
| `card-detail` > Timestamps > Future day | A64, C11 |
| `card-detail` > Timestamps > Older date | A51, C10 |
| `card-detail` > Timestamps (month abbreviations Jan…Dec) | C10 |
| `card-detail` > Timestamps > Today | A51, C11 |
| `card-detail` > Timestamps > Yesterday | A51, C11 |
| `card-detail` > Timestamps > Day boundary in the device time zone | A51, C11 |
| `card-detail` > Restore after process death > Edits restored | A52, C42 |
| `card-detail` > Restore after process death (dialogs and picker not restored) | C43, C44 |
| `card-detail` > Accessibility labels > Delete button | A53 |
| `card-detail` > Accessibility labels (close, edit labels, chips) | C49 |
| design > Repository and errors (NotConnected stand-in) | C09 |
| design > Koin (bindings) | C50 |
| design > Domain model (display ID) | C08 |
| design > Validation (`validateMultiLineText`) | C01, C02, C03, C04 |

## Acceptance tests

All `A` tests: Level "UI (`*UiTest`, `CardDetailRoot` + real `CardDetailViewModel` with fakes, `runComposeUiTest`, `:feature:cards:presentation` commonTest)" unless stated. Window class is Desktop unless stated. Nodes are found by the English copy from the spec, loaded from string resources (keys named in the scaffold), by content description, or by the test tags from design > Test hooks: `card_detail_skeleton`, `card_detail_picker_sheet`, `card_detail_picker_popover`. The picker is `LabelPickerContent` from `mob-labels-ui`, shown in card detail's own `BottomSheet` (Phone, tag `card_detail_picker_sheet`) or `Popover` (Tablet and Desktop, tag `card_detail_picker_popover`). The picker's own strings ("Couldn't load your labels", "Try again", "Done", "Manage labels", "No labels match “{query}”.") and its skeleton-row tag come from `mob-labels-ui` and are named in the scaffold. The Root's `modifier` goes on the outermost container (phone `Column` or `Panel`), so a test tag passed to the Root measures the panel. On `CardDeleted` / `CardMissing` the Root calls only `onCardDeleted` / `onCardMissing`, never `onClose` (design > Root and host contract).

### A01: Loaded card shows display ID, column and board, fields and times
- Source: specs/card-detail/spec.md > Card detail content > Card loaded
- Level: UI, parameterized over Phone and Desktop
- Arrange: repository returns the sample card.
- Act: show the Root.
- Expect: "CRD-109" shows; on Phone "In progress · Cardigan v1" shows, on Desktop "in In progress" shows; the title field holds the title, the description field holds "Rotate once.", chips `api`, `Bug`, `frontend` show, "Created Oct 12, 2026, 14:03" and "Updated today, 11:20" show; `loadCard` was called once with `sampleCardId`.
- Must fail when: the wide layout reuses the phone line "In progress · Cardigan v1", or the card ID is read from a different `SavedStateHandle` key, so the load gets the wrong ID and nothing shows.

### A02: Empty description is an empty editable field
- Source: spec > Card detail content > Empty description
- Level: UI
- Arrange: sample card with description "".
- Act: show the Root, type "Notes" into the description field.
- Expect: before typing the description field's text is empty; after typing it holds "Notes" and the button reads "Save changes".
- Must fail when: an empty description renders a read-only placeholder text or no field at all, so text input fails.

### A03: Phone layout fills the window with Delete and Save, no Cancel
- Source: spec > Layout per window class > Phone
- Level: UI, Phone window class, Root in a 390 x 844 dp box
- Arrange: sample card.
- Act: show the Root with `Modifier.testTag("cardDetail")` passed as its `modifier` (design > Root and host contract: modifier on the outermost container).
- Expect: the tagged node is 390 dp wide; "Delete" and "Save" show; "Cancel" does not exist; the close button ("Close card") exists.
- Must fail when: the Root ignores the window class and always shows the panel with "Cancel".

### A04: Desktop layout is a 452 dp panel with Delete, Cancel, Save
- Source: spec > Layout per window class > Desktop
- Level: UI, Desktop window class, Root in a 1440 x 900 dp box
- Arrange: sample card.
- Act: show the Root tagged as in A03.
- Expect: the panel node is 452 dp wide; "Delete", "Cancel" and "Save" show.
- Must fail when: Desktop uses `panelTablet` (420 dp) or fills the window.

### A05: Tablet layout is a 420 dp panel with Delete, Cancel, Save
- Source: spec > Layout per window class > Tablet
- Level: UI, Tablet window class, Root in an 834 x 1194 dp box
- Arrange / Act: as A04.
- Expect: the panel node is 420 dp wide; "Delete", "Cancel" and "Save" show.
- Must fail when: Tablet is treated as Phone (full screen, no Cancel) or uses 452 dp.

### A06: Network failure on load shows the load error
- Source: spec > Loading and load failure > Load fails
- Level: UI
- Arrange: `loadCard` returns `Failed(DataError.Network.NO_INTERNET)` (any network value).
- Act: show the Root.
- Expect: "Couldn't load this card", "Check your connection and try again." and "Try again" show; no toast; `onCardMissing` not called.
- Must fail when: every load error is treated as a missing card (closes with "This card no longer exists.").

### A07: Try again loads and shows the card
- Source: spec > Loading and load failure > Try again
- Level: UI
- Arrange: first `loadCard` fails with a network error, second returns the sample card.
- Act: show the Root, tap "Try again".
- Expect: the title and "CRD-109" show, "Couldn't load this card" is gone; `loadCard` was called twice.
- Must fail when: "Try again" only resets the state to loading without calling the repository again.

### A08: Card missing on open closes with a toast and tells the host
- Source: spec > Missing card > Deleted elsewhere before opening
- Level: UI
- Arrange: `loadCard` returns `CardLoadError.NotFound`.
- Act: show the Root.
- Expect: `onCardMissing` was called once with `sampleCardId.toString()`; `onClose` was never called; the toast controller got exactly one message "This card no longer exists."; "Couldn't load this card" does not show.
- Must fail when: NotFound on load is shown as the load error screen, or the Root calls `onClose` as well, so the host closes twice.

### A09: Card missing on save closes, drops the edits and shows the toast
- Source: spec > Missing card > Deleted elsewhere while editing
- Level: UI
- Arrange: sample card; `updateCard` returns `CardSaveError.NotFound`.
- Act: change the title to "New title", tap "Save changes".
- Expect: `onCardMissing` called once with the card ID string; one toast "This card no longer exists."; no "Couldn't save ..." toast; `onClose` never called.
- Must fail when: save NotFound is treated as a generic failure (error toast, stays open).

### A10: Edit then revert counts as unchanged
- Source: spec > Unsaved changes > Edit then revert
- Level: UI
- Arrange: sample card.
- Act: replace the title with title + "x", then with the original title.
- Expect: after the first step the button reads "Save changes"; after the second it reads "Save".
- Must fail when: `isChanged` becomes a sticky "was edited" flag instead of a comparison with the loaded card.

### A11: Trailing spaces in the title count as unchanged
- Source: spec > Unsaved changes > Whitespace only
- Level: UI
- Arrange: sample card.
- Act: replace the title with title + "   ".
- Expect: the button reads "Save"; tapping × closes without a dialog (`onClose` called once).
- Must fail when: the comparison uses the raw title instead of the normalized one.

### A12: Adding a label in the picker makes the form changed
- Source: spec > Unsaved changes > Label toggled
- Level: UI
- Arrange: sample card with no labels; `LabelSource` returns `bug`.
- Act: tap "Edit labels", tap `bug` in the picker.
- Expect: the button reads "Save changes".
- Must fail when: `isChanged` only compares title and description.

### A13: Save on an unchanged form closes without a request
- Source: spec > Save > Nothing changed
- Level: UI
- Arrange: sample card.
- Act: tap "Save".
- Expect: `onClose` called once; `updateCard` never called; no toast.
- Must fail when: Save always calls `updateCard`.

### A14: Changed description is saved, then the detail closes without a toast
- Source: spec > Save > Saved
- Level: UI
- Arrange: sample card; `updateCard` succeeds.
- Act: replace the description with "Rotate once, then retry.", tap "Save changes".
- Expect: `updateCard` called once with `sampleCardId` and `CardUpdate(title = sample title, description = "Rotate once, then retry.", labelIds = IDs of api, Bug, frontend)`; `onClose` called once; no toast.
- Must fail when: the success path shows a "Saved" toast, or the request leaves out the labels.

### A15: Close button and Cancel do nothing while saving (commonTest)
- Source: spec > Saving state (requirement text: fields, Delete, Cancel, the close button and back do nothing); scenario Back while saving
- Level: UI, parameterized over Phone (× ) and Desktop (×, Cancel)
- Arrange: sample card; `updateCard` gated.
- Act: change the title, tap "Save changes", then tap × (and "Cancel" on Desktop).
- Expect: "Saving…" shows; `onClose` not called; no "Discard changes?" dialog; completing the gate with success then calls `onClose` exactly once.
- Must fail when: the close path ignores `isSaving` and opens the discard dialog or closes mid-save.

### A15b: System back while saving keeps the detail open (Android)
- Source: spec > Saving state > Back while saving
- Level: UI, `androidDeviceTest` (Android only, not a gate), back via `KEYCODE_BACK` as in `BoardsGraphBackUiTest`
- Arrange / Act: as A15, then press back.
- Expect: "Saving…" still shows, `onClose` not called, no dialog; after the gate completes `onClose` is called once and `updateCard` was called once.
- Must fail when: `BackHandler` is disabled while saving, so back reaches the host and pops the detail.

### A16: Network failure on save keeps the edits and shows the toast
- Source: spec > Save failure > Network failure
- Level: UI, parameterized over Phone and Desktop ("on every window class")
- Arrange: sample card; `updateCard` returns `Failed(DataError.Network.NO_INTERNET)`.
- Act: change the title to "New title", tap "Save changes".
- Expect: the title field still holds "New title"; the button reads "Save changes" again (not "Saving…"); one toast "Couldn't save CRD-109. Check your connection and try again."; `onClose` not called.
- Must fail when: the form is reset to the loaded card on failure, or the toast is only sent on Phone.

### A17: Server field error for the title shows under the title
- Source: spec > Server field errors > Server rejects the title
- Level: UI
- Arrange: sample card; `updateCard` returns `InvalidFields(title = NameError.TooLong(150), description = null)`.
- Act: change the title to "New title", tap "Save changes".
- Expect: "Use at most 150 characters." shows under the title; the Save button is not enabled; `onClose` not called; no toast.
- Must fail when: `InvalidFields` falls into the generic failure branch (toast, no field error), the copy uses the client max 200, or Save stays enabled while the server error shows.

### A18: Empty title shows "Enter a title.", sends nothing, disables Save
- Source: spec > Field validation > Empty title
- Level: UI
- Arrange: sample card.
- Act: clear the title, tap "Save changes".
- Expect: "Enter a title." shows; "Enter a name." does not show; `updateCard` never called; the Save button is not enabled.
- Must fail when: the presentation reuses `NameError.toUiText()` ("Enter a name."), or Save stays enabled.

### A19: Title error clears live and Save is enabled again
- Source: spec > Field validation > Error clears live
- Level: UI
- Arrange: state of A18 after the Save tap.
- Act: type "a" into the title.
- Expect: "Enter a title." is gone; the Save button is enabled; `updateCard` still not called.
- Must fail when: errors are only recomputed on Save.

### A20: Title of normalized length 201 shows the length error
- Source: spec > Field validation > Title too long
- Level: UI
- Arrange: sample card.
- Act: set the title to "a" x 201, tap "Save changes".
- Expect: "Use at most 200 characters." shows; `updateCard` not called.
- Must fail when: the title limit uses the label/board limit or 200 is exclusive.

### A21: Pasted line break in the title shows the single-line error and stays
- Source: spec > Field validation > Line break in the title; spec > Field validation ("SHALL NOT change the user's text")
- Level: UI
- Arrange: sample card.
- Act: `performTextReplacement("Fix\nlogin")` on the title, tap "Save changes".
- Expect: "Use a single line without control characters." shows; the title field's text is "Fix\nlogin"; `updateCard` not called.
- Must fail when: line breaks are stripped from the title on input.

### A22: Description of normalized length 10,001 shows the length error
- Source: spec > Field validation > Description too long
- Level: UI
- Arrange: sample card.
- Act: set the description to "a" x 10,001, tap "Save changes".
- Expect: "Use at most 10,000 characters." shows (with the grouping comma); `updateCard` not called.
- Must fail when: the number is formatted without a grouping separator ("10000").

### A23: U+0000 in the description shows "Remove control characters."
- Source: spec > Field validation > Control character in the description
- Level: UI
- Arrange: sample card.
- Act: set the description to "a\u0000b", tap "Save changes".
- Expect: "Remove control characters." shows; `updateCard` not called.
- Must fail when: the description is validated with the single-line rule, which shows the title copy or nothing.

### A24: Line breaks in the description raise no error
- Source: spec > Field validation > Line breaks in the description
- Level: UI
- Arrange: sample card; `updateCard` succeeds.
- Act: set the description to "Line 1\nLine 2\r\nLine 3", tap "Save changes".
- Expect: no error text shows; `updateCard` called once with description "Line 1\nLine 2\nLine 3".
- Must fail when: the description is validated with `validateName`, which rejects LF.

### A25: No error before the first Save
- Source: spec > Field validation > Before the first Save
- Level: UI
- Arrange: sample card.
- Act: clear the title.
- Expect: "Enter a title." does not exist; the Save button is enabled.
- Must fail when: validation is shown live from the first keystroke.

### A26: Enter in the title adds no line break and saves nothing
- Source: spec > Enter in the title > Enter pressed
- Level: UI, parameterized: hardware Enter key (`performKeyInput { pressKey(Key.Enter) }`) and software IME action (`performImeAction` if the field exposes one, otherwise assert no IME action is set)
- Arrange: sample card, title focused.
- Act: press Enter.
- Expect: the title text is unchanged (no "\n"); `updateCard` not called; `onClose` not called; no error text shows.
- Must fail when: Enter is handled as Save, or the `TextArea` keeps its default multi-line Enter behavior.

### A27: Close with edits opens the discard dialog
- Source: spec > Discard changes > Close with edits
- Level: UI, parameterized over Phone (×) and Desktop (×, Cancel, and `leaveHandle.outsideClick()`)
- Arrange: sample card; Root with an explicit `CardDetailLeaveHandle`.
- Act: change the title, use the close control.
- Expect: "Discard changes?", "Your changes to CRD-109 haven't been saved.", "Keep editing" and "Discard" show; `onClose` not called.
- Must fail when: Cancel or `outsideClick()` closes directly while × asks, or the dialog body uses the card title instead of the display ID.

### A28: Discard closes without saving
- Source: spec > Discard changes > Discard
- Level: UI
- Arrange: dialog from A27.
- Act: tap "Discard".
- Expect: `onClose` called once; `updateCard` never called.
- Must fail when: "Discard" saves the edits before closing.

### A29: Keep editing closes only the dialog (commonTest)
- Source: spec > Discard changes ("Keep editing", back and a tap outside the dialog close only the dialog); scenario Keep editing
- Level: UI
- Arrange: dialog from A27 with title "New title".
- Act: tap "Keep editing".
- Expect: "Discard changes?" is gone; the title still holds "New title"; `onClose` not called.
- Must fail when: "Keep editing" resets the form.

### A29b: Back on the discard dialog keeps editing (Android)
- Source: spec > Discard changes > Keep editing
- Level: UI, `androidDeviceTest` (not a gate)
- Arrange: as A29.
- Act: press back.
- Expect: as A29.
- Must fail when: back on the dialog is mapped to "Discard" or closes the detail.

### A30: Tap outside with an unchanged form closes without a dialog
- Source: spec > Discard changes > Close without edits
- Level: UI, Desktop
- Arrange: sample card, nothing edited; Root with an explicit `CardDetailLeaveHandle`.
- Act: `leaveHandle.outsideClick()` (design > Root and host contract).
- Expect: `onClose` called once; "Discard changes?" never shows.
- Must fail when: a tap outside always opens the dialog.

### A31: Host leave with edits waits for Discard
- Source: spec > Leave requests from the host > Another card with edits
- Level: UI
- Arrange: Root with an explicit `CardDetailLeaveHandle` from `rememberCardDetailLeaveHandle()`; change the title.
- Act: `leaveHandle.requestLeave { continued++ }`; check; tap "Discard".
- Expect: after the request "Discard changes?" shows and `continued == 0`; after "Discard" `continued == 1`; `updateCard` never called.
- Must fail when: `requestLeave` runs the continuation right away regardless of the form.

### A32: Host leave without edits continues at once
- Source: spec > Leave requests from the host > Another card without edits
- Level: UI
- Arrange: as A31 without editing.
- Act: `leaveHandle.requestLeave { continued++ }`.
- Expect: `continued == 1`; "Discard changes?" never shows.
- Must fail when: the handle always shows the dialog.

### A33: Delete opens the confirm dialog with display ID and title
- Source: spec > Delete > Confirm dialog
- Level: UI
- Arrange: sample card.
- Act: tap "Delete".
- Expect: "Delete card CRD-109?", "“Single-flight token refresh in the Ktor client” will be deleted. This can't be undone.", "Cancel" and "Delete card" show; `deleteCard` not called.
- Must fail when: "Delete" deletes without confirmation, or the body uses straight quotes.

### A34: Confirmed delete closes and reports the card ID without a toast
- Source: spec > Delete > Deleted
- Level: UI
- Arrange: dialog from A33; `deleteCard` succeeds.
- Act: tap "Delete card".
- Expect: `deleteCard` called once with `sampleCardId`; `onCardDeleted` called once with `sampleCardId.toString()`; `onClose` never called; no toast.
- Must fail when: success shows a toast or passes the display ID instead of the UUID string.

### A35: Delete of a missing card closes like a success
- Source: spec > Delete > Already gone
- Level: UI
- Arrange: dialog from A33; `deleteCard` returns `CardDeleteError.NotFound`.
- Act: tap "Delete card".
- Expect: `onCardDeleted` called once with the card ID string; no toast; `onCardMissing` and `onClose` not called.
- Must fail when: NotFound on delete goes to the failure branch (dialog stays, error toast).

### A36: Dialog Cancel does nothing while deleting (commonTest)
- Source: spec > Delete ("While the delete runs ... the dialog SHALL not close"); scenario Back while deleting
- Level: UI
- Arrange: dialog from A33; `deleteCard` gated.
- Act: tap "Delete card", then tap "Cancel" in the dialog.
- Expect: "Delete card CRD-109?" still shows; `onCardDeleted` not called until the gate completes; after it completes with success `onCardDeleted` is called once.
- Must fail when: the dialog's dismiss ignores `isDeleting`.

### A36b: Back while deleting keeps the dialog (Android)
- Source: spec > Delete > Back while deleting
- Level: UI, `androidDeviceTest` (not a gate)
- Arrange: as A36.
- Act: press back.
- Expect: "Delete card CRD-109?" still shows; `onClose` not called.
- Must fail when: the dialog uses a dismiss-on-back setting that is not tied to `isDeleting`.

### A37: Failed delete keeps the dialog and shows the toast
- Source: spec > Delete failure > Network failure
- Level: UI
- Arrange: dialog from A33; `deleteCard` returns `Failed(DataError.Network.NO_INTERNET)`.
- Act: tap "Delete card".
- Expect: "Delete card CRD-109?" still shows and "Delete card" is tappable again; one toast "Couldn't delete CRD-109. Check your connection and try again."; `onCardDeleted` not called.
- Must fail when: the dialog closes on failure (the rejected alternative in D13).

### A38: Chips are sorted by name ignoring case
- Source: spec > Label field > Sorted chips
- Level: UI
- Arrange: sample card (labels in repository order `frontend`, `Bug`, `api`).
- Act: show the Root.
- Expect: the nodes with content descriptions "Label api", "Label Bug", "Label frontend" appear in this order (tree order, or left/top bounds); none of them has a click action that removes it (no node with a remove content description inside the chips).
- Must fail when: chips keep the repository order, or sort case-sensitively (`Bug` before `api`).

### A39: No labels shows "No labels"
- Source: spec > Label field > No labels
- Level: UI
- Arrange: sample card with no labels.
- Act: show the Root.
- Expect: "No labels" shows; no node with a content description starting with "Label ".
- Must fail when: the empty field renders nothing.

### A40: Edit labels on phone opens a bottom sheet
- Source: spec > Label field > Picker on phone
- Level: UI, Phone
- Arrange: sample card; `LabelSource` returns `api`, `bug`.
- Act: tap "Edit labels".
- Expect: the node tagged `card_detail_picker_sheet` exists and contains `bug`; no node tagged `card_detail_picker_popover` exists.
- Must fail when: the picker always uses `Popover`.

### A41: First open shows skeleton rows while labels load
- Source: spec > Label picker data > First open
- Level: UI
- Arrange: sample card; `LabelSource` gated.
- Act: tap "Edit labels".
- Expect: the picker skeleton rows (tag from `mob-labels-ui`, named in the scaffold) show and no label row shows; after the gate completes the label rows show.
- Must fail when: the picker shows "Couldn't load your labels" or an empty list while the first load runs.

### A42: Reopen shows the previous list while reloading
- Source: spec > Label picker data > Reopen
- Level: UI
- Arrange: first `LabelSource` call returns `api`, `bug`; second call gated.
- Act: open the picker, close it ("Done"), open it again.
- Expect: on the second open `api` and `bug` show at once and no skeleton row shows; `LabelSource` was called twice.
- Must fail when: the picker reuses the cache without reloading, or clears it on every open.

### A43: First load failure shows the error, and Try again reloads
- Source: spec > Label picker data > First load fails
- Level: UI
- Arrange: first `LabelSource` call fails, second returns `api`.
- Act: open the picker, then tap the picker's "Try again".
- Expect: "Couldn't load your labels" and "Try again" show; after the tap `api` shows and `LabelSource` was called twice.
- Must fail when: "Try again" in the picker is not wired to a reload.

### A44: Reload failure keeps the earlier list without an error
- Source: spec > Label picker data > Reload fails
- Level: UI
- Arrange: first call returns `api`, `bug`; second call fails.
- Act: open, close, open the picker.
- Expect: `api` and `bug` show; "Couldn't load your labels" does not show.
- Must fail when: any failed load replaces the list with the error state.

### A45: Checking a label adds its chip and changes the button
- Source: spec > Label picker selection > Toggle
- Level: UI
- Arrange: sample card with no labels; `LabelSource` returns `bug`.
- Act: open the picker, tap `bug`.
- Expect: a node "Label bug" shows on the form; the button reads "Save changes"; `updateCard` not called.
- Must fail when: toggles are saved at once (rejected alternative in D16) or only applied on "Done".

### A46: Back closes the picker before anything else (Android)
- Source: spec > Label picker selection > Back closes the picker
- Level: UI, `androidDeviceTest` (not a gate), Phone
- Arrange: sample card, title changed, picker open with labels loaded.
- Act: press back.
- Expect: the picker is gone; "Discard changes?" does not show; `onClose` not called; the changed title stays.
- Must fail when: back while the picker is open goes to the discard flow.

### A47: A label missing from the loaded list drops from the form
- Source: spec > Label picker selection > Label deleted elsewhere
- Level: UI
- Arrange: sample card carries `docs`; `LabelSource` returns `api` only.
- Act: open the picker.
- Expect: "Label docs" no longer exists on the form; the button reads "Save changes".
- Must fail when: draft labels are kept regardless of the loaded list.

### A48: Search matches ignoring case
- Source: spec > Label picker search > Match ignoring case
- Level: UI
- Arrange: `LabelSource` returns `api`, `bug`.
- Act: open the picker, type "API" into its search field.
- Expect: `api` shows in the list; `bug` does not.
- Must fail when: search is case-sensitive.

### A49: Search with no match shows the empty message with the trimmed query
- Source: spec > Label picker search > No match; spec > Label picker search (requirement: message "with the trimmed text")
- Level: UI, parameterized: "zzz" and "  zzz "
- Arrange: as A48.
- Act: type the query.
- Expect: for both rows "No labels match “zzz”." shows; no label row shows.
- Must fail when: an empty result shows the generic empty list, the query lacks curly quotes, or the raw query with spaces is quoted.

### A50: Manage labels with edits leaves without a dialog
- Source: spec > Leaving for the labels page > Manage labels with edits
- Level: UI
- Arrange: sample card, title changed, picker open (`LabelSource` returns `api`).
- Act: tap "Manage labels" in the picker.
- Expect: `onOpenLabels` called once; "Discard changes?" never shows; `updateCard` never called.
- Must fail when: "Manage labels" goes through the discard flow.

### A51: Timestamps in the device time zone
- Source: spec > Timestamps > Older date, Today, Yesterday, Day boundary in the device time zone
- Level: UI, parameterized; time zone UTC+2, clock at `2026-11-30T10:00:00Z` (local 12:00)
- Arrange / Expect per row:
  - created `2026-10-12T12:03:00Z` → "Created Oct 12, 2026, 14:03"
  - updated `2026-11-30T09:20:00Z` → "Updated today, 11:20"
  - updated `2026-11-29T07:05:00Z` → "Updated yesterday, 09:05"
  - updated `2026-11-29T23:30:00Z` → "Updated today, 01:30"
- Act: show the Root.
- Must fail when: the date is compared in UTC, so the last row reads "yesterday, 23:30" or "yesterday, 01:30".

### A52: Edited description survives process death
- Source: spec > Restore after process death > Edits restored
- Level: UI
- Arrange: one `SavedStateHandle` with the card ID; Root with ViewModel #1 built from it; a `mutableStateOf` switch in the test content to swap ViewModels.
- Act: type description "Draft text"; build ViewModel #2 from a new `SavedStateHandle` that copies every key and value of the first one; swap the Root to ViewModel #2.
- Expect: `loadCard` was called twice; the description field holds "Draft text"; the button reads "Save changes".
- Must fail when: the draft is held only in ViewModel memory, or restored before the load and then overwritten by the loaded card.

### A53: Delete button announces the display ID
- Source: spec > Accessibility labels > Delete button
- Level: UI, parameterized over Phone and Desktop
- Arrange: sample card.
- Act: find the node with content description "Delete card CRD-109".
- Expect: it exists and has a click action; clicking it opens "Delete card CRD-109?".
- Must fail when: the button has no content description, or uses one without the display ID.

### A54: Close while loading closes without a dialog
- Source: spec > Before the card loads > Close while loading
- Level: UI, parameterized over Phone (×) and Desktop (×, Cancel, `leaveHandle.outsideClick()`)
- Arrange: `loadCard` gated (never completed in the test).
- Act: use the close control.
- Expect: `onClose` called once; "Discard changes?" never shows.
- Must fail when: close is ignored until the card loads, or the empty loading form counts as changed and asks first.

### A55: Save, Delete and Edit labels are hidden before the card loads
- Source: spec > Before the card loads > Actions hidden before load
- Level: UI, parameterized: content Loading (gated load) and LoadFailed (network error), on Phone and Desktop
- Act: show the Root.
- Expect: no node with text "Save", "Save changes", "Delete" or "Edit labels" and no node with content description "Edit labels" or starting with "Delete card"; "Close card" exists.
- Must fail when: the footer renders disabled Save and Delete while loading instead of hiding them.

### A56: Save tapped twice sends one request
- Source: spec > Saving state > Save tapped twice
- Level: UI
- Arrange: sample card; `updateCard` gated.
- Act: change the title, tap "Save changes", then tap the Save button again (it now reads "Saving…").
- Expect: the Save button is not enabled; `updateCard` was called once; after the gate completes with success `onClose` is called once.
- Must fail when: Save stays enabled during the request, so the second tap sends a second update.

### A57: Edit labels is disabled while saving
- Source: spec > Saving state > Edit labels while saving
- Level: UI, parameterized over Phone and Desktop
- Arrange: sample card; `updateCard` gated.
- Act: change the title, tap "Save changes", then tap "Edit labels".
- Expect: the "Edit labels" node is not enabled; no picker node (`card_detail_picker_sheet` / `card_detail_picker_popover`) exists; `LabelSource` was not called.
- Must fail when: only the text fields are disabled during the save and the picker can still open and toggle labels.

### A58: Typing in the title clears the server error
- Source: spec > Server field errors > Server error cleared by editing
- Level: UI
- Arrange: sample card; `updateCard` returns `InvalidFields(title = NameError.TooLong(150), description = null)`.
- Act: change the title to "New title", tap "Save changes"; then type "x" into the title; then clear the title.
- Expect: after the save "Use at most 150 characters." shows; after typing "x" it is gone and no error shows; after clearing, "Enter a title." shows (client rules decide, errors are already visible after the first Save).
- Must fail when: the server error stays until the next Save, or it is cleared by editing the description.

### A59: Unknown server field rule shows the save toast and keeps the edits
- Source: spec > Server field errors > Unknown field rule
- Level: UI
- Arrange: sample card; `updateCard` returns `InvalidFields(title = null, description = null, hasUnknownRule = true)`.
- Act: change the title to "New title", tap "Save changes".
- Expect: the title still holds "New title"; one toast "Couldn't save CRD-109. Check your connection and try again."; `onClose` not called; the button reads "Save changes".
- Must fail when: an `InvalidFields` with no known field is treated as success or shows nothing.

### A60: Delete dialog quotes the loaded title, not the draft
- Source: spec > Delete > Edited title not quoted
- Level: UI
- Arrange: sample card.
- Act: change the title to "New title", tap "Delete".
- Expect: "“Single-flight token refresh in the Ktor client” will be deleted. This can't be undone." shows; no text containing "“New title”" shows.
- Must fail when: the dialog reads the title from the form state.

### A61: Delete card tapped twice sends one request
- Source: spec > Delete > Delete card tapped twice
- Level: UI
- Arrange: dialog from A33; `deleteCard` gated.
- Act: tap "Delete card" twice.
- Expect: the "Delete card" button is not enabled after the first tap; `deleteCard` called once; after the gate completes with success `onCardDeleted` is called once.
- Must fail when: the button only shows a spinner but stays clickable.

### A62: Search trims surrounding spaces
- Source: spec > Label picker search > Surrounding spaces
- Level: UI
- Arrange: `LabelSource` returns `api`, `bug`.
- Act: open the picker, type " api ".
- Expect: `api` shows; `bug` does not; "No labels match" text does not show.
- Must fail when: the raw query is matched, so " api " finds nothing.

### A63: Blank search shows all labels
- Source: spec > Label picker search > Blank search
- Level: UI
- Arrange: as A62.
- Act: open the picker, type "   ".
- Expect: `api` and `bug` show; "No labels match" text does not show.
- Must fail when: a whitespace query is matched literally and shows the no-match message.

### A64: An updated time tomorrow shows the full date
- Source: spec > Timestamps > Future day
- Level: UI
- Arrange: sample card with updated `2026-12-01T08:00:00Z`; clock `2026-11-30T10:00:00Z`; zone UTC+2.
- Act: show the Root.
- Expect: "Updated Dec 1, 2026, 10:00" shows; no text "Updated today, 10:00" or "Updated yesterday, 10:00".
- Must fail when: the day check uses an absolute day difference, so tomorrow shows as "yesterday".

## Component tests

### C01: validateMultiLineText length boundaries
- Source: design > Validation (`validateMultiLineText`); shared `text-length` > Length is counted in Unicode code points
- Level: unit (`:core:domain` commonTest)
- Unit under test: `validateMultiLineText(normalized, max)`
- Technique: boundary
- Arrange: max = 10.
- Act / Expect: "" → null; "a" x 10 → null; "a" x 11 → `TooLong(10)`; "a" x 9 → null.
- Must fail when: the check uses `>=` (10 rejected) or reports the length instead of the max.

### C02: validateMultiLineText character rules
- Source: shared `text-length` > Invalid characters are rejected (tab, LF, CR allowed in multi-line; U+0000–U+001F and unpaired surrogates rejected)
- Level: unit
- Unit under test: `validateMultiLineText`
- Technique: equivalence classes, break vector: control characters, surrogates
- Act / Expect (max 100): "a\tb", "a\nb", "a\rb" → null; "a\u0000b", "a\u001Fb", "a\u0007b", "a\uD83D", "\uDC00a" → `InvalidCharacter`; "a\u007Fb" (DEL, outside the range) → null; "👍" (valid pair) → null.
- Must fail when: it reuses the single-line rule (rejects tab/LF) or only checks U+0000.

### C03: Invalid character wins over too long
- Source: design > Validation ("invalid char first, then length")
- Level: unit
- Unit under test: `validateMultiLineText`
- Technique: decision table
- Act / Expect: "a" x 11 + "\u0000" with max 10 → `InvalidCharacter`.
- Must fail when: length is checked first.

### C04: Length counts code points, not UTF-16 units
- Source: shared `text-length` > Length is counted in Unicode code points
- Level: unit
- Unit under test: `validateMultiLineText`
- Technique: break vector: emoji, ZWJ sequences, non-Latin script
- Act / Expect: "👍" x 10 with max 10 → null; "👨‍👩‍👧" (5 code points) with max 4 → `TooLong(4)`, with max 5 → null; "看板" with max 2 → null.
- Must fail when: `String.length` is used (10 thumbs = 20 units → rejected).

### C05: validateCardTitle boundaries and required
- Source: design > Validation (`validateCardTitle`, `CardRules.TITLE_MAX = 200`); shared `domain-card` > Card title
- Level: unit (`:feature:cards:domain` commonTest)
- Unit under test: `validateCardTitle(raw)`
- Technique: boundary, break vector: whitespace-only, emoji
- Act / Expect: "" → `NameError.Required`; " \t　 " → `Required`; "a" → null; "a" x 200 → null; "a" x 201 → `TooLong(200)`; "  " + "a" x 200 + "  " → null; "👍" x 200 → null; "👍" x 201 → `TooLong(200)`.
- Must fail when: the raw text is validated without `normalizeText`, so padded 200 fails, or the limit is a different constant.

### C06: validateCardTitle rejects line breaks and control characters
- Source: shared `text-length` > Invalid characters are rejected; spec > Field validation > Line break in the title
- Level: unit
- Unit under test: `validateCardTitle`
- Technique: equivalence classes, break vector: unicode normalization
- Act / Expect: "a\nb", "a\r\nb", "a\tb", "a\u0000b" → `InvalidCharacter`; "Fix\n" (trailing LF is trimmed) → null; "é" x 200 (400 code points decomposed, 200 after NFC) → null.
- Must fail when: validation runs before NFC, so the decomposed title counts 400.

### C07: validateCardDescription boundaries and line breaks
- Source: design > Validation (`validateCardDescription`, `DESCRIPTION_MAX = 10_000`); shared `domain-card` > Card description; shared `text-length` > Text is normalized before validation
- Level: unit
- Unit under test: `validateCardDescription(raw)`
- Technique: boundary, break vector: CRLF counting, whitespace-only
- Act / Expect: "" → null; " \n\t " → null; "a" x 10,000 → null; "a" x 10,001 → `TooLong(10000)`; "a" x 5,000 + "\r\n" + "a" x 4,999 (10,001 UTF-16 units, 10,000 after CRLF → LF) → null; "a\u0000" → `InvalidCharacter`.
- Must fail when: it normalizes in single-line mode or counts before converting CRLF.

### C08: CardDetail.displayId
- Source: design > Domain model; shared `domain-card` > Card display ID
- Level: unit (`:feature:cards:domain`)
- Unit under test: `CardDetail.displayId`
- Technique: equivalence class, boundary
- Act / Expect: key `CRD`, number 109 → "CRD-109"; number 1 → "CRD-1"; number `Long.MAX_VALUE` → "CRD-9223372036854775807".
- Must fail when: the number is padded or the separator differs from core `Card.displayId()`.

### C09: NotConnectedCardRepository fails every call
- Source: design > Repository and errors (`Failed(DataError.Network.UNKNOWN)` from every call); D3
- Level: unit (`:feature:cards:data` commonTest)
- Unit under test: `NotConnectedCardRepository`
- Technique: equivalence class (each operation)
- Act / Expect: `loadCard(id)` → `Error(CardLoadError.Failed(UNKNOWN))`; `updateCard(id, update)` → `Error(CardSaveError.Failed(UNKNOWN))`; `deleteCard(id)` → `Error(CardDeleteError.Failed(UNKNOWN))`.
- Must fail when: the stand-in returns `NotFound`, which would close the detail with "This card no longer exists." in the app.

### C10: formatCardTime absolute dates
- Source: D17; spec > Timestamps; design > Timestamps
- Level: unit (`:feature:cards:presentation` commonTest), UiText resolved with `asStringAsync()` as in `UiTextTest`
- Unit under test: `formatCardTime(instant, now, timeZone)`
- Technique: boundary, break vector: single-digit day/hour, month names
- Arrange: zone UTC+2, now `2026-11-30T10:00Z`.
- Act / Expect: `2026-10-12T12:03Z` → "Oct 12, 2026, 14:03"; `2026-03-02T07:05Z` → "Mar 2, 2026, 09:05" (day not padded, hour padded); `2026-11-27T22:00Z` (local Nov 28, 00:00, two days back) → "Nov 28, 2026, 00:00"; one row per month of 2026 (the 15th, 10:00 UTC → 12:00 local) expecting "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec" (spec > Timestamps, D20).
- Must fail when: a 12-hour clock or "dd" day pattern is used, or a month resource is wired to the wrong month (for example "Sept" or June/July swapped).

### C11: formatCardTime today / yesterday edges
- Source: D17; spec > Timestamps (Today, Yesterday, Day boundary)
- Level: unit
- Unit under test: `formatCardTime`
- Technique: boundary, break vector: midnight, time zones, year boundary, daylight saving, future instants
- Act / Expect:
  - zone UTC+2, now `2026-11-30T10:00Z`: `2026-11-29T22:00Z` (local 00:00 today) → "today, 00:00"; `2026-11-29T21:59Z` (local 23:59 yesterday) → "yesterday, 23:59"; `2026-11-28T22:00Z` (local 00:00 yesterday) → "yesterday, 00:00"; `2026-11-28T21:59Z` → "Nov 28, 2026, 23:59".
  - zone UTC+2, now `2027-01-01T08:00Z`: `2026-12-31T20:00Z` → "yesterday, 22:00".
  - zone `Europe/Berlin`, now `2026-03-29T08:00Z` (local 10:00 CEST, DST day): `2026-03-28T22:30Z` (local 23:30 CET) → "yesterday, 23:30"; `2026-03-29T00:30Z` (local 01:30 CET) → "today, 01:30".
  - zone UTC+2, now `2026-11-30T10:00Z`: `2026-12-01T08:00Z` (tomorrow) → "Dec 1, 2026, 10:00" (spec > Timestamps > Future day); `2026-12-01T21:59Z` (local Dec 1, 23:59) → "Dec 1, 2026, 23:59".
- Must fail when: "yesterday" is computed as `now - 24h` instead of the previous calendar date in the zone, or "today" is chosen by `abs(days) == 0` from a day difference that also maps tomorrow to "yesterday".

### C12: Load fills the state from the repository
- Source: design > ViewModel (state fields), Domain model ("presentation sorts with `sortedForCard()`"); spec > Card detail content
- Level: unit (ViewModel, Turbine on `state`)
- Unit under test: `CardDetailViewModel` load
- Technique: state transition (Loading → Loaded)
- Arrange: sample card; `loadCard` gated.
- Act: create the ViewModel; collect; complete the gate.
- Expect: first `content == Loading`; then `Loaded` with `displayId = "CRD-109"`, `columnName = "In progress"`, `boardName = "Cardigan v1"`, `title`, `description`, `labels` names `api`, `Bug`, `frontend`, `isChanged = false`, `dialog = null`, `picker = null`, `titleError = null`; `loadCard` called once with `sampleCardId`.
- Must fail when: labels are not sorted, or `isChanged` starts as true because the comparison runs before the load.

### C13: Load failure and retry transitions
- Source: design > ViewModel (Load: `Failed` → `LoadFailed`; `RetryLoad` loads again); spec > Loading and load failure
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition
- Arrange: results: `Failed`, `Failed`, success (second retry gated).
- Act: create; `RetryLoad`; `RetryLoad`; complete the gate.
- Expect: `LoadFailed` → `LoadFailed` → `Loading` while the gate is open → `Loaded`; three `loadCard` calls; no toast and no event.
- Must fail when: `RetryLoad` stays in `LoadFailed` without showing `Loading`, or a failure emits `CardMissing`.

### C14: Load NotFound emits CardMissing once with a toast
- Source: design > ViewModel (Load: `NotFound` → toast + `CardMissing`); spec > Missing card
- Level: unit (Turbine on events)
- Unit under test: `CardDetailViewModel`
- Technique: equivalence class (error kind)
- Act / Expect: `CardMissing(sampleCardId.toString())` exactly once; one toast "This card no longer exists."; `content` is not `LoadFailed`.
- Must fail when: the event carries the display ID instead of the UUID string.

### C15: Timestamps use the injected Clock and TimeZone
- Source: design > Timestamps ("computed at load time with the injected `Clock`"); design > ViewModel constructor
- Level: unit
- Unit under test: `CardDetailViewModel` (`createdText`, `updatedText`)
- Technique: equivalence class
- Arrange: sample card; clock at `2026-12-05T10:00Z`, zone UTC+2.
- Act: load.
- Expect: `updatedText` resolves to "Updated Nov 30, 2026, 11:20"; with the clock at `2026-11-30T10:00Z` it resolves to "Updated today, 11:20"; `createdText` resolves to "Created Oct 12, 2026, 14:03".
- Must fail when: the ViewModel uses `Clock.System` or `TimeZone.currentSystemDefault()`.

### C16: isChanged decision table
- Source: spec > Unsaved changes; D8; design > ViewModel ("Changed" rule)
- Level: unit
- Unit under test: `CardDetailViewModel.state.isChanged`
- Technique: decision table, break vector: whitespace, unicode normalization, line endings, toggle back and forth
- Arrange: sample card; for the description rows the loaded description is "Line 1\nLine 2"; for the NFC row the loaded title is "Café" (NFC).
- Act / Expect (each row from a fresh load):
  - title + "x" → true; then original → false
  - title + "   " → false; "  " + title → false
  - title "Café" (NFD) when loaded "Café" → false
  - description "Line 1\r\nLine 2" → false; "Line 1\nLine 2\n\n" → false; "Line 1\nLine 2 x" → true
  - description "   " when loaded "" → false
  - toggle `bug` on → true; toggle `bug` off again → false
  - toggle an existing label off → true
- Must fail when: description is normalized in single-line mode, raw strings are compared, or labels are compared as an ordered list.

### C17: Validation visibility: off until first Save, then live
- Source: D10; design > ViewModel (Validation: `showErrors`); spec > Field validation
- Level: unit
- Unit under test: `CardDetailViewModel` (`titleError`, `descriptionError`, `SaveClick`)
- Technique: state transition
- Act / Expect: `TitleChange("")` → `titleError == null`; `SaveClick` → `titleError` resolves to "Enter a title.", `updateCard` not called, no event; `TitleChange("a")` → `titleError == null`; `TitleChange("")` → error again; `SaveClick` again → still no request.
- Must fail when: `showErrors` resets after the error clears, so the second empty title shows nothing until the next Save.

### C18: Both fields invalid block the save until both are fixed
- Source: spec > Field validation ("Save SHALL be disabled while an error shows")
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: decision table
- Act / Expect: title "", description "a\u0000" → `SaveClick` → both errors set, no request; fix the title → `descriptionError` still set and `SaveClick` sends nothing; fix the description → both null; `SaveClick` → one `updateCard` call.
- Must fail when: only the title error gates the save.

### C21: Unchanged Save closes without a request
- Source: spec > Save > Nothing changed; design > ViewModel (Save: unchanged → `Close`)
- Level: unit
- Unit under test: `CardDetailViewModel` `SaveClick`
- Technique: equivalence class
- Arrange: sample card; title + "  " (still unchanged).
- Act: `SaveClick`.
- Expect: event `Close` once; `updateCard` not called; `isSaving` never true.
- Must fail when: whitespace-only edits trigger a request.

### C22: Changed Save sends normalized values once and closes
- Source: spec > Save; spec > Field validation ("SHALL NOT change the user's text"); design > Repository ("the ViewModel normalizes before calling")
- Level: unit
- Unit under test: `CardDetailViewModel` `SaveClick`
- Technique: break vector: whitespace, NFD, CRLF, label set
- Arrange: sample card; `updateCard` gated.
- Act: `TitleChange("  New Café ")`, `DescriptionChange("a\r\nb  ")`, toggle `bug` on (picker loaded with `bug`), `SaveClick`.
- Expect: `updateCard(sampleCardId, CardUpdate("New Café", "a\nb", {api, Bug, frontend, bug IDs}))` once; `isSaving == true` while gated and `state.title` still equals the raw "  New Café "; after success event `Close`, no toast, `isSaving == false`.
- Must fail when: the raw strings are sent, or the field value is replaced with the normalized text.

### C23: Save result decision table
- Source: design > ViewModel (Save results), Repository and errors (`InvalidFields` with server max and `hasUnknownRule`); spec > Missing card, Save failure, Server field errors; D20
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: decision table
- Arrange: sample card; title changed to "New title"; one row per `updateCard` result.
- Act: `SaveClick`.
- Expect:
  - `NotFound` → toast "This card no longer exists.", event `CardMissing(sampleCardId.toString())`, no `Close`.
  - `InvalidFields(title = NameError.Required, description = null)` → `titleError` "Enter a title.", `descriptionError == null`, no toast, no event, `isSaving == false`.
  - `InvalidFields(title = null, description = MultiLineTextError.TooLong(10_000))` → `descriptionError` "Use at most 10,000 characters.", no toast.
  - `InvalidFields(title = NameError.TooLong(150), description = null)` → `titleError` "Use at most 150 characters." (server max, spec > Server field errors).
  - `InvalidFields(title = null, description = MultiLineTextError.TooLong(5_000))` → `descriptionError` "Use at most 5,000 characters.".
  - `InvalidFields(title = null, description = null, hasUnknownRule = true)` → toast "Couldn't save CRD-109. Check your connection and try again.", no field error, `title == "New title"`, no event.
  - `InvalidFields(title = NameError.Required, description = null, hasUnknownRule = true)` → `titleError` "Enter a title." and the "Couldn't save CRD-109 ..." toast.
  - `Failed(NO_INTERNET)` → toast "Couldn't save CRD-109. Check your connection and try again.", no event, `title == "New title"`, `isChanged == true`, `isSaving == false`.
- Must fail when: `isSaving` stays true after a failure, known `InvalidFields` also show the generic toast, the copy uses the client max 200 instead of the server's 150, or `hasUnknownRule` is ignored.

### C24: Saving guard decision table
- Source: spec > Saving state (Save tapped twice, Edit labels while saving, Back while saving); D12, D20; design > ViewModel (Save: ignored while `isSaving`; Saving; Leave)
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition (forbidden transitions while saving)
- Arrange: title changed, `SaveClick` with `updateCard` gated.
- Act (each row from the same saving state): `SaveClick`, `TitleChange("x")`, `DescriptionChange("x")`, `EditLabelsClick`, `DeleteClick`, `CloseClick`, `RequestLeave`.
- Expect: `title`/`description` unchanged, `picker == null`, `dialog == null`, no `Close` and no `LeaveAllowed` while saving; after the gate completes with success exactly one `Close` and exactly one `updateCard` call (the second `SaveClick` sent nothing).
- Must fail when: `CloseClick` while saving opens the discard dialog, or text edits during the save change the form.

### C26: Close flow with and without changes
- Source: spec > Discard changes; design > ViewModel (Leave)
- Level: unit
- Unit under test: `CardDetailViewModel` (`CloseClick`, `DiscardConfirm`, `DiscardDismiss`)
- Technique: state transition
- Act / Expect:
  - unchanged: `CloseClick` → `Close`, `dialog == null`.
  - changed: `CloseClick` → `dialog == Discard`, no event; `DiscardDismiss` → `dialog == null`, no event, title kept; `CloseClick` → `Discard` again; `DiscardConfirm` → `Close` once; `updateCard` never called.
- Must fail when: `DiscardDismiss` emits `Close`, or a second `CloseClick` after dismiss closes without asking.

### C27: Leave request target is remembered and replaced
- Source: design > ViewModel (Leave: the pending target is remembered; `DiscardConfirm` emits that target's event; `DiscardDismiss` clears both); spec > Leave requests from the host
- Level: unit
- Unit under test: `CardDetailViewModel` (`RequestLeave`)
- Technique: state transition, decision table
- Act / Expect:
  - unchanged: `RequestLeave` → `LeaveAllowed`, not `Close`.
  - changed: `RequestLeave` → `Discard`; `DiscardConfirm` → `LeaveAllowed`, not `Close`.
  - changed: `CloseClick` → `DiscardDismiss` → `RequestLeave` → `DiscardConfirm` → `LeaveAllowed` only.
  - changed: `RequestLeave` → `DiscardDismiss` → `CloseClick` → `DiscardConfirm` → `Close` only.
- Must fail when: the pending target is not cleared on dismiss, so a stale `LeaveAllowed` runs the host's continuation.

### C28: CloseClick while the picker is open closes only the picker
- Source: design > ViewModel (Picker open: `CloseClick` while `picker != null` closes the picker only); spec > Label picker selection > Back closes the picker
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: decision table (form changed / unchanged)
- Act / Expect: with a changed form and with an unchanged form: `EditLabelsClick`, `CloseClick` → `picker == null`, `dialog == null`, no event; a second `CloseClick` then follows C26.
- Must fail when: an unchanged form plus open picker closes the whole detail on back.

### C30: ManageLabelsClick leaves silently
- Source: spec > Leaving for the labels page; design > ViewModel (`ManageLabelsClick` → `OpenLabels`, no dialog)
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: decision table (changed / unchanged, picker open / closed)
- Act / Expect: every combination → event `OpenLabels` once, `dialog == null`, `updateCard` not called, no `Close`.
- Must fail when: a changed form routes through the discard dialog.

### C31: Delete state transitions
- Source: spec > Delete (Edited title not quoted, Delete card tapped twice, Back while deleting); D13, D20; design > ViewModel (Delete)
- Level: unit
- Unit under test: `CardDetailViewModel` (`DeleteClick`, `DeleteConfirm`, `DeleteDismiss`)
- Technique: state transition, forbidden transitions
- Act / Expect: `TitleChange("New title")`, `DeleteClick` → `Delete(title = "Single-flight token refresh in the Ktor client", isDeleting = false)`; `DeleteDismiss` → `dialog == null`, `deleteCard` not called; `DeleteClick`, `DeleteConfirm` (gated) → `Delete(isDeleting = true)`; `DeleteConfirm` again, `DeleteDismiss` and `CloseClick` while deleting → dialog unchanged, no event; complete with success → `deleteCard(sampleCardId)` was called exactly once, `CardDeleted(sampleCardId.toString())`, no toast.
- Must fail when: `DeleteDismiss` is honored while deleting, a second `DeleteConfirm` sends another request, or the dialog quotes `state.title` (the draft).

### C32: Delete result decision table
- Source: spec > Delete (Already gone), Delete failure; design > Repository ("the ViewModel treats `CardDeleteError.NotFound` as success")
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: decision table
- Act / Expect:
  - `Success` → `CardDeleted`, no toast.
  - `NotFound` → `CardDeleted`, no toast, no `CardMissing`.
  - `Failed(NO_INTERNET)` → `dialog == Delete(isDeleting = false)`, toast "Couldn't delete CRD-109. Check your connection and try again.", no event; a second `DeleteConfirm` calls `deleteCard` again.
- Must fail when: a failure leaves `isDeleting = true`, so the user can't retry or cancel.

### C34: First picker open loads labels
- Source: D15; design > ViewModel (Picker data); spec > Label picker data > First open
- Level: unit
- Unit under test: `CardDetailViewModel` (`EditLabelsClick`, `picker`)
- Technique: state transition
- Arrange: sample card (`api`, `Bug`, `frontend`); `LabelSource` gated, returns `frontend`, `zeta`, `Bug`, `api`.
- Act: `EditLabelsClick`; complete the gate.
- Expect: `picker.status == Loading`, `options` empty, `query == ""`; then `Ready` with options in order `api`, `Bug`, `frontend`, `zeta`, checked = true for the first three, false for `zeta`; one `labels()` call.
- Must fail when: options keep the source order or checked flags ignore the draft.

### C35: Reopen shows the cache and reloads; query resets
- Source: D15 ("on every open", cached list while reloading); design > ViewModel (`picker` null = closed)
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition
- Arrange: first `labels()` returns `api`, `bug`; second gated.
- Act: `EditLabelsClick`, `PickerQueryChange("a")`, `PickerClose`, `EditLabelsClick`.
- Expect: after reopen `status == Ready`, options `api`, `bug`, `query == ""`; `labels()` called twice.
- Must fail when: the query survives closing, or the cache is dropped on close.

### C36: First load failure and retry
- Source: D15; spec > Label picker data > First load fails
- Level: unit
- Unit under test: `CardDetailViewModel` (`PickerRetry`)
- Technique: state transition
- Arrange: `labels()` results: failure, failure, success (`api`).
- Act: `EditLabelsClick`, `PickerRetry`, `PickerRetry`.
- Expect: `Failed`, then `Loading` → `Failed`, then `Loading` → `Ready` with `api`; three calls; draft labels unchanged by the failures.
- Must fail when: `PickerRetry` doesn't call `LabelSource`.

### C37: Reload failure keeps the cache and drops nothing
- Source: D15 ("a failed reload keeps the cached list with no error and drops nothing"); spec > Label picker selection ("a failed load SHALL remove nothing")
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: collaborator failure
- Arrange: sample card carries `docs`; first `labels()` returns `api`, `docs`; second fails.
- Act: open, close, open.
- Expect: `status == Ready`, options `api`, `docs`; `labels` on the form still contain `docs`; `isChanged == false`.
- Must fail when: a failed reload treats the list as empty and drops `docs`.

### C38: Successful load drops missing draft labels, even after the picker closed
- Source: D15; design > ViewModel ("A load that finishes after the picker closed still updates the cache and the draft"); spec > Label picker selection > Label deleted elsewhere
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition, break vector: ordering (late result)
- Arrange: sample card carries `api`, `docs`; `labels()` gated, returns `api`.
- Act: `EditLabelsClick`, `PickerClose`, complete the gate.
- Expect: `labels` on the form == [`api`]; `isChanged == true`; reopening shows `api` from the cache.
- Must fail when: a late result is discarded because the picker is closed.

### C39: Toggle changes the draft only; Done keeps it
- Source: spec > Label picker selection; D16 (changes apply with Save)
- Level: unit
- Unit under test: `CardDetailViewModel` (`PickerToggle`, `PickerClose`)
- Technique: state transition, break vector: ordering
- Arrange: sample card with labels `Bug` only; picker loaded with `api`, `Bug`, `zeta`.
- Act: toggle `api` on; toggle `zeta` on; toggle `Bug` off; `PickerClose`.
- Expect: after each toggle the form labels are sorted (`api`, `Bug` → `api`, `Bug`, `zeta` → `api`, `zeta`), each with its name and color from the list; the option checked flags match; after `PickerClose` the labels stay `api`, `zeta`; `updateCard` never called.
- Must fail when: a toggled label is appended unsorted, or `PickerClose` reverts the draft.

### C40: Search filter equivalence classes
- Source: spec > Label picker search; D15, D20; design > ViewModel (Picker data: the ViewModel stores the raw query; filtering is `filterLabelOptions` in the picker, tested by `mob-labels-ui`)
- Level: unit
- Unit under test: `CardDetailViewModel` (`PickerQueryChange`, `picker.query`, `picker.options`)
- Technique: equivalence classes
- Arrange: labels `api`, `Bug`, `frontend`.
- Act / Expect: for each of "", "   ", " api ", "API", "zzz": `picker.query` equals the raw input and `picker.options` still holds all three labels in order `api`, `Bug`, `frontend`, `status == Ready`. The matching itself is covered at UI level by A48, A49, A62 and A63.
- Must fail when: the ViewModel filters `options`, so a no-match query hands the picker an empty list and it shows its empty state instead of "No labels match “zzz”.".

### C41: Filtered-out labels stay in the draft
- Source: spec > Label picker selection ("Toggling ... add it to or remove it from the form"); D15 (search only filters)
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: break vector: hidden selection
- Arrange: form labels `Bug`; picker loaded with `api`, `Bug`.
- Act: `PickerQueryChange("api")`, `PickerToggle(api)`, `PickerQueryChange("")`.
- Expect: form labels `api`, `Bug`; both options checked.
- Must fail when: the draft is rebuilt from the visible options, dropping `Bug`.

### C42: Draft written and restored after process death
- Source: spec > Restore after process death; D18; design > Restore after process death
- Level: unit
- Unit under test: `CardDetailViewModel` + `SavedStateHandle`
- Technique: state transition (recreate)
- Arrange: handle H1 with the card ID; ViewModel #1; picker loaded with `bug`.
- Act: `TitleChange("New title")`, `DescriptionChange("Draft")`, toggle `bug` on; build ViewModel #2 from a handle copied from H1 (every key and value); its `loadCard` gated, then completed.
- Expect: ViewModel #2 calls `loadCard` once; after the load `title == "New title"`, `description == "Draft"`, labels include `bug` with its name and color, `isChanged == true`; `labels()` was not called by ViewModel #2.
- Must fail when: only label IDs are saved, so the `bug` chip has no name until the picker opens, or the loaded card overwrites the draft.

### C43: Dialogs, picker and error visibility are not restored
- Source: spec > Restore after process death ("Dialogs and the picker SHALL not be restored"); design > Restore ("`showErrors` ... not saved")
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition (recreate)
- Arrange: ViewModel #1: `TitleChange("")`, `SaveClick` (error shows), `CloseClick` (Discard dialog shows); separately `EditLabelsClick` (picker open).
- Act: recreate from a copied handle, load.
- Expect: `dialog == null`, `picker == null`, `titleError == null`, `title == ""`.
- Must fail when: the whole state is serialized into the handle.

### C44: A reverted form restores the loaded values
- Source: spec > Restore after process death ("keep the edited title"; the edited title equals the loaded one after a revert)
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition, break vector: stale draft
- Act: `TitleChange("New title")`, `TitleChange(original)`; recreate from a copied handle and load a server card whose title is "Renamed elsewhere".
- Expect: `title == "Renamed elsewhere"`, `isChanged == false`.
- Must fail when: the draft is written while changed but never cleared, so the stale "New title" comes back.

### C45: Skeleton while the card loads
- Source: spec > Loading and load failure ("skeleton fields"); D14
- Level: UI (`CardDetailScreenUiTest` or Root), Phone and Desktop
- Unit under test: `CardDetailScreen` with `content = Loading`
- Technique: equivalence class (content state)
- Expect: nodes tagged `card_detail_skeleton` exist; no text field with set-text action exists; "Couldn't load this card" does not show.
- Must fail when: Loading renders the empty form, which the user could edit before the card arrives.

### C46: Saving state visuals on every window class
- Source: spec > Saving state (requirement: spinner, "Saving…", disabled, on every window class); D12, D20
- Level: UI (Root), parameterized over Phone and Desktop
- Unit under test: `CardDetailScreen` in the saving state
- Technique: equivalence class (window class)
- Arrange: changed title, `updateCard` gated, Save tapped.
- Expect: "Saving…" shows with a progress indicator (`ProgressBarRangeInfo.Indeterminate` semantics) in the Save button; title and description fields, "Delete", "Cancel" (Desktop) and "Close card" are not enabled; "Edit labels" is not enabled; the Save button is not enabled.
- Must fail when: the saving state only disables the Save button.

### C47: Leave handle continuation lifecycle in the Root
- Source: design > Root and host contract (`LeaveAllowed` runs and clears it; `DiscardDismiss` clears it; a second `requestLeave` replaces it)
- Level: UI (Root)
- Unit under test: `CardDetailLeaveHandle.requestLeave`, `CardDetailRoot`
- Technique: state transition
- Arrange: changed form, counters `a` and `b`.
- Act / Expect:
  - `requestLeave { a++ }`, "Keep editing", then × and "Discard" → `a == 0`, `onClose` called once.
  - `requestLeave { a++ }`, `requestLeave { b++ }`, "Discard" → `a == 0`, `b == 1`.
  - unchanged form: `requestLeave { a++ }` twice → `a == 2` (runs each time, not only once).
  - changed form, save gated: tap "Save changes", `requestLeave { a++ }`, complete the save with success → `a == 0`, `onClose` called once.
- Must fail when: the continuation is kept after "Keep editing" and runs on a later close.

### C48: Picker is a popover on tablet and desktop
- Source: spec > Label field ("a popover on tablet and desktop"); D15
- Level: UI (Root), parameterized over Tablet and Desktop
- Unit under test: `CardDetailScreen` picker placement
- Technique: equivalence class (window class)
- Act: tap "Edit labels".
- Expect: the node tagged `card_detail_picker_popover` exists; no node tagged `card_detail_picker_sheet` exists.
- Must fail when: Tablet is mapped to the phone bottom sheet.

### C49: Accessibility labels for close, edit labels and chips
- Source: spec > Accessibility labels; D19
- Level: UI (Root), Phone and Desktop
- Unit under test: `CardDetailScreen`
- Technique: equivalence class
- Expect: a clickable node "Close card" exists; a clickable node "Edit labels" exists; chips have "Label api", "Label Bug", "Label frontend".
- Must fail when: the Panel's close button keeps a generic "Close" description, or chips are announced only by name.

### C50: Koin resolves the card detail with the stand-in repository
- Source: design > Koin; design > Module and package layout (Clock/TimeZone move to `appModule`)
- Level: unit (`:composeApp` commonTest, extending `AppModulesTest`)
- Unit under test: `appModules()`
- Technique: equivalence class
- Act: start Koin with `appModules()`; resolve `CardRepository`, and `CardDetailViewModel` with a `SavedStateHandle` holding a card ID; resolve the boards ViewModels that need `Clock`/`TimeZone` as the existing test does.
- Expect: `CardRepository` is a `NotConnectedCardRepository`; every resolution succeeds.
- Must fail when: the cards modules are not added to `appModules()`, or `Clock`/`TimeZone` stay in the boards module only and the card ViewModel can't resolve them.

### C51: Server field errors clear on the next edit of their own field
- Source: spec > Server field errors; design > ViewModel (Server field errors: held separately; the next change of that field clears it); D20
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: state transition, decision table (which field is edited)
- Arrange: sample card; title changed to "New title"; `updateCard` returns `InvalidFields(title = NameError.TooLong(150), description = MultiLineTextError.InvalidCharacter)`.
- Act / Expect: `SaveClick` → `titleError` "Use at most 150 characters.", `descriptionError` "Remove control characters."; `DescriptionChange("ok")` → `descriptionError == null`, `titleError` still "Use at most 150 characters."; `TitleChange("New title!")` → `titleError == null`; `TitleChange("")` → `titleError` "Enter a title."; `TitleChange("Fine")`, `SaveClick` → a second `updateCard` call.
- Must fail when: one edit clears both server errors, or the server error is merged into the client error and recomputed away only on the next Save.

### C52: Before load decision table
- Source: spec > Before the card loads; design > ViewModel (Before load); D20
- Level: unit
- Unit under test: `CardDetailViewModel`
- Technique: decision table (content Loading / LoadFailed × action)
- Arrange: `loadCard` gated (Loading) or failing (LoadFailed).
- Act / Expect per content state: `CloseClick` → `Close`, `dialog == null`; `RequestLeave` → `LeaveAllowed`, `dialog == null`; `SaveClick` → no `updateCard`, no event; `DeleteClick` → `dialog == null`; `EditLabelsClick` → `picker == null`, `LabelSource` not called.
- Must fail when: `SaveClick` on the empty pre-load form treats it as changed and calls `updateCard` with empty fields, or `RequestLeave` waits for the load.

### C53: Leave requests while busy, with the picker or a dialog open
- Source: spec > Leave requests from the host (Leave while saving, Leave while deleting, Leave with the picker open, Leave with the delete dialog open); design > ViewModel (Leave)
- Level: unit
- Unit under test: `CardDetailViewModel` (`RequestLeave`)
- Technique: decision table (state × form changed)
- Act / Expect:
  - changed, `SaveClick` with `updateCard` gated, `RequestLeave`, complete with success → exactly one `Close`, no `LeaveAllowed`, `dialog == null` throughout.
  - `DeleteClick`, `DeleteConfirm` gated, `RequestLeave` → `dialog == Delete(isDeleting = true)`, no event.
  - changed, `EditLabelsClick`, `RequestLeave` → `picker == null`, `dialog == Discard`; `DiscardConfirm` → `LeaveAllowed`.
  - unchanged, `EditLabelsClick`, `RequestLeave` → `picker == null`, `LeaveAllowed`.
  - changed, `DeleteClick`, `RequestLeave` → `dialog == Discard`; `DiscardConfirm` → `LeaveAllowed`, `deleteCard` not called.
  - unchanged, `DeleteClick`, `RequestLeave` → `LeaveAllowed`, `dialog == null`.
- Must fail when: a leave request during a save is queued and emits `LeaveAllowed` after the save, a leave request cancels a running delete, or the picker stays open under the discard dialog.

### C54: A draft for another card is ignored
- Source: design > Restore after process death (`draftCardId`; one ViewModel per card ID)
- Level: unit
- Unit under test: `CardDetailViewModel` + `SavedStateHandle`
- Technique: break vector: stale state from another card
- Arrange: handle with `cardId` = card B and a draft (`draftCardId` = card A, `draftTitle` = "A's title").
- Act: create the ViewModel; card B loads with title "B title".
- Expect: `title == "B title"`, `isChanged == false`; the draft keys are removed from the handle.
- Must fail when: the draft is applied without checking its card ID, so A's title could be saved onto B.
