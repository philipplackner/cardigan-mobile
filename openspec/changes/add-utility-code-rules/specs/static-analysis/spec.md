## ADDED Requirements

### Requirement: Blocking and global coroutine calls are reported
detekt SHALL report every call of `kotlinx.coroutines.runBlocking` and every `GlobalScope.launch` and `GlobalScope.async` call in production and test code of every analyzed module. The `runBlocking` finding's message SHALL say to use suspend functions, or `runTest` in tests. Source sets analyzed without type resolution (`iosMain`, `iosTest`) are not checked, see "Type resolution where the platform allows it".

#### Scenario: runBlocking in a test
- **WHEN** a file in `commonTest` calls `runBlocking { repository.load() }`
- **THEN** `./gradlew detekt` reports the call and fails

#### Scenario: GlobalScope in production code
- **WHEN** a file in `commonMain` calls `GlobalScope.launch { sync() }`
- **THEN** `./gradlew detekt` reports it

#### Scenario: Structured coroutines
- **WHEN** a ViewModel calls `viewModelScope.launch { load() }` and a test uses `runTest { }`
- **THEN** neither is reported

### Requirement: GlobalScope imports are reported
detekt SHALL report every import of `kotlinx.coroutines.GlobalScope` in production and test code of every analyzed module. The message SHALL say that `GlobalScope` is forbidden and to use a lifecycle-bound scope.

#### Scenario: GlobalScope passed as a scope
- **WHEN** a file in `commonMain` imports `kotlinx.coroutines.GlobalScope` and calls `flow.shareIn(GlobalScope, SharingStarted.Eagerly)`
- **THEN** `./gradlew detekt` reports the import with that message

#### Scenario: Other coroutine imports
- **WHEN** a file imports `kotlinx.coroutines.CoroutineScope` and `kotlinx.coroutines.launch`
- **THEN** no import finding is reported

### Requirement: runCatching is reported
detekt SHALL report every call of `kotlin.runCatching`, with or without a receiver, in production and test code. The message SHALL say that it catches `CancellationException` and to use try/catch with the specific exception instead. Source sets analyzed without type resolution (`iosMain`, `iosTest`) are not checked, see "Type resolution where the platform allows it".

#### Scenario: Parsing with runCatching
- **WHEN** a file in `commonMain` contains `runCatching { Instant.parse(text) }.getOrNull()`
- **THEN** `./gradlew detekt` reports the `runCatching` call with that message

#### Scenario: Receiver form
- **WHEN** a test file contains `json.runCatching { decode(text) }`
- **THEN** the call is reported

#### Scenario: try/catch
- **WHEN** code catches `IllegalArgumentException` around `Instant.parse(text)` with try/catch
- **THEN** no finding is reported

### Requirement: collectAsState is reported
detekt SHALL report every call of `androidx.compose.runtime.collectAsState`, on a `Flow` or a `StateFlow`, in production and test code. The message SHALL say to use `collectAsStateWithLifecycle`. Source sets analyzed without type resolution (`iosMain`, `iosTest`) are not checked, see "Type resolution where the platform allows it".

#### Scenario: collectAsState on state
- **WHEN** a Root composable calls `viewModel.state.collectAsState()`
- **THEN** `./gradlew detekt` reports it with that message

#### Scenario: Lifecycle-aware collection
- **WHEN** a Root composable calls `viewModel.state.collectAsStateWithLifecycle()`
- **THEN** no finding is reported

### Requirement: Console output is reported
detekt SHALL report every call of `kotlin.io.println` and `kotlin.io.print` in production and test code and in build-logic. The message SHALL say to use a real logger (Kermit). Source sets analyzed without type resolution (`iosMain`, `iosTest`) are not checked, see "Type resolution where the platform allows it".

#### Scenario: println in a test
- **WHEN** a test prints a timing with `println("took $duration")`
- **THEN** `./gradlew detekt` reports it

#### Scenario: Gradle logger
- **WHEN** a build-logic task writes output with `logger.lifecycle("HTML: $path")`
- **THEN** no finding is reported

### Requirement: Only the project's method bans apply
The method-call ban SHALL contain only `runBlocking`, `runCatching`, `collectAsState`, `println` and `print`. detekt's default entries for that rule (the `BigDecimal` constructors and `measureTimeMillis`) SHALL NOT be reported.

#### Scenario: Default entry
- **WHEN** JVM code in `:tooling` calls `measureTimeMillis { run() }`
- **THEN** no method-call ban finding is reported

### Requirement: kotlin.Result is reported
The `cardigan` rule set SHALL contain the rule `NoKotlinResult`. It SHALL report every type reference to `kotlin.Result` and every call of a `kotlin.Result` member, companion function or extension function, in production and test code. Uses of the project's `Result` SHALL NOT be reported. Source sets analyzed without type resolution (`iosMain`, `iosTest`) are not checked, see "Type resolution where the platform allows it".

#### Scenario: Return type
- **WHEN** a file outside `com.plcoding.cardiganapp.core.domain.util` that doesn't import the project's `Result` declares `fun parse(): Result<Int>`
- **THEN** `NoKotlinResult` reports the type reference

#### Scenario: Companion call
- **WHEN** a test calls `Result.success(1)` and the name resolves to `kotlin.Result`
- **THEN** `NoKotlinResult` reports it

#### Scenario: Chained after runCatching
- **WHEN** code contains `runCatching { load() }.getOrNull()`
- **THEN** the method-call ban reports `runCatching` and `NoKotlinResult` reports `getOrNull`

#### Scenario: Project Result
- **WHEN** a file imports `com.plcoding.cardiganapp.core.domain.util.Result` and declares `fun load(): Result<Board, DataError>`
- **THEN** `NoKotlinResult` reports nothing

### Requirement: kotlin.Result message
Each `NoKotlinResult` finding SHALL have the message `kotlin.Result is not allowed. Use the project's Result from com.plcoding.cardiganapp.core.domain.util.`

#### Scenario: Message
- **WHEN** `NoKotlinResult` reports `fun parse(): Result<Int>`
- **THEN** the finding's message is `kotlin.Result is not allowed. Use the project's Result from com.plcoding.cardiganapp.core.domain.util.`

### Requirement: One-time events are collected with ObserveAsEvents
The `cardigan` rule set SHALL contain the rule `ObserveEventsWithObserveAsEvents`. Inside a `@Composable` function or its lambdas, it SHALL report a `collect`, `collectLatest`, `collectAsState` or `collectAsStateWithLifecycle` call whose receiver is written `x.property`, where `x` is a `ViewModel` subclass and the property's type is a `Flow` or `SharedFlow` but not a `StateFlow`. Production and test code are checked, except `iosMain` and `iosTest` (no type resolution).

#### Scenario: Events collected in LaunchedEffect
- **WHEN** a Root composable contains `LaunchedEffect(Unit) { viewModel.events.collect { onEvent(it) } }`
- **THEN** `ObserveEventsWithObserveAsEvents` reports the `collect` call

#### Scenario: Events collected as state
- **WHEN** a composable calls `viewModel.events.collectAsStateWithLifecycle(null)`
- **THEN** the call is reported

#### Scenario: ObserveAsEvents
- **WHEN** a Root composable calls `ObserveAsEvents(viewModel.events) { event -> … }`
- **THEN** nothing is reported

#### Scenario: State flow
- **WHEN** a Root composable calls `viewModel.state.collectAsStateWithLifecycle()` and `state` is a `StateFlow`
- **THEN** nothing is reported

#### Scenario: Collected through a local variable or scope function
- **WHEN** a composable contains `val events = viewModel.events` followed by `LaunchedEffect(Unit) { events.collect { } }`, or `with(viewModel) { events.collect { } }`
- **THEN** nothing is reported

#### Scenario: Outside a composable
- **WHEN** a ViewModel test collects `viewModel.events` with Turbine inside `runTest`
- **THEN** nothing is reported

### Requirement: ObserveAsEvents rule message
Each `ObserveEventsWithObserveAsEvents` finding SHALL have the message `'<property>' is a one-time event flow. Collect it with ObserveAsEvents.`, where `<property>` is the name of the collected property.

#### Scenario: Message
- **WHEN** the rule reports `viewModel.events.collect { }`
- **THEN** the finding's message is `'events' is a one-time event flow. Collect it with ObserveAsEvents.`

### Requirement: Screen state and events hold no string resource IDs
The `cardigan` rule set SHALL contain the rule `NoStringResourceInUiState`. In production code, it SHALL report a property of a class named `<Name>State` or `<Name>Event`, or of a class whose supertype list names such a `<Name>State` or `<Name>Event` class by simple name, nested or top-level, typed `StringResource` or `PluralStringResource` (nullable, or as a type argument). Referenced types SHALL NOT be followed.

#### Scenario: Direct property
- **WHEN** `LabelsState` declares `val error: StringResource?`
- **THEN** `NoStringResourceInUiState` reports the property

#### Scenario: Sealed event subtype
- **WHEN** `sealed interface BoardEvent` nests `data class ShowError(val message: StringResource) : BoardEvent`
- **THEN** the property is reported

#### Scenario: Top-level sealed event subtype
- **WHEN** `BoardEvent.kt` declares top-level `data class ShowError(val message: StringResource) : BoardEvent`
- **THEN** the property is reported

#### Scenario: Type argument
- **WHEN** `RegisterState` declares `val rules: List<PluralStringResource>`
- **THEN** the property is reported

#### Scenario: UiText
- **WHEN** `LabelsState` declares `val error: UiText?`
- **THEN** nothing is reported

#### Scenario: Wrapping type
- **WHEN** `RegisterState` declares `val emailServerError: AuthFieldMessage?` and `AuthFieldMessage` is an enum holding a `StringResource`
- **THEN** nothing is reported

#### Scenario: Other classes
- **WHEN** a design-system enum `LabelColor` declares `val displayName: StringResource`
- **THEN** nothing is reported

### Requirement: String resource rule message
Each `NoStringResourceInUiState` finding SHALL have the message `'<Class>.<property>' exposes a string resource ID. Use UiText instead.`, where `<Class>` is the simple name of the class that declares the property.

#### Scenario: Message
- **WHEN** the rule reports `LabelsState.error`
- **THEN** the finding's message is `'LabelsState.error' exposes a string resource ID. Use UiText instead.`

#### Scenario: Message for a nested subtype
- **WHEN** the rule reports `message` of `BoardEvent.ShowError`
- **THEN** the finding's message is `'ShowError.message' exposes a string resource ID. Use UiText instead.`

### Requirement: Hardcoded UI text is reported in presentation code
The `cardigan` rule set SHALL contain the rule `HardcodedUiText`. It SHALL report every string literal whose literal parts contain at least one letter, in the production source sets of the feature presentation modules, `:core:presentation`, `:core:designsystem` and `:composeApp`. Templates count by their literal parts only.

#### Scenario: Text in a composable
- **WHEN** a composable in `:feature:labels:presentation` calls `Text("No labels yet")`
- **THEN** `HardcodedUiText` reports the literal

#### Scenario: Template with words
- **WHEN** a ViewModel builds `"$count cards"`
- **THEN** the literal is reported

#### Scenario: Values and separators
- **WHEN** presentation code contains `"$name"`, `""`, `":"`, `"\n"` or `"-$grouped"`
- **THEN** none of them is reported

#### Scenario: Other script
- **WHEN** presentation code contains `"Größe"`
- **THEN** the literal is reported

#### Scenario: Test code
- **WHEN** a file in `commonTest` of `:feature:boards:presentation` contains `UiText.DynamicString("first")`
- **THEN** `HardcodedUiText` reports nothing

#### Scenario: Other layers
- **WHEN** a file in `:feature:boards:data` contains `"boards"`
- **THEN** `HardcodedUiText` reports nothing

### Requirement: Hardcoded text message depends on where it is
A `HardcodedUiText` finding inside a `@Composable` function SHALL have the message `Hardcoded UI text. Use stringResource(Res.string.…). If the text can't be localized, add @Suppress("HardcodedUiText") with a one-line comment saying why.` Anywhere else, the message SHALL be the same with `Use UiText.Resource.` in place of `Use stringResource(Res.string.…).`

#### Scenario: Composable
- **WHEN** the literal is inside a function annotated `@Composable`
- **THEN** the message starts with `Hardcoded UI text. Use stringResource(Res.string.…).`

#### Scenario: ViewModel
- **WHEN** the literal is in a ViewModel function
- **THEN** the message starts with `Hardcoded UI text. Use UiText.Resource.`

### Requirement: DynamicString with hardcoded text has its own message
When the reported literal is the argument of `UiText.DynamicString(…)`, the `HardcodedUiText` finding SHALL have the message `Hardcoded text in UiText.DynamicString. Use UiText.Resource (or stringResource() in a composable). If the text can't be localized, pass it as a plain String and add @Suppress("HardcodedUiText") with a one-line comment saying why.` and no other finding for that literal.

#### Scenario: Literal
- **WHEN** a ViewModel creates `UiText.DynamicString("Something went wrong")`
- **THEN** exactly one finding is reported, with the DynamicString message

#### Scenario: Variable
- **WHEN** a ViewModel creates `UiText.DynamicString(board.name)`
- **THEN** nothing is reported

### Requirement: Technical string contexts are allowed
`HardcodedUiText` SHALL NOT report a literal that is:
- the initializer of a `const val`
- an annotation argument
- a `key`, `contentType` or `testTag` argument
- the message of `error`, `require` or `check`
- the `label` argument of a call imported from `androidx.compose.animation`

#### Scenario: Constants and annotations
- **WHEN** code declares `const val KEY_NAME = "new_board_name"` and `@SerialName("picking")`
- **THEN** nothing is reported

#### Scenario: Keys and test tags
- **WHEN** a composable contains `item(key = "error") { … }` and `Modifier.testTag("board_strip")`
- **THEN** nothing is reported

#### Scenario: Developer messages
- **WHEN** code contains `error("No AppTheme around this composable")`
- **THEN** nothing is reported

#### Scenario: Animation label
- **WHEN** a composable calls `rememberInfiniteTransition(label = "spinner")`, imported from `androidx.compose.animation.core`
- **THEN** nothing is reported

#### Scenario: UI parameter named label
- **WHEN** a composable calls `FilterButton(label = "Labels", …)` from the design system
- **THEN** the literal is reported

### Requirement: Previews are skipped
`HardcodedUiText` SHALL NOT report literals in files named `*Preview.kt` or `*Previews.kt`, or inside a function annotated `@Preview`, wherever that function lives. It SHALL also skip a private function or property whose every reference in its file sits inside a `@Preview` function or inside another such skipped declaration. A private declaration without references, or with a reference outside previews, is still checked.

#### Scenario: Preview function in a component file
- **WHEN** `Menu.kt` has a `@Preview` function containing `MenuItem(text = "Rename", …)`
- **THEN** nothing is reported for it

#### Scenario: Preview file
- **WHEN** `BoardListScreenPreviews.kt` contains `UiText.DynamicString("12 cards")`
- **THEN** nothing is reported

#### Scenario: Component next to a preview
- **WHEN** the same `Menu.kt` has a non-preview composable calling `Text("Board")`
- **THEN** that literal is reported

#### Scenario: Sample helper used only by previews
- **WHEN** `Boards.kt` has `private fun BoardsSamples()` containing `BoardTile(name = "Board name", …)`, and only a `@Preview` function calls it
- **THEN** nothing is reported for it

#### Scenario: Private helper used outside previews
- **WHEN** a private composable containing `Text("Shared")` is called from a `@Preview` function and from a non-preview composable
- **THEN** the literal is reported

### Requirement: Hardcoded text can be suppressed at the site
A `HardcodedUiText` finding SHALL be silenced by `@Suppress("HardcodedUiText")` on the literal's expression, an enclosing declaration or the file.

#### Scenario: Suppressed debug text
- **WHEN** a debug-only composable is annotated `@Suppress("HardcodedUiText")` and contains `text = "Expire session"`
- **THEN** nothing is reported

### Requirement: Utility rules are off unless configured
`NoKotlinResult`, `ObserveEventsWithObserveAsEvents`, `NoStringResourceInUiState` and `HardcodedUiText` SHALL report nothing unless the detekt config activates them. `config/detekt/detekt.yml` SHALL activate all four, with the source sets and modules their requirements name.

#### Scenario: Not configured
- **WHEN** detekt runs with a config that does not mention these rules
- **THEN** none of them reports anything
