# static-analysis Specification

## Purpose

Lets developers run static analysis on the mobile codebase from the terminal on demand: detekt for code smells and likely bugs, Konsist for architecture rules, and a project rule set for custom detekt rules.

## Requirements

### Requirement: One command runs detekt on the whole codebase
Running `./gradlew detekt` SHALL run detekt on every module that applies the detekt convention plugin and on the build-logic included build. All KMP modules, `:androidApp` and `:tooling` opt in.

#### Scenario: Whole codebase
- **WHEN** a developer runs `./gradlew detekt`
- **THEN** detekt analyzes the Kotlin sources of every KMP module, `:androidApp`, `:tooling` and build-logic

#### Scenario: Module without the plugin
- **WHEN** a module does not apply the detekt convention plugin
- **THEN** `./gradlew detekt` does not analyze it

### Requirement: One module runs through its task path
A single module SHALL be analyzed with `./gradlew <module path>:detekt`. There SHALL be no property to select modules.

#### Scenario: Single module
- **WHEN** a developer runs `./gradlew :feature:boards:data:detekt`
- **THEN** only `:feature:boards:data` is analyzed

### Requirement: detekt fails on any finding
A detekt run SHALL fail when it reports at least one finding and SHALL succeed when it reports none. There SHALL be no baseline file: every finding in existing code counts.

#### Scenario: Finding present
- **WHEN** an analyzed file has a finding from an active rule
- **THEN** the detekt command fails and names the rule, file and line

#### Scenario: No findings
- **WHEN** no analyzed file has a finding
- **THEN** the detekt command succeeds

### Requirement: Production and test code are analyzed
detekt SHALL analyze the production and test source sets of every opted-in module. Generated sources under build directories SHALL NOT be analyzed.

#### Scenario: Test code
- **WHEN** a file in a module's `commonTest`, `androidHostTest`, `androidDeviceTest`, `iosTest` or `src/test` has a finding
- **THEN** `./gradlew detekt` reports it

#### Scenario: Generated code
- **WHEN** a generated file (compose resources, BuildKonfig, OpenAPI DTOs) would break a rule
- **THEN** `./gradlew detekt` does not report it

### Requirement: Type resolution where the platform allows it
Code compiled for Android (`commonMain`, `androidMain`, Android host tests and JVM code) SHALL be analyzed with type resolution. `iosMain` and `iosTest` SHALL be analyzed without type resolution, so rules that need type information are skipped there.

#### Scenario: iOS-only file
- **WHEN** a file in `iosMain` breaks a rule that does not need type information
- **THEN** `./gradlew detekt` reports it

#### Scenario: Shared file with a type-aware finding
- **WHEN** a file in `commonMain` breaks an active rule that needs type information
- **THEN** `./gradlew detekt` reports it

### Requirement: Default rules with project overrides
detekt SHALL use its default active rules, changed only by the overrides in `config/detekt/detekt.yml`. Rules that check formatting covered by ktlint SHALL be inactive, and no ktlint wrapper rules SHALL run.

#### Scenario: Formatting is left to ktlint
- **WHEN** a file's only problems are a 130-character line and trailing whitespace
- **THEN** `./gradlew detekt` reports no `MaxLineLength` and no `TrailingWhitespace` finding

### Requirement: build-logic uses default rules only
build-logic SHALL be analyzed with the same detekt version and `config/detekt/detekt.yml`, without the `cardigan` rule set.

#### Scenario: build-logic finding
- **WHEN** a convention plugin source file has a finding from a default rule
- **THEN** `./gradlew detekt` reports it and fails

### Requirement: HTML and SARIF reports
Each detekt run SHALL write an HTML and a SARIF report per analyzed module. `./gradlew detekt` SHALL also write one merged SARIF report under `build/reports/detekt/` of the root project.

#### Scenario: Reports after a run
- **WHEN** a developer runs `./gradlew detekt`, whether it passes or fails
- **THEN** each analyzed module has an HTML and a SARIF report, and the root has one merged SARIF report

### Requirement: Mocking library imports are reported in test code
The `cardigan` rule set SHALL contain the rule `NoMockingLibraries`. It SHALL report every import of a declaration in `org.mockito` or `io.mockk` or their subpackages, including star and aliased imports, in test source sets only.

#### Scenario: MockK import in a test
- **WHEN** a file in a test source set contains `import io.mockk.every`
- **THEN** detekt reports `cardigan:NoMockingLibraries` at that import

#### Scenario: Star and aliased imports
- **WHEN** a test file contains `import org.mockito.*` or `import org.mockito.Mockito.mock as m`
- **THEN** each import is reported

#### Scenario: Production code
- **WHEN** a file in `commonMain` imports `io.mockk.every`
- **THEN** `NoMockingLibraries` does not report it

#### Scenario: Suppressed import
- **WHEN** a test file annotated `@file:Suppress("NoMockingLibraries")` imports `io.mockk.every`
- **THEN** `NoMockingLibraries` does not report it

### Requirement: Mocking rule message
Each `NoMockingLibraries` finding SHALL have the message `Import of '<path>' is not allowed. Use fakes instead of mocking libraries.`, where `<path>` is the import path as written without an alias, including `.*` for star imports.

#### Scenario: Plain import message
- **WHEN** a test file contains `import io.mockk.every`
- **THEN** the finding's message is `Import of 'io.mockk.every' is not allowed. Use fakes instead of mocking libraries.`

#### Scenario: Star import message
- **WHEN** a test file contains `import io.mockk.*`
- **THEN** the finding's message is `Import of 'io.mockk.*' is not allowed. Use fakes instead of mocking libraries.`

#### Scenario: Aliased import message
- **WHEN** a test file contains `import org.mockito.Mockito.mock as m`
- **THEN** the finding's message is `Import of 'org.mockito.Mockito.mock' is not allowed. Use fakes instead of mocking libraries.`

### Requirement: Mocking rule is off unless configured
`NoMockingLibraries` SHALL report nothing unless the detekt config activates it. `config/detekt/detekt.yml` SHALL activate it.

#### Scenario: Not configured
- **WHEN** detekt runs with a config that does not mention the `cardigan` rule set
- **THEN** `NoMockingLibraries` reports nothing

### Requirement: Mocking rule ignores everything but those imports
`NoMockingLibraries` SHALL NOT report fully qualified references without an import, imports of packages that only share a name prefix with `org.mockito` or `io.mockk`, or imports that differ from them only in letter case.

#### Scenario: Fully qualified reference
- **WHEN** a test file calls `io.mockk.mockk<Foo>()` without importing it
- **THEN** `NoMockingLibraries` does not report it

#### Scenario: Similar package name
- **WHEN** a test file imports `io.mockkfake.Thing` or `org.mockitox.Thing`
- **THEN** `NoMockingLibraries` does not report it

#### Scenario: Different letter case
- **WHEN** a test file imports `Org.Mockito.Mockito`
- **THEN** `NoMockingLibraries` does not report it

### Requirement: Konsist checks run on demand
Running `./gradlew konsist` SHALL run all Konsist checks and nothing else. It SHALL fail when a check fails.

#### Scenario: Konsist run
- **WHEN** a developer runs `./gradlew konsist`
- **THEN** the Konsist checks run and the unit tests of the custom detekt rules do not

### Requirement: Domain code stays free of other layers and frameworks
A Konsist check SHALL fail when a file in `:core:domain` or a feature domain module (any source set, whatever its package line says) imports from `*.data`, `*.presentation`, `*.designsystem`, `io.ktor`, `org.koin`, `androidx` (including `androidx.compose`), `org.jetbrains.compose` or `kotlinx.serialization`.

#### Scenario: Domain imports Ktor
- **WHEN** a file in `:feature:boards:domain` imports `io.ktor.client.HttpClient`
- **THEN** `./gradlew konsist` fails and names the file and import

#### Scenario: Domain imports kotlinx.serialization
- **WHEN** a file in `:core:domain` imports `kotlinx.serialization.Serializable`
- **THEN** `./gradlew konsist` fails and names the file and import

#### Scenario: Domain file without a package line
- **WHEN** a file in `:feature:cards:domain` has no package line and imports `io.ktor.client.HttpClient`
- **THEN** `./gradlew konsist` fails and names the file and import

#### Scenario: Clean domain
- **WHEN** domain files import only the Kotlin standard library, kotlinx libraries other than kotlinx.serialization, and other domain packages
- **THEN** the check passes

### Requirement: One command runs both tools
Running `./gradlew staticAnalysis` SHALL run detekt and the Konsist checks. It SHALL run both even when one fails, and fail afterwards if either failed.

#### Scenario: detekt fails
- **WHEN** detekt has a finding and the Konsist checks pass
- **THEN** `./gradlew staticAnalysis` still runs the Konsist checks, then fails

### Requirement: Static analysis stays on demand
detekt and Konsist SHALL run only when one of their tasks is requested. The gate commands, `testAndroidHostTest`, `check`, `coverageReport` and `mutationReport` SHALL NOT run them or include `:tooling`.

#### Scenario: Gate run
- **WHEN** a developer runs the gate commands
- **THEN** no detekt task and no Konsist check runs

#### Scenario: check run
- **WHEN** a developer runs `./gradlew check`
- **THEN** no detekt task and no Konsist check runs

### Requirement: Custom rule tests run separately
`./gradlew :tooling:test` SHALL run the unit tests of the custom detekt rules and SHALL NOT run the Konsist checks.

#### Scenario: Rule tests
- **WHEN** a developer runs `./gradlew :tooling:test`
- **THEN** the `NoMockingLibraries` tests run and no Konsist check runs

### Requirement: Repository and data source functions return typed results
A Konsist check SHALL fail when a function of a `*Repository` or `*DataSource` interface in a domain module or `*.domain` package does not return the project's `Result` or `EmptyResult` (`com.plcoding.cardiganapp.core.domain.util`), or a `kotlinx.coroutines.flow` `Flow`, `StateFlow` or `SharedFlow` of one. Type names SHALL be resolved from the file's package, imports and aliases. Properties SHALL NOT be checked.

#### Scenario: Function returns a plain value
- **WHEN** a domain interface `LabelRepository` declares `suspend fun labels(): List<Label>`
- **THEN** `./gradlew konsist` fails and names the interface and function

#### Scenario: Function returns Unit
- **WHEN** a domain interface `CardRepository` declares `suspend fun deleteCard(id: Uuid)` with no return type
- **THEN** `./gradlew konsist` fails

#### Scenario: Accepted return types
- **WHEN** functions of a domain `*Repository` or `*DataSource` interface return `Result<Board, BoardLoadError>`, `EmptyResult<DataError.Network>`, `Flow<Result<List<Board>, DataError>>` or `StateFlow<EmptyResult<DataError>>`
- **THEN** the check passes

#### Scenario: Kotlin's Result
- **WHEN** a domain `*Repository` function returns `Result<List<String>>` and the file doesn't import the project's `Result`, so the name refers to `kotlin.Result`
- **THEN** `./gradlew konsist` fails and names the interface and function

#### Scenario: Import alias
- **WHEN** a file imports `com.plcoding.cardiganapp.core.domain.util.Result as DomainResult` and a domain `*Repository` function returns `DomainResult<Int, DataError>`
- **THEN** the check passes

#### Scenario: Flow of a plain value
- **WHEN** a domain `*Repository` function returns `Flow<List<Board>>`
- **THEN** `./gradlew konsist` fails

#### Scenario: Property is not checked
- **WHEN** a domain `*Repository` interface declares `val boards: StateFlow<List<BoardSummary>?>`
- **THEN** the check does not report it

#### Scenario: Domain module file without a package line
- **WHEN** a file in `:feature:cards:domain` has no package line and declares `interface DemoRepository { fun getItems(): List<String> }`
- **THEN** `./gradlew konsist` fails and names `DemoRepository.getItems`

#### Scenario: Other interfaces
- **WHEN** a domain interface not named `*Repository` or `*DataSource` declares `suspend fun logout()`
- **THEN** the check does not report it

### Requirement: Presentation code does not reach the network or data layer
A Konsist check SHALL fail when a file in a feature presentation module, `:core:presentation` or `:core:designsystem` (any source set, whatever its package line says) imports from `io.ktor` or from a `*.data` package.

#### Scenario: Presentation imports Ktor
- **WHEN** a file in `:feature:labels:presentation` imports `io.ktor.client.HttpClient`
- **THEN** `./gradlew konsist` fails and names the file and import

#### Scenario: Presentation imports a data package
- **WHEN** a file in `:feature:boards:presentation` imports `com.plcoding.cardiganapp.feature.boards.data.InMemoryBoardRepository`
- **THEN** `./gradlew konsist` fails

#### Scenario: Presentation file without a package line
- **WHEN** a file in `:feature:labels:presentation` has no package line and imports `io.ktor.client.HttpClient`
- **THEN** `./gradlew konsist` fails and names the file and import

#### Scenario: Clean presentation
- **WHEN** presentation files import domain, core presentation, design system, Compose and Koin packages only
- **THEN** the check passes

### Requirement: Screen states are immutable data classes
A Konsist check SHALL fail when a class named `<Name>State` in a `*.presentation` package has a class `<Name>ViewModel` in the same package and is not a data class, has a `var` property, or has a property typed `MutableList`, `MutableMap`, `MutableSet`, `MutableStateFlow` or `Array`.

#### Scenario: Mutable property
- **WHEN** `LabelsState` next to `LabelsViewModel` declares `var query: String`
- **THEN** `./gradlew konsist` fails and names the class and property

#### Scenario: Mutable collection type
- **WHEN** `BoardListState` next to `BoardListViewModel` declares `val boards: MutableList<BoardItemUi>`
- **THEN** `./gradlew konsist` fails

#### Scenario: Not a data class
- **WHEN** `NewBoardState` next to `NewBoardViewModel` is a plain class
- **THEN** `./gradlew konsist` fails

#### Scenario: State without a ViewModel
- **WHEN** a sealed interface `BoardLoadState` has no `BoardLoadViewModel` in its package
- **THEN** the check does not report it

#### Scenario: Immutable screen state
- **WHEN** a screen state is a data class with only `val` properties of read-only types such as `List`
- **THEN** the check passes

### Requirement: Screen composables do not take or obtain a ViewModel
A Konsist check SHALL fail when a `@Composable` function whose name ends in `Screen` has a parameter whose type name ends in `ViewModel`, or calls `koinViewModel` or `viewModel` in its body.

#### Scenario: ViewModel parameter
- **WHEN** `LabelsScreen` declares a parameter `viewModel: LabelsViewModel`
- **THEN** `./gradlew konsist` fails and names the function

#### Scenario: ViewModel obtained inside
- **WHEN** `BoardListScreen` calls `koinViewModel<BoardListViewModel>()`
- **THEN** `./gradlew konsist` fails

#### Scenario: Root composable
- **WHEN** `LabelsRoot` takes a `LabelsViewModel` and passes state and `onAction` to `LabelsScreen`
- **THEN** the check passes

### Requirement: Konsist scope covers every source set in use
A Konsist check SHALL fail when the project scope that the checks read contains no Kotlin file from one of these source sets: `commonMain`, `androidMain`, `iosMain`, `commonTest`, `androidHostTest`, `iosTest`, `androidDeviceTest`.

#### Scenario: Source set missing from scope
- **WHEN** the scope contains no file from `iosTest`
- **THEN** `./gradlew konsist` fails and names `iosTest`

#### Scenario: All source sets present
- **WHEN** the scope contains files from all seven source sets
- **THEN** the check passes

### Requirement: No architecture check passes on an empty selection
Every Konsist architecture check SHALL fail when the declarations or files it selects are empty, instead of passing.

#### Scenario: Selection is empty
- **WHEN** the declarations a check selects (for example domain `*Repository` interfaces) are not found in the scope
- **THEN** that check fails with a message saying it matched nothing

### Requirement: Every KMP module has commonMain and commonTest
A Konsist check SHALL fail when a KMP module (`:composeApp`, the core modules or the feature modules) has no `src/commonMain` folder or no `src/commonTest` folder. A folder counts when it exists on disk, even if it holds only a `.gitkeep` file. `:androidApp` and `:tooling` SHALL NOT be checked.

#### Scenario: Missing commonTest
- **WHEN** `feature/labels/domain/src/commonTest` does not exist
- **THEN** `./gradlew konsist` fails and names the module and folder

#### Scenario: Placeholder folder
- **WHEN** a module's `src/commonTest` folder holds only a `.gitkeep` file
- **THEN** the check passes for that module

#### Scenario: App shell
- **WHEN** `:androidApp` has no `commonTest` folder
- **THEN** the check does not report it

### Requirement: Tests sit in the package of the class they are named after
A Konsist check SHALL fail when a test class named `<Name>Test` or `<Name>UiTest` in a module's test source sets has a class, interface or object `<Name>` in that module's production source sets, and none of those `<Name>` declarations is in the test's package. Test classes whose `<Name>` matches no production declaration SHALL NOT be checked.

#### Scenario: Misplaced test
- **WHEN** `LabelsViewModelTest` is in `com.plcoding.cardiganapp.feature.labels.presentation.fakes` and `LabelsViewModel` is in `com.plcoding.cardiganapp.feature.labels.presentation`
- **THEN** `./gradlew konsist` fails and names the test class and the expected package

#### Scenario: UI test
- **WHEN** a test class `ToastHostUiTest` sits in the package of the class `ToastHost` declared in the same module
- **THEN** the check passes

#### Scenario: Subject is a function
- **WHEN** `CardDetailScreenUiTest` exists and `CardDetailScreen` is only a function, not a class, interface or object
- **THEN** the check does not report it

#### Scenario: Scenario-named test
- **WHEN** `LabelsFlowUiTest` exists and the module has no production declaration `LabelsFlow`
- **THEN** the check does not report it

#### Scenario: Name in several packages
- **WHEN** a module declares `Mapper` in two packages and `MapperTest` sits in one of them
- **THEN** the check passes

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
