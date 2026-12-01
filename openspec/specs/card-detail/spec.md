# card-detail Specification

## Purpose

Defines how the mobile app shows one existing card on Android and iOS phones and tablets and lets the user edit and delete it: layouts, loading and missing-card states, validation, saving, deleting, unsaved changes, labels and timestamps.

## Requirements

### Requirement: Card detail content
The card detail SHALL load one card by its ID and show its display ID as defined in cardigan-shared-specs `domain-card` "Card display ID", its column and board name, an editable title, its labels, an editable description with the helper "Plain text", and its created and updated times. The column and board SHALL be read-only. The card detail SHALL NOT create cards.

#### Scenario: Card loaded
- **WHEN** the user opens card 109 of the board `CRD` ("Cardigan v1") in the column "In progress"
- **THEN** the card detail shows `CRD-109`, the column and board as "In progress · Cardigan v1" on phone and "in In progress" on tablet and desktop, and the card's title, labels, description and times

#### Scenario: Empty description
- **WHEN** the loaded card's description is the empty string
- **THEN** the description field is empty and editable

### Requirement: Layout per window class
On the phone window class the card detail SHALL fill the screen, with a close button on the left, the display ID centered, the line "{column} · {board}", and a footer with "Delete" and "Save" and no "Cancel". On tablet and desktop window classes it SHALL be a side panel (420 dp on tablet, 452 dp on desktop) headed by the display ID and "in {column}", with "Delete", "Cancel" and "Save". Tablet SHALL use the desktop variant of every state without a tablet frame.

#### Scenario: Phone
- **WHEN** the card detail opens in a window of the phone window class
- **THEN** it fills the window and its footer shows "Delete" and "Save" but no "Cancel"

#### Scenario: Desktop
- **WHEN** the card detail opens in a window of the desktop window class
- **THEN** it is a 452 dp side panel with "Delete", "Cancel" and "Save"

#### Scenario: Tablet
- **WHEN** the card detail opens in a window of the tablet window class
- **THEN** it is a 420 dp side panel with "Delete", "Cancel" and "Save"

### Requirement: Loading and load failure
While the card loads, the card detail SHALL show skeleton fields. When loading fails for any reason other than a missing card, it SHALL show "Couldn't load this card", "Check your connection and try again." and a "Try again" button that loads the card again.

#### Scenario: Load fails
- **WHEN** loading the card fails with a network error
- **THEN** the card detail shows "Couldn't load this card", "Check your connection and try again." and "Try again"

#### Scenario: Try again
- **WHEN** the user taps "Try again" and the card loads
- **THEN** the card detail shows the card

### Requirement: Before the card loads
Until the card has loaded, "Save", "Delete" and "Edit labels" SHALL be hidden. The close button, back, "Cancel" and a tap outside the side panel SHALL close the card detail without a dialog, and a leave request from the host SHALL continue at once.

#### Scenario: Close while loading
- **WHEN** the card is still loading and the user taps the close button
- **THEN** the card detail closes without a dialog

#### Scenario: Actions hidden before load
- **WHEN** the card is loading or failed to load
- **THEN** "Save", "Delete" and "Edit labels" are not shown

### Requirement: Missing card
When loading or saving reports that the card no longer exists, the card detail SHALL close, the toast "This card no longer exists." SHALL show, and the host SHALL be told so it can refresh the board.

#### Scenario: Deleted elsewhere before opening
- **WHEN** the card detail opens a card that no longer exists
- **THEN** it closes, "This card no longer exists." shows, and the host is told the card is gone

#### Scenario: Deleted elsewhere while editing
- **WHEN** the user saves edits to a card that was deleted on another device
- **THEN** the card detail closes, the edits are dropped, and "This card no longer exists." shows

### Requirement: Unsaved changes
The form SHALL count as changed when its title or description, normalized as defined in cardigan-shared-specs `text-length` "Text is normalized before validation", or its set of labels differs from the loaded card. While the form is changed, the Save button SHALL read "Save changes"; otherwise it SHALL read "Save".

#### Scenario: Edit then revert
- **WHEN** the user adds a letter to the title and removes it again
- **THEN** the form counts as unchanged and the button reads "Save"

#### Scenario: Whitespace only
- **WHEN** the user adds trailing spaces to the title
- **THEN** the form counts as unchanged

#### Scenario: Label toggled
- **WHEN** the user adds a label in the picker
- **THEN** the button reads "Save changes"

### Requirement: Save
Save with an unchanged form SHALL close the card detail without a request. Save with a changed, valid form SHALL send the normalized title, the normalized description and the set of label IDs in one request, and SHALL close the card detail when it succeeds, without a toast.

#### Scenario: Nothing changed
- **WHEN** the user taps "Save" on an unchanged form
- **THEN** the card detail closes and no request is sent

#### Scenario: Saved
- **WHEN** the user changes the description and taps "Save changes", and the save succeeds
- **THEN** the card detail closes and no toast shows

### Requirement: Saving state
While a save runs, the Save button SHALL show a spinner and "Saving…" and be disabled, and the fields, "Edit labels", "Delete", "Cancel", the close button and back SHALL do nothing, on every window class. A second tap on Save SHALL NOT send a second request.

#### Scenario: Save tapped twice
- **WHEN** the user taps "Save changes" twice in a row
- **THEN** only one save request is sent

#### Scenario: Edit labels while saving
- **WHEN** a save runs
- **THEN** "Edit labels" is disabled

#### Scenario: Back while saving
- **WHEN** the user presses back while a save runs
- **THEN** the card detail stays open and the save continues

### Requirement: Save failure
When a save fails for any reason other than a missing card or a known field error, the card detail SHALL stay open with the edits, and the toast "Couldn't save {displayId}. Check your connection and try again." SHALL show on every window class.

#### Scenario: Network failure
- **WHEN** saving card `CRD-109` fails with a network error
- **THEN** the edits stay in the form and "Couldn't save CRD-109. Check your connection and try again." shows

### Requirement: Server field errors
Field errors with a known rule, as defined in cardigan-shared-specs `api-errors` "Field errors identify the field and rule", SHALL show under their field with the field's validation copy, using the server's maximum when it sends one. A field error with an unknown rule SHALL also show the "Couldn't save {displayId}. Check your connection and try again." toast. The next edit of a field SHALL clear its server error, after which the client rules decide what shows.

#### Scenario: Server rejects the title
- **WHEN** the server answers the save with a field error for the title with the length rule and a maximum of 150
- **THEN** the card detail stays open, "Use at most 150 characters." shows under the title, and no toast shows


#### Scenario: Server error cleared by editing
- **WHEN** a server error shows under the title and the user types in the title
- **THEN** the server error disappears and only client rule errors can show

#### Scenario: Unknown field rule
- **WHEN** the server answers the save with a field error whose rule the app does not know
- **THEN** the edits stay and "Couldn't save CRD-109. Check your connection and try again." shows

### Requirement: Save disabled by server field errors
While a server field error shows under a field, Save SHALL be disabled, as for client errors.

#### Scenario: Save disabled by a server error
- **WHEN** the server rejects the title and the user has not edited the title yet
- **THEN** Save is disabled

### Requirement: Field validation
The title SHALL be validated as a single-line field of 1 to 200 and the description as a multi-line field of 0 to 10,000, as defined in cardigan-shared-specs `domain-card` and `text-length`. Errors SHALL show after the first Save and then update live while typing. Save SHALL be disabled while an error shows. The app SHALL NOT change the user's text to make it valid.

#### Scenario: Empty title
- **WHEN** the user clears the title and taps Save
- **THEN** "Enter a title." shows under the title, nothing is sent, and Save is disabled

#### Scenario: Error clears live
- **WHEN** "Enter a title." shows and the user types a letter
- **THEN** the error disappears and Save is enabled

#### Scenario: Title too long
- **WHEN** the title has a normalized length of 201 and the user taps Save
- **THEN** "Use at most 200 characters." shows under the title

#### Scenario: Line break in the title
- **WHEN** the user pastes text with a line break into the title and taps Save
- **THEN** "Use a single line without control characters." shows and the line break stays in the field

#### Scenario: Description too long
- **WHEN** the description has a normalized length of 10,001 and the user taps Save
- **THEN** "Use at most 10,000 characters." shows under the description

#### Scenario: Control character in the description
- **WHEN** the description contains U+0000 and the user taps Save
- **THEN** "Remove control characters." shows under the description

#### Scenario: Line breaks in the description
- **WHEN** the description contains line breaks
- **THEN** no error shows for them

#### Scenario: Before the first Save
- **WHEN** the user clears the title but has not tapped Save yet
- **THEN** no error shows

### Requirement: Enter in the title
Pressing Enter on a hardware or software keyboard in the title field SHALL do nothing.

#### Scenario: Enter pressed
- **WHEN** the user presses Enter in the title field
- **THEN** no line break is added and nothing is saved

### Requirement: Discard changes
While the form is changed, the close button, back or swipe back, "Cancel" and a tap outside the side panel SHALL open the dialog "Discard changes?" / "Your changes to {displayId} haven't been saved." with "Keep editing" and "Discard". "Discard" SHALL close the card detail without saving. "Keep editing", back and a tap outside the dialog SHALL close only the dialog. With an unchanged form these actions SHALL close the card detail directly.

#### Scenario: Close with edits
- **WHEN** the user changes the title of `CRD-109` and taps the close button
- **THEN** "Discard changes?" and "Your changes to CRD-109 haven't been saved." show

#### Scenario: Discard
- **WHEN** the dialog shows and the user taps "Discard"
- **THEN** the card detail closes and nothing is saved

#### Scenario: Keep editing
- **WHEN** the dialog shows and the user presses back
- **THEN** the dialog closes and the edits stay

#### Scenario: Close without edits
- **WHEN** the form is unchanged and the user taps outside the side panel
- **THEN** the card detail closes without a dialog

### Requirement: Leave requests from the host
The card detail SHALL let its host ask to leave, for example to open another card or leave the board. With a changed form it SHALL show the "Discard changes?" dialog and let the host continue only after "Discard". With an unchanged form it SHALL let the host continue right away.

#### Scenario: Another card with edits
- **WHEN** the form is changed and the host asks to leave
- **THEN** the dialog shows, and the host continues only after the user taps "Discard"

#### Scenario: Another card without edits
- **WHEN** the form is unchanged and the host asks to leave
- **THEN** the host continues without a dialog

### Requirement: Leave requests while busy or with an overlay open
While a save or delete runs, a leave request from the host SHALL be ignored and its continuation dropped. While the picker is open, a leave request SHALL close the picker and then follow "Leave requests from the host". While the delete or discard dialog is open, it SHALL replace that dialog with the discard dialog when the form is changed, or let the host continue at once when it is not.

#### Scenario: Leave while saving
- **WHEN** a save runs and the host asks to leave
- **THEN** nothing happens, and the host does not continue, also after the save finishes

#### Scenario: Leave while deleting
- **WHEN** a delete runs and the host asks to leave
- **THEN** the delete dialog stays and the host does not continue

#### Scenario: Leave with the picker open
- **WHEN** the picker is open over a changed form and the host asks to leave
- **THEN** the picker closes and the discard dialog shows

#### Scenario: Leave with the delete dialog open
- **WHEN** the delete dialog is open, no delete runs, and the host asks to leave
- **THEN** the discard dialog replaces it when the form is changed, or the host continues at once when it is not

### Requirement: Delete
"Delete" SHALL open the dialog "Delete card {displayId}?" / "“{title}” will be deleted. This can't be undone." with "Cancel" and "Delete card", where {title} is the title of the loaded card, not the edited one. While the delete runs, "Delete card" SHALL show a spinner and be disabled, so a second tap sends no second request, and the dialog SHALL not close. On success, or when the card no longer exists, the card detail SHALL close and report the deleted card to the host, without a toast.

#### Scenario: Confirm dialog
- **WHEN** the user taps "Delete" on `CRD-109` titled "Single-flight token refresh in the Ktor client"
- **THEN** "Delete card CRD-109?" and "“Single-flight token refresh in the Ktor client” will be deleted. This can't be undone." show

#### Scenario: Edited title not quoted
- **WHEN** the user changes the title to "New title" without saving and taps "Delete"
- **THEN** the dialog quotes the loaded title, not "New title"

#### Scenario: Delete card tapped twice
- **WHEN** the user taps "Delete card" twice in a row
- **THEN** only one delete request is sent

#### Scenario: Deleted
- **WHEN** the user taps "Delete card" and the delete succeeds
- **THEN** the card detail closes, the host learns the deleted card's ID, and no toast shows

#### Scenario: Already gone
- **WHEN** the delete reports that the card no longer exists
- **THEN** the card detail closes as for a successful delete

#### Scenario: Back while deleting
- **WHEN** the user presses back while the delete runs
- **THEN** the dialog stays open

### Requirement: Delete failure
When a delete fails for any other reason, the dialog SHALL stay open and the toast "Couldn't delete {displayId}. Check your connection and try again." SHALL show.

#### Scenario: Network failure
- **WHEN** deleting `CRD-109` fails with a network error
- **THEN** the dialog stays open and "Couldn't delete CRD-109. Check your connection and try again." shows

### Requirement: Label field
The label field SHALL show the form's labels as chips with color and name, sorted as defined in cardigan-shared-specs `domain-card` "Card labels are a set sorted by name", and "No labels" when there are none. Chips SHALL have no remove control. "Edit labels" SHALL open the label picker: a popover on tablet and desktop, a bottom sheet on phone. Label changes SHALL apply only with Save.

#### Scenario: Sorted chips
- **WHEN** the card carries `frontend`, `Bug` and `api`
- **THEN** the chips show `api`, `Bug`, `frontend`

#### Scenario: No labels
- **WHEN** the card carries no labels
- **THEN** the label field shows "No labels"

#### Scenario: Picker on phone
- **WHEN** the user taps "Edit labels" in the phone window class
- **THEN** the picker opens as a bottom sheet

### Requirement: Label picker data
Each time the picker opens, the card detail SHALL load the user's labels. While it loads it SHALL show the list from the previous load, or skeleton rows when there is none. With no previous list, a failed load SHALL show "Couldn't load your labels" and "Try again". With a previous list, a failed load SHALL keep that list and show no error.

#### Scenario: First open
- **WHEN** the user opens the picker for the first time and labels are loading
- **THEN** skeleton rows show

#### Scenario: Reopen
- **WHEN** the user opens the picker again while the reload runs
- **THEN** the previously loaded labels show

#### Scenario: First load fails
- **WHEN** the first load fails
- **THEN** "Couldn't load your labels" and "Try again" show, and "Try again" loads again

#### Scenario: Reload fails
- **WHEN** a reload fails after an earlier load succeeded
- **THEN** the earlier list stays and no error shows

### Requirement: Label picker selection
Labels on the form SHALL show as checked in the picker. Toggling a label SHALL add it to or remove it from the form at once. "Done" and dismissing the picker SHALL only close it. Back while the picker is open SHALL close the picker first. After a successful load, labels on the form that are missing from the loaded list SHALL be removed from the form; a failed load SHALL remove nothing.

#### Scenario: Toggle
- **WHEN** the user checks `bug` in the picker
- **THEN** a `bug` chip shows on the form and the button reads "Save changes"

#### Scenario: Back closes the picker
- **WHEN** the picker is open over a changed form and the user presses back
- **THEN** the picker closes and no discard dialog shows

#### Scenario: Label deleted elsewhere
- **WHEN** the card carries `docs`, which was deleted on another device, and the picker loads without it
- **THEN** the `docs` chip disappears from the form

### Requirement: Label picker search
The picker SHALL trim the search text, filter labels by a case-insensitive "contains" match of the trimmed text on the label name, show all labels when the trimmed text is empty, and show "No labels match “{query}”." with the trimmed text when none match.

#### Scenario: Surrounding spaces
- **WHEN** the user searches " api " and the label `api` exists
- **THEN** `api` shows in the list

#### Scenario: Blank search
- **WHEN** the search text is only spaces
- **THEN** all labels show

#### Scenario: Match ignoring case
- **WHEN** the user searches "API" and the label `api` exists
- **THEN** `api` shows in the list

#### Scenario: No match
- **WHEN** the user searches "zzz" and no label name contains it
- **THEN** "No labels match “zzz”." shows

### Requirement: Leaving for the labels page
"Manage labels" and "Go to Labels" SHALL close the card detail without asking, dropping unsaved changes, and tell the host to open the labels page.

#### Scenario: Manage labels with edits
- **WHEN** the form is changed and the user taps "Manage labels"
- **THEN** no dialog shows, the edits are dropped and the host opens the labels page

### Requirement: Timestamps
The created and updated times SHALL show in the device time zone on a 24-hour clock as "Created {date}" and "Updated {date}", where the date is "MMM d, yyyy, HH:mm" with the English month abbreviations Jan, Feb, Mar, Apr, May, Jun, Jul, Aug, Sep, Oct, Nov, Dec, or "today, HH:mm" / "yesterday, HH:mm" when the day matches. Any other day, including a day in the future, SHALL show the full date.

#### Scenario: Future day
- **WHEN** the card's updated time is tomorrow in the device time zone because of clock skew
- **THEN** the full date shows, not "today" or "yesterday"

#### Scenario: Older date
- **WHEN** the card was created on 2026-10-12 at 12:03 UTC and the device time zone is UTC+2
- **THEN** "Created Oct 12, 2026, 14:03" shows

#### Scenario: Today
- **WHEN** the card was updated today at 11:20 in the device time zone
- **THEN** "Updated today, 11:20" shows

#### Scenario: Yesterday
- **WHEN** the card was updated yesterday at 09:05 in the device time zone
- **THEN** "Updated yesterday, 09:05" shows

#### Scenario: Day boundary in the device time zone
- **WHEN** now is 2026-11-30 10:00 in UTC+2, the card was updated at 2026-11-29 23:30 UTC, and the device time zone is UTC+2
- **THEN** "Updated today, 01:30" shows

### Requirement: Restore after process death
After process death the card detail SHALL load the card again and keep the edited title, description and labels. Dialogs and the picker SHALL not be restored.

#### Scenario: Edits restored
- **WHEN** the user edits the description, the app process is killed in the background, and the user returns
- **THEN** the card is loaded again and the edited description is in the field

### Requirement: Accessibility labels
The close button SHALL be announced as "Close card", "Edit labels" as "Edit labels", "Delete" as "Delete card {displayId}", and each chip as "Label {name}".

#### Scenario: Delete button
- **WHEN** a screen reader focuses "Delete" on `CRD-109`
- **THEN** it announces "Delete card CRD-109"
