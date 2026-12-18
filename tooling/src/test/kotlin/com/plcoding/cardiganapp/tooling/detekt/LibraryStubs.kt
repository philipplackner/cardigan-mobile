package com.plcoding.cardiganapp.tooling.detekt

/**
 * Minimal sources for the library types the rules resolve. They copy only the FQ names and the type
 * relationships the rules read, so `:tooling` needs no Android, Compose or coroutines artifacts.
 */
internal object LibraryStubs {
    val coroutines =
        """
        package kotlinx.coroutines

        interface CoroutineScope
        object GlobalScope : CoroutineScope
        interface Job
        interface Deferred<out T> : Job
        object NonCancellable : Job

        suspend fun <T> withContext(context: Job, block: suspend CoroutineScope.() -> T): T = TODO()
        fun CoroutineScope.launch(block: suspend CoroutineScope.() -> Unit): Job = TODO()
        fun <T> CoroutineScope.async(block: suspend CoroutineScope.() -> T): Deferred<T> = TODO()
        fun <T> runBlocking(block: suspend CoroutineScope.() -> T): T = TODO()
        """.trimIndent()

    val coroutinesTest =
        """
        package kotlinx.coroutines.test

        import kotlinx.coroutines.CoroutineScope

        interface TestScope : CoroutineScope
        fun runTest(testBody: suspend TestScope.() -> Unit): Unit = TODO()
        """.trimIndent()

    val flow =
        """
        package kotlinx.coroutines.flow

        import kotlinx.coroutines.CoroutineScope
        import kotlinx.coroutines.Job

        fun interface FlowCollector<in T> { suspend fun emit(value: T) }
        interface Flow<out T> { suspend fun collect(collector: FlowCollector<T>) }
        interface SharedFlow<out T> : Flow<T>
        interface StateFlow<out T> : SharedFlow<T> { val value: T }
        interface MutableStateFlow<T> : StateFlow<T>
        class SharingStarted { companion object { val Eagerly: SharingStarted = TODO() } }

        suspend fun <T> Flow<T>.collectLatest(action: suspend (T) -> Unit): Unit = TODO()
        fun <T> Flow<T>.shareIn(scope: CoroutineScope, started: SharingStarted): SharedFlow<T> = TODO()
        fun <T> Flow<T>.launchIn(scope: CoroutineScope): Job = TODO()
        """.trimIndent()

    val lifecycle =
        """
        package androidx.lifecycle

        import kotlinx.coroutines.CoroutineScope

        abstract class ViewModel
        val ViewModel.viewModelScope: CoroutineScope get() = TODO()
        """.trimIndent()

    val lifecycleCompose =
        """
        package androidx.lifecycle.compose

        import androidx.compose.runtime.Composable
        import androidx.compose.runtime.State
        import kotlinx.coroutines.flow.Flow
        import kotlinx.coroutines.flow.StateFlow

        @Composable fun <T> StateFlow<T>.collectAsStateWithLifecycle(): State<T> = TODO()
        @Composable fun <T> Flow<T>.collectAsStateWithLifecycle(initialValue: T): State<T> = TODO()
        """.trimIndent()

    val composeRuntime =
        """
        package androidx.compose.runtime

        import kotlinx.coroutines.CoroutineScope
        import kotlinx.coroutines.flow.Flow
        import kotlinx.coroutines.flow.StateFlow

        annotation class Composable
        interface State<out T> { val value: T }

        @Composable fun <T> StateFlow<T>.collectAsState(): State<T> = TODO()
        @Composable fun <T> Flow<T>.collectAsState(initial: T): State<T> = TODO()
        @Composable fun LaunchedEffect(key1: Any?, block: suspend CoroutineScope.() -> Unit): Unit = TODO()
        """.trimIndent()

    val gradleLogging =
        """
        package org.gradle.api.logging

        interface Logger { fun lifecycle(message: String) }
        """.trimIndent()

    /** Each stub with the file it goes into. */
    val all: List<Pair<String, String>> =
        listOf(
            "Coroutines.kt" to coroutines,
            "CoroutinesTest.kt" to coroutinesTest,
            "Flow.kt" to flow,
            "Lifecycle.kt" to lifecycle,
            "LifecycleCompose.kt" to lifecycleCompose,
            "ComposeRuntime.kt" to composeRuntime,
            "GradleLogging.kt" to gradleLogging,
        )

    fun writeTo(project: DetektTestProject) {
        all.forEach { (name, content) -> project.write("stubs/src/main/kotlin/$name", content) }
    }
}
