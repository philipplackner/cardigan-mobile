# Proposal

## Why

Cards can be created by quick add and shown on the board, but nobody can open a card, read its description, change it or delete it. Chunk `mob-card-detail-ui` builds the card detail now against a cards repository interface, so `mob-cards-connect` only has to add the HTTP calls and host it in the board view once `be-cards` exists (D2, D3).

## What Changes

- **Card detail** in `:feature:cards:presentation`, for an existing card only. Creating cards stays quick add in the board view (D1).
  - Loaded by card ID through the cards repository. Skeleton fields while loading; "Couldn't load this card" / "Check your connection and try again." / "Try again" on failure (D14).
  - Fields: title, labels, description, plus read-only display ID, column · board and created/updated times (D4, D17).
  - Phone: full screen with × on the left, display ID centered, the column · board line and a footer with Delete and Save. Tablet and desktop: the design-system `Panel` (420 / 452 dp) with Delete, Cancel and Save. Tablet uses the desktop variant of every state without a tablet frame. The Root picks the layout by window class (D6).
  - Always-editable fields with an explicit Save. "Save" turns into "Save changes" once the form differs from the loaded card. Save with no changes closes without a request. A successful save closes the detail (D7).
  - Validation after the first Save, then live; Save disabled while an error shows; Enter does nothing in the title (D10, D11).
  - Saving: "Saving…" spinner, everything else disabled; failure keeps the edits and shows a toast (D12).
  - Delete with the Figma confirm dialog; spinner while deleting; failure keeps the dialog and shows a toast; success or 404 closes and reports the deleted card to the host (D13).
  - "Discard changes?" on ×, back or swipe back, Cancel and a tap outside the panel when the form has unsaved changes, plus a "request leave" call with a continuation for the host (D8, D9).
  - A 404 on load or save closes the detail with "This card no longer exists." (D14).
  - Labels: chips sorted by name, no remove control, "No labels" when empty. "Edit labels" opens the stateless label picker from `mob-labels-ui` (popover on tablet/desktop, bottom sheet on phone). The ViewModel loads labels through `LabelSource` on every open, owns search and selection, and applies label changes with Save (D15, D16).
  - Process death keeps the edited title, description and labels (D18).
- **`:feature:cards:domain`**: `CardDetail` model with full labels, the cards repository (load, update, delete) and its error types (D2, D4, D5).
- **`:feature:cards:data`**: a NotConnected stand-in repository that always fails, bound in Koin with a TODO(mob-cards-connect) comment (D3).
- **`:core:domain`**: a multi-line text check for the description, next to the existing name rule.

### Copy

From Figma, unchanged: "Title", "Card title", "Labels", "Edit labels", "No labels", "Description", "Plain text", "Created {date}", "Updated {date}", "Delete", "Cancel", "Save", "Save changes", "Saving…", "Enter a title.", "Couldn't save {displayId}. Check your connection and try again.", "Discard changes?", "Your changes to {displayId} haven't been saved.", "Keep editing", "Discard", "Delete card {displayId}?", "“{title}” will be deleted. This can't be undone.", "Delete card".

Confirmed via the orchestrator: "Use at most 200 characters." / "Use a single line without control characters." (title), "Use at most 10,000 characters." / "Remove control characters." (description), "Couldn't delete {displayId}. Check your connection and try again.", "Couldn't load this card", "Check your connection and try again.", "Try again", "This card no longer exists.", "today", "yesterday" (D10, D13, D14, D17).

Accessibility labels (D19): "Close card", "Edit labels", "Delete card {displayId}", and a chip reads "Label {name}".

## Capabilities

### New Capabilities
- `card-detail`: how the app shows one card on Android and iOS and lets the user edit and delete it: layout per window class, loading and missing-card states, validation, saving, deleting, unsaved changes, the host leave contract, the label field and its picker data, timestamps and restore after process death.

### Modified Capabilities
- (none) `board-view` keeps reporting card taps to the host; opening the detail from there is `mob-cards-connect`. `design-system` keeps its requirements; the picker comes from `mob-labels-ui`.

### Shared-spec requirements

This change implements or depends on:
- cardigan-shared-specs `domain-card`: "Card title", "Card description", "Card display ID", "Display ID is not a card's identity", "Card labels are a set sorted by name", "Card timestamps", "A card stays in one board" (the column is read-only here).
- cardigan-shared-specs `domain-label`: "Label names are unique per user ignoring case" (its case folding sorts the chips), "Label color is a palette name", "Labels are shared across a user's boards", "Deleting a label removes it from cards" (a deleted label drops out of the draft).
- cardigan-shared-specs `text-length`: "Text is normalized before validation", "Length is counted in Unicode code points", "Invalid characters are rejected", "Clients validate with the same rule", "Backend stores and returns normalized text".
- cardigan-shared-specs `api-errors`: "Field errors identify the field and rule", "Other users' data is not found, never forbidden".
- cardigan-shared-specs `api-conventions`: "Deleting a missing resource is not found".

## Impact

- **New code** in `feature/cards/{domain,data,presentation}` (today they hold only build files), a multi-line text check in `:core:domain`, and the cards Koin module loaded from `:composeApp`.
- **Depends on `mob-labels-ui`** (same repo): the stateless label picker in `:core:designsystem`, and the case-folded label order if it replaces `sortedForCard()`. This change is planned on top of it.
- **Hosting**: none yet. `AppNavHost`'s `onCardClick` stays a TODO for `mob-cards-connect`, which also places the detail (route on phone, overlay on wider windows) and refreshes the board after a delete or a 404.
- **Dependencies**: none new.
- **Backend**: no cards endpoints yet (`be-cards`), no OpenAPI snapshot in this repo. The repository follows the shared specs; `mob-cards-connect` maps the real contract.
- **Tests**: ViewModel unit tests with fakes for the cards repository and `LabelSource`, validation and timestamp formatting tests, and `*UiTest`s for the screen and Root + real ViewModel on phone and wide window classes. Run on Android host and the iOS simulator.
