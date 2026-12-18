# Lessons

Patterns that came up in review and how they are enforced now. Written by
/never-again. Check here before adding a rule.

| Date | Pattern | Why | Enforced by | Runs at |
|---|---|---|---|---|
| 2026-12-12 | A class without constructor parameters and without mutable state is an `object` | No reason to create instances of something that holds no state | detekt `ClassCouldBeObject` (cardigan rule set); iOS-only source sets are not covered, they run without type resolution | PRISM turn |
| 2026-12-18 | `NonCancellable` only for cleanup in a `finally` block; work that must outlive its caller runs in an injected scope | Wrapping business logic in `NonCancellable` hides it from cancellation; it is meant for cleanup only | detekt `NonCancellableOutsideFinally` (cardigan rule set, matches by name, so iOS source sets are covered) and built-in `SuspendFunInFinallySection`, which also flags suspend calls inside a `launch { }` in `finally`: move that launch into a non-suspend function | PRISM turn |
