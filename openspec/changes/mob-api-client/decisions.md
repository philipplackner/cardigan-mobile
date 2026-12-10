# Decisions: mob-api-client

Confirmed with Philipp Lackner on 2026-12-10 (through the orchestrator session "API Client Foundation OpenSpec proposals"). D14–D17 settled the open questions of the test plan.

**Workflow**: Test-first (careful-planning-tdd) — parsing problem details into errors, the status fallback, unknown codes, Retry-After and the sample call to `GET /users/me` are observable with `MockEngine`. Spec sync, the drift check, code generation and Gradle wiring become `[plain]` tasks.

## Summary

Builds the API client foundation every mobile connect chunk uses. Kotlin DTOs are generated from a committed copy of the backend's OpenAPI snapshot, and a local check catches when that copy falls behind the backend. The Ktor client gets shared timeouts, request JSON settings and debug-only logging through Kermit. Failed calls keep their status-based `DataError.Network` category and also carry the parsed problem details (code, field errors) and `Retry-After`, so feature data modules can map codes to their own error types later. Base URLs and cleartext HTTP for development are already in place and don't change.

## Decisions

### D1 — Workflow
- **Question**: Should this change use the test-first workflow or plain?
- **Decision**: Test-first. Build and codegen wiring are `[plain]` tasks.
- **Alternatives**: Plain.
- **Why**: Error parsing and the sample call have clear `MockEngine` scenarios.
- **Depends on**: —

### D2 — Contract hand-off
- **Question**: How does the backend's spec reach this repo?
- **Decision**: `./gradlew syncOpenApiSpec` copies `<cardigan.backend.dir>/app/src/test/resources/openapi/openapi.json` to `api/openapi.json`, which is committed. It fails with a clear message when the property or the file is missing.
- **Alternatives**: — (already decided in CLAUDE.md)
- **Depends on**: —

### D3 — Drift check
- **Question**: Besides the manual sync, should anything detect that `api/openapi.json` is behind the backend snapshot, and when does it run?
- **Decision**: A `checkOpenApiSpec` task fails when `api/openapi.json` differs from the backend snapshot and is skipped when `cardigan.backend.dir` is missing. It runs in the PRISM commit gate when a commit touches `api/openapi.json`, `:core:data` or any feature data module.
- **Alternatives**: Manual sync only; run on every commit; run only in the push gate.
- **Why**: Catches drift when someone writes code against the contract, without blocking UI-only work.
- **Depends on**: D2

### D4 — Code generation
- **Question**: How are DTOs generated?
- **Decision**: OpenAPI Generator, `kotlin` generator, multiplatform with kotlinx.serialization, models only, into the build directory of `:core:data` under a package with a `generated` segment. Not committed, never edited, left out of coverage, mutation testing and lint. Generation runs before compilation for Android and iOS. Date-time and UUID fields stay `String`; mappers convert them.
- **Alternatives**: — (already decided in CLAUDE.md)
- **Depends on**: D2

### D5 — Enums in generated DTOs
- **Question**: How should generated DTOs handle response enum values the app doesn't know?
- **Decision**: Every enum in the generated DTOs maps to `String`, in requests and responses alike. Mappers own the conversion and the fallback.
- **Alternatives**: Generated enums with no new values in v1; generated enums with an UNKNOWN entry.
- **Why**: Survives new enum values. The generator's type mapping is global, so unlike web (strict request enums), both directions become `String` on mobile.
- **Depends on**: D4

### D6 — How problem details reach features
- **Question**: How should the ProblemDetail `code` and `fieldErrors` travel from the safe call helpers to feature error types?
- **Decision**: The safe call helpers return a core error that keeps the `DataError.Network` status category plus an optional parsed problem (top-level code and field errors with field, code, min, max) and `retryAfter`. `application/problem+json` is parsed once in `:core:data`. Error bodies that aren't valid problem details fall back to status only. Feature data mappers turn known codes into feature errors.
- **Alternatives**: A per-call mapper lambda; status only with features parsing bodies themselves.
- **Depends on**: —

### D7 — Error code representation
- **Question**: How are top-level and field error codes represented in Kotlin?
- **Decision**: Hand-written enums in `:core:domain` for the top-level and field codes listed in shared `api-errors`, each with an `UNKNOWN` fallback.
- **Alternatives**: Raw strings.
- **Depends on**: D6

### D8 — Retry-After
- **Question**: Should the core error carry the `Retry-After` seconds of a 429 now?
- **Decision**: Yes. Parsed in the client; null when missing or not a whole number of seconds.
- **Alternatives**: Leave it to mob-auth-connect.
- **Depends on**: D6

### D9 — Timeouts and JSON
- **Question**: Which HTTP timeouts should the client use?
- **Decision**: Ktor `HttpTimeout` set once in `HttpClientFactory` for both platforms: 15 s connect, 30 s request and socket, overridable per request. JSON keeps ignoring unknown keys and does not send null for absent optional request fields.
- **Alternatives**: Engine defaults (differ per platform).
- **Depends on**: —

### D10 — Debug logging
- **Question**: What does HTTP logging look like in debug builds, and where does it go?
- **Decision**: Ktor `Logging` plugin at level ALL, headers and bodies included, no redaction, installed only in debug builds (`AppBuildInfo.isDebug`). It writes to Kermit through a small logger adapter. Nothing is logged in release. Adds Kermit to the version catalog.
- **Alternatives**: Redacted logs; request line and status only; no logging; Ktor's default logger.
- **Why**: Debug builds are used with test accounts, so redaction isn't needed (user). Kermit matches CLAUDE.md.
- **Depends on**: —

### D11 — Sample protected endpoint
- **Question**: What satisfies "a call to the sample protected endpoint maps success and error responses correctly"?
- **Decision**: A `MockEngine` integration test in `:core:data` calls `GET /users/me` through the real client and helpers with the generated `CurrentUserDto`: 200, 401 `UNAUTHENTICATED`, 500 `INTERNAL_ERROR`, a 5xx without problem details, and an unknown code. No production data source.
- **Alternatives**: A real current-user data source in `:feature:auth:data`; also a manual 401 check against the local backend.
- **Depends on**: D4, D6

### D12 — Compatibility
- **Question**: Is this change breaking?
- **Decision**: Not for users. The helpers' error type changes, but no feature uses the helpers yet.
- **Alternatives**: —
- **Depends on**: D6

### D13 — Base URL and cleartext
- **Question**: Does this change touch base URLs or cleartext HTTP?
- **Decision**: No. Already built: BuildKonfig `BASE_URL` per platform with validation, Android debug network security config, iOS `NSAllowsLocalNetworking`.
- **Alternatives**: —
- **Depends on**: —

### D14 — Acceptance level without UI
- **Question**: What counts as an acceptance test for this change, which has no UI?
- **Decision**: `MockEngine` integration tests in `:core:data` through the real client and helpers; debug-logging tests through `appModules(isDebug)` in `:composeApp`. Also add a permanent rule to `.claude/tdd/project.md`: foundation changes without UI use integration tests as acceptance level.
- **Alternatives**: Exception for this change only.
- **Depends on**: D1

### D15 — Field code matching
- **Question**: Should `FieldErrorCode.fromWire` match exactly and case-sensitively like top-level codes?
- **Decision**: No. Field codes are trimmed and matched ignoring case. Top-level codes stay exact and case-sensitive.
- **Alternatives**: The same exact rule for both.
- **Depends on**: D7

### D16 — Incomplete problem bodies
- **Question**: Does an incomplete problem body still carry its code?
- **Decision**: No. Strict: any missing required problem field, a field error without `field` or `code`, a non-integer `min`/`max` or a null entry in `fieldErrors` gives the status category only.
- **Alternatives**: Lenient, keep what parses.
- **Depends on**: D6

### D17 — Very large Retry-After
- **Question**: What does an absurdly large `Retry-After` do?
- **Decision**: Values above 24 hours (86 400 s) are treated as missing (no delay).
- **Alternatives**: Clamp to 24 hours.
- **Depends on**: D8

## Facts

- Backend snapshot exists: OpenAPI 3.0.1, 18 operations, all paths start with `/api/v1/`, `servers` is `/` — source: `<cardigan.backend.dir>/app/src/test/resources/openapi/openapi.json`
- Errors use schema `Problem` (`type`, `title`, `status`, `detail`, `code`, `fieldErrors`, all required) with `FieldError` (`field`, `code` required; `min`, `max` optional int64), content type `application/problem+json`; codes appear only in response descriptions ("Error codes: …") — source: backend snapshot
- `GET /api/v1/users/me` (`getCurrentUser`, bearerAuth) returns `CurrentUserDto` (`id` uuid, `email`, `createdAt` date-time), 401 `UNAUTHENTICATED`, 500 `INTERNAL_ERROR` — source: backend snapshot
- `LabelDto.color` is an enum of 20 colors — source: backend snapshot
- Top-level codes: VALIDATION_FAILED, MALFORMED_REQUEST, UNAUTHENTICATED, INVALID_CREDENTIALS, INVALID_REFRESH_TOKEN, NOT_FOUND, ROUTE_NOT_FOUND, CONFLICT, PAYLOAD_TOO_LARGE, UNSUPPORTED_MEDIA_TYPE, INVALID_EXPORT_FILE, RATE_LIMITED, INTERNAL_ERROR. Field codes: REQUIRED, TOO_SHORT, TOO_LONG, INVALID_CHARACTER, INVALID_FORMAT, INVALID_VALUE, PASSWORD_TOO_WEAK, ALREADY_USED, OUT_OF_RANGE — source: cardigan-shared-specs `api-errors`
- Unknown codes and non-problem bodies are handled by HTTP status; 5xx are temporary — source: `api-errors` "Clients handle unknown error codes by status"
- Optional request fields are omitted, never sent as null — source: backend `AGENTS.md`, API contract section
- `HttpClientFactory` installs only ContentNegotiation (application/json, ignoreUnknownKeys) and a JSON content type; `responseToResult` maps by status only — source: `core/data/.../networking/`
- `syncOpenApiSpec` and `api/openapi.json` don't exist yet — source: repo search
- Debug flag available as `AppBuildInfo(isDebug)` from `initKoin` — source: `composeApp/.../di/InitKoin.kt`
- Feature error types wrap `DataError.Network` as fallback — source: `BoardErrors.kt`, `LabelErrors.kt`
- PRISM commit gate already lists `api/openapi.json` as a build trigger — source: `.prism/prism.yml`

## Out of scope

- Auth headers, the bearer plugin, token storage and refresh (mob-auth-connect)
- Feature data sources and code-to-feature-error mappers (connect chunks)
- UI for 429, network error and offline states
- A production data source for `GET /users/me`

## Deferred

- Shared `api-conventions` should state that adding an enum value is additive — settle in cardigan-shared-specs (cross-repo, not blocking this change)
