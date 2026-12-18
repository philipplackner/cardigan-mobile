# api-client Specification

## Purpose
Defines how the mobile app talks to the Cardigan API on Android and iOS: how its copy of the contract stays in step with the backend, how responses and failures reach features, request timeouts, and HTTP logging in debug builds.

## Requirements

### Requirement: The contract copy comes from the backend snapshot
The app SHALL keep a committed copy of the backend's OpenAPI snapshot and generate its DTOs from that copy for Android and iOS. A sync command SHALL replace the copy with the snapshot from the developer's backend checkout. It SHALL fail with a message naming the missing setting or file when the checkout location is not configured or holds no snapshot.

#### Scenario: Sync with a configured backend
- **WHEN** a developer runs the sync with a backend checkout that holds a snapshot
- **THEN** the committed copy is byte-identical to that snapshot

#### Scenario: Backend location missing
- **WHEN** a developer runs the sync without a configured backend checkout
- **THEN** the sync fails and its message names the missing setting

#### Scenario: Snapshot missing
- **WHEN** the configured backend checkout holds no snapshot file
- **THEN** the sync fails, names the expected file path, and the committed copy is unchanged

#### Scenario: Both platforms build from the copy
- **WHEN** the app is built for Android and for iOS with `local.properties` holding only the base URLs (no `cardigan.backend.dir`)
- **THEN** both builds succeed with DTOs generated from the committed copy, without a backend checkout

### Requirement: Drift from the backend snapshot is caught before commit
A drift check SHALL fail when the committed contract copy differs from the snapshot in the configured backend checkout, and its message SHALL name the sync command without claiming which side is newer. It SHALL pass without comparing when no backend checkout is configured. It SHALL run before every commit that changes the contract copy, the core data module or a feature data module.

#### Scenario: Backend ahead of the copy
- **WHEN** the backend snapshot differs from the committed copy and a commit changes a feature data module
- **THEN** the commit is blocked and the message tells the developer to run the sync

#### Scenario: Backend checkout on an older revision
- **WHEN** the committed copy differs from the snapshot because the backend checkout is on an older branch
- **THEN** the message says the copy differs from the backend checkout and that the checkout must be on the backend revision the app targets before syncing

#### Scenario: Copy up to date
- **WHEN** the committed copy equals the backend snapshot
- **THEN** the drift check passes

#### Scenario: No backend configured
- **WHEN** no backend checkout is configured
- **THEN** the drift check passes and reports that it skipped the comparison

#### Scenario: Unrelated commit
- **WHEN** a commit changes only presentation code
- **THEN** the drift check does not run

### Requirement: Failed calls carry the problem details
When an error response is valid problem details, the failure SHALL report the HTTP status category as before, the top-level code, and every field error with its field, code and, when present, `min` and `max`. `title` and `detail` SHALL NOT be passed on. Shared `api-errors` defines the codes and fields.

#### Scenario: Validation failure
- **WHEN** a call gets 400 `VALIDATION_FAILED` with field errors `name` `TOO_LONG` `max` 100 and `key` `REQUIRED`
- **THEN** the failure has the bad-request category, the code `VALIDATION_FAILED` and both field errors in response order, with `max` 100 on `name` and no limits on `key`

#### Scenario: Conflict with a field
- **WHEN** a call gets 409 `CONFLICT` with field error `key` `ALREADY_USED`
- **THEN** the failure has the conflict category, the code `CONFLICT` and the field error `key` `ALREADY_USED`

#### Scenario: Error without field errors
- **WHEN** a call gets 404 `NOT_FOUND` with an empty `fieldErrors`
- **THEN** the failure has the not-found category, the code `NOT_FOUND` and no field errors

### Requirement: Unknown codes keep the status category
A top-level or field error code the app does not know SHALL be reported as unknown, while the status category and all other parts of the problem are kept. Top-level codes SHALL match exactly. Field error codes SHALL match ignoring case and surrounding whitespace.

#### Scenario: New top-level code
- **WHEN** a call gets 409 with a code the app does not know
- **THEN** the failure has the conflict category and an unknown code

#### Scenario: Top-level code in another case
- **WHEN** a call gets 404 with the code `not_found`
- **THEN** the failure has the not-found category and an unknown code

#### Scenario: Field code in another case
- **WHEN** a call gets 400 `VALIDATION_FAILED` with field error code ` required ` for `name`
- **THEN** the field error for `name` has the code `REQUIRED`

#### Scenario: New field code
- **WHEN** a call gets 400 `VALIDATION_FAILED` with a field error code the app does not know for `name`
- **THEN** the failure has the code `VALIDATION_FAILED` and a field error for `name` with an unknown code

### Requirement: Error bodies that are not problem details fall back to the status
When an error response has no body, a body that is not problem details, or problem details that can't be read, lack a field shared `api-errors` requires, hold a `null` field error, or have a `min` or `max` that is not an integer, the failure SHALL report the status category with no problem details. Such a failure SHALL NOT be reported as a decoding failure.

#### Scenario: Proxy error page
- **WHEN** a call gets 502 with an HTML body
- **THEN** the failure has the server-error category and no problem details

#### Scenario: Truncated problem
- **WHEN** a call gets 500 with `application/problem+json` content that is not valid JSON
- **THEN** the failure has the server-error category and no problem details

#### Scenario: Incomplete problem
- **WHEN** a call gets 409 with a body holding `code` `CONFLICT` and `fieldErrors` but no `title`
- **THEN** the failure has the conflict category and no problem details

#### Scenario: Broken field error
- **WHEN** a call gets 400 `VALIDATION_FAILED` whose only field error has no `field`
- **THEN** the failure has the bad-request category and no problem details

#### Scenario: Null field error
- **WHEN** a call gets 400 `VALIDATION_FAILED` whose `fieldErrors` is `[null]`
- **THEN** the failure has the bad-request category and no problem details

#### Scenario: Empty body
- **WHEN** a call gets 401 with no body
- **THEN** the failure has the unauthorized category and no problem details

### Requirement: Rate-limited failures carry the retry delay
A 429 failure SHALL carry the `Retry-After` delay when the header is a whole number of seconds from 1 to 86 400 (24 hours), and no delay otherwise. Failures with any other status SHALL carry no delay. Shared `api-auth-tokens` "Auth endpoints are rate limited" defines the header.

#### Scenario: Valid header
- **WHEN** a call gets 429 `RATE_LIMITED` with `Retry-After: 30`
- **THEN** the failure has the too-many-requests category, the code `RATE_LIMITED` and a delay of 30 seconds

#### Scenario: Missing header
- **WHEN** a call gets 429 without `Retry-After`
- **THEN** the failure has the too-many-requests category and no delay

#### Scenario: Invalid header
- **WHEN** a call gets 429 with `Retry-After` set to `0`, `-5`, `1.5` or an HTTP date
- **THEN** the failure has no delay

#### Scenario: Delay above 24 hours
- **WHEN** a call gets 429 with `Retry-After: 86401`
- **THEN** the failure has no delay

#### Scenario: Retry-After on another status
- **WHEN** a call gets 503 with `Retry-After: 30`
- **THEN** the failure has the service-unavailable category and no delay

### Requirement: Successful responses tolerate additive contract changes
A successful response SHALL be decoded when it contains fields the app does not know, and when an enumerated field holds a value the app does not know. The value SHALL reach the data layer unchanged.

#### Scenario: New response field
- **WHEN** `GET /users/me` returns 200 with the documented fields plus an unknown field
- **THEN** the call succeeds with the documented values

#### Scenario: New enum value
- **WHEN** a label response holds a color the app does not know
- **THEN** the call succeeds and the data layer receives that color name

#### Scenario: Malformed success body
- **WHEN** `GET /users/me` returns 200 with a body missing the required `email`
- **THEN** the call fails with the decoding-failure category

### Requirement: Absent optional request fields are not sent
A request body SHALL omit every optional field the caller did not set, and SHALL NOT send it as `null`. This relies on v1 having no nullable request fields (shared `api-conventions` > Null values). The change that first adds a nullable request field SHALL define how the client sends an explicit `null` for it.

#### Scenario: Partial update
- **WHEN** a data source sends an update with only `name` set
- **THEN** the request body contains `name` and no other field

### Requirement: Requests time out the same on both platforms
The client SHALL configure the same limits on Android and iOS: 15 seconds to connect and 30 seconds for the whole request and between received bytes. A single call MAY set longer request and between-bytes limits. A timeout SHALL be reported with the timeout category, including a connect timeout. On iOS the engine applies no separate connect limit; the 30-second between-bytes limit also bounds connecting.

#### Scenario: Configured limits
- **WHEN** any request is sent without its own limit
- **THEN** it carries a 15-second connect, 30-second request and 30-second between-bytes limit

#### Scenario: Server does not accept the connection
- **WHEN** the connection is not set up within the connect limit
- **THEN** the call fails with the timeout category, not the no-internet category

#### Scenario: Slow server
- **WHEN** the server does not finish a response within 30 seconds
- **THEN** the call fails with the timeout category on both platforms

#### Scenario: Longer limit for one call
- **WHEN** a call sets a 120-second request limit and the server answers after 45 seconds
- **THEN** the call succeeds

### Requirement: HTTP traffic is logged only in debug builds
Debug builds SHALL log every request and response with method, URL, status, headers and bodies to the platform console, unredacted. Release builds SHALL NOT log HTTP traffic.

#### Scenario: Debug build
- **WHEN** a debug build sends a request
- **THEN** the app's log (Kermit, tag `HTTP`) receives its method, URL, headers and body and the response's status, headers and body

#### Scenario: Release build
- **WHEN** a release build sends a request
- **THEN** the HTTP client has no logging installed and nothing about the request or response reaches the app's log
