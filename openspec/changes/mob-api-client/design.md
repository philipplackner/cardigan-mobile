# Design

## Context

See proposal.md for why. Current state that shapes the approach:

- `:core:data` has `HttpClientFactory.create(engine)` (ContentNegotiation with `ignoreUnknownKeys`, JSON content type) and the helpers in `HttpClientExt.kt`: `get`, `post`, `patch`, `delete`, `safeCall`, `responseToResult`, `constructRoute`, plus `expect fun platformSafeCall` with Android and iOS actuals. All return `Result<T, DataError.Network>` mapped by status only. No feature calls them yet; feature repositories are NotConnected stand-ins or in-memory.
- `DataError` (`:core:domain`, `core.domain.util`) is a sealed interface with one member, `enum class Network`. Feature error types (`BoardSaveError.Network`, `LabelSaveError.Network`) wrap `DataError.Network` and stay as they are.
- `CodeExclusions.packages` already holds `*.generated.*`, so Kover and PIT leave generated code out. ktlint and detekt already skip files under `build/`.
- The debug flag reaches Koin as `initKoin(isDebug)` → `appModules(isDebug)` in `:composeApp`; `coreDataModule` is a plain `val`.
- The backend snapshot is OpenAPI 3.0.1. `Problem` and `FieldError` are schemas in it, so they are generated like every other DTO.

## Goals / Non-Goals

**Goals:**
- One error type every feature data module maps from, filled in one place.
- Generated DTOs that build for `android`, `iosArm64` and `iosSimulatorArm64` from a clean checkout without a backend.
- A public surface precise enough for tests to be written against it first.

**Non-Goals:**
- Bearer auth, token refresh, `Auth` plugin setup (mob-auth-connect).
- Mapping codes to feature error types (connect chunks).
- Test-first for build-logic code. `build-logic` has a test source set (`./gradlew -p build-logic :convention:test`), but the Workflow line makes the Gradle tasks `[plain]`; they are checked by running them.

## Decisions

### 1. Public surface in `:core:domain` (`com.plcoding.cardiganapp.core.domain.util`)

```kotlin
/** Top-level problem `code`, as listed in shared api-errors. */
enum class ApiErrorCode {
    VALIDATION_FAILED, MALFORMED_REQUEST, UNAUTHENTICATED, INVALID_CREDENTIALS,
    INVALID_REFRESH_TOKEN, NOT_FOUND, ROUTE_NOT_FOUND, CONFLICT, PAYLOAD_TOO_LARGE,
    UNSUPPORTED_MEDIA_TYPE, INVALID_EXPORT_FILE, RATE_LIMITED, INTERNAL_ERROR,
    UNKNOWN;

    companion object {
        /** Exact, case-sensitive match on the constant name; anything else is [UNKNOWN]. */
        fun fromWire(code: String): ApiErrorCode
    }
}

/** Field error `code`, as listed in shared api-errors. */
enum class FieldErrorCode {
    REQUIRED, TOO_SHORT, TOO_LONG, INVALID_CHARACTER, INVALID_FORMAT, INVALID_VALUE,
    PASSWORD_TOO_WEAK, ALREADY_USED, OUT_OF_RANGE,
    UNKNOWN;

    companion object {
        /** Trims whitespace and matches the constant name ignoring case; anything else is [UNKNOWN]. */
        fun fromWire(code: String): FieldErrorCode
    }
}

data class ApiFieldError(
    val field: String,          // JSON path as sent, e.g. "labelIds[2]"
    val code: FieldErrorCode,
    val min: Long? = null,
    val max: Long? = null,
)

data class ApiProblem(
    val code: ApiErrorCode,
    val fieldErrors: List<ApiFieldError>,   // response order
)

/** A failed call: status category, plus problem details and retry delay when the response had them. */
data class NetworkError(
    val type: DataError.Network,
    val problem: ApiProblem? = null,
    val retryAfter: Duration? = null,       // kotlin.time.Duration, only for 429
) : DataError
```

`fromWire("UNKNOWN")` returns `UNKNOWN` like any other unknown string; there is no wire value `UNKNOWN`. The two `fromWire` functions differ on purpose (D15): top-level codes match exactly and case-sensitively, field codes are trimmed and matched ignoring case, so `" required "` is `REQUIRED` but `"not_found"` is a top-level `UNKNOWN`.

Why a new type next to `DataError.Network` instead of turning the enum into a sealed class: feature error types and `mayHaveBeenStored` switch on `DataError.Network` values today. Keeping the enum as the `type` lets them keep that code and only read `problem` where they need a code. Alternative considered: `DataError.Network` as a sealed class with a payload: touches every feature and every test that compares enum values.

Field limits are `Long` because the spec types `min`/`max` as int64.

### 2. Public surface in `:core:data` (`com.plcoding.cardiganapp.core.data.networking`)

Signatures that change (only the error type and the new optional timeout):

```kotlin
suspend inline fun <reified Response> HttpClient.get(
    route: String,
    queryParameters: Map<String, Any?> = mapOf(),
    requestTimeout: Duration? = null,
): Result<Response, NetworkError>
// post, patch, delete: same new parameter and error type
suspend inline fun <reified T> safeCall(noinline execute: suspend () -> HttpResponse): Result<T, NetworkError>
expect suspend fun <T> platformSafeCall(
    execute: suspend () -> HttpResponse,
    handleResponse: suspend (HttpResponse) -> Result<T, NetworkError>,
): Result<T, NetworkError>
suspend inline fun <reified T> responseToResult(response: HttpResponse): Result<T, NetworkError>
```

New functions:

```kotlin
/** Reads the received error body of [this] non-2xx response. Never throws except CancellationException. */
@PublishedApi internal suspend fun HttpResponse.toNetworkError(): NetworkError

/** Body text → problem; null when the text isn't a readable `Problem`. */
internal fun parseProblem(body: String): ApiProblem?

/** `Retry-After` value → delay; null unless it is a positive whole number of seconds. */
internal fun parseRetryAfter(value: String?): Duration?
```

Rules:
- `toNetworkError` sets `type` from the existing `HttpStatusCode.toNetworkError()`, `problem` from `parseProblem(bodyAsText())` regardless of the `Content-Type` header, and `retryAfter` only for 429. Reading or parsing failures give `problem = null`, never `SERIALIZATION` (spec: "Error bodies that are not problem details fall back to the status"). This covers failures after the body has been received: Ktor 3's default `SaveBody` plugin reads the whole body inside `execute()`, so a transport failure while the body arrives is an exception of `execute()` and maps like any other exception.
- `parseProblem` parses the body to a `JsonObject` with the client's `Json`. It returns `null` when `status`, or `min`/`max` of any field error, is a JSON string (kotlinx.serialization accepts quoted numbers for `Int`/`Long` even when not lenient). Otherwise it decodes the generated `Problem` DTO from that tree and maps it. Strict (D16): the body is not a problem (`null`) when any of the six fields `type`, `title`, `status`, `detail`, `code`, `fieldErrors` is missing or null, when any field error lacks `field` or `code`, when `min` or `max` is not an integer, or when `fieldErrors` holds a `null` entry. Unknown extra fields are ignored. Field `min`/`max` pass through unchanged.
- `parseRetryAfter` accepts only ASCII digits without sign, value from 1 to 86 400 (24 h, `MAX_RETRY_AFTER`); `"0"`, `"-5"`, `"1.5"`, `" 30"`, HTTP dates, values above 86 400 and values that overflow `Long` → null, the same as a missing header (D17).
- Exceptions keep their current mapping and become `NetworkError(type)` with no problem. Decoding failures of a 2xx body stay `SERIALIZATION`.
- Timeouts map to `REQUEST_TIMEOUT` on both platforms: `HttpRequestTimeoutException`, Ktor's `ConnectTimeoutException` and Ktor's `SocketTimeoutException`. On Android, `ConnectTimeoutException` extends `java.net.ConnectException`, so it is matched before the `ConnectException -> NO_INTERNET` branch. On iOS, the Darwin engine throws `SocketTimeoutException` for `NSURLErrorTimedOut` instead of `DarwinHttpRequestException`, so `platformSafeCall` matches it explicitly.
- `requestTimeout` sets Ktor's `timeout { requestTimeoutMillis; socketTimeoutMillis }` for that request only.

Rejected: a per-call `(ApiProblem) -> E?` mapper (decisions D6).

### 3. `HttpClientFactory`

```kotlin
object HttpClientFactory {
    val CONNECT_TIMEOUT: Duration = 15.seconds
    val REQUEST_TIMEOUT: Duration = 30.seconds   // also used as socket timeout
    fun create(engine: HttpClientEngine, logHttp: Boolean = false): HttpClient
}
```

- `HttpTimeout` with the three limits, configured the same for both engines (D9). Darwin ignores `connectTimeoutMillis`; on iOS, `NSURLRequest.timeoutInterval` (the socket timeout) also bounds connecting. Engine timeout exceptions are mapped as described in §2.
- `Json { ignoreUnknownKeys = true; explicitNulls = false }`. `encodeDefaults` stays false, so optional properties left at their `null` default are not sent; `explicitNulls = false` also drops a null the caller passed explicitly to a property without a null default (spec: "Absent optional request fields are not sent").
- `logHttp = true` installs Ktor `Logging` with `level = LogLevel.ALL` and `logger = KermitHttpLogger`, no `sanitizeHeader` (D10). `internal object KermitHttpLogger : io.ktor.client.plugins.logging.Logger` writes each message with `co.touchlab.kermit.Logger.withTag("HTTP").d(...)`.
- With `logHttp = false` the `Logging` plugin is not installed at all; no other code in `:core:data` installs it.
- The timeout, JSON and logging config sits in `create`'s lambdas, which `mutation-testing` excludes by name. That's accepted for this change: C20–C23 and A15 cover it. A follow-up can narrow the exclusion.
- Kermit goes into the version catalog, into `:core:data` (`commonMain`), and into `:composeApp` `commonTest` for the logging acceptance tests.

Koin: `coreDataModule` becomes `fun coreDataModule(logHttp: Boolean): Module`, and `appModules(isDebug)` passes `isDebug`. Alternative considered: bind a flag type in `:core:data` and look it up; a parameter is simpler and keeps release builds free of the plugin. `AppBuildInfo` stays in `:composeApp`.

### 4. Generated DTOs

- Plugin `org.openapi.generator` (pinned in the catalog), wrapped in a new convention plugin `com.plcoding.cardiganapp.convention.openapi` applied only to `:core:data`.
- Generator `kotlin`, `library = multiplatform`, `serializationLibrary = kotlinx_serialization`, `dateLibrary = string`, models only (`globalProperties`: `models = ""`, `modelDocs = false`, `modelTests = false`, no apis, no supporting files), `modelPackage = com.plcoding.cardiganapp.core.data.generated.dto`. Type mapping `UUID`/`uuid` → `kotlin.String`.
- Output in `core/data/build/generated/openapi/`, added to `commonMain` through the task's output provider so every Kotlin compile task (Android and both iOS targets) depends on it.
- **Enums as strings (D5):** a `prepareOpenApiSpec` task writes `build/openapi/openapi-strings.json`, a copy of `api/openapi.json` with every `enum` keyword removed. The generator reads that copy, so every enum becomes a `String` property. Chosen over generator settings because the Kotlin generator has no switch for this and inline enums don't go through `typeMappings`. The prepare task is a pure JSON transform (kotlinx.serialization JSON tree or Groovy's JSON in build-logic).
- `Problem` and `FieldError` are generated like other DTOs and used only inside `:core:data`.

Konsist and the duplication check scan sources under `src/`; the generated root is under `build/`, so they don't see it. If one does, add the generated root to its exclusions in the same task.

### 5. Contract hand-off tasks (root project)

A root convention plugin `com.plcoding.cardiganapp.convention.openapi.root`, applied in the root `build.gradle.kts`, registers:

- `syncOpenApiSpec`: reads `cardigan.backend.dir` from `local.properties`; fails with "Missing cardigan.backend.dir in local.properties" or "No OpenAPI snapshot at <path>"; otherwise copies the file byte for byte to `api/openapi.json`. Not cacheable, always runs.
- `checkOpenApiSpec`: without the property, logs at `quiet` level (`logger.quiet`, so `-q` still shows it) "cardigan.backend.dir not set, skipping the OpenAPI drift check" and passes. With it, fails when the snapshot is missing or its bytes differ from `api/openapi.json`, with "api/openapi.json differs from <path>. Check that the backend checkout is on its up-to-date main branch, then run ./gradlew syncOpenApiSpec." Byte comparison, because the sync copies bytes.

PRISM commit gate gets a step before `android build`:

```yaml
- name: openapi drift
  files: ["api/openapi.json", "core/data/**", "feature/*/data/**"]
  run: ./gradlew -q checkOpenApiSpec
```

The first `api/openapi.json` comes from running `syncOpenApiSpec` once and goes into its own commit, as CLAUDE.md requires for spec changes.

### 6. Tests

**Acceptance level (D14).** This change has no UI and no feature uses the helpers yet, so the acceptance tests are `MockEngine` integration tests in `:core:data` commonTest through `HttpClientFactory.create` and the helpers from §2–§3, and the debug-logging acceptance tests go through `appModules(isDebug)` in `:composeApp`. They may use the new public types. A `[plain]` task adds the same rule, including the use of the new public types, permanently to `.claude/tdd/project.md`: foundation changes without UI use integration tests as their acceptance level.


- Unit (`:core:domain` commonTest): `ApiErrorCode.fromWire`, `FieldErrorCode.fromWire`.
- Unit (`:core:data` commonTest): `parseProblem`, `parseRetryAfter`.
- Integration (`:core:data` commonTest, `MockEngine` with `HttpClientFactory.create`): error mapping through `get`/`post`, unknown codes, non-problem bodies, Retry-After, timeouts, request bodies without nulls, unknown fields and enum values in success bodies, and the sample `GET /users/me` with the generated `CurrentUserDto` (D11). Fixtures follow the spec's `Problem` and `CurrentUserDto` shapes.
- The existing `SafeCallIntegrationTest` and `PlatformSafeCallAndroidTest`/`NSErrorMappingTest` move to the new error type (`.type` on the error).
- Logging: a test with `logHttp = true` and a capturing Kermit `LogWriter` checks that method, URL, headers and body are logged; `logHttp = false` logs nothing and has no `Logging` plugin installed (`pluginOrNull(Logging)` is null). The debug/release switch itself is `appModules(isDebug)` wiring, checked in `AppModulesTest`.
- The Gradle tasks and the PRISM step are `[plain]` and verified by running them (sync with the real backend dir, check with an edited copy, check without the property).

## Risks / Trade-offs

- [The multiplatform generator emits infrastructure references (e.g. `OctetByteArray`) for binary fields] → No binary fields in the spec today. If generation output doesn't compile without supporting files, enable only the needed infrastructure files and note it in the convention plugin.
- [Removing `enum` also removes the enum list from request fields] → Mappers send only known constants; the backend still validates (`INVALID_VALUE`). Accepted in D5.
- [`explicitNulls = false` also lets a missing nullable response field decode as null] → v1 has no nullable response fields; required fields stay non-null in generated DTOs, so a missing one still fails decoding.
- [Unredacted debug logs contain passwords and tokens] → Debug builds only, by user decision (D10). Release builds are checked once by hand (task 7.3), because tests pass `isDebug` explicitly and never go through `FLAG_DEBUGGABLE` or `Platform.isDebugBinary`.
- [`explicitNulls = false` means the client can't send an explicit `null`] → v1 has no nullable request fields (shared `api-conventions` > Null values). The change that first adds one defines how the client sends `null` for it.
- [The drift check passes silently on machines without a backend checkout] → The skip is logged; CI has no backend either, by design (D3).
- [Changing `coreDataModule` to a function touches `AppModulesTest` and `CoreDataModuleIntegrationTest`] → Small, covered by the same task.

## Migration Plan

No data migration and no user-visible change. Order: catalog entries and convention plugins → first sync commit of `api/openapi.json` → generation → domain error types → client and helpers → tests → PRISM step and CLAUDE.md (Commands table, remove the open items on the snapshot and on how codes reach features). Rollback is a revert; no feature depends on the new types yet.
