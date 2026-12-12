# Proposal

## Why

Every mobile connect chunk needs the same base: Kotlin DTOs that match the backend's contract, a configured Ktor client, and errors that carry the backend's `code` and field errors so features can show the right message. Today DTOs don't exist and the safe call helpers map failures by HTTP status only. The backend now commits its OpenAPI snapshot, so chunk `mob-api-client` can build this before `mob-auth-connect` starts.

## What Changes

- **Contract hand-off** (D2, D3): a `syncOpenApiSpec` Gradle task copies the backend snapshot from `cardigan.backend.dir` to a committed `api/openapi.json`. A `checkOpenApiSpec` task fails when the copy differs from the backend snapshot and is skipped without the property; it runs in the PRISM commit gate for changes to `api/openapi.json`, `:core:data` or a feature data module.
- **Generated DTOs** (D4, D5): OpenAPI Generator (`kotlin`, multiplatform, kotlinx.serialization, models only) generates DTOs into the build directory of `:core:data` under a `generated` package, for Android and iOS. Enums, date-times and UUIDs are generated as `String`. Generated code is not committed and is left out of coverage, mutation testing and lint.
- **Error model** (D6, D7, D8): the safe call helpers return a core network error that keeps the existing `DataError.Network` status category and adds the parsed problem details (top-level code, field errors with `min`/`max`) and the `Retry-After` seconds. `:core:domain` gets enums for the top-level and field error codes, each with an `UNKNOWN` fallback. Error bodies that aren't problem details fall back to the status category. The helpers' return type changes; no feature calls them yet (D12).
- **Ktor client** (D9, D10): shared timeouts (15 s connect, 30 s request and socket, overridable per request), no nulls sent for absent optional request fields, problem details read from any error body whatever its content type, and Ktor logging of headers and bodies to Kermit in debug builds only. Adds the OpenAPI Generator Gradle plugin and Kermit to the version catalog (both in the CLAUDE.md stack table).
- **Sample call** (D11): a `MockEngine` integration test calls `GET /users/me` through the real client and helpers and checks success and error mapping. No production data source.
- Base URLs per platform and cleartext HTTP for development are already built and don't change (D13).

## Capabilities

### New Capabilities
- `api-client`: how the mobile app talks to the Cardigan API: keeping its contract copy in step with the backend, how failed calls are reported to features (status category, error codes, field errors, retry delay), request timeouts, and debug-only HTTP logging.

### Modified Capabilities
- (none)

### Shared-spec requirements

This change implements or depends on:
- cardigan-shared-specs `api-errors`: "Errors use problem details", "Error text is for developers only", "Top-level error codes", "Clients handle unknown error codes by status", "Field errors identify the field and rule", "Field error codes", "Limit errors carry the limit".
- cardigan-shared-specs `api-conventions`: "Generated OpenAPI is authoritative for wire shape", "All endpoints use a versioned base path", "Changes within a version are additive", "Unknown fields are ignored", "Null values", "HTTPS only" (release builds; already built).
- cardigan-shared-specs `api-auth-tokens`: "Auth endpoints are rate limited" (`Retry-After` in whole seconds, at least 1; only parsed here, used by `mob-auth-connect`).

Cross-repo follow-up (not blocking): `api-conventions` should state that adding an enum value is an additive change (D5). The web client made the same decision.

## Impact

- `:core:domain`: new error code enums and the core network error type.
- `:core:data`: generator setup, generated DTOs, `HttpClientFactory` (timeouts, JSON, logging), safe call helpers (problem parsing, `Retry-After`), new integration tests.
- `:composeApp`: passes the debug flag to the client for logging.
- `build-logic`: OpenAPI convention (sync, check, generation), generated package added to coverage, mutation, detekt and ktlint exclusions.
- `gradle/libs.versions.toml`: OpenAPI Generator plugin, Kermit.
- `.prism/prism.yml`: new commit gate step `openapi drift`.
- `api/openapi.json`: new committed file.
- No change for users and no change to feature modules.
