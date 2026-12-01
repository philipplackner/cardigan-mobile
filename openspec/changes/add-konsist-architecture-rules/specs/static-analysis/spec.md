# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
