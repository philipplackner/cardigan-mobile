# Artifact review: mob-api-client

**Verdict:** Ready (all 18 findings applied; the new wording has not been reviewed yet)
**Reviewed:** 2026-12-10, schema `careful-planning-tdd`, repo kind `code`

| Reviewer | Blocker | Major | Minor |
|---|---|---|---|
| Testability | 0 | 4 | 6 |
| Security | 0 | 0 | 2 |
| Hidden assumptions | 0 | 2 | 3 |
| Design contract | 0 | 2 | 4 |

Counts are per reviewer before merging. After merging duplicates: 18 findings (0 blocker, 5 major, 13 minor).

## Findings

### A1 / T1: Timeout exceptions from the real engines don't map to the timeout category
**Status:** applied
- Severity: major. The spec requirement fails on both platforms with the real engines, and no planned test can catch it, because MockEngine only throws `HttpRequestTimeoutException`.
- Location: design.md > Decisions > 3. `HttpClientFactory`; specs/api-client/spec.md > Requests time out the same on both platforms; tests.md > C19
- Current text: "Timeouts already map to `REQUEST_TIMEOUT` on both platforms." (design) / "A timeout SHALL be reported with the timeout category." (spec)
- Assumption: every engine timeout reaches `platformSafeCall` as an exception that the existing code maps to `REQUEST_TIMEOUT`.
- Problem (checked against the Ktor 3.6.1 sources):
  - Android: OkHttp turns a connect timeout into `io.ktor.client.network.sockets.ConnectTimeoutException`. On the JVM that class extends `java.net.ConnectException`. `PlatformSafeCall.android.kt` checks `is ConnectException -> NO_INTERNET` first, so a 15 s connect timeout becomes `NO_INTERNET`.
  - iOS: the Darwin engine's `handleNSError` turns `NSURLErrorTimedOut` into Ktor's `SocketTimeoutException`, which on native is a plain `IOException`. It never becomes a `DarwinHttpRequestException`, so `toCommonNetworkError()` returns `UNKNOWN`, and the existing `NSURLErrorTimedOut -> REQUEST_TIMEOUT` branch never runs.
  - C19 and `PlatformSafeCallAndroidTest` only use `HttpRequestTimeoutException` and `java.net.SocketTimeoutException`.
- Failure scenario: on Android, a wrong LAN base URL or a firewall that drops SYN packets is reported as offline after 15 s. On iOS, a server that stops sending bytes can be reported as `UNKNOWN`.
- Proposed fix: design.md §2 Rules, new bullet: "Timeouts map to `REQUEST_TIMEOUT` on both platforms: `HttpRequestTimeoutException`, Ktor's `ConnectTimeoutException` and Ktor's `SocketTimeoutException`. On Android, `ConnectTimeoutException` extends `java.net.ConnectException`, so it is matched before the `ConnectException -> NO_INTERNET` branch. On iOS, the Darwin engine throws `SocketTimeoutException` for `NSURLErrorTimedOut` instead of `DarwinHttpRequestException`, so `platformSafeCall` matches it explicitly." Replace the design §3 sentence with "Engine timeout exceptions are mapped as described in §2." Add a row to C19: "engine throws `ConnectTimeoutException` (androidHostTest, `PlatformSafeCallAndroidTest`) and Ktor `SocketTimeoutException` (iosTest) → `NetworkError(REQUEST_TIMEOUT)`; Must fail when: the `ConnectException` branch catches it first." Spec: add the scenario "Server does not accept the connection: **WHEN** the connection is not set up within the connect limit **THEN** the call fails with the timeout category, not the no-internet category". Alternative, for the user to decide: keep connect timeouts as no-internet and say so in the spec.
- Upstream: no

### T2 / A2: The 15 s connect limit doesn't exist on iOS
**Status:** applied
- Severity: major (T2; A2 rated it minor). The requirement promises the same limits on both platforms, the iOS engine can't meet that, and C20 checks the configuration only through `MockEngine`.
- Location: specs/api-client/spec.md > Requests time out the same on both platforms; design.md §3; tests.md > C20, A16
- Current text: "Android and iOS SHALL use the same limits: 15 seconds to connect and 30 seconds for the whole request and between received bytes." / "`HttpTimeout` with the three limits, the same on both engines (D9)."
- Problem: in Ktor 3.6.1 the Darwin engine (`TimeoutUtils.kt`, `setupSocketTimeout`) reads only `socketTimeoutMillis` and puts it into `NSURLRequest.timeoutInterval`. `connectTimeoutMillis` is ignored, so on iOS connecting is bounded by 30 s. C20 reads `HttpTimeoutCapability` on a MockEngine request and sees 15000 on both platforms, whatever the real engine does.
- Failure scenario: a later change (such as session restore in mob-auth-connect) relies on the 15 s connect limit, and iOS users wait 30 s. All tests are green.
- Proposed fix (the two reviewers worded it differently; either works):
  - T2: replace the requirement text with "The client SHALL configure the same limits on Android and iOS: 15 seconds to connect and 30 seconds for the whole request and between received bytes. ... On iOS the engine applies no separate connect limit; the 30-second between-bytes limit also bounds connecting." Add the scenario "Configured limits: **WHEN** any request is sent without its own limit **THEN** it carries a 15-second connect, 30-second request and 30-second between-bytes limit", which C20 then tests directly.
  - A2: "Android and iOS SHALL use 30 seconds for the whole request and between received bytes. Android SHALL also limit connecting to 15 seconds. On iOS, connecting counts against the 30-second limit, because the Darwin engine has no separate connect limit." Add to design §3: "Darwin ignores `connectTimeoutMillis`."
  - Alternative: drop the connect limit on both platforms for parity. D9 assumed equal behavior, so the user should confirm.
- Upstream: no

### A3 / T4 / D1: Quoted numbers pass the strict `min`/`max` rule
**Status:** applied
- Severity: major. The design's parsing approach can't produce the D16 behavior, so C08 stays red at green and `parseProblem` needs rework. It would be caught during implementation.
- Location: design.md > Decisions > 2 > Rules (`parseProblem`); tests.md > C08; tasks.md > 4.3
- Current text: "`parseProblem` decodes the generated `Problem` DTO with the client's `Json` and maps it. Strict (D16): ... when `min` or `max` is not an integer" / C08: "`\"max\":\"100\"`" ... "Must fail when: ... `\"100\"` is coerced to a number (`isLenient`/`coerceInputValues`)"
- Problem: `AbstractJsonLexer.consumeNumericLiteral()` in kotlinx.serialization 1.13.0 accepts a quoted numeric literal for `Int`/`Long` even with `isLenient = false`. No `Json` setting turns this off. `"max":"100"` decodes to `100L`, and `"status":"409"` decodes too. C08's "Must fail when" names flags the implementation never sets.
- Failure scenario: task 4.3 implements `parseProblem` "through the generated `Problem` DTO" as written, and the C08 row stays red. The implementer can't change tests, so the change stalls in a dispute or the strict rule gets weakened quietly.
- Proposed fix: design.md §2, replace the first sentence of the `parseProblem` rule with: "`parseProblem` parses the body to a `JsonObject` with the client's `Json`. It returns `null` when `status`, or `min`/`max` of any field error, is a JSON string (kotlinx.serialization accepts quoted numbers even when not lenient). Otherwise it decodes the generated `Problem` DTO from that tree and maps it." tests.md C08, change the "Must fail when" clause to "`\"100\"` is accepted because the generated DTO is decoded without the primitive check", and add a `"status":"409"` row. tasks.md 4.3: "through the generated `Problem` DTO after the JSON type check". Alternative: the user accepts quoted numbers as integers, and the row moves to C05 with `max = 100`.
- Upstream: no

### T3: C17 expects a result that Ktor 3 can't produce
**Status:** applied
- Severity: major. No implementation of `toNetworkError` can make the red test pass, so a dispute or a workaround is forced during apply.
- Location: tests.md > C17; design.md §2 (`toNetworkError` "Never throws except CancellationException")
- Current text: "Arrange: handler answers 500 with a `ByteReadChannel` that is closed with `IOException(\"reset\")` before any byte. ... Expect: `Result.Error(NetworkError(SERVER_ERROR))`"
- Problem: Ktor 3 installs `SaveBody` by default. It reads the whole response body in the receive pipeline, inside `execute()`. The broken channel throws there, before `handleResponse`/`toNetworkError` sees the response. The status is lost, and the outer catch maps the `IOException` to `UNKNOWN`.
- Failure scenario: the tdd-implementer can't make C17 pass and either special-cases exceptions or disputes the test.
- Proposed fix: tests.md C17, Arrange: "handler answers 500 with a body whose bytes are not valid UTF-8 (`byteArrayOf(0xC3.toByte(), 0x28)`) as `application/problem+json`". Expect: "`Result.Error(NetworkError(SERVER_ERROR))` (problem null), no exception". Must fail when: "a decoding exception from `bodyAsText`/`parseProblem` escapes `toNetworkError` and becomes `UNKNOWN` or `SERIALIZATION`". In design §2, limit the "never throws" promise to failures after the body has been received.
- Upstream: no

### D2: A18/A19 in `:composeApp` can't compile as planned
**Status:** applied
- Severity: major. The acceptance tests of task 1.1 won't compile without build changes no task covers. It would be caught at red.
- Location: tests.md > A18, A19; tasks.md > 1.1, 5.1; design.md > Decisions > 3
- Current text: A18: "capturing Kermit `LogWriter`" ... "the captured messages together contain `POST`, `${BuildKonfig.BASE_URL}/labels`"; design §3: "Kermit goes into the version catalog and only into `:core:data` for now."
- Problem: Kermit is an `implementation` dependency of `:core:data`, so `LogWriter` isn't on `:composeApp`'s test classpath. `BuildKonfig` is generated as `internal` in `:core:data`. A18 also uses generated `CreateLabelRequest`/`LabelDto` in `:composeApp`, against CLAUDE.md's "Generated DTOs never leave the `data` layer".
- Failure scenario: the test writer writes `HttpLoggingAppModulesTest` from tests.md, compilation fails on unresolved `LogWriter` and `BuildKonfig`, and the writer has to add dependencies the plan didn't approve or rewrite the assertions.
- Proposed fix: design §3, last bullet: "Kermit goes into the version catalog, into `:core:data` (`commonMain`), and into `:composeApp` `commonTest` for the logging acceptance tests." tasks.md 5.1: add "add Kermit to `:composeApp` commonTest". tests.md A18: replace `${BuildKonfig.BASE_URL}/labels` with `constructRoute("/labels")`, and replace the generated DTOs with a `@Serializable` test fixture (`LabelFixture(name = "Bug", color = "AMBER")`).
- Upstream: no

### S1 / T6: The release-logging tests only see Kermit
**Status:** applied
- Severity: minor. It needs an implementation slip or a later change, but the result would be unredacted tokens and passwords in release device logs with every test green.
- Location: tests.md > A19, C23; specs/api-client/spec.md > HTTP traffic is logged only in debug builds > Debug build, Release build; design.md §3
- Current text: A19 "Expect: no captured message contains `/labels`, `AMBER`, `req-7f3a` or the label `id`, and no entry has the tag `HTTP`." / C23 "Expect: no captured entries." / spec "**THEN** the console shows its method, URL, headers and body ..."
- Problem: both assertions only see Kermit. Ktor `Logging` with `Logger.DEFAULT`/`SIMPLE` writes to stdout, which shows up in logcat and the Xcode console but not in these tests. A19's "Must fail when: logging is installed regardless of the flag" doesn't hold for that case. The spec also promises "console" output that no allowed test level can observe.
- Failure scenario: an implementation installs `Logging` with `level = if (logHttp) ALL else NONE`, or a later change adds `install(Logging)` with the default logger. The release client prints requests, and A19 and C23 still pass.
- Proposed fix: tests.md A19 Expect, add "and the Koin `HttpClient` has no `Logging` plugin (`pluginOrNull(Logging)` is null)". C23 Expect, add "and `create(engine).pluginOrNull(Logging)` is null". A18 Expect, add "and `pluginOrNull(Logging)` is not null". design §3, after the `logHttp = true` bullet: "With `logHttp = false` the `Logging` plugin is not installed at all; no other code in `:core:data` installs it." Spec (T6): Debug build THEN → "the app's log (Kermit, tag `HTTP`) receives its method, URL, headers and body and the response's status, headers and body"; Release build THEN → "the HTTP client has no logging installed and nothing about the request or response reaches the app's log".
- Upstream: no

### S2: Nothing checks that real release artifacts compute `isDebug = false`
**Status:** applied
- Severity: minor. The flag sources are standard and already gate the auth fixture, but this change makes them the only barrier between release builds and unredacted credential logging, and no test goes through them.
- Location: tasks.md > 7. Integration; specs/api-client/spec.md > HTTP traffic is logged only in debug builds > Release build
- Current text: spec "**WHEN** a release build sends a request **THEN** nothing about the request or response is logged"; tasks 5.5 and 7.1 verify only through `appModules(isDebug)` and debug builds.
- Problem: every test passes `isDebug` by hand. The production values (`FLAG_DEBUGGABLE` on Android, `Platform.isDebugBinary` on iOS, chosen by the Xcode configuration) are never checked in a release artifact.
- Failure scenario: an iOS archive is built with `KOTLIN_FRAMEWORK_BUILD_TYPE=debug`, or an Android variant is marked `debuggable`. The app logs tokens and passwords, and all tests pass.
- Proposed fix: tasks.md, add "7.3 [plain] Check that release builds don't log HTTP traffic: install `./gradlew :androidApp:assembleRelease` (signed with the debug key for the check) and an iOS Release-configuration build on the simulator, trigger one API call, and confirm that logcat and the Xcode console show no `HTTP`-tagged or Ktor log lines. Record the result in the task." Alternative: a host test in `:androidApp` asserting that the release variant isn't debuggable.
- Upstream: no

### T5: A15 can't fail for the mutation it names
**Status:** applied
- Severity: minor. The test still guards against `encodeDefaults = true`, but it gives false confidence about `explicitNulls`.
- Location: tests.md > A15; design.md §3 (`explicitNulls = false` rationale)
- Current text: "Must fail when: the client `Json` keeps `explicitNulls = true` (body is `{\"name\":\"Bug\",\"color\":null}`)"
- Problem: `encodeDefaults` is false by default, so `color = null` equals its default and is left out even with `explicitNulls = true` (unless the generator adds `@EncodeDefault`, which wasn't checked).
- Failure scenario: someone drops `explicitNulls = false` while refactoring, and A15 stays green.
- Proposed fix: A15 "Must fail when" → "the client `Json` sets `encodeDefaults = true` without `explicitNulls = false` (body is `{\"name\":\"Bug\",\"color\":null}`)". design §3 → "`encodeDefaults` stays false, so optional properties left at their `null` default are not sent; `explicitNulls = false` also drops a null the caller passed explicitly to a property without a null default."
- Upstream: no

### T7: The spec doesn't state the strict-parsing rules from D16
**Status:** applied
- Severity: minor. The tests come from design.md, so the behavior is covered, but the spec alone allows a lenient parser.
- Location: specs/api-client/spec.md > Error bodies that are not problem details fall back to the status
- Current text: "or problem details that can't be read or lack a field shared `api-errors` requires"
- Problem: D16 also rejects non-integer `min`/`max` and `null` entries in `fieldErrors`. The spec mentions neither.
- Failure scenario: a later change relaxes `parseProblem`, citing the spec, and deletes those C08 rows as over-specified.
- Proposed fix: requirement text → "... or problem details that can't be read, lack a field shared `api-errors` requires, hold a `null` field error, or have a `min` or `max` that is not an integer ...". Add the scenario "Null field error: **WHEN** a call gets 400 `VALIDATION_FAILED` whose `fieldErrors` is `[null]` **THEN** the failure has the bad-request category and no problem details".
- Upstream: no

### T8: Nothing in the spec says other statuses carry no retry delay
**Status:** applied
- Severity: minor. C13 covers it from the design, but the requirement only talks about 429.
- Location: specs/api-client/spec.md > Rate-limited failures carry the retry delay
- Current text: "A 429 failure SHALL carry the `Retry-After` delay ... and no delay otherwise."
- Problem: "otherwise" covers invalid headers on a 429, not other statuses.
- Failure scenario: mob-auth-connect treats any non-null `retryAfter` as rate limiting, and a 503 from a proxy with `Retry-After` shows a rate-limit state.
- Proposed fix: append "Failures with any other status SHALL carry no delay." Add the scenario "Retry-After on another status: **WHEN** a call gets 503 with `Retry-After: 30` **THEN** the failure has the service-unavailable category and no delay".
- Upstream: no

### T9: "From a clean checkout, without a backend checkout" can't be run as written
**Status:** applied
- Severity: minor. CI without a backend would catch a regression later.
- Location: specs/api-client/spec.md > The contract copy comes from the backend snapshot > Both platforms build from the copy; tasks.md > 2.4
- Current text: "**WHEN** the app is built for Android and for iOS from a clean checkout" / "**THEN** both builds succeed ... without a backend checkout"
- Problem: a clean checkout has no `local.properties`, and BuildKonfig fails without the base URLs. Task 2.4 compiles on a machine where `cardigan.backend.dir` is set, so it misses generation that reads the backend.
- Failure scenario: generation is wired to the sync by mistake. It works locally, then fails for the next developer or in CI.
- Proposed fix: spec WHEN → "the app is built for Android and for iOS with `local.properties` holding only the base URLs (no `cardigan.backend.dir`)". tasks.md 2.4 Verify, append: "Repeat the two compile tasks with `cardigan.backend.dir` removed from a temporary copy of `local.properties`; both succeed and `syncOpenApiSpec` doesn't run."
- Upstream: no

### T10: The task check never confirms that a stale copy blocks a commit
**Status:** applied
- Severity: minor. The scenario's main promise isn't checked, though its pieces are.
- Location: tasks.md > 2.5; specs/api-client/spec.md > Drift from the backend snapshot is caught before commit > Backend ahead of the copy
- Current text: "Verify with `./prism` reporting the step for a commit that touches `core/data/` and not for one that touches only presentation code."
- Problem: this checks which commits run the step, not that a stale copy fails the gate and shows the sync hint through `./gradlew -q`.
- Failure scenario: `-q` or PRISM's output handling hides the hint, or the task logs instead of failing, and the commit goes through with a stale copy.
- Proposed fix: tasks.md 2.5 Verify, append: "With a temporarily edited `api/openapi.json` and a staged change under `feature/labels/data/`, the commit gate fails and its output contains `Run ./gradlew syncOpenApiSpec`; restore the file afterwards."
- Upstream: no

### A4: "Never send null" assumes no request field will ever need an explicit null
**Status:** applied
- Severity: minor. v1 has no nullable request fields, but shared `api-conventions` allows adding them later.
- Location: specs/api-client/spec.md > Absent optional request fields are not sent; design.md §3
- Current text: "A request body SHALL omit every optional field the caller did not set, and SHALL NOT send it as `null`."
- Assumption: "not set" and "set to null" never need to differ in a request.
- Problem: shared `api-conventions` "Null values": "A nullable field MAY be added later". With `x: T? = null` and `explicitNulls = false`, a client can't send `null` to clear a value.
- Failure scenario: a later v1 release adds a nullable PATCH field. The data source sets it to `null`, the field is dropped, the backend keeps the old value, and the user's change silently doesn't apply.
- Proposed fix: append to the requirement: "This relies on v1 having no nullable request fields (shared `api-conventions` > Null values). The change that first adds a nullable request field SHALL define how the client sends an explicit `null` for it." Add the same line to design.md Risks.
- Upstream: no

### A5: The drift check assumes the backend checkout is on the contract the app targets
**Status:** applied
- Severity: minor. It affects the commit workflow only, but following the message blindly can downgrade the contract copy.
- Location: specs/api-client/spec.md > Drift from the backend snapshot is caught before commit; design.md §5
- Current text: "its message SHALL name the sync command." / "api/openapi.json is out of date. Run ./gradlew syncOpenApiSpec."
- Assumption: any difference means the backend is ahead.
- Problem: the check compares against whatever working tree `cardigan.backend.dir` points to: a feature branch, an old commit, or uncommitted edits.
- Failure scenario: the backend checkout is on an older branch. A commit is blocked, the developer runs the sync as told, and the copy loses fields the app already uses.
- Proposed fix: spec, append: "The check does not know which side is newer. Its message SHALL say that the copy differs from the backend checkout and that the checkout must be on the backend revision the app targets before syncing." design §5 message: "api/openapi.json differs from <path>. Check that the backend checkout is on its up-to-date main branch, then run ./gradlew syncOpenApiSpec." Alternative (user decision): compare against a fixed backend ref such as `origin/main`.
- Upstream: no

### D3: project.md's acceptance rule still forbids the new types, and task 2.6 doesn't lift that
**Status:** applied
- Severity: minor. It can cause a test-writer dispute, but design §6 and tests.md state the intent clearly.
- Location: tasks.md > 2.6; `.claude/tdd/project.md` > Acceptance tests
- Current text: tasks 2.6: "Add the permanent rule from D14 ..." / project.md: "They use only the public interface of that level, never types or functions the change adds."
- Problem: A01–A24 assert on `NetworkError`, `ApiProblem`, `ApiErrorCode` and `retryAfter`, all new. Task 2.6 adds the level rule but leaves the conflicting sentence.
- Failure scenario: the test writer or the apply checks flag A01–A24 as violating project.md, which stalls 1.1 or leads to weaker status-only assertions.
- Proposed fix: append to task 2.6: "In the same section, state that for such foundation changes the acceptance tests may use the public types the change adds to the module under test (they are the module's public interface)."
- Upstream: no

### D4: The drift check's skip message is hidden by `-q`
**Status:** applied
- Severity: minor. It affects only whether the skip is visible.
- Location: design.md > Decisions > 5; spec > Drift ... > Scenario: No backend configured
- Current text: "without the property, logs \"cardigan.backend.dir not set, skipping the OpenAPI drift check\" and passes" / "run: ./gradlew -q checkOpenApiSpec"
- Problem: `-q` hides lifecycle and warn output, so the gate shows nothing although the spec requires that the check "reports that it skipped the comparison".
- Failure scenario: a developer without `cardigan.backend.dir` commits a data-layer change, the gate passes silently, and they assume the contract was checked.
- Proposed fix: design §5: "logs at `quiet` level (`logger.quiet`) ..." or drop `-q` from the PRISM step.
- Upstream: no

### D5: The proposal promises `application/problem+json` decoding in the client; the design doesn't build it
**Status:** applied
- Severity: minor. Two implementers could make different but harmless choices.
- Location: proposal.md > What Changes > Ktor client; design.md > Decisions > 2–3
- Current text: proposal: "`application/problem+json` decoding"; design §2: "`problem` from `parseProblem(bodyAsText())` regardless of the `Content-Type` header"
- Problem: design §3 doesn't register `application/problem+json` with `ContentNegotiation`; problem bodies are parsed by hand.
- Failure scenario: an implementer adds a dead `ContentNegotiation` registration to match the proposal, inside the mutation-excluded `create` lambdas.
- Proposed fix: proposal.md: replace "`application/problem+json` decoding" with "problem details read from any error body, whatever its content type". Also proposal Impact line "`HttpClientFactory` (timeouts, JSON, problem+json, logging)" → drop "problem+json".
- Upstream: no

### D6: The mutation exclusion of `HttpClientFactory.create` lambdas now hides testable logic
**Status:** applied
- Severity: minor. C20–C23 still cover the code; only the optional mutation pass loses sight of it.
- Location: design.md > Decisions > 3; main spec `mutation-testing` > "Runtime-bound members are not mutated"
- Current text: (main spec) "the plugin-config lambdas of `HttpClientFactory.create` SHALL NOT be mutated, because host tests can't observe them without ... a real client configuration"
- Problem: this change puts observable, tested logic into those lambdas (timeouts, `explicitNulls`, the `logHttp` branch). `MutationExclusions.kt:29` (`*.HttpClientFactory#create$lambda*`) drops those mutants silently.
- Failure scenario: the adversary pass reports no surviving mutants for an inverted `logHttp` check because none were generated.
- Proposed fix: add to design §3: "The timeout, JSON and logging config sits in `create`'s lambdas, which `mutation-testing` excludes by name. That's accepted for this change: C20–C23 and A15 cover it. A follow-up can narrow the exclusion." Or move the `if (logHttp)` decision out of the config lambda.
- Upstream: no

## Security analysis

### Trust boundaries
- **HTTP error response → client error model** (`toNetworkError`, `parseProblem`). Attacker: whoever controls the response (backend or infra in release, LAN in debug). Crafted bodies can at most cause a wrong error message. Stopped by the status fallback, "never throws", dropped `title`/`detail`, exact `fromWire`, and category always from status. The error body has no size limit; accepted because only the first-party backend sends it in release.
- **`Retry-After` → retry delay.** A huge, negative or malformed header could lock users out of login. Stopped by the 1–86 400 s ASCII-digit rule (D17, C10), and the delay is read only on 429 (C13).
- **Success response → generated DTOs.** Unknown fields or enum values cause at most a decoding failure. Stopped by `ignoreUnknownKeys` and enums as `String` (D5).
- **Client request → server.** A `null` for an absent PATCH field is prevented by "Absent optional request fields are not sent" (A15).
- **HTTP traffic → log sinks.** Anyone who can read device logs could read tokens and passwords. Open on purpose in debug (D10). In release, see S1 and S2.
- **Build flag → logging switch.** No active attacker; risk is a release artifact computing `isDebug = true`. Not verified anywhere (S2).
- **Backend checkout → `api/openapi.json` → generator.** Code injection through spec names. First-party source, committed copy visible in diffs, pinned generator. No finding.

### Test versus production
- **Release builds don't log HTTP traffic (A19, C23).** The tests watch only Kermit; Ktor's default logger writes to stdout. See S1.
- **The release flag is false in release artifacts.** Tests pass `isDebug` by hand; `FLAG_DEBUGGABLE` and `Platform.isDebugBinary` are never checked in a release build. See S2.
- **`title`/`detail` never reach features.** `ApiProblem` has no text field, so the type enforces it. No gap.

## Assumptions safe to leave implicit
| Assumption | Where it is implied | Why it is safe |
|---|---|---|
| The pre-commit hook is active, so the commit gate runs | spec "SHALL run before every commit" | Single-developer repo; `core.hooksPath=.githooks` is set; agent commits go through PRISM directly. |
| Byte comparison is stable (line endings, encoding) | design §5 | macOS only; the sync copies bytes; no formatter touches `api/openapi.json`. |
| `cardigan.backend.dir` is a usable absolute path | design §5 | A wrong path fails loudly. |
| Error bodies are small and UTF-8 | design §2 `bodyAsText()` | Shared `api-conventions` requires UTF-8; proxy error pages are small. |
| No nullable response fields, so `explicitNulls = false` can't hide a missing required field | design Risks | Snapshot has no `nullable`; shared "Null values" says so for v1. |
| No `default` values in request schemas | design §3 | Snapshot has no `default` keywords; a dropped required field fails loudly with 400 `REQUIRED`. |
| `RefreshTokenTransportDto` still generates after the enum is stripped | design §4 | Becomes a `string` alias; task 2.4's compile check fails loudly otherwise. |
| `retryAfter` is relative to response receipt | design §1 | Gap until read is milliseconds; mob-auth-connect defines its own timing. |
| Logcat truncates long entries (~4 KB) | spec "Debug build" | Debug-only diagnostics. |
| Kermit runs with default config (min severity Verbose) | design §3, C22, A18 | Nothing else configures Kermit; a later change would fail C22/A18 loudly. |
| Generated sources are skipped by detekt and ktlint | design Context | Both plugins exclude files under `buildDir`; `CodeExclusions` holds `*.generated.*`. |
| The debug flag reflects the build type | design §3 Koin | Already gates the auth fixture (see S2 for the release check). |
| Swapping Kermit's global log writer in tests doesn't race | tests.md notes | JVM test classes run sequentially per fork; native tests run sequentially. |

## New abstractions
- `ApiErrorCode`, `FieldErrorCode` (`:core:domain`): fine as is. Documented, D7, list matches shared `api-errors`.
- `ApiFieldError`, `ApiProblem` (`:core:domain`): fine as is. Needed so features map codes without seeing DTOs.
- `NetworkError : DataError` (`:core:domain`): keep. Design §1 explains why it wraps `DataError.Network`.
- `toNetworkError`, `parseProblem`, `parseRetryAfter`, `MAX_RETRY_AFTER` (`:core:data`, internal): fine as is (see A3/T4/D1 for how `parseProblem` decodes).
- `KermitHttpLogger` (`:core:data`, internal): fine as is. Thin adapter required by D10.
- `HttpClientFactory.CONNECT_TIMEOUT`/`REQUEST_TIMEOUT`, `create(engine, logHttp)`: fine as is.
- `fun coreDataModule(logHttp)`: fine as is. Callers named in tasks.
- `requestTimeout` parameter on the helpers: fine as is.
- Convention plugins `openapi` and `openapi.root`, `prepareOpenApiSpec`: keep. Enum stripping is documented; the root/module split follows `api/` living at the root.

## Coverage
- Artifacts reviewed: decisions.md, proposal.md, specs/api-client/spec.md, design.md, tasks.md, tests.md (non-standard)
- Missing artifacts: none
- Testability: all 10 requirements and their scenarios, plus A01–A24 and C01–C24. Flagged 6 requirements and 4 scenarios directly; tests C08, C17, C19, C20, A15, A19 have findings. Checked against Ktor 3.6.1 and kotlinx-serialization-json 1.13.0 sources. Not checked: whether the generator adds `@EncodeDefault` (T5 assumes it doesn't).
- Security: 7 trust boundaries and 3 invariants examined. D10 and D13 not challenged.
- Hidden assumptions: not applicable: process lifetime, concurrency, idempotency, clock and time zones, locale, quotas, rollout. Could not check the generator's multiplatform output or whether Kermit's OSLog writer redacts dynamic strings.
- Design contract: code mode. Checked against `openspec/config.yaml`, CLAUDE.md, `.claude/tdd/project.md`, main specs `code-style`, `mutation-testing`, `test-coverage`, shared `api-errors`, the existing networking code, build setup and the backend snapshot. The kotlinx quoted-number behavior is from library sources, not a run.
- Reviewers that did not complete: none
- Findings dropped because their evidence did not exist: 0
- Findings dropped because they challenged decisions.md: 0
- Merged duplicates: A1/T1, T2/A2 (kept major), A3/T4/D1, S1/T6

## Applied changes
All 18 findings were applied on 2026-12-10 at the user's request ("apply the recommendations"). Where a finding offered alternatives, the recommended option was used. For T2/A2, T2's wording was used.
- Files changed: proposal.md, specs/api-client/spec.md, design.md, tasks.md, tests.md (the user confirmed the tests.md edits).
- Spec additions: scenarios "Backend checkout on an older revision", "Null field error", "Retry-After on another status", "Configured limits", "Server does not accept the connection". The A5 message rule was moved from the drift requirement into its own scenario to stay under the strict length limit.
- tests.md additions: A25 (null field error), A26 (Retry-After on 503), A27 (connect and socket timeout exceptions → REQUEST_TIMEOUT). Task 1.1 now covers A01–A27.
- Stale non-standard artifacts the user chose not to update: none.
- Contradictions with decisions.md: possibly D9. It says the timeouts are "set once in HttpClientFactory for both platforms: 15 s connect", and the spec now says iOS applies no separate connect limit. The configuration is still the same on both platforms, so decisions.md was left unchanged. Confirm or amend D9 if you want the platform difference recorded there.
- Accepted risks: none.
- `openspec validate mob-api-client --strict`: passes.
- Several majors were fixed, so the new wording has not been reviewed yet. A re-run in a fresh session is recommended.
