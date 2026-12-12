# Lessons

Patterns that came up in review and how they are enforced now. Written by
/never-again. Check here before adding a rule.

| Date | Pattern | Why | Enforced by | Runs at |
|---|---|---|---|---|
| 2026-12-12 | A class without constructor parameters and without mutable state is an `object` | No reason to create instances of something that holds no state | detekt `ClassCouldBeObject` (cardigan rule set); iOS-only source sets are not covered, they run without type resolution | PRISM turn |
