# Proposal

## Why

The mobile board shows cards but can't move them, and a full board has no way to find a card. Dragging is the only planned way to move cards, and `mob-cards-connect` needs the move interface from this change.

## What Changes

- Cards can be dragged within and between columns on phones and tablets, with the lifted card, the gap, the drop line and auto-scroll from Figma.
- Moves show at once and are saved one after another. A failed move is undone with a toast. Waiting moves are still sent after the user leaves the board.
- Screen readers get invisible move actions on every card.
- The board gets a text search over title, description and card ID, and a label filter. Both run on the device.
- Cards can be dragged while a filter is active.
- "Add card" and "Add column" are hidden while a filter is active. Column counts then show "matching/all".
- The shared `Card` model gets a description.
- Temporary in-memory board data for manual checks, removed before archive.

## Capabilities

### New Capabilities

- `card-moves`: moving cards on the mobile board by drag & drop or accessibility action, including saving, undo and failure messages.
- `board-filter`: text search and label filter over the cards of the open board.

### Modified Capabilities

- `board-view`: "Board content area", "Empty board and empty column" and "Missing board" change for filtered boards and for moves that finish after the board was left.

## Shared specs

Implemented or relied on from `cardigan-shared-specs`:

- `domain-ordering`: "Cards have dense positions in their column", "Order is defined only by positions", "Concurrent changes resolve as last write wins", "Changes to a deleted card are not found"
- `domain-card`: "A card stays in one board", "Card display ID", "Card description", "Card labels are a set sorted by name"
- `api-conventions`: "Move target is the final position", "Clients recover from a stale move", "Move responses contain all affected items", "Retries after a lost response", "Label list order"
- `api-errors`: "Clients handle unknown error codes by status"
- `text-length`: the normalization rules, for the search text

## Impact

- `:core:domain`: `Card.description`.
- `:core:designsystem`: new components for the label filter list and the auto-scroll hint; `PageHeader` gives its actions the free space.
- `:feature:boards:domain`: card move repository interface and errors, pure placement rules.
- `:feature:boards:data`: placeholder binding until `mob-cards-connect`.
- `:feature:boards:presentation`: app-wide move queue, board ViewModel, board screen, delete board ViewModel.
- `:composeApp`: the queue and the toast controller join the stores that are cleared at sign-out. The stores are also cleared when the app opens already signed out.
- No new dependency and no API call.
- Other repos: the backend's card endpoints must deliver the description in the board response and the planned move endpoint. `mob-cards-connect` connects them.
