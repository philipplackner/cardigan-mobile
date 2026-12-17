# Decisions: mob-card-dnd-search-filter

Confirmed with the user on 2026-12-16 through the orchestrator session "OpenSpec Wave 4 cross-session proposals", which relayed the questions in four rounds (Q1-Q27). "Both" means the answer was given once for this change and for the web change.

**Workflow**: Test-first (careful-planning-tdd) — target positions, rollback, the move queue, matching rules, counts and dragging while filtered can all be observed by tests. Pure visuals are plain tasks.

## Summary

Cards on the mobile board can be dragged within and between columns. A drop shows at once, moves are saved one after another in the background, and a failed move jumps back with a toast. The open board also gets a text search and a label filter that run on the device. Both work together: cards can be dragged while a filter is active.

## Decisions

### D1 — Scope: one change for both chunks
- **Question**: One change or two for `mob-card-dnd` and `mob-search-filter`?
- **Decision**: One change. This replaces that part of D1 of the archived `add-board-view-ui`.
- **Alternatives**: Two changes, as in the breakdown.
- **Why**: User decision, given with the task. Planning didn't show a much bigger change than expected.
- **Depends on**: —

### D2 — Dragging while filtered (Q2, both)
- **Question**: Can cards be dragged while a filter is active, and where do they land among hidden cards?
- **Decision**: Yes. The card lands directly after the visible card above the drop point. If there is none, directly before the visible card below it. In a column that shows no cards, at the end of the column.
- **Alternatives**: No drag while filtered; only to other columns.
- **Why**: User decision.
- **Depends on**: —

### D3 — Optimistic moves in a queue (Q3, both)
- **Question**: Can the user drag another card while an earlier move is still being saved?
- **Decision**: Yes. A move shows at once, with no loading or delay. Moves are sent one after another in drop order. Only a failed move is undone, later moves stay.
- **Alternatives**: Block dragging until the move is saved.
- **Why**: User: it should work like the like action on social platforms. The card jumps back if the move fails.
- **Depends on**: D21 of `add-board-view-ui` (card moves are optimistic)

### D4 — Failure messages (Q4, both)
- **Question**: Which messages show when a move fails?
- **Decision**: Network or server error: Figma's "Couldn’t move CRD-115. It’s back in In progress." Out of range, or card or column gone: "Couldn't move CRD-115. The board changed on another device, so it was reloaded." Board gone: board list with "This board no longer exists."
- **Alternatives**: Separate messages for a missing card and a missing column.
- **Why**: User decision.
- **Depends on**: —

### D5 — Description in the board data (Q5, all three repos)
- **Question**: Does the board load include each card's description?
- **Decision**: Yes, in full.
- **Alternatives**: Leave the description out of the search.
- **Why**: Search is client-side and has to match the description.
- **Depends on**: —

### D6 — Text matching (Q6, both)
- **Question**: How does the search text match a card?
- **Decision**: The trimmed, NFC-normalized text must appear as a whole in the title, the description or the card ID, ignoring case.
- **Alternatives**: Every word in any order.
- **Why**: Same rule as the label picker.
- **Depends on**: D5

### D7 — Text and labels together (Q7, both)
- **Question**: Must a card match both the text and the labels?
- **Decision**: Both. Several labels combine with OR (DECISIONS.md).
- **Alternatives**: Either.
- **Why**: Matches the numbers in Figma.
- **Depends on**: D6

### D8 — Open inline field (Q8, both)
- **Question**: What happens to an open "Add card" or "Add column" field when a filter starts?
- **Decision**: The field stays usable until it is closed. The "Add card" and "Add column" buttons are hidden while a filter is active. A card added this way is hidden if it doesn't match.
- **Alternatives**: Ask to discard; keep the buttons visible.
- **Why**: Figma's filtered frames show neither button. Typed text is never dropped silently.
- **Depends on**: —

### D9 — Lifetime of the filter (Q9, both)
- **Question**: How long does a filter stay active?
- **Decision**: Until the board is left. It survives opening a card and coming back, refresh, rotation and the system ending the app. Opening the board again starts unfiltered.
- **Alternatives**: Remember per board during the session.
- **Why**: User decision.
- **Depends on**: —

### D10 — Labels in the filter list (Q10, Q11, both)
- **Question**: Which labels are listed, and what shows if there are none?
- **Decision**: All labels of the user, sorted by name. The filter button is hidden if the user has no labels.
- **Alternatives**: Only labels used on the board; an empty state with "Go to Labels"; a disabled button.
- **Why**: User decision.
- **Depends on**: —

### D11 — Phone search field (Q12, both)
- **Question**: How does the search field open and close on phones?
- **Decision**: The search icon opens the field with the keyboard. The icon or Android back closes it and clears the text. X clears the text and never closes the field. Selected labels stay.
- **Alternatives**: X closes the field; closing keeps the text.
- **Why**: User decision. A hidden text never filters.
- **Depends on**: —

### D12 — Labels filter at once (Q13, both)
- **Question**: Do label checkboxes apply at once?
- **Decision**: Yes. "Show {n} cards" on phones shows the live count and only closes the sheet. "Clear" unchecks all labels and keeps the list open.
- **Alternatives**: Apply on the button.
- **Why**: Figma shows the board behind the list already filtered.
- **Depends on**: —

### D13 — Drag technique (Q14)
- **Question**: Library, platform drag and drop, or own code?
- **Decision**: Own code on Compose foundation. No new dependency.
- **Alternatives**: `dragAndDropSource`/`dragAndDropTarget`; a reorder library.
- **Why**: Libraries sort within one list. The gesture has to survive a column scrolling out of the lazy strip.
- **Depends on**: —

### D14 — Lifting a card (Q15)
- **Question**: How does a drag start?
- **Decision**: Touch and stylus: long press. Mouse: press and move, without waiting.
- **Alternatives**: Long press for every pointer.
- **Why**: Figma annotation.
- **Depends on**: —

### D15 — Accessibility moves (Q16)
- **Question**: Which move actions do screen reader users get?
- **Decision**: "Move up", "Move down" and "Move to “{column}”" for every other column, which puts the card at the end. Actions that can't apply are left out. Afterwards the app announces "Moved to “{column}”, position {n} of {count}". No visible UI.
- **Alternatives**: To the top; no announcement.
- **Why**: Required by AGENTS.md, details by the user.
- **Depends on**: D2

### D16 — Temporary board data (Q17)
- **Question**: Add in-memory board data for manual checks?
- **Decision**: Yes, in debug builds. It is removed in its own commit before archive.
- **Alternatives**: Tests only.
- **Why**: The real repositories come with the connect changes. Gesture feel has to be checked on devices.
- **Depends on**: —

### D17 — Drag details (Q18)
- **Question**: Are the drag details that Figma doesn't cover right?
- **Decision**: (a) A drop in the old place sends nothing. (b) An interrupted drag returns the card and sends nothing. (c) A light vibration on lifting. (d) The drag ends if a reload removes the card. (e) An open inline field doesn't prevent a drag and stays open. (f) Pull to refresh doesn't start during a drag.
- **Alternatives**: —
- **Why**: Confirmed as proposed.
- **Depends on**: —

### D18 — Filter details (Q19, both)
- **Question**: Are the filter details that Figma doesn't cover right?
- **Decision**: (a) Results follow every typed letter, and spaces only count as no search. (b) "1 of 12 cards match"; "Show 1 card", "Show 0 cards". (c) With zero matches and only labels selected, wide screens say "No cards match" instead of "No cards match your search". (d) A column without any cards shows "0/0" and "No matching cards" while filtered. (e) Selected labels are sorted by name, and the row scrolls sideways if it is too long. (f) A selected label that no longer exists drops out after a reload. (g) "Clear filters" clears text and labels, and on phones the search field stays open. (h) On wide screens the search field takes the space that is left, down to a minimum width, then the board name gets an ellipsis. (i) The delete column dialog counts all cards.
- **Alternatives**: —
- **Why**: Confirmed as proposed. (h) was made more precise by the user.
- **Depends on**: D6, D7

### D19 — Auto-scroll hint and empty drop target (both)
- **Question**: Where does the blue edge hint show, and how does an empty column look as a target?
- **Decision**: The hint shows on phones only, at both edges, and only on a side where the board can still scroll. Auto-scroll works at every size. In a column without visible cards, the blue line shows above the dashed box, which stays.
- **Alternatives**: —
- **Why**: Asked by the web session.
- **Depends on**: —

### D20 — Same card moved twice (Q20, both)
- **Question**: Does the first failure show a message if a later move of the same card is still waiting?
- **Decision**: No. The later move decides. If it fails too, the card goes back to its original column, with the toast.
- **Alternatives**: Show every failure.
- **Why**: User decision.
- **Depends on**: D3, D4

### D21 — Small points confirmed with the summary (Q21)
- **Question**: Is the summary the shared understanding?
- **Decision**: Yes. It added: the search field's minimum width on wide screens is 137 dp; a board without columns keeps its "Add column" empty state while a filter is active; if a window shrinks to phone size while a search text is set, the phone search field is open.
- **Alternatives**: —
- **Why**: 137 is the field's width in Figma's tablet frame.
- **Depends on**: D11, D18

### D22 — Leaving the board with waiting moves (both)
- **Question**: What happens to waiting moves when the user leaves the board?
- **Decision**: They are all still sent. If one fails, the toast shows on the current screen.
- **Alternatives**: —
- **Why**: User decision, asked by the web session.
- **Depends on**: D3

### D23 — Board gone while the user is elsewhere (Q22, both)
- **Question**: What shows when a waiting move finds the board gone and the user is on another screen?
- **Decision**: The user stays where they are and sees the message for a changed board from D4. The board disappears from the board list. Its other waiting moves are dropped without more messages.
- **Alternatives**: "This board no longer exists."; no message.
- **Why**: "This board" could be read as the board on screen.
- **Depends on**: D4, D22

### D24 — User deletes the board (Q23, both)
- **Question**: What happens to waiting moves of a board the user deletes?
- **Decision**: After a successful delete they are dropped, and a running one fails silently.
- **Alternatives**: Treat it like any failure.
- **Why**: User decision.
- **Depends on**: D22

### D25 — Board gone under another screen (Q24)
- **Question**: The user saw the general move message while another screen covered the board. What happens when they go back to the board?
- **Decision**: The board list shows with "This board no longer exists."
- **Alternatives**: The list without a message.
- **Why**: It explains why the board didn't open.
- **Depends on**: D23

### D26 — Column name in the failure message (Q25, both)
- **Question**: Which name does "It’s back in {column}" use after a rename?
- **Decision**: The current name. If the board isn't loaded anymore, the last known name.
- **Alternatives**: The name at the drop.
- **Why**: The message matches the board.
- **Depends on**: D4

### D27 — Filter gaps found by the test plan (Q26, both)
- **Question**: Are the small filter points right?
- **Decision**: (a) With no text and no label set, the phone sheet button counts all cards: "Show 12 cards". (b) "No matching cards" is hidden in a column whose "Add card" field is open. (c) "Find a label" is empty each time the list opens. (d) A text typed and cleared on a wide window leaves no open field when the window shrinks to phone size.
- **Alternatives**: —
- **Why**: Confirmed as proposed.
- **Depends on**: D10, D11, D12, D18

### D28 — Move gaps found by the test plan (Q27)
- **Question**: Are the small points about moving cards right?
- **Decision**: (a) No waiting move of a board is sent while the user's delete of that board is running. They continue if the delete fails. (b) Only one toast shows at a time, so after several failures only the last one stays visible. (c) Auto-scroll goes on at full speed while the pointer is beyond the board's edge. (d) A card dropped outside every column returns to its old place and nothing is sent. The empty space below a column's last card counts as the end of that column. (e) Spoken positions count only visible cards. (f) "Move to “{column}”" uses the real end of the column, also while filtered. (g) Accessible names: "Search cards", "Filter by label", "Clear search" and "Remove “{name}” from the filter".
- **Alternatives**: For (d), the nearest column; for (e), all cards.
- **Why**: User decision. (d), (e) and (g) were aligned with web.
- **Depends on**: D15, D17, D24

### D29 — Reload after a failed move (both)
- **Question**: What shows when the reload after a failed move doesn't work out?
- **Decision**: If a move fails without a response and the reload finds no board, both messages show one after the other: first "Couldn’t move CRD-115. It’s back in In progress.", then "This board no longer exists." on the board list. If the user has left the board, there is no second message and the board just disappears from the board list. If a move is rejected because the board changed and the reload fails too, "Couldn't refresh the board. Check your connection and try again." shows instead of the text that says the board was reloaded.
- **Alternatives**: —
- **Why**: User decision, asked by the web session.
- **Depends on**: D4, D22, D23

## Settled without a question

- **Logout and expired session**: waiting moves are dropped without a message. Follows from `session-lifecycle` "Logout needs no confirmation" and "Signing out clears user data in memory". Web does the same.
- **Filter button while labels load**: the board and the labels load together, and failed labels fail the load (`board-view` "Loading and load failure"). So the button only exists once both are there.
- **Reload after a failed move**: required by `api-conventions` ("Clients recover from a stale move", "Retries after a lost response"). It runs once no move of the board is waiting, so the board doesn't jump in between. The user confirmed this timing for web. This change does the same.

- **Covered board, network error, then no board**: the user stays on the covering screen and sees only the first message. Going back leads to the board list with "This board no longer exists." This combines D25 and D29.
- **Which reload counts after leaving**: if the board isn't open anymore, there is no board to reload. The app reloads the board list instead. This follows from D29, because the board has to disappear from the list.

## Facts

- Figma page 9:6 has phone and desktop frames for dragging, move failed, search and label filter, open label list and no results. The only tablet frame is the main board. — source: Figma `MALwbOph7Uj2QtiTy21JaQ`
- Figma's filtered frames show counts as "1/4" and hide "Add card" and "Add column". "All columns deleted" still shows search and filter. Loading and error frames don't. — source: Figma 38:9613, 37:8826, 33:5702, 32:5239, 32:5599
- On phones, selected labels are removable chips below the search field. On wide screens, the filter bar shows the quoted text and chips without a remove button. — source: Figma 38:9613, 37:8826
- The phone auto-scroll hint is 56 wide with a chevron. — source: Figma 36:8335
- `:core:designsystem` already has `BoardCardState.Dragging` and `Placeholder`, `DropIndicator`, `FilterButton`, `LabelChip`, `Popover`, `BottomSheet`, `Option` and the icons. — source: `core/designsystem`
- `Card` in `:core:domain` has no description yet. — source: `core/domain/.../board/BoardContent.kt`
- A move sends the final index. Success returns all cards of the source and target column. — source: cardigan-shared-specs `api-conventions`
- The backend plans `POST /api/v1/boards/{boardId}/cards/{cardId}/move` with `columnId` and `position`, answered with `{ "cards": [...] }`. — source: backend-cards session, not in the OpenAPI snapshot yet
- The API answers a missing board, column and card with the same `NOT_FOUND` code. — source: cardigan-shared-specs `api-errors`, `api-conventions`
- `viewModelScope` ends when the board is left, so it can't run the queue. `SessionScopedStore`s are cleared at sign-out. — source: `BoardViewModel.kt`, `AppViewModel.kt`
- `mob-auth-connect` deletes the debug login. If it is applied first, manual checks need a running local backend to log in. — source: mobile-auth-connect session

## Out of scope

- Calling the backend for moves (`mob-cards-connect`). It also has to tell a missing board from a missing card or column.
- Dragging columns.
- A visible way to move cards other than dragging.
- Search across boards, a backend search and highlighting matches.
- Sending waiting moves after the app was ended.

## Deferred

- (none)
