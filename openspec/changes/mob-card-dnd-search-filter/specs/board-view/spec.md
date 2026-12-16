# Spec Delta

## MODIFIED Requirements

### Requirement: Board content area
The board view SHALL show the board's name, key and card count, and the board's columns in position order. Each column SHALL show its name, its card count, a ⋯ menu button, its cards in position order and an "Add card" button. While a filter is active, `board-filter` applies instead. Counts SHALL use plural forms. The board view SHALL render only its content area. The sidebar and phone menu belong to the app shell.

#### Scenario: Board with columns and cards
- **WHEN** the user opens a board with the key `CRD`, 4 columns and 12 cards
- **THEN** the header shows the board name, `CRD` and "12 cards", and the 4 columns show in position order with their cards in position order

#### Scenario: Single card
- **WHEN** the board has exactly one card
- **THEN** the header shows "1 card"

#### Scenario: Filtered board
- **WHEN** a filter is active on the board
- **THEN** the header still shows "12 cards" and the columns show their counts, cards and buttons as `board-filter` defines

### Requirement: Empty board and empty column
A board without columns SHALL show "This board has no columns" / "Add a column to start adding cards." with an "Add column" button. A column without cards SHALL show "No cards yet" above its "Add card" button. While a filter is active, a column SHALL show "No matching cards" instead, and a board without columns SHALL keep its empty state with the "Add column" button.

#### Scenario: All columns deleted
- **WHEN** the user deletes the last column of a board
- **THEN** the empty board state shows

#### Scenario: New board
- **WHEN** the user opens a new board with the default columns
- **THEN** each column shows "No cards yet"

#### Scenario: No columns while filtered
- **WHEN** a filter is active and the user deletes the last column of the board
- **THEN** "This board has no columns" shows with its "Add column" button

### Requirement: Missing board
When a load or a write reports that the board no longer exists, the app SHALL leave the board view, show the board list and show the toast "This board no longer exists." When a card move, or the reload after a failed move, reports it while the board is not on screen, `card-moves` "Board gone after leaving" SHALL apply instead. The board SHALL also disappear from the board list and the sidebar.

#### Scenario: Board deleted on another device
- **WHEN** the user opens a board that was deleted on another device
- **THEN** the board list shows with the toast "This board no longer exists." and the board is not in the list

#### Scenario: Card move on a missing board
- **WHEN** the board is on screen and a card move reports that the board no longer exists
- **THEN** the board list shows with only the toast "This board no longer exists.", and the board's other waiting moves are not sent
