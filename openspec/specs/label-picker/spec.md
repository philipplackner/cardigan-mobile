# label-picker Specification

## Purpose

Defines the reusable label picker the app uses to choose a card's labels: its phone and wide layouts, search, loading, error, empty and no-match states, and what it reports to the screen that hosts it. The host owns the labels, the selection, the search text and the bottom sheet or popover the picker shows in.

## Requirements

### Requirement: Picker shows the host's state
The picker SHALL show only what its host passes in: the load state, the list of labels, the selected labels and the search text. It SHALL NOT load labels or keep its own selection. The host SHALL pass all loaded labels, unfiltered, with the search text; the picker alone SHALL filter them. Every toggle, search change, "Try again", "Done", "Manage labels" and "Go to Labels" SHALL be reported to the host.

#### Scenario: Host changes the selection
- **WHEN** the host passes `api` as selected
- **THEN** the `api` row shows as checked

#### Scenario: Toggle is reported
- **WHEN** the user taps the unchecked `web` row
- **THEN** the picker reports a toggle of `web` and checks it only once the host passes it as selected

### Requirement: Layout follows the window class
In the Phone window class, the content SHALL have the title "Labels", a "Manage labels" link, the "Find a label" search field, the label rows and a "Done" button. In the Tablet and Desktop window classes, it SHALL have the search field, the label rows and a footer with "Labels are shared across boards" and "Manage labels", and no "Done".

#### Scenario: Phone
- **WHEN** the picker shows in a 390 dp window
- **THEN** it shows "Labels", "Manage labels", "Find a label", the rows and "Done", and no footer

#### Scenario: Tablet
- **WHEN** the picker shows in an 834 dp window
- **THEN** it shows the search field, the rows and the footer, and no "Done"

### Requirement: Host provides the container
The picker SHALL provide only its content, without a container. The host SHALL show it in a bottom sheet in the Phone window class and in a popover anchored to its trigger in the Tablet and Desktop window classes.

#### Scenario: Content in a plain box
- **WHEN** a host places the picker in a plain box in a 390 dp window
- **THEN** the picker's title, search field and rows show inside that box and no bottom sheet opens

### Requirement: Label rows
Each row SHALL show a checkbox, the label's color dot and its name, in the order the host passes them. Tapping anywhere on a row SHALL report a toggle of that label.

#### Scenario: Row content
- **WHEN** the host passes `api` (Blue) as selected and `bug` (Red) as not selected
- **THEN** `api` shows checked with a blue dot and `bug` unchecked with a red dot

### Requirement: Toggles apply at once
A toggle SHALL be reported as soon as the row is tapped, on every window class. "Done" SHALL only report that the picker closes; it SHALL NOT apply or discard toggles. Swiping the sheet down, tapping outside and back are handled by the host's container and SHALL NOT need the picker to apply anything.

#### Scenario: Close after toggles
- **WHEN** the user checks `web` and taps "Done"
- **THEN** the toggle of `web` was already reported and only a close is reported now

### Requirement: Search
The picker SHALL show only labels whose name contains the search text after trimming and NFC normalization, compared case-insensitively. A blank or spaces-only search text SHALL show all labels. Filtering SHALL keep the order of the rows and SHALL NOT change the selection.

#### Scenario: Contains
- **WHEN** the labels are `api`, `backend` and `bug` and the search text is `END`
- **THEN** only `backend` shows

#### Scenario: Surrounding spaces
- **WHEN** the search text is `  bug `
- **THEN** only `bug` shows

#### Scenario: Decomposed accent
- **WHEN** the labels are `Café` and `api` and the search text is `cafe` followed by U+0301 (combining acute accent)
- **THEN** only `Café` shows

#### Scenario: Spaces only
- **WHEN** the search text is three spaces
- **THEN** all labels show

#### Scenario: Selection kept
- **WHEN** `api` is selected and the search text hides it
- **THEN** `api` stays selected and shows as checked when the search text is cleared

### Requirement: No matches
When labels exist but none matches the search text, the picker SHALL show "No labels match “{query}”." with the trimmed search text instead of the rows.

#### Scenario: No match
- **WHEN** the labels are `api` and `bug` and the search text is ` zzz `
- **THEN** "No labels match “zzz”." shows

### Requirement: Loading state
When the host reports a load in progress and has no labels to show yet, the picker SHALL show skeleton option rows. When the host reports a load in progress with labels from an earlier load, the picker SHALL show those labels.

#### Scenario: First open
- **WHEN** the picker opens and the host has no labels yet
- **THEN** skeleton rows show

#### Scenario: Reopen with a cached list
- **WHEN** the picker opens again while the host reloads and passes the earlier list
- **THEN** the earlier rows show without a skeleton

### Requirement: Error state
When the host reports a failed load and has no labels to show, the picker SHALL show "Couldn't load your labels" with a "Try again" button that is reported to the host. When the host has labels from an earlier load, a failed reload SHALL show those labels without an error.

#### Scenario: Load fails without a cache
- **WHEN** the host reports a failed load and no labels
- **THEN** "Couldn't load your labels" and "Try again" show

#### Scenario: Reload fails with a cache
- **WHEN** the host reports a failed reload and passes the earlier list
- **THEN** the earlier rows show and no error shows

### Requirement: Empty state
When the host reports a successful load with no labels, the picker SHALL show "You don’t have any labels yet" with "Create labels on the Labels page, then come back to add them to this card." and a "Go to Labels" button, without the search field and rows.

#### Scenario: No labels
- **WHEN** the load returns no labels on a phone
- **THEN** the picker shows "Labels", "You don’t have any labels yet", its text and "Go to Labels"

### Requirement: Links to the Labels page
"Manage labels" and "Go to Labels" SHALL report to the host that the user wants the Labels page. The picker SHALL NOT navigate by itself.

#### Scenario: Manage labels
- **WHEN** the user taps "Manage labels"
- **THEN** the picker reports the request to open the Labels page

### Requirement: Picker accessibility
Each row SHALL read the label's name and whether it is checked. The search field SHALL have the accessible name "Find a label" at all times and show "Find a label" as its placeholder while empty. Every interactive element SHALL have a touch target of at least 48 dp.

#### Scenario: Checked row
- **WHEN** a screen reader focuses the checked `api` row
- **THEN** it reads "api" and that it is checked

#### Scenario: Search field with text
- **WHEN** the search text is `bu` and a screen reader focuses the field
- **THEN** it reads "Find a label" and the text `bu`
