# card-moves Specification

## Purpose

Defines how cards are moved within and between the columns of the open board in the mobile app: by drag & drop, by accessibility action, how moves are saved in the background, and what happens when one fails.

## Requirements

### Requirement: Lifting a card
A long press with a finger or stylus on a card tile SHALL lift the card. A mouse SHALL lift it once the pressed pointer has moved past the platform's drag threshold, without waiting. A smaller movement SHALL still count as a click. Lifting SHALL trigger a light vibration where the device supports it. A short tap or click SHALL still open the card, and a swipe SHALL still scroll.

#### Scenario: Long press
- **WHEN** the user presses a card tile until the long press fires and moves the finger
- **THEN** the card is lifted and follows the finger, and card detail doesn't open on release

#### Scenario: Swipe
- **WHEN** the user swipes over a card tile without a long press
- **THEN** the column or the board scrolls and no card is lifted

#### Scenario: Mouse
- **WHEN** the user presses a card tile with a mouse and moves at once
- **THEN** the card is lifted without waiting for a long press

### Requirement: Feedback while dragging
While a card is dragged, it SHALL follow the pointer in its lifted look, its old place SHALL show as an empty dashed gap, and a line SHALL mark where it will land. In a column without visible cards, the line SHALL show above the "No cards yet" or "No matching cards" box, which stays.

#### Scenario: Over another column
- **WHEN** the user drags `CRD-115` from "In progress" between the two cards of "Review"
- **THEN** "In progress" shows the gap and the line shows between the two cards of "Review"

#### Scenario: Over an empty column
- **WHEN** the user drags a card over a column without cards
- **THEN** the line shows above "No cards yet"

### Requirement: Drop target
The target SHALL be the column under the pointer, including the free space below the column. The card SHALL land between the visible cards above and below the pointer. A card SHALL count as below the pointer while the pointer is above that card's vertical center, and as above the pointer otherwise. Below the last visible card, it SHALL land after that card. Outside every column there SHALL be no target and no line, and a drop there SHALL put the card back and send nothing.

#### Scenario: Within a column
- **WHEN** a column shows A, B, C and the user drops A below C
- **THEN** the column shows B, C, A

#### Scenario: Between columns
- **WHEN** "To do" shows A, B, "Done" shows C, D, and the user drops A between C and D
- **THEN** "To do" shows B and "Done" shows C, A, D

#### Scenario: Below a short column
- **WHEN** the user drops a card in the free space below a column's last card
- **THEN** the card is last in that column

#### Scenario: Outside every column
- **WHEN** the user drops a card next to the last column, on the "Add column" button or on the header
- **THEN** the card is back in its old place and no move is sent

### Requirement: Dropping while filtered
While a filter is active, a dropped card SHALL land directly after the visible card above the drop point. If there is none, it SHALL land directly before the visible card below. In a column that shows no cards, it SHALL land at the end of the column, after all hidden cards.

#### Scenario: After a visible card
- **WHEN** a column holds A, B, C, D, only A and D are visible, and the user drops X between A and D
- **THEN** the column holds A, X, B, C, D

#### Scenario: Above the first visible card
- **WHEN** a column holds A, B, C, only B is visible, and the user drops X above B
- **THEN** the column holds A, X, B, C

#### Scenario: No visible card
- **WHEN** a column holds A and B, neither is visible, and the user drops X there
- **THEN** the column holds A, B, X

### Requirement: Drop without a change
A drop in the same column between the same visible neighbors as before SHALL change nothing and SHALL send nothing, also when hidden cards lie between them.

#### Scenario: Same place
- **WHEN** the user lifts a card and drops it in its gap
- **THEN** the order stays and no move is sent

#### Scenario: Same place while filtered
- **WHEN** a column holds A, B, C, only A and C are visible, and the user lifts C and drops it below A
- **THEN** the column still holds A, B, C and no move is sent

### Requirement: Auto-scroll
While a card is dragged near the left or right edge of the board, the board SHALL scroll in that direction. Near the top or bottom of a column that can scroll, the column SHALL scroll. Near SHALL mean less than 56 dp from the edge. Both SHALL work on every window class and go on while the pointer is beyond the edge. The drag SHALL continue when the card's old column scrolls out of view.

#### Scenario: Reach an off-screen column
- **WHEN** the phone layout shows "To do" and the user holds a dragged card at the right edge
- **THEN** the board scrolls until the edge is left or the board's end is reached, and the card can be dropped in a column that was off screen

#### Scenario: Old column out of view
- **WHEN** the board auto-scrolls until the card's old column is no longer visible
- **THEN** the card still follows the pointer and can be dropped

#### Scenario: Above a scrolled column
- **WHEN** a column is scrolled down and the user holds a dragged card above the board's top edge, within that column's left and right edges
- **THEN** the column scrolls up until its start, and releasing there puts the card back and sends nothing

### Requirement: Auto-scroll next to a cutout
On the left and right, the 56 dp of "Auto-scroll" SHALL start where a display cutout or system bar ends, and the part under it SHALL count as near too.

#### Scenario: Cutout in landscape
- **WHEN** a display cutout covers the left 52 dp of the board and the user holds a dragged card 30 dp to the right of the cutout, with more columns to the left
- **THEN** the board scrolls left

### Requirement: Auto-scroll hint on phones
On the phone window class, the left and right edge SHALL show the auto-scroll hint while a card is dragged near that edge and the board can still scroll that way. The hint SHALL also cover a display cutout or system bar at that edge, with its arrow beside it. The tablet and desktop window classes SHALL show no hint.

#### Scenario: More columns on the right
- **WHEN** a card is dragged near the right edge on a phone and more columns follow
- **THEN** the hint shows at the right edge

#### Scenario: End of the board
- **WHEN** a card is dragged near the right edge on a phone and the board is scrolled to its end
- **THEN** no hint shows

#### Scenario: Tablet
- **WHEN** a card is dragged near an edge in the tablet window class
- **THEN** the board scrolls and no hint shows

### Requirement: Interrupted drag
When a drag is interrupted by the system, a rotation or another change of the window size, or the app going to the background, or when the dragged card disappears in a reload, the drag SHALL end without a move. A card that still exists SHALL show in its old place.

#### Scenario: App goes to the background
- **WHEN** the app goes to the background during a drag
- **THEN** the card is back in its old place and no move is sent

#### Scenario: Window size changes
- **WHEN** the window changes its size, for example by a rotation, while a card is dragged, and the user then lifts the finger
- **THEN** the card is back in its old place and no move is sent

#### Scenario: Card deleted elsewhere
- **WHEN** a reload during a drag returns the board without the dragged card
- **THEN** the drag ends and no move is sent

### Requirement: Drag and other board controls
Pull to refresh SHALL NOT start during a drag. An open inline field SHALL stay open with its text while a card is dragged and dropped.

#### Scenario: Open quick add
- **WHEN** a quick add field holds "Write docs" and the user drags a card to another column
- **THEN** the card moves and the field still holds "Write docs"

#### Scenario: Dragging down at the top
- **WHEN** the user lifts the first card of a column that is scrolled to the top and drags it down
- **THEN** no refresh starts

### Requirement: Moves show at once
A dropped card SHALL show in its new place immediately, without a loading state, and column counts SHALL follow at once. The user SHALL be able to move more cards while earlier moves are still being saved. The shown board SHALL always include all waiting moves, also after a reload and when the board is opened again.

#### Scenario: Slow connection
- **WHEN** the user drops a card and the server takes several seconds to answer
- **THEN** the card shows in its new place right away and other cards can be dragged

#### Scenario: Board opened again
- **WHEN** the user drops a card, leaves the board while the move is waiting, and opens the board again
- **THEN** the loading skeleton shows until the waiting moves are answered and the board has loaded, and the card then shows in its new place

### Requirement: Moves are saved in drop order
Moves of a board SHALL be sent one at a time in the order of the drops, and in order with the board's other writes and loads. Each move SHALL be sent with the final position it has on the board as confirmed at that moment, so an earlier failed move doesn't shift a later one to a wrong place.

#### Scenario: Two quick moves
- **WHEN** the user moves A and then B before the first move is confirmed
- **THEN** the move of B is sent only after the move of A was answered

#### Scenario: Earlier move failed
- **WHEN** "Done" holds C, the user drops A after C and then B after A, and the move of A fails with a server error
- **THEN** the move of B is sent with a position that puts it directly after C, and "Done" shows C, B

#### Scenario: Move, then delete the column
- **WHEN** the user drops a card in "Done" and then confirms deleting "Done" before the move is confirmed
- **THEN** the delete is sent only after the move was answered

### Requirement: Confirmed moves follow the server
After a successful move, the cards of the affected columns SHALL follow the server's answer, with the moves that are still waiting applied on top. No success toast SHALL show.

#### Scenario: Server has more cards
- **WHEN** the answer to a move contains a card in the target column that another device added
- **THEN** that card shows on the board without a reload

### Requirement: Failed move is undone
When a move fails with a network error, a server error or an unknown code, only that move SHALL be undone, and the toast "Couldn’t move {displayId}. It’s back in {column}." SHALL show with the current name of the column the card is back in, or its last known name if the board isn't open. Later moves SHALL stay. The app SHALL NOT send the move again on its own.

#### Scenario: Server error
- **WHEN** `CRD-115` is moved from "In progress" to "Review" and the move fails with a server error
- **THEN** the card is back in its old place in "In progress" and the toast "Couldn’t move CRD-115. It’s back in In progress." shows

#### Scenario: Later move stays
- **WHEN** the user moves A and then B, and only the move of A fails
- **THEN** A is back in its old place and B stays in its new place

#### Scenario: Column renamed meanwhile
- **WHEN** a refresh is running, the user moves a card out of "Doing", the refresh then delivers that column with the name "In progress", and the move fails with a network error
- **THEN** the toast says "It’s back in In progress."

### Requirement: Move rejected because the board changed
When a move is rejected as out of range, or its card or column no longer exists, the move SHALL be undone at once. After the reload that follows, the toast "Couldn't move {displayId}. The board changed on another device, so it was reloaded." SHALL show. If that reload fails, "Couldn't refresh the board. Check your connection and try again." SHALL show instead.

#### Scenario: Out of range
- **WHEN** the move of `CRD-115` is rejected as out of range
- **THEN** the board reloads and the toast "Couldn't move CRD-115. The board changed on another device, so it was reloaded." shows

#### Scenario: Target column deleted
- **WHEN** the move's target column was deleted on another device
- **THEN** the same toast shows, and after the reload that column is gone

#### Scenario: Reload fails too
- **WHEN** a move is rejected as out of range and the reload fails with a network error
- **THEN** the card is back in its old place and only "Couldn't refresh the board. Check your connection and try again." shows

### Requirement: Reload after a failed move
After a failed move, the app SHALL reload the open board in the background once none of its moves is waiting. Several failures in a row SHALL lead to one reload. If the board isn't open anymore, the board list SHALL reload instead. After a network or server error, a failed reload SHALL keep the data as shown without another toast.

#### Scenario: Lost response
- **WHEN** a move fails with a network error after the server applied it
- **THEN** the failure toast shows, the board reloads, and the card shows in its new place

#### Scenario: More moves waiting
- **WHEN** the first of three waiting moves fails
- **THEN** the reload starts only after the other two were answered

#### Scenario: Reload finds no board
- **WHEN** a move fails with a network error while the board is on screen, and the reload reports that the board no longer exists
- **THEN** the failure toast shows first, and then the board list with "This board no longer exists."

#### Scenario: Board deleted elsewhere after leaving
- **WHEN** the user has left the board, a move fails with a network error, and the board was deleted on another device
- **THEN** the failure toast shows, no second toast shows, and the board disappears from the board list

### Requirement: Same card moved again
When a move fails while a later move of the same card is waiting, no toast SHALL show for it and the card SHALL stay where the later move puts it. If that move fails too, the card SHALL return to the column it was in after its last successful move, or before the first of these moves if none succeeded. Only the usual toast for the last failure SHALL show. It names that column, unless the move was rejected because the board changed.

#### Scenario: Only the first fails
- **WHEN** a card is moved from "To do" to "Review" and then to "Done", the first move fails and the second succeeds
- **THEN** the card stays in "Done" and no toast shows

#### Scenario: Both fail
- **WHEN** both moves fail with a network error
- **THEN** the card is back in "To do" and one toast names "To do"

### Requirement: Leaving the board keeps saving
Waiting moves SHALL still be sent after the user leaves the board for another screen of the app. When one fails, its toast SHALL show on the screen the user is on.

#### Scenario: Failure after leaving
- **WHEN** the user drops a card, goes back to the board list, and the move then fails with a network error
- **THEN** the board list shows the toast "Couldn’t move CRD-115. It’s back in In progress."

#### Scenario: Success after leaving
- **WHEN** the user drops two cards and leaves the board at once
- **THEN** both moves are sent in order and no toast shows

### Requirement: Board gone after leaving
When a move, or the reload after a failed move, reports that the board no longer exists while it is not on screen, the user SHALL stay on the current screen. A rejected move SHALL show the toast from "Move rejected because the board changed" once. After a network or server error, no second toast SHALL show. The board's other waiting moves SHALL be dropped without a message, and the board SHALL disappear from the board list and the sidebar once the list has reloaded.

#### Scenario: On the Labels page
- **WHEN** two moves of a board are waiting, the user is on the Labels page, and the first move reports that the board no longer exists
- **THEN** the Labels page stays, one toast shows, the second move is not sent, and the board is gone from the board list

#### Scenario: Board list reload fails
- **WHEN** a move reports that the board no longer exists after the user left it, and the board list reload fails
- **THEN** only "Couldn't refresh the board. Check your connection and try again." shows, and the board stays in the list until the next successful reload

#### Scenario: Covered board after a network error
- **WHEN** another screen covers the board, a move fails with a network error and the reload reports that the board no longer exists
- **THEN** the covering screen stays and only "Couldn’t move CRD-115. It’s back in In progress." shows

#### Scenario: Back to the covered board
- **WHEN** the board was found to be gone while another screen covered it, and the user goes back to the board
- **THEN** the board list shows with the toast "This board no longer exists."

### Requirement: Moves of a deleted board
After the user deleted a board on this device, its waiting moves SHALL be dropped, and a move or a reload that was running SHALL show no message. While the delete runs, no waiting move of the board SHALL be sent. If the delete fails, moves SHALL continue and their failures SHALL show as usual.

#### Scenario: Delete with a waiting move
- **WHEN** a move is waiting and the user deletes the board successfully
- **THEN** the move is not sent and no error toast shows

#### Scenario: Running move fails during the delete
- **WHEN** a running move reports a missing board while the user's delete is in progress, and the delete then succeeds
- **THEN** no toast shows for the move

#### Scenario: Running reload during the delete
- **WHEN** the reload after a failed move reports a missing board while the user's delete is in progress, and the delete then succeeds
- **THEN** "This board no longer exists." doesn't show

#### Scenario: Reload finds no board and the delete fails
- **WHEN** the reload after a failed move reports a missing board while the user's delete is in progress, and the delete then fails with a network error
- **THEN** the delete's failure toast shows first, and then the board list with "This board no longer exists."

#### Scenario: Delete fails
- **WHEN** a move fails with a network error while the delete is in progress, and the delete fails too
- **THEN** the move's failure toast shows first and the delete's failure toast replaces it, and the waiting moves are sent

### Requirement: Waiting moves at sign-out
When the session ends by logout or on its own, all waiting moves SHALL be dropped. No toast about a move SHALL show afterwards, also not for a move that was already running. A toast that is still showing, or that waits to be shown, when the session ends SHALL be removed, whatever it is about. It MAY still fade out while the login screen appears.

#### Scenario: Logout
- **WHEN** two moves are waiting and the user logs out
- **THEN** no further move is sent and the login screen shows no toast about a move

#### Scenario: Next user
- **WHEN** a move is still running at logout and another user logs in
- **THEN** the second user's moves are sent without waiting for it, and its result changes nothing

#### Scenario: Toast still showing
- **WHEN** a move has failed, its toast is showing, and the user logs out
- **THEN** the login screen shows no toast

#### Scenario: Session ends while the app is closed
- **WHEN** the user closes the app with back while moves are waiting, the session then ends on its own, and another user logs in without the process having ended
- **THEN** no move of the first user is sent, and none of their boards or messages show

#### Scenario: A move finds the session ended
- **WHEN** two moves are waiting, and the first is rejected because the session has ended
- **THEN** the second move is not sent, and the login screen shows the session expired banner and no toast about a move

### Requirement: Accessibility move actions
Each card tile SHALL offer screen readers the actions "Move up", "Move down" and "Move to “{column}”" for every other column, within the limits of "Move actions on special boards". "Move up" and "Move down" SHALL be left out on the first and last visible card. While filtered, they SHALL move the card past its visible neighbor by the rules of "Dropping while filtered". "Move to “{column}”" SHALL put the card at the end of the column. The actions SHALL have no visible UI.

#### Scenario: Middle card
- **WHEN** a screen reader opens the actions of the second of three cards in "To do" on a board that also has "Done"
- **THEN** it offers "Move up", "Move down" and "Move to “Done”"

#### Scenario: Only card
- **WHEN** a screen reader opens the actions of the only card in a column
- **THEN** it offers no "Move up" and no "Move down"

#### Scenario: Move to a column
- **WHEN** the user picks "Move to “Done”" and "Done" holds 3 cards
- **THEN** the card is the fourth card of "Done" and is saved like a dropped card

### Requirement: Move actions on special boards
When several columns of the board have the same name, the action for each of them SHALL read "Move to “{column}”, column {n}", with the column's 1-based position on the board, so every action has its own name. A card SHALL offer at most 29 "Move to" actions. On a board with more than 30 columns, these SHALL be the 29 columns closest to the card's own column. Of two equally close columns, the one further left SHALL be kept. The actions SHALL be listed in board order, from left to right.

#### Scenario: Columns with the same name
- **WHEN** a board has the columns "To do", "Review" and "Review", and the user picks "Move to “Review”, column 3" on a card in "To do"
- **THEN** the card is at the end of the third column

#### Scenario: Many columns
- **WHEN** a board has 40 columns and a screen reader opens the actions of the second of three cards in the first column
- **THEN** it offers "Move up", "Move down" and the actions for columns 2 to 30, and the app doesn't crash

### Requirement: Move announcement
After an accessibility move action, the app SHALL announce "Moved to “{column}”, position {n} of {count}", counting the column's visible cards. A failed move SHALL be announced through its toast.

#### Scenario: Announcement
- **WHEN** the user picks "Move to “Done”" and "Done" held 3 cards
- **THEN** "Moved to “Done”, position 4 of 4" is announced

#### Scenario: Announcement while filtered
- **WHEN** a filter is active, "Done" holds 3 cards of which 1 is visible, and the user picks "Move to “Done”"
- **THEN** the card is the fourth card of "Done" and "Moved to “Done”, position 2 of 2" is announced
