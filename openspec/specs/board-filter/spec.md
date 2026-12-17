# board-filter Specification

## Purpose

Defines how the user narrows the cards of the open board in the mobile app with a text search and a label filter: the controls per window class, which cards match, what a filtered board shows, and how long a filter lasts.

## Requirements

### Requirement: Filter controls in the header
Once the board has loaded, its header SHALL offer a search and a label filter, also on a board without columns or cards. While the board loads and when the load failed, both SHALL be hidden. When the user has no labels, the label filter SHALL be hidden.

#### Scenario: Loading
- **WHEN** the board is loading
- **THEN** the header shows no search and no label filter

#### Scenario: No labels
- **WHEN** the board has loaded and the user has no labels
- **THEN** the search shows and the label filter doesn't

#### Scenario: No columns
- **WHEN** a board without columns has loaded and the user has labels
- **THEN** the search and the label filter show

### Requirement: Filtering happens on the device
Searching and filtering SHALL use only the loaded board and labels and SHALL NOT send any request.

#### Scenario: No request
- **WHEN** the user types a search text and selects labels
- **THEN** the matching cards show and no request is sent

### Requirement: Text search
A card SHALL match the search text when its title, its description or its display ID contains the text after trimming and NFC normalization, compared after full Unicode default case folding, independent of the device language. Words SHALL NOT be matched separately. Results SHALL update with every change of the text. A blank text SHALL count as no search.

#### Scenario: Title
- **WHEN** the search text is `TOKEN ref`
- **THEN** a card titled "Single-flight token refresh" matches and a card titled "Refresh token transport" doesn't

#### Scenario: Description
- **WHEN** a card's description contains "websocket", its title doesn't, and the search text is `websocket`
- **THEN** the card matches

#### Scenario: Display ID
- **WHEN** the search text is `crd-11` on the board `CRD`
- **THEN** `CRD-11`, `CRD-112` and `CRD-118` match by their ID and `CRD-101` doesn't

#### Scenario: Surrounding spaces
- **WHEN** the search text is `  token `
- **THEN** it matches the same cards as `token`

#### Scenario: Decomposed accent
- **WHEN** a card is titled "Café" and the search text is `cafe` followed by U+0301
- **THEN** the card matches

#### Scenario: Case folding beyond lowercase
- **WHEN** a card is titled "Straße" and the search text is `STRASSE`
- **THEN** the card matches

#### Scenario: Spaces only
- **WHEN** the search text is three spaces and no label is selected
- **THEN** the board shows as unfiltered

### Requirement: Label filter
A card SHALL match the label filter when it carries at least one of the selected labels. When a search text and labels are set, a card SHALL match both.

#### Scenario: Any selected label
- **WHEN** `api` and `bug` are selected
- **THEN** cards with `api`, cards with `bug` and cards with both show

#### Scenario: Text and label
- **WHEN** the search text is `token` and `api` is selected
- **THEN** a card titled "Token cache" without `api` doesn't show

### Requirement: Label list
The label filter SHALL open a list titled "Filter by label" with all labels of the user, sorted as in cardigan-shared-specs `api-conventions` "Label list order". Checking or unchecking a label SHALL filter the board at once. "Clear" SHALL uncheck all labels and keep the list open.

#### Scenario: Unused label
- **WHEN** the user has a label that no card of the board carries
- **THEN** the label is in the list

#### Scenario: Applied at once
- **WHEN** the user checks `api` with the list open
- **THEN** the board behind the list is already filtered

#### Scenario: Clear
- **WHEN** `api` and `web` are checked and the user taps "Clear"
- **THEN** no label is checked, the list is still open and the search text is unchanged

### Requirement: Label list per window class
On the phone window class, the list SHALL open in a bottom sheet with "Any selected label", "Clear" and a button that shows the live number of matching cards, "Show {n} cards" in plural forms, and only closes the sheet. On the tablet and desktop window classes, it SHALL open in a popover with a "Find a label" field, "Shows cards with any selected label" and "Clear".

#### Scenario: Live count
- **WHEN** 2 cards match the current text and labels
- **THEN** the sheet button reads "Show 2 cards"

#### Scenario: One and none
- **WHEN** 1 card matches, and after another change 0 cards match
- **THEN** the button reads "Show 1 card" and then "Show 0 cards", and stays enabled

#### Scenario: No filter set
- **WHEN** the sheet opens on a board with 12 cards without a search text or a selected label
- **THEN** the button reads "Show 12 cards"

#### Scenario: Swipe the sheet away
- **WHEN** the user checks `api` and swipes the sheet down
- **THEN** the board stays filtered by `api`

#### Scenario: Find a label
- **WHEN** the user types `END` into "Find a label" on a tablet and the labels are `api`, `backend` and `bug`
- **THEN** only `backend` shows and the checked labels don't change

#### Scenario: No label found
- **WHEN** no label name contains the text ` zzz `
- **THEN** "No labels match “zzz”." shows

#### Scenario: List opened again
- **WHEN** "Find a label" holds `END` and the user closes and opens the list
- **THEN** the field is empty and all labels show

### Requirement: Search field on phones
On the phone window class, the search icon SHALL open the search field below the app bar with focus. Tapping the icon again, or Android back, SHALL close the field and clear its text. The X SHALL clear the text and keep the field open. Selected labels SHALL stay in every case. An open inline field SHALL get Android back first.

#### Scenario: Close with the icon
- **WHEN** the field holds `token`, `api` is selected, and the user taps the search icon
- **THEN** the field closes, the text is gone and the board is filtered by `api` only

#### Scenario: Android back
- **WHEN** the search field is open and the user presses back
- **THEN** the field closes and the board stays open

#### Scenario: X
- **WHEN** the field holds `token` and the user taps X
- **THEN** the field is empty and still open

#### Scenario: Window shrinks to phone size
- **WHEN** a search text is set in the tablet window class and the window is resized to the phone window class
- **THEN** the search field is open with the text

#### Scenario: Text cleared before the window shrinks
- **WHEN** a text was typed and cleared in the tablet window class and the window is then resized to the phone window class
- **THEN** the search field is closed

### Requirement: Search field on wide windows
On the tablet and desktop window classes, the header SHALL always show the search field, with an X while it holds text. The field SHALL take the space that is left, up to 240 dp and down to 137 dp. If that isn't enough, the header SHALL leave out the card count first and then the board key, and cut off the board name with an ellipsis. No header controls SHALL overlap.

#### Scenario: Tablet portrait
- **WHEN** the board shows in an 834 dp wide window with the sidebar
- **THEN** the search field, the label filter and the board menu are fully visible and don't overlap

#### Scenario: Narrowest tablet window
- **WHEN** the board shows in a 600 dp wide window with the sidebar
- **THEN** the search field is at least 137 dp wide, and the search field, the label filter and the board menu are fully visible and don't overlap

#### Scenario: Long board name
- **WHEN** the board has a name of 100 characters in an 834 dp wide window with the sidebar
- **THEN** the search field is 137 dp wide and the name ends with an ellipsis

### Requirement: Active filter summary
While a filter is active, a bar SHALL show "{matches} of {all} cards match" and "Clear filters". On wide windows it SHALL also show the quoted search text, cut off with an ellipsis beyond 240 dp, and the selected labels. On phones the selected labels SHALL show above the bar as chips that can be removed. Selected labels SHALL be sorted by name and scroll sideways when they don't fit. The label filter button SHALL show the number of selected labels.

#### Scenario: Wide window
- **WHEN** the text is ` token `, `api` is selected and 2 of 12 cards match
- **THEN** the bar shows "2 of 12 cards match", "“token”", `api` and "Clear filters", and the filter button shows 1

#### Scenario: One match
- **WHEN** 1 of 12 cards matches
- **THEN** the bar shows "1 of 12 cards match"

#### Scenario: Remove a chip on a phone
- **WHEN** `api` and `web` are selected and the user removes the `api` chip
- **THEN** the board is filtered by `web` only

### Requirement: Clear filters
"Clear filters" SHALL clear the search text and all selected labels. On phones, an open search field SHALL stay open.

#### Scenario: Clear on a phone
- **WHEN** the field holds `token`, `api` is selected, and the user taps "Clear filters"
- **THEN** all cards show, no chip is left and the empty search field is still open

### Requirement: Filtered columns
While a filter is active, all columns SHALL stay visible and show only their matching cards in position order. Each column's count SHALL read "{matches}/{all}". A column without a match SHALL show "No matching cards", also when it holds no cards at all, unless its quick add field is open. The card count in the header and in the delete column dialog SHALL still count all cards.

#### Scenario: Counts
- **WHEN** 1 of 4 cards in "To do" and 0 of 2 in "Review" match
- **THEN** "To do" shows "1/4" and "Review" shows "0/2" and "No matching cards"

#### Scenario: Empty column
- **WHEN** a filter is active and a column holds no cards
- **THEN** it shows "0/0" and "No matching cards"

#### Scenario: Delete a filtered column
- **WHEN** the user deletes a column that shows "1/4"
- **THEN** the dialog names 4 cards

### Requirement: No results
When no card matches, the bar SHALL read "No cards match your search" on wide windows if a search text is set, and "No cards match" on phones or if only labels are selected. The columns SHALL stay visible.

#### Scenario: Search on a wide window
- **WHEN** no card matches `websocket` on a tablet
- **THEN** the bar shows "No cards match your search", "“websocket”" and "Clear filters", and every column shows "No matching cards"

#### Scenario: Only labels on a wide window
- **WHEN** a label that no card carries is selected on a tablet and the search is empty
- **THEN** the bar shows "No cards match"

#### Scenario: Phone
- **WHEN** no card matches on a phone
- **THEN** the bar shows "No cards match" and "Clear filters"

### Requirement: Adding while filtered
While a filter is active, the "Add card" and "Add column" buttons SHALL be hidden. An inline field that is already open SHALL stay open and usable until it is closed. A card added from it SHALL be hidden if it doesn't match.

#### Scenario: Open quick add
- **WHEN** a quick add field holds "Write docs" and the user searches for `token`
- **THEN** the field stays with its text, its column doesn't show "No matching cards", and no column shows the button that opens quick add

#### Scenario: New card doesn't match
- **WHEN** the user adds "Write docs" from that field while `token` is searched
- **THEN** the card is saved, the column's total goes up by one and the card doesn't show

#### Scenario: Field closed
- **WHEN** the user cancels the field while the filter is active
- **THEN** no column shows the button that opens quick add until the filter is cleared

#### Scenario: Open add column field
- **WHEN** the "Add column" field holds "Blocked" and the user searches for `token`
- **THEN** the field stays open with "Blocked", submitting it adds the column, and afterwards no "Add column" button shows while the filter is active

### Requirement: Filter follows the loaded board
After a reload or a change on the board, the filter SHALL apply to the new cards. A selected label that no longer exists SHALL drop out of the selection.

#### Scenario: Label deleted elsewhere
- **WHEN** only `api` is selected and a refresh returns the labels without `api`
- **THEN** no label is selected and all cards show

### Requirement: Lifetime of a filter
The search text and the selected labels SHALL stay while the board is open: after a refresh, when the user returns from a screen opened on top, after a rotation and, on Android, after the system ended and restored the app. Opening the board again after leaving it SHALL start without a filter. On iOS the app starts on the board list after the system ended it, so no filter is restored.

#### Scenario: Back from a screen on top
- **WHEN** `token` and `api` are set on a phone, and the user opens a screen on top of the board and goes back
- **THEN** the search field is open with `token`, `api` is selected and the same cards show

#### Scenario: App restored by the system (Android)
- **WHEN** `token` and `api` are set and the system ends and restores the app
- **THEN** the board shows filtered by both once it has loaded

#### Scenario: Board opened again
- **WHEN** the user filters a board, goes back to the board list and opens the board again
- **THEN** the board shows unfiltered

### Requirement: Filter accessibility
Filter controls without visible text SHALL have the accessible names "Search cards", "Filter by label", "Clear search" and "Remove “{name}” from the filter". The phone label filter button SHALL also read the number of selected labels. A change of the match count SHALL be announced.

#### Scenario: Search icon
- **WHEN** a screen reader focuses the search icon on a phone
- **THEN** it reads "Search cards"

#### Scenario: First letter
- **WHEN** no filter is active and the user types a letter that 3 of 12 cards match
- **THEN** "3 of 12 cards match" is announced

#### Scenario: Results change
- **WHEN** a filter is active and the next letter changes the bar from "3 of 12 cards match" to "2 of 12 cards match"
- **THEN** "2 of 12 cards match" is announced
