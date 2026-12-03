package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import kotlin.test.Test

class ObserveEventsWithObserveAsEventsTest {
    private val environment = createEnvironment()

    private fun lint(vararg lines: String): List<Finding> =
        ObserveEventsWithObserveAsEvents(TestConfig("active" to true)).lintWithContext(
            environment,
            (HEADER + lines).joinToString("\n"),
            LibraryStubs.coroutines,
            LibraryStubs.coroutinesTest,
            LibraryStubs.flow,
            LibraryStubs.lifecycle,
            LibraryStubs.lifecycleCompose,
            LibraryStubs.composeRuntime,
            APP_STUBS,
        )

    private fun List<Finding>.lines() = map { it.entity.location.source.line - HEADER.size }

    @Test
    fun `events collected in LaunchedEffect are reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel, onEvent: (BoardEvent) -> Unit) {",
                "    LaunchedEffect(Unit) { viewModel.events.collect { onEvent(it) } }",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `events collected as state are reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel) {",
                "    val event = viewModel.events.collectAsStateWithLifecycle(null)",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3)
    }

    @Test
    fun `every collecting call on a shared or plain event flow is reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel) {",
                "    LaunchedEffect(Unit) {",
                "        viewModel.events.collectLatest { }",
                "        viewModel.sharedEvents.collect { }",
                "    }",
                "    val a = viewModel.events.collectAsState(null)",
                "    val b = viewModel.sharedEvents.collectAsStateWithLifecycle(null)",
                "}",
            )

        assertThat(findings.lines()).containsExactly(4, 5, 7, 8)
    }

    @Test
    fun `ObserveAsEvents is not reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel, onEvent: (BoardEvent) -> Unit) {",
                "    ObserveAsEvents(viewModel.events) { event -> onEvent(event) }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a StateFlow is not reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel) {",
                "    val state = viewModel.state.collectAsStateWithLifecycle()",
                "    LaunchedEffect(Unit) { viewModel.state.collect { } }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `collection through a local variable or a scope function is not reported`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel) {",
                "    val events = viewModel.events",
                "    LaunchedEffect(Unit) { events.collect { } }",
                "    LaunchedEffect(Unit) { with(viewModel) { events.collect { } } }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `collection outside a composable is not reported`() {
        val findings =
            lint(
                "class BoardViewModelTest {",
                "    fun emitsEvents() = runTest {",
                "        val viewModel = BoardViewModel()",
                "        viewModel.events.test { }",
                "        viewModel.events.collect { }",
                "    }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a flow property of a class that is not a ViewModel is not reported`() {
        val findings =
            lint(
                "class EventBus { val events: Flow<BoardEvent> = TODO() }",
                "",
                "@Composable",
                "fun BoardRoot(bus: EventBus) {",
                "    LaunchedEffect(Unit) { bus.events.collect { } }",
                "}",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `the message names the collected property`() {
        val findings =
            lint(
                "@Composable",
                "fun BoardRoot(viewModel: BoardViewModel) {",
                "    LaunchedEffect(Unit) { viewModel.events.collect { } }",
                "    LaunchedEffect(Unit) { viewModel.sharedEvents.collect { } }",
                "}",
            )

        assertThat(findings.map { it.message }).containsExactly(
            "'events' is a one-time event flow. Collect it with ObserveAsEvents.",
            "'sharedEvents' is a one-time event flow. Collect it with ObserveAsEvents.",
        )
    }

    private companion object {
        val HEADER =
            listOf(
                "package com.example",
                "",
                "import androidx.compose.runtime.Composable",
                "import androidx.compose.runtime.LaunchedEffect",
                "import androidx.compose.runtime.collectAsState",
                "import androidx.lifecycle.compose.collectAsStateWithLifecycle",
                "import com.example.app.BoardEvent",
                "import com.example.app.BoardViewModel",
                "import com.example.app.ObserveAsEvents",
                "import com.example.app.test",
                "import kotlinx.coroutines.flow.Flow",
                "import kotlinx.coroutines.flow.collectLatest",
                "import kotlinx.coroutines.test.runTest",
                "",
            )

        val APP_STUBS =
            """
            package com.example.app

            import androidx.compose.runtime.Composable
            import androidx.lifecycle.ViewModel
            import kotlinx.coroutines.flow.Flow
            import kotlinx.coroutines.flow.SharedFlow
            import kotlinx.coroutines.flow.StateFlow

            interface BoardEvent
            data class BoardState(val name: String = "")

            class BoardViewModel : ViewModel() {
                val state: StateFlow<BoardState> = TODO()
                val events: Flow<BoardEvent> = TODO()
                val sharedEvents: SharedFlow<BoardEvent> = TODO()
            }

            @Composable fun <T> ObserveAsEvents(flow: Flow<T>, onEvent: (T) -> Unit): Unit = TODO()

            suspend fun <T> Flow<T>.test(validate: suspend () -> Unit): Unit = TODO()
            """.trimIndent()
    }
}
