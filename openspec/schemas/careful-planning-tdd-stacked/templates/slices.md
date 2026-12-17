# Slices: <change-id>

**Delivery**: <Single pull request | Stack of N pull requests> — <one-line reason>
**Base branch**: <exact name of the branch the finished change is merged into>

<!-- One section per slice, bottom of the stack first. S1 targets the base
     branch, every later slice targets the slice below it. For a single
     slice, keep only S1 and drop "Why separate" and the Shared files table. -->

## S1 — <title, as it will appear in the pull request>

- **Purpose**: <one sentence: what this pull request does>
- **Why separate**: <foundation others build on | higher blast radius | independently reviewable and too large to combine>
- **Task groups**: <topics of the tasks.md groups this slice owns, e.g. "Setup", "Preferences storage">
- **Delivers**: <`capability` > requirement > scenario, one per line, or "none yet: foundation only">
- **Tests**: <C IDs; A IDs only on the slice with the acceptance-green task>
- **Paths**: <directories or files this slice owns>
- **Ships**: <unreachable until S<n> | behind flag `<name>` | user-visible>
- **Reviewer focus**: <the one question a reviewer should answer, e.g. "Is the migration backward compatible?">
- **Risk**: <low | medium | high> — <why; for high, what a reviewer must check by hand>
- **Rollback**: <how to undo this slice once merged>
- **Estimated size**: <~N changed lines, excluding generated files>

## S2 — <title>

- **Purpose**:
- **Why separate**:
- **Builds on**: S1 — <what it uses from S1>
- **Task groups**:
- **Delivers**:
- **Tests**:
- **Paths**:
- **Ships**:
- **Reviewer focus**:
- **Risk**:
- **Rollback**:
- **Estimated size**:

## Shared files

<!-- Files more than one slice edits. A lower slice never adds an entry
     that only a higher slice needs. -->

| File | S1 adds | S2 adds |
|---|---|---|
| <path, e.g. app/src/main/.../AppModule.kt> | <e.g. repository binding> | <e.g. ViewModel binding> |
