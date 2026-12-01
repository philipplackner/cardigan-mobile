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
