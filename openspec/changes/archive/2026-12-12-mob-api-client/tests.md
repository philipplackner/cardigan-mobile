# Test plan: mob-api-client

<!-- Written by the tdd-test-designer agent from the change's planning
     artifacts only. Every test states where its expected result comes from.
     A test that asserts something no artifact states is a bug in this plan. -->

Notes for the test writer:

- Scope (decisions.md, Workflow line): test-first covers problem parsing, the status fallback, unknown codes, `Retry-After`, the sample `GET /users/me` call and the rest of the client behavior. Spec sync, the drift check, code generation and Gradle wiring are `[plain]` and get no tests here.
- Types under test come from design.md §1 (`ApiErrorCode`, `FieldErrorCode`, `ApiFieldError`, `ApiProblem`, `NetworkError` in `com.plcoding.cardiganapp.core.domain.util`), §2 (`get`/`post`/`patch`/`delete` with `requestTimeout`, internal `parseProblem`, `parseRetryAfter` in `com.plcoding.cardiganapp.core.data.networking`) and §3 (`HttpClientFactory.create(engine, logHttp)`, `CONNECT_TIMEOUT`, `REQUEST_TIMEOUT`, `fun coreDataModule(logHttp: Boolean)`).
- Generated DTOs live in `com.plcoding.cardiganapp.core.data.generated.dto` (design §4). Class and property names follow the schema names in `api/openapi.json`: `CurrentUserDto` (`id`, `email`, `createdAt`), `LabelDto` (`id`, `name`, `color`, `createdAt`, `updatedAt`), `LabelListDto` (`labels`), `CreateLabelRequest` (`name`, `color`), `UpdateLabelRequest` (`name`, `color`, both optional, default `null`), `Problem`, `FieldError`. Enums, UUIDs and date-times are `String` (D4, D5).
- Every `MockEngine` problem body has all six `Problem` fields (`type`, `title`, `status`, `detail`, `code`, `fieldErrors`) unless a test says otherwise, served as `application/problem+json`. Build them with one fixture helper.
- "Integration" tests build the client with `HttpClientFactory.create(MockEngine(...))` and call the public helpers. Assert the whole `Result.Error(NetworkError(...))` with `isEqualTo`, so `problem` and `retryAfter` are always checked too.
- Timeout tests must not wait in real time: run `MockEngine` on the test's dispatcher (`MockEngineConfig.dispatcher`) so `delay` uses virtual time.
- Logging tests swap Kermit's global log writers for a capturing `LogWriter` and restore them in `@AfterTest`.
- Existing tests that move to the new error type (design §6): `SafeCallIntegrationTest`, `PlatformSafeCallAndroidTest`, `NSErrorMappingTest`, `CoreDataModuleIntegrationTest` (now `coreDataModule(logHttp = false)`), `AppModulesTest`. C18 and C19 describe what they must still check.

## Coverage

| Spec > Requirement > Scenario | Tests |
|---|---|
| `api-client` > The contract copy comes from the backend snapshot > Sync with a configured backend | not test-first (Workflow line) |
| `api-client` > The contract copy comes from the backend snapshot > Backend location missing | not test-first (Workflow line) |
| `api-client` > The contract copy comes from the backend snapshot > Snapshot missing | not test-first (Workflow line) |
| `api-client` > The contract copy comes from the backend snapshot > Both platforms build from the copy | not test-first (Workflow line) |
| `api-client` > Drift from the backend snapshot is caught before commit > Backend ahead of the copy | not test-first (Workflow line) |
| `api-client` > Drift from the backend snapshot is caught before commit > Backend checkout on an older revision | not test-first (Workflow line) |
| `api-client` > Drift from the backend snapshot is caught before commit > Copy up to date | not test-first (Workflow line) |
| `api-client` > Drift from the backend snapshot is caught before commit > No backend configured | not test-first (Workflow line) |
| `api-client` > Drift from the backend snapshot is caught before commit > Unrelated commit | not test-first (Workflow line) |
| `api-client` > Failed calls carry the problem details > Validation failure | A01, C06, C15 |
| `api-client` > Failed calls carry the problem details > Conflict with a field | A02 |
| `api-client` > Failed calls carry the problem details > Error without field errors | A03 |
| `api-client` > Failed calls carry the problem details (requirement: `min` and `max` when present, `title`/`detail` not passed on, status category as before) | A01, C05, C07, C11, C12, C18 |
| `api-client` > Unknown codes keep the status category > New top-level code | A04, C02 |
| `api-client` > Unknown codes keep the status category > Top-level code in another case | A20, C02 |
| `api-client` > Unknown codes keep the status category > Field code in another case | A21, C24 |
| `api-client` > Unknown codes keep the status category > New field code | A05, C04 |
| `api-client` > Error bodies that are not problem details fall back to the status > Proxy error page | A06, C08 |
| `api-client` > Error bodies that are not problem details fall back to the status > Truncated problem | A07, C08 |
| `api-client` > Error bodies that are not problem details fall back to the status > Incomplete problem | A22, C08 |
| `api-client` > Error bodies that are not problem details fall back to the status > Broken field error | A23, C08 |
| `api-client` > Error bodies that are not problem details fall back to the status > Null field error | A25, C08 |
| `api-client` > Error bodies that are not problem details fall back to the status > Empty body | A08 |
| `api-client` > Error bodies that are not problem details fall back to the status (requirement: non-integer `min`/`max`; design §2: body bytes that can't be decoded) | C08, C17 |
| `api-client` > Rate-limited failures carry the retry delay > Valid header | A09, C09, C14 |
| `api-client` > Rate-limited failures carry the retry delay > Missing header | A10 |
| `api-client` > Rate-limited failures carry the retry delay > Invalid header | A11, C10 |
| `api-client` > Rate-limited failures carry the retry delay > Delay above 24 hours | A24, C09, C10 |
| `api-client` > Rate-limited failures carry the retry delay > Retry-After on another status | A26, C13 |
| `api-client` > Successful responses tolerate additive contract changes > New response field | A12 |
| `api-client` > Successful responses tolerate additive contract changes > New enum value | A13 |
| `api-client` > Successful responses tolerate additive contract changes > Malformed success body | A14, C16 |
| `api-client` > Absent optional request fields are not sent > Partial update | A15 |
| `api-client` > Requests time out the same on both platforms > Slow server | A16, C19 |
| `api-client` > Requests time out the same on both platforms > Longer limit for one call | A17, C20 |
| `api-client` > Requests time out the same on both platforms > Configured limits | C20 |
| `api-client` > Requests time out the same on both platforms > Server does not accept the connection | A27, C19 |
| `api-client` > HTTP traffic is logged only in debug builds > Debug build | A18, C21, C22 |
| `api-client` > HTTP traffic is logged only in debug builds > Release build | A19, C23 |
| decisions.md D7, D15 / design §1 (`fromWire`, `UNKNOWN` fallback, field codes trimmed and case-insensitive) | C01, C02, C03, C04, C24 |
| decisions.md D16 / design §2 (strict `parseProblem`) | A22, A23, A25, C08 |
| decisions.md D17 / design §2 (`Retry-After` from 1 to 86 400 s) | A24, C09, C10 |
| decisions.md D11 (sample `GET /users/me`: 200, 401, 500, 5xx without problem, unknown code) | A03, A04, A06, A12, A14 |

## Acceptance tests

<!-- Level (decisions.md D14, design.md §6): MockEngine integration tests
     in :core:data commonTest through HttpClientFactory.create and the
     helpers, and the debug-logging tests through appModules(isDebug) in
     :composeApp. They may use the new public types. -->

### A01: A validation failure carries its code and every field error in order
- Source: specs/api-client/spec.md > Failed calls carry the problem details > Validation failure
- Level: integration (`:core:data` commonTest, `MockEngine`; acceptance level per D14)
- Arrange: handler answers 400 with a problem: `code` `VALIDATION_FAILED`, `title` and `detail` set to non-empty text, `fieldErrors` `[{"field":"name","code":"TOO_LONG","max":100},{"field":"key","code":"REQUIRED"}]`.
- Act: `client.post<CreateBoardRequest, BoardDto>("/boards", CreateBoardRequest(key = "CRD", name = "x"))`.
- Expect: `Result.Error(NetworkError(type = BAD_REQUEST, problem = ApiProblem(VALIDATION_FAILED, listOf(ApiFieldError("name", TOO_LONG, max = 100), ApiFieldError("key", REQUIRED))), retryAfter = null))`.
- Must fail when: the helpers still return status only (problem null), field errors are reordered or deduplicated, `max` is dropped, or `min` is filled with a default instead of null.

### A02: A conflict carries the clashing field
- Source: specs/api-client/spec.md > Failed calls carry the problem details > Conflict with a field
- Level: integration
- Arrange: handler answers 409 with problem `CONFLICT`, `fieldErrors` `[{"field":"key","code":"ALREADY_USED"}]`.
- Act: `client.post<CreateBoardRequest, BoardDto>("/boards", ...)`.
- Expect: `Result.Error(NetworkError(CONFLICT, ApiProblem(ApiErrorCode.CONFLICT, listOf(ApiFieldError("key", ALREADY_USED)))))`.
- Must fail when: problem parsing only runs for 400, or `ALREADY_USED` maps to `UNKNOWN`.

### A03: Problems with empty field errors keep their code (404, and the sample call's 401 and 500)
- Source: specs/api-client/spec.md > Failed calls carry the problem details > Error without field errors; decisions.md D11
- Level: integration, parameterized
- Arrange / Act / Expect, one row each:
  - 404 problem `NOT_FOUND`, `fieldErrors: []`, `get<BoardDto>("/boards/<uuid>")` → `NetworkError(NOT_FOUND, ApiProblem(ApiErrorCode.NOT_FOUND, emptyList()))`.
  - 401 problem `UNAUTHENTICATED`, `fieldErrors: []`, `get<CurrentUserDto>("/users/me")` → `NetworkError(UNAUTHORIZED, ApiProblem(UNAUTHENTICATED, emptyList()))`.
  - 500 problem `INTERNAL_ERROR`, `fieldErrors: []`, `get<CurrentUserDto>("/users/me")` → `NetworkError(SERVER_ERROR, ApiProblem(INTERNAL_ERROR, emptyList()))`.
- Must fail when: an empty `fieldErrors` array makes the problem null, or 5xx bodies are not parsed.

### A04: An unknown top-level code keeps the conflict category and the rest of the problem
- Source: specs/api-client/spec.md > Unknown codes keep the status category > New top-level code; decisions.md D11 (unknown code on the sample call)
- Level: integration
- Arrange: handler answers 409 with problem `code` `BOARD_ARCHIVED`, `fieldErrors` `[{"field":"key","code":"ALREADY_USED"}]`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(CONFLICT, ApiProblem(ApiErrorCode.UNKNOWN, listOf(ApiFieldError("key", ALREADY_USED)))))`.
- Must fail when: an unknown code makes the whole problem null, the result becomes `SERIALIZATION` or `UNKNOWN` type, or `fromWire` throws.

### A05: An unknown field code is reported as unknown on its field
- Source: specs/api-client/spec.md > Unknown codes keep the status category > New field code
- Level: integration
- Arrange: handler answers 400 with problem `VALIDATION_FAILED`, `fieldErrors` `[{"field":"name","code":"NO_EMOJI"}]`.
- Act: `client.patch<UpdateLabelRequest, LabelDto>("/labels/<uuid>", UpdateLabelRequest(name = "x"))`.
- Expect: `Result.Error(NetworkError(BAD_REQUEST, ApiProblem(VALIDATION_FAILED, listOf(ApiFieldError("name", FieldErrorCode.UNKNOWN)))))`.
- Must fail when: the field error is dropped, or the whole problem becomes null because one field code is unknown.

### A06: A proxy HTML page falls back to the server-error category
- Source: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status > Proxy error page; decisions.md D11 (5xx without problem details)
- Level: integration
- Arrange: handler answers 502 with `text/html` body `<html><body>Bad Gateway</body></html>`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERVER_ERROR))` (problem null, retryAfter null).
- Must fail when: an unparseable error body becomes `SERIALIZATION`, or the exception from parsing escapes.

### A07: A truncated problem+json body falls back to the server-error category
- Source: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status > Truncated problem
- Level: integration
- Arrange: handler answers 500, `Content-Type: application/problem+json`, body `{"type":"about:blank","title":"Internal","status":500,"code":"INTER`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERVER_ERROR))`.
- Must fail when: the problem+json content type makes the client decode strictly and report `SERIALIZATION`, or a partial problem is returned.

### A08: A 401 without a body is unauthorized with no problem
- Source: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status > Empty body
- Level: integration
- Arrange: handler answers 401 with empty content.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(UNAUTHORIZED))`.
- Must fail when: an empty body is treated as a decoding failure (`SERIALIZATION`).

### A09: A 429 with a valid Retry-After carries the delay
- Source: specs/api-client/spec.md > Rate-limited failures carry the retry delay > Valid header
- Level: integration
- Arrange: handler answers 429 with problem `RATE_LIMITED`, `fieldErrors: []`, header `Retry-After: 30`.
- Act: `client.post<LoginFixture, Unit>("/auth/login", fixture)` (a `@Serializable` test body; the route is not significant).
- Expect: `Result.Error(NetworkError(TOO_MANY_REQUESTS, ApiProblem(RATE_LIMITED, emptyList()), retryAfter = 30.seconds))`.
- Must fail when: `Retry-After` is ignored, read as milliseconds, or read from the problem body.

### A10: A 429 without Retry-After has no delay
- Source: specs/api-client/spec.md > Rate-limited failures carry the retry delay > Missing header
- Level: integration
- Arrange: as A09 without the header.
- Act: same call.
- Expect: `Result.Error(NetworkError(TOO_MANY_REQUESTS, ApiProblem(RATE_LIMITED, emptyList()), retryAfter = null))`.
- Must fail when: a missing header gives a default delay (for example 0 s or 60 s).

### A11: A 429 with an unusable Retry-After has no delay
- Source: specs/api-client/spec.md > Rate-limited failures carry the retry delay > Invalid header
- Level: integration, parameterized over `0`, `-5`, `1.5`, `Wed, 21 Oct 2026 07:28:00 GMT`
- Arrange: as A09 with `Retry-After` set to the row's value.
- Act: same call.
- Expect: `retryAfter` is null and the rest equals A10's expectation.
- Must fail when: `0` becomes `Duration.ZERO`, `-5` becomes a negative duration, `1.5` is truncated to 1 s, or the HTTP date is turned into a delay.

### A12: The sample call succeeds when the response has an unknown field
- Source: specs/api-client/spec.md > Successful responses tolerate additive contract changes > New response field; decisions.md D11 (200)
- Level: integration
- Arrange: handler answers 200 `application/json` with `{"id":"3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43","email":"ann@example.com","createdAt":"2026-11-04T09:15:30.123Z","displayName":"Ann"}`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Success(CurrentUserDto(id = "3f2b8c1e-...", email = "ann@example.com", createdAt = "2026-11-04T09:15:30.123Z"))`, and the engine saw exactly one `GET` to `${BuildKonfig.BASE_URL}/users/me`.
- Must fail when: the new `Json` drops `ignoreUnknownKeys` (decoding fails), or `createdAt`/`id` are changed on the way.

### A13: A label with an unknown color reaches the data layer unchanged
- Source: specs/api-client/spec.md > Successful responses tolerate additive contract changes > New enum value; decisions.md D5
- Level: integration
- Arrange: handler answers 200 with a `LabelListDto` body holding two labels, one with `"color":"AMBER"` and one with `"color":"ULTRAVIOLET"`.
- Act: `client.get<LabelListDto>("/labels")`.
- Expect: `Success`; `labels.map { it.color }` equals `listOf("AMBER", "ULTRAVIOLET")`.
- Must fail when: `color` is generated as an enum (decoding fails on `ULTRAVIOLET`), or an unknown value is replaced by a fallback.

### A14: A success body missing a required field is a decoding failure
- Source: specs/api-client/spec.md > Successful responses tolerate additive contract changes > Malformed success body; design.md §2 ("Decoding failures of a 2xx body stay SERIALIZATION")
- Level: integration
- Arrange: handler answers 200 with A12's body without `email`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERIALIZATION))`.
- Must fail when: `explicitNulls = false` or a generator setting lets the required `email` default (to null or empty), so the call succeeds.

### A15: A partial update sends only the field that was set
- Source: specs/api-client/spec.md > Absent optional request fields are not sent > Partial update
- Level: integration
- Arrange: handler records the request body and answers 200 with a valid `LabelDto`.
- Act: `client.patch<UpdateLabelRequest, LabelDto>("/labels/<uuid>", UpdateLabelRequest(name = "Bug"))`.
- Expect: the recorded body parses to the JSON object `{"name":"Bug"}` with exactly one key; the text does not contain `color` or `null`.
- Must fail when: the client `Json` sets `encodeDefaults = true` without `explicitNulls = false` (body is `{"name":"Bug","color":null}`).

### A16: A response that takes longer than 30 seconds times out
- Source: specs/api-client/spec.md > Requests time out the same on both platforms > Slow server
- Level: integration (runs on Android host and iOS simulator)
- Arrange: handler `delay(31.seconds)` then answers 200 with A12's body; engine on the test dispatcher.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(REQUEST_TIMEOUT))`.
- Must fail when: `HttpTimeout` is not installed (the call succeeds after 31 s), or the timeout exception maps to `UNKNOWN`.

### A17: One call can set a longer limit
- Source: specs/api-client/spec.md > Requests time out the same on both platforms > Longer limit for one call
- Level: integration
- Arrange: handler `delay(45.seconds)` then answers 200 with A12's body; engine on the test dispatcher.
- Act: `client.get<CurrentUserDto>("/users/me", requestTimeout = 120.seconds)`.
- Expect: `Result.Success(...)` with A12's values.
- Must fail when: `requestTimeout` is ignored and the call times out at 30 s.

### A18: A debug build logs request and response
- Source: specs/api-client/spec.md > HTTP traffic is logged only in debug builds > Debug build; design.md §3 (Koin), §6
- Level: integration (`:composeApp` commonTest, `AppModulesTest` or a sibling)
- Arrange: `koinApplication { modules(appModules(isDebug = true) + module { single<HttpClientEngine> { mockEngine } }) }`; capturing Kermit `LogWriter` (Kermit is on `:composeApp` commonTest, design §3); handler answers 201 with header `X-Request-Id: req-7f3a` and a body `{"id":"<uuid>","name":"Bug","color":"AMBER"}`. Generated DTOs stay in the data layer, so the test uses its own `@Serializable` fixtures (`LabelFixture(name, color)` for the request, `LabelResponseFixture(id, name, color)` for the response).
- Act: the Koin `HttpClient` calls `post<LabelFixture, LabelResponseFixture>("/labels", LabelFixture(name = "Bug", color = "AMBER"))`.
- Expect: the captured messages together contain `POST`, `constructRoute("/labels")`, a request header line with `Content-Type` and `application/json`, the request body text `"color":"AMBER"`, `201`, `X-Request-Id` with `req-7f3a`, and the response body's `id`; and `pluginOrNull(Logging)` on the Koin `HttpClient` is not null.
- Must fail when: `appModules` does not pass `isDebug` to `coreDataModule`, logging is installed at a level below ALL (no bodies or headers), or the logger is Ktor's default instead of Kermit.

### A19: A release build logs nothing about HTTP
- Source: specs/api-client/spec.md > HTTP traffic is logged only in debug builds > Release build
- Level: integration (`:composeApp` commonTest)
- Arrange: as A18 with `appModules(isDebug = false)`.
- Act: same call.
- Expect: no captured message contains `/labels`, `AMBER`, `req-7f3a` or the response `id`, no entry has the tag `HTTP`, and the Koin `HttpClient` has no `Logging` plugin (`pluginOrNull(Logging)` is null).
- Must fail when: logging is installed regardless of the flag (including at `LogLevel.NONE` or with Ktor's default logger, which writes to stdout and not to Kermit), or `appModules` passes `true` to `coreDataModule`.

### A20: A top-level code in another case is unknown
- Source: specs/api-client/spec.md > Unknown codes keep the status category > Top-level code in another case; decisions.md D15
- Level: integration
- Arrange: handler answers 404 with a problem whose `code` is `not_found`, `fieldErrors: []`.
- Act: `client.get<BoardDto>("/boards/<uuid>")`.
- Expect: `Result.Error(NetworkError(NOT_FOUND, ApiProblem(ApiErrorCode.UNKNOWN, emptyList())))`.
- Must fail when: `ApiErrorCode.fromWire` reuses the field-code rule (ignore case, trim) and returns `NOT_FOUND`.

### A21: A field code in another case with surrounding spaces is recognized
- Source: specs/api-client/spec.md > Unknown codes keep the status category > Field code in another case; decisions.md D15
- Level: integration
- Arrange: handler answers 400 with problem `VALIDATION_FAILED`, `fieldErrors` `[{"field":"name","code":" required "}]`.
- Act: `client.patch<UpdateLabelRequest, LabelDto>("/labels/<uuid>", UpdateLabelRequest(name = ""))`.
- Expect: `Result.Error(NetworkError(BAD_REQUEST, ApiProblem(VALIDATION_FAILED, listOf(ApiFieldError("name", FieldErrorCode.REQUIRED)))))`.
- Must fail when: `FieldErrorCode.fromWire` matches exactly (gives `UNKNOWN`), or it ignores case but does not trim.

### A22: A problem without `title` falls back to the conflict category
- Source: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status > Incomplete problem; decisions.md D16
- Level: integration
- Arrange: handler answers 409 `application/problem+json` with `{"type":"about:blank","status":409,"detail":"Key used","code":"CONFLICT","fieldErrors":[{"field":"key","code":"ALREADY_USED"}]}` (no `title`).
- Act: `client.post<CreateBoardRequest, BoardDto>("/boards", ...)`.
- Expect: `Result.Error(NetworkError(CONFLICT))` (problem null), not `SERIALIZATION`.
- Must fail when: the parser is lenient and returns `ApiProblem(CONFLICT, ...)`, or the decoding failure is reported as `SERIALIZATION`.

### A23: A field error without `field` drops the whole problem
- Source: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status > Broken field error; decisions.md D16
- Level: integration
- Arrange: handler answers 400 with an otherwise complete problem `VALIDATION_FAILED` whose only field error is `{"code":"REQUIRED"}`.
- Act: `client.post<CreateBoardRequest, BoardDto>("/boards", ...)`.
- Expect: `Result.Error(NetworkError(BAD_REQUEST))` (problem null).
- Must fail when: the broken entry is skipped and `ApiProblem(VALIDATION_FAILED, emptyList())` is returned, or `field` defaults to `""`.

### A24: A Retry-After above 24 hours gives no delay
- Source: specs/api-client/spec.md > Rate-limited failures carry the retry delay > Delay above 24 hours; decisions.md D17
- Level: integration
- Arrange: as A09 with `Retry-After: 86401`.
- Act: same call as A09.
- Expect: `Result.Error(NetworkError(TOO_MANY_REQUESTS, ApiProblem(RATE_LIMITED, emptyList()), retryAfter = null))`.
- Must fail when: the value is clamped to 24 hours or passed through as 86 401 s.

### A25: A null field error drops the whole problem
- Source: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status > Null field error; decisions.md D16
- Level: integration
- Arrange: handler answers 400 with an otherwise complete problem `VALIDATION_FAILED` whose `fieldErrors` is `[null]`.
- Act: `client.post<CreateBoardRequest, BoardDto>("/boards", ...)`.
- Expect: `Result.Error(NetworkError(BAD_REQUEST))` (problem null).
- Must fail when: null entries are filtered out and `ApiProblem(VALIDATION_FAILED, emptyList())` is returned, or the decoding failure is reported as `SERIALIZATION`.

### A26: Retry-After on a status other than 429 gives no delay
- Source: specs/api-client/spec.md > Rate-limited failures carry the retry delay > Retry-After on another status
- Level: integration
- Arrange: handler answers 503 with problem `INTERNAL_ERROR`, `fieldErrors: []`, header `Retry-After: 30`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERVICE_UNAVAILABLE, ApiProblem(INTERNAL_ERROR, emptyList()), retryAfter = null))`.
- Must fail when: the header is parsed for every status, and the result carries `30.seconds`.

### A27: A connect or socket timeout from the engine is reported as a timeout
- Source: specs/api-client/spec.md > Requests time out the same on both platforms > Server does not accept the connection; design.md §2 (timeout rule)
- Level: integration, parameterized (commonTest, runs on Android host and iOS simulator)
- Arrange: handler throws Ktor's `io.ktor.client.network.sockets.ConnectTimeoutException("connect", null)`; second row: Ktor's `io.ktor.client.network.sockets.SocketTimeoutException("read", null)`.
- Act: `client.get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(REQUEST_TIMEOUT))` for both rows.
- Must fail when: on Android the `ConnectException -> NO_INTERNET` branch catches `ConnectTimeoutException` first (it extends `java.net.ConnectException` there), or on iOS `SocketTimeoutException` falls through to `UNKNOWN`.

## Component tests

### C01: `ApiErrorCode.fromWire` maps every listed code to its constant
- Source: design.md §1 (`ApiErrorCode`); decisions.md Facts (top-level codes from shared `api-errors`)
- Level: unit (`:core:domain` commonTest)
- Unit under test: `ApiErrorCode.fromWire(code: String)`
- Technique: equivalence class (one row per listed code)
- Arrange: the 13 wire strings `VALIDATION_FAILED` … `INTERNAL_ERROR` from the Facts list, written as literals (not `entries.map { it.name }`).
- Act: `fromWire` on each.
- Expect: the constant of the same name; also `ApiErrorCode.entries` has exactly those 13 plus `UNKNOWN`.
- Must fail when: a code is missing or misspelled (for example `INVALID_REFRESH_TOKEN` absent, so it maps to `UNKNOWN`).

### C02: `ApiErrorCode.fromWire` matches exactly and returns `UNKNOWN` for anything else
- Source: design.md §1 (KDoc: "Exact, case-sensitive match on the constant name; anything else is UNKNOWN")
- Level: unit
- Unit under test: `ApiErrorCode.fromWire`
- Technique: break vectors: case folding, whitespace, zero-width and homoglyph characters, empty input, codes of the other enum
- Arrange: `""`, `"conflict"`, `"Conflict"`, `" CONFLICT"`, `"CONFLICT "`, `"CONFLICT​"`, `"СONFLICT"` (Cyrillic С), `"NOT FOUND"`, `"REQUIRED"` (a field code), `"😀"`.
- Act: `fromWire` on each.
- Expect: `ApiErrorCode.UNKNOWN` for every row, no exception.
- Must fail when: matching uses `ignoreCase` or `trim()`, uses `valueOf` (throws), or shares one lookup with `FieldErrorCode`.

### C03: `FieldErrorCode.fromWire` maps every listed code to its constant
- Source: design.md §1 (`FieldErrorCode`); decisions.md Facts (field codes)
- Level: unit (`:core:domain` commonTest)
- Unit under test: `FieldErrorCode.fromWire(code: String)`
- Technique: equivalence class
- Arrange: the 9 literals `REQUIRED` … `OUT_OF_RANGE`.
- Act: `fromWire` on each.
- Expect: the constant of the same name; `entries` has exactly those 9 plus `UNKNOWN`.
- Must fail when: a field code is missing (for example `PASSWORD_TOO_WEAK` maps to `UNKNOWN`).

### C04: `FieldErrorCode.fromWire` returns `UNKNOWN` for codes it does not list
- Source: design.md §1 (`FieldErrorCode` KDoc: "anything else is UNKNOWN"); decisions.md D7, D15
- Level: unit
- Unit under test: `FieldErrorCode.fromWire`
- Technique: equivalence class, break vectors (empty and whitespace-only input, codes of the other enum, inner whitespace, emoji)
- Arrange: `""`, `"   "`, `"NO_EMOJI"`, `"VALIDATION_FAILED"` (a top-level code), `"RE QUIRED"`, `"REQUIRED_"`, `"😀"`.
- Act: `fromWire` on each.
- Expect: `FieldErrorCode.UNKNOWN`, no exception.
- Must fail when: `valueOf` is used (throws), the lookup accepts top-level codes, all whitespace is stripped instead of trimming the ends, or matching uses `startsWith`/`contains`.

### C05: `parseProblem` passes field limits through unchanged as int64
- Source: design.md §1 ("Field limits are Long because the spec types min/max as int64"), §2 ("Field min/max pass through unchanged"); spec Failed calls carry the problem details (requirement text: `min` and `max` when present)
- Level: unit (`:core:data` commonTest)
- Unit under test: `parseProblem(body: String)`
- Technique: boundary values (0, negative, above `Int.MAX_VALUE`), absent vs present
- Arrange: problem `VALIDATION_FAILED` with `fieldErrors` `[{"field":"position","code":"OUT_OF_RANGE","min":0,"max":2},{"field":"size","code":"TOO_LONG","max":4294967296},{"field":"offset","code":"OUT_OF_RANGE","min":-1,"max":9223372036854775807},{"field":"name","code":"REQUIRED"}]`.
- Act: `parseProblem(body)`.
- Expect: `ApiProblem(VALIDATION_FAILED, listOf(ApiFieldError("position", OUT_OF_RANGE, 0, 2), ApiFieldError("size", TOO_LONG, null, 4294967296), ApiFieldError("offset", OUT_OF_RANGE, -1, Long.MAX_VALUE), ApiFieldError("name", REQUIRED, null, null)))`.
- Must fail when: limits are decoded as `Int` (overflow fails the whole parse), `0` is treated as absent, or absent limits become `0`.

### C06: `parseProblem` keeps every field error as sent, in order, including duplicates
- Source: specs/api-client/spec.md > Failed calls carry the problem details (requirement: "every field error with its field"; scenario: "in response order"); design.md §1 (`field`: "JSON path as sent")
- Level: unit
- Unit under test: `parseProblem`
- Technique: ordering and duplicates; break vectors: nested and array paths, non-ASCII field names
- Arrange: `fieldErrors` in this order: `labelIds[2]` `INVALID_FORMAT`; `columns[0].name` `TOO_LONG` (max 100); `name` `REQUIRED`; `name` `INVALID_CHARACTER`; `名前` `REQUIRED`.
- Act: `parseProblem(body)`.
- Expect: five `ApiFieldError`s with exactly those fields and codes in that order.
- Must fail when: errors are grouped or deduplicated by field (`associateBy`), sorted, or the field path is normalized (brackets or dots rewritten, non-ASCII escaped).

### C07: `parseProblem` ignores problem fields it does not know
- Source: shared `api-conventions` > Unknown fields are ignored; design.md §2 ("decodes the generated Problem DTO with the client's Json")
- Level: unit
- Unit under test: `parseProblem`
- Technique: equivalence class (additive change)
- Arrange: a valid `NOT_FOUND` problem plus `"instance":"/api/v1/boards/x"`, `"traceId":"abc"`, and a field error with an extra `"hint":"x"`.
- Act: `parseProblem(body)`.
- Expect: `ApiProblem(NOT_FOUND, listOf(ApiFieldError(...)))` with the listed field error, not null.
- Must fail when: `parseProblem` uses a default `Json` without `ignoreUnknownKeys`, so the body is reported as not a problem.

### C08: `parseProblem` returns null for bodies that are not readable problem details
- Source: design.md §2 (`parseProblem` strict rule); decisions.md D16; spec Error bodies that are not problem details fall back to the status (Incomplete problem, Broken field error)
- Level: unit, parameterized
- Unit under test: `parseProblem`
- Technique: equivalence classes and break vectors (empty, JSON of the wrong shape, wrong types, null for required fields, incomplete field errors, nulls inside a list, HTML, truncation)
- Arrange: `""`, `"   "`, `"null"`, `"[]"`, `"\"text\""`, `<html><body>Bad Gateway</body></html>`, a truncated problem; then an otherwise valid problem (`code` `VALIDATION_FAILED`) changed in exactly one way per row:
  - each of `type`, `title`, `status`, `detail`, `code`, `fieldErrors` missing (six rows),
  - each of those six set to `null` (six rows),
  - `"code":409`, `"fieldErrors":{}`,
  - a field error without `field`, a field error without `code`,
  - `"max":"100"`, `"max":1.5`, `"min":true`, `"status":"409"`,
  - `"fieldErrors":[null]`, and `"fieldErrors":[{"field":"name","code":"REQUIRED"},null]`.
- Act: `parseProblem(body)` for each.
- Expect: `null` for every row, no exception.
- Must fail when: the parser is lenient (keeps the code when `title` or `detail` is missing), a missing `code` becomes `ApiErrorCode.UNKNOWN` with a problem, a missing `fieldErrors` becomes an empty list, broken or null field error entries are skipped instead of rejecting the body, `"100"` or `"409"` is accepted because the generated DTO is decoded without the JSON type check of design §2 (kotlinx.serialization accepts quoted numbers even when not lenient), or any decoding exception escapes.

### C09: `parseRetryAfter` accepts positive whole seconds
- Source: design.md §2 (`parseRetryAfter` rule: "ASCII digits without sign, value from 1 to 86 400"); decisions.md D8, D17; spec Rate-limited failures carry the retry delay
- Level: unit (`:core:data` commonTest)
- Unit under test: `parseRetryAfter(value: String?)`
- Technique: boundary values (lowest and highest valid value), leading zeros
- Arrange: `"1"`, `"30"`, `"007"`, `"86399"`, `"86400"`.
- Act: `parseRetryAfter` on each.
- Expect: `1.seconds`, `30.seconds`, `7.seconds`, `86399.seconds`, `86400.seconds` (24 hours).
- Must fail when: the lower bound is `> 1`, the upper bound is exclusive (`< 86400`), values are read as milliseconds, or leading zeros are rejected.

### C10: `parseRetryAfter` rejects everything that is not a positive ASCII whole number
- Source: design.md §2 (`"0"`, `"-5"`, `"1.5"`, `" 30"`, HTTP dates, values above 86 400 and `Long` overflow → null; ASCII digits only, no sign); decisions.md D17; spec Rate-limited failures carry the retry delay
- Level: unit, parameterized
- Unit under test: `parseRetryAfter`
- Technique: boundary (0 one below the minimum, 86 401 one above the maximum), break vectors: sign, decimals and exponent, whitespace, non-ASCII digits, numeric overflow, HTTP date, null and empty
- Arrange: `null`, `""`, `"0"`, `"00"`, `"-5"`, `"+5"`, `"1.5"`, `"1e3"`, `" 30"`, `"30 "`, `"3 0"`, `"٣٠"` (Arabic-Indic digits), `"３０"` (fullwidth digits), `"Wed, 21 Oct 2026 07:28:00 GMT"`, `"86401"`, `"086401"`, `"9223372036854775807"`, `"9223372036854775808"`, `"99999999999999999999"`.
- Act: `parseRetryAfter` on each.
- Expect: `null` for every row, no exception.
- Must fail when: the parser uses `toLongOrNull()` alone (accepts `"+5"` and, on JVM, Unicode digits), trims input, clamps values above 24 hours to 86 400 s instead of dropping them, returns `Duration.INFINITE` for `Long.MAX_VALUE`, or lets overflow throw.

### C11: The problem is parsed whatever the Content-Type header says
- Source: design.md §2 (`toNetworkError`: problem "from parseProblem(bodyAsText()) regardless of the Content-Type header")
- Level: integration (`:core:data` commonTest, `MockEngine`)
- Unit under test: `HttpClient.get` → `toNetworkError`
- Technique: equivalence classes of the content type
- Arrange: a valid 404 `NOT_FOUND` problem served as `application/json`, as `text/plain`, and with no `Content-Type` header.
- Act: `get<CurrentUserDto>("/users/me")` for each.
- Expect: `Result.Error(NetworkError(NOT_FOUND, ApiProblem(ApiErrorCode.NOT_FOUND, emptyList())))` in all three cases.
- Must fail when: parsing is gated on `application/problem+json`.

### C12: The category comes from the HTTP status, not from the problem body
- Source: design.md §2 (`type` "from the existing HttpStatusCode.toNetworkError()"); spec Unknown codes keep the status category (requirement: status category and all other parts kept)
- Level: integration
- Unit under test: `HttpClient.get` → `toNetworkError`
- Technique: decision table (HTTP status vs body `status`/`code` disagree)
- Arrange: HTTP 409 with a problem whose `status` is 400 and `code` is `VALIDATION_FAILED`, `fieldErrors: []`.
- Act: `get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(CONFLICT, ApiProblem(VALIDATION_FAILED, emptyList())))`.
- Must fail when: the type is derived from the body's `status` or from the code (BAD_REQUEST), or the code is rewritten to match the status.

### C13: Retry-After is ignored on statuses other than 429
- Source: design.md §1 (`retryAfter`: "only for 429"), §2 ("retryAfter only for 429")
- Level: integration
- Unit under test: `HttpClient.get` → `toNetworkError`
- Technique: equivalence class (non-429 status with a valid header)
- Arrange: 503 with problem `INTERNAL_ERROR`, `fieldErrors: []`, header `Retry-After: 30`.
- Act: `get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERVICE_UNAVAILABLE, ApiProblem(INTERNAL_ERROR, emptyList()), retryAfter = null))`.
- Must fail when: the header is parsed for every status.

### C14: A 429 keeps its delay when the body is not problem details
- Source: design.md §2 (`problem` and `retryAfter` filled independently; parsing failures give `problem = null`); spec Rate-limited failures carry the retry delay
- Level: integration
- Unit under test: `HttpClient.post` → `toNetworkError`
- Technique: decision table (problem unreadable × header valid)
- Arrange: 429, `text/plain` body `Too Many Requests`, header `Retry-After: 30`.
- Act: `post<LoginFixture, Unit>("/auth/login", fixture)`.
- Expect: `Result.Error(NetworkError(TOO_MANY_REQUESTS, problem = null, retryAfter = 30.seconds))`.
- Must fail when: `retryAfter` is only read after a successful problem parse.

### C15: post, patch and delete failures carry the problem too
- Source: design.md §2 (all helpers return `Result<_, NetworkError>`); design.md §6 ("error mapping through get/post")
- Level: integration, parameterized over the three helpers
- Unit under test: `HttpClient.post`, `HttpClient.patch`, `HttpClient.delete`
- Technique: equivalence class per entry point
- Arrange: each call answered with 409 problem `CONFLICT`, `fieldErrors` `[{"field":"key","code":"ALREADY_USED"}]`.
- Act: `post<CreateBoardRequest, BoardDto>("/boards", ...)`, `patch<UpdateBoardRequest, BoardDto>("/boards/<uuid>", ...)`, `delete<Unit>("/boards/<uuid>")`.
- Expect: each returns `Result.Error(NetworkError(CONFLICT, ApiProblem(ApiErrorCode.CONFLICT, listOf(ApiFieldError("key", ALREADY_USED)))))`.
- Must fail when: one helper bypasses `safeCall`/`responseToResult` and maps by status only.

### C16: A 2xx body shaped like a problem is still a decoding failure
- Source: design.md §2 ("Decoding failures of a 2xx body stay SERIALIZATION"; `toNetworkError` reads non-2xx responses)
- Level: integration
- Unit under test: `HttpClient.get` → `responseToResult`
- Technique: equivalence class (wrong success body that is valid problem JSON)
- Arrange: 200 `application/json` with a valid `NOT_FOUND` problem body.
- Act: `get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERIALIZATION))` with no problem.
- Must fail when: every decoding failure falls back to `parseProblem`, giving a problem on a 200.

### C17: An error body that can't be decoded as text gives the status category, not a decoding failure
- Source: design.md §2 (`toNetworkError` "Never throws except CancellationException" for a received body; "Reading or parsing failures give problem = null, never SERIALIZATION")
- Level: integration
- Unit under test: `HttpClient.get` → `toNetworkError`
- Technique: break vector: undecodable bytes (invalid UTF-8)
- Arrange: handler answers 500, `Content-Type: application/problem+json`, with the bytes `byteArrayOf(0xC3.toByte(), 0x28)`.
- Act: `get<CurrentUserDto>("/users/me")`.
- Expect: `Result.Error(NetworkError(SERVER_ERROR))` (problem null), no exception.
- Must fail when: a decoding exception from `bodyAsText`/`parseProblem` escapes `toNetworkError` and becomes `UNKNOWN` or `SERIALIZATION`.

### C18: The status category table is unchanged (migrated)
- Source: specs/api-client/spec.md > Failed calls carry the problem details ("the HTTP status category as before"); design.md §6 (existing `SafeCallIntegrationTest` moves to the new type)
- Level: integration (update the three status tests in `SafeCallIntegrationTest`)
- Unit under test: `HttpClient.get` → `toNetworkError`
- Technique: equivalence classes per status
- Arrange: empty-body responses for 400, 401, 403, 404, 408, 409, 413, 415, 422, 429, 500, 503, 502, 504, 418, 451.
- Act: `get<ItemFixture>("/items")` for each.
- Expect: `Result.Error(NetworkError(<the existing mapping>))` with `problem` and `retryAfter` null: 400 BAD_REQUEST, 401 UNAUTHORIZED, 403 FORBIDDEN, 404 NOT_FOUND, 408 REQUEST_TIMEOUT, 409 CONFLICT, 413 PAYLOAD_TOO_LARGE, 415 UNSUPPORTED_MEDIA_TYPE, 422 UNPROCESSABLE_ENTITY, 429 TOO_MANY_REQUESTS, 500 SERVER_ERROR, 503 SERVICE_UNAVAILABLE, 502 and 504 SERVER_ERROR, 418 and 451 UNKNOWN.
- Must fail when: the new `toNetworkError` changes a status mapping (for example sends 422 to BAD_REQUEST).

### C19: Exceptions still map to their category, now as `NetworkError` without a problem (migrated)
- Source: design.md §2 ("Exceptions keep their current mapping and become NetworkError(type) with no problem"; timeout rule), §6
- Level: integration (update `SafeCallIntegrationTest`, `PlatformSafeCallAndroidTest` in androidHostTest, `NSErrorMappingTest` in iosTest)
- Unit under test: `safeCall` / `platformSafeCall`
- Technique: collaborator failures; class hierarchy (Ktor's `ConnectTimeoutException` is a `java.net.ConnectException` on Android)
- Arrange: engine throws `HttpRequestTimeoutException`, `IllegalStateException`, `CancellationException`, plus the platform exceptions the existing platform tests use. New platform rows: `ConnectTimeoutException("connect", null)` in `PlatformSafeCallAndroidTest`, and Ktor's `SocketTimeoutException("read", null)` in `NSErrorMappingTest` (the exception the Darwin engine throws for `NSURLErrorTimedOut`).
- Act: `get<ItemFixture>("/items")`, or `platformSafeCall` directly in the platform tests.
- Expect: `NetworkError(REQUEST_TIMEOUT)`, `NetworkError(UNKNOWN)`, cancellation rethrown, each existing platform case `NetworkError(<its existing type>)`, and both new platform rows `NetworkError(REQUEST_TIMEOUT)`; a plain `java.net.ConnectException` still gives `NetworkError(NO_INTERNET)`.
- Must fail when: exceptions are wrapped with a problem or retry delay, cancellation is swallowed by the new error path, the `ConnectException` branch catches `ConnectTimeoutException` first, or Ktor's `SocketTimeoutException` on iOS falls through to `UNKNOWN`.

### C20: Every request carries the shared timeouts; a per-call limit applies to that call only
- Source: design.md §3 (`CONNECT_TIMEOUT` 15 s, `REQUEST_TIMEOUT` 30 s "also used as socket timeout"), §2 ("requestTimeout sets requestTimeoutMillis and socketTimeoutMillis for that request only"); spec Requests time out the same on both platforms > Configured limits, Longer limit for one call
- Level: integration
- Unit under test: `HttpClientFactory.create`, `get`/`post`/`patch`/`delete` with `requestTimeout`
- Technique: state transition (override, then no override), equivalence class per helper
- Arrange: handler records `request.getCapabilityOrNull(HttpTimeoutCapability)` and answers 204.
- Act: `get<Unit>("/a")`; then each of `get`, `post`, `patch`, `delete` with `requestTimeout = 120.seconds`; then `get<Unit>("/a")` again.
- Expect: `HttpClientFactory.CONNECT_TIMEOUT == 15.seconds`, `REQUEST_TIMEOUT == 30.seconds`; first and last request: connect 15000, request 30000, socket 30000 ms; each overridden request: connect 15000, request 120000, socket 120000 ms.
- Must fail when: the socket timeout is left at the engine default, the connect timeout is missing, a helper drops `requestTimeout`, or the override leaks into the next request.

### C21: Debug logging is not redacted
- Source: decisions.md D10 ("no redaction"); design.md §3 ("no sanitizeHeader")
- Level: integration (`:core:data` commonTest)
- Unit under test: `HttpClientFactory.create(engine, logHttp = true)`
- Technique: break vector: secrets in headers and body
- Arrange: capturing Kermit `LogWriter`; request sent with `Authorization: Bearer tok-123` (through a raw Ktor call on the factory client) and body `{"password":"hunter2"}`; response header `Set-Cookie: rt=secret-rt`.
- Act: one `POST`.
- Expect: the captured messages contain `Bearer tok-123`, `hunter2` and `secret-rt` verbatim.
- Must fail when: `sanitizeHeader { it == Authorization }` or any body filter is added.

### C22: HTTP log lines go to Kermit with tag `HTTP` at debug severity
- Source: design.md §3 (`KermitHttpLogger` writes with `Logger.withTag("HTTP").d(...)`); decisions.md D10
- Level: integration
- Unit under test: `HttpClientFactory.create(engine, logHttp = true)`
- Technique: equivalence class
- Arrange: capturing Kermit `LogWriter` that records severity and tag.
- Act: one `GET`.
- Expect: at least one entry, and every entry from the call has tag `HTTP` and severity `Debug`.
- Must fail when: Ktor's default logger is used (nothing reaches Kermit), or the adapter logs at `Info` or without the tag.

### C23: The factory logs nothing by default
- Source: design.md §3 (`logHttp: Boolean = false`); spec HTTP traffic is logged only in debug builds
- Level: integration
- Unit under test: `HttpClientFactory.create(engine)`
- Technique: default parameter value
- Arrange: capturing Kermit `LogWriter`.
- Act: one `POST` with a body, using `create(engine)` without `logHttp`.
- Expect: no captured entries, and `create(engine).pluginOrNull(Logging)` is null.
- Must fail when: the default of `logHttp` is `true`, or `Logging` is installed unconditionally (including at `LogLevel.NONE` or with Ktor's default logger).


### C24: `FieldErrorCode.fromWire` trims and ignores case
- Source: design.md §1 (`FieldErrorCode` KDoc: "Trims whitespace and matches the constant name ignoring case"; `" required "` is `REQUIRED`); decisions.md D15
- Level: unit (`:core:domain` commonTest)
- Unit under test: `FieldErrorCode.fromWire`
- Technique: break vectors: case folding, leading and trailing whitespace (spaces, tab, newline)
- Arrange: `"required"` → `REQUIRED`, `"Too_Long"` → `TOO_LONG`, `" REQUIRED "` → `REQUIRED`, `"\tout_of_range\n"` → `OUT_OF_RANGE`, `"  already_used"` → `ALREADY_USED`.
- Act: `fromWire` on each.
- Expect: the constant shown for each row.
- Must fail when: matching is exact (any row gives `UNKNOWN`), only lowercases without trimming, or only trims spaces and not tabs or newlines.
