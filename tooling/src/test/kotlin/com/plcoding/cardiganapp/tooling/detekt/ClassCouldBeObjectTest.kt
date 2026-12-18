package com.plcoding.cardiganapp.tooling.detekt

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.detekt.api.Finding
import dev.detekt.test.TestConfig
import dev.detekt.test.lintWithContext
import dev.detekt.test.utils.createEnvironment
import kotlin.test.Test

class ClassCouldBeObjectTest {
    private val environment = createEnvironment()

    private fun lint(
        vararg lines: String,
        config: TestConfig = TestConfig("active" to true),
    ): List<Finding> =
        ClassCouldBeObject(config)
            .lintWithContext(environment, lines.joinToString("\n"), *STUBS)

    private fun lintClassBody(vararg body: String): List<Finding> =
        lint(
            "package com.example",
            "",
            "class Holder {",
            *body,
            "}",
        )

    private fun List<Finding>.lines() = map { it.entity.location.source.line }

    @Test
    fun `a class with an immutable logger val and an interface is reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "interface Logger { fun log(message: String) }",
                "class Tagged(val tag: String) { fun d(message: String) = Unit }",
                "",
                "internal class KermitHttpLogger : Logger {",
                "    private val kermit = Tagged(\"HTTP\")",
                "",
                "    override fun log(message: String) {",
                "        kermit.d(message)",
                "    }",
                "",
                "    private companion object {",
                "        const val TAG = \"HTTP\"",
                "    }",
                "}",
            )

        assertThat(findings.lines()).containsExactly(6)
    }

    @Test
    fun `classes without body, with only functions or with immutable vals are reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "class Empty",
                "class OnlyFunctions { fun one() = 1 }",
                "class ImmutableVals {",
                "    val name = \"x\"",
                "    val numbers = listOf(1, 2)",
                "    val lookup = mapOf(1 to \"a\")",
                "    val transform: (Int) -> Int = { it + 1 }",
                "    val cached by lazy { listOf(1) }",
                "    val fresh: MutableList<Int> get() = mutableListOf()",
                "}",
            )

        assertThat(findings.lines()).containsExactly(3, 4, 5)
    }

    @Test
    fun `the finding names the class and asks for an object`() {
        val findings = lint("package com.example", "", "class Empty")

        assertThat(findings.map { it.message }).containsExactly(
            "'Empty' has no constructor parameters and no mutable state. Make it an object.",
        )
    }

    @Test
    fun `var, lateinit and non-lazy delegated properties are mutable state`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import kotlin.properties.Delegates",
                "",
                "class WithVar { var count = 0 }",
                "class WithPrivateVar { private var count = 0 }",
                "class WithLateinit { lateinit var name: String }",
                "class WithObservable { val name: String by Delegates.notNull() }",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `mutable collections and maps from the standard library are mutable state`() {
        val types =
            listOf(
                "mutableListOf<Int>()",
                "mutableSetOf<Int>()",
                "mutableMapOf<Int, String>()",
                "ArrayList<Int>()",
                "HashMap<Int, String>()",
                "HashSet<Int>()",
                "LinkedHashMap<Int, String>()",
                "LinkedHashSet<Int>()",
                "ArrayDeque<Int>()",
                "mutableListOf<Int>().listIterator()",
            )

        types.forEach { initializer ->
            assertThat(lintClassBody("    private val state = $initializer"), name = initializer).isEmpty()
        }
    }

    @Test
    fun `a mutable type hidden behind a read-only declared type is still mutable state`() {
        val findings = lintClassBody("    private val state: MutableCollection<Int> = ArrayList()")

        assertThat(findings).isEmpty()
    }

    @Test
    fun `arrays and string builders are mutable state`() {
        listOf("arrayOf(1)", "IntArray(2)", "ByteArray(2)", "StringBuilder()").forEach { initializer ->
            assertThat(lintClassBody("    private val state = $initializer"), name = initializer).isEmpty()
        }
    }

    @Test
    fun `flows, channels, mutexes and atomics are mutable state`() {
        listOf(
            "kotlinx.coroutines.flow.MutableStateFlow(0)",
            "kotlinx.coroutines.flow.MutableSharedFlow<Int>()",
            "kotlinx.coroutines.channels.Channel<Int>()",
            "kotlinx.coroutines.sync.Mutex()",
            "kotlinx.coroutines.sync.Semaphore(1)",
            "kotlin.concurrent.atomics.AtomicInt(0)",
            "kotlinx.atomicfu.atomic(0)",
        ).forEach { initializer ->
            assertThat(lintClassBody("    private val state = $initializer"), name = initializer).isEmpty()
        }
    }

    @Test
    fun `a type that declares a var is mutable state`() {
        val findings =
            lint(
                "package com.example",
                "",
                "class SnackbarHost { var current: String? = null }",
                "open class Base { var count = 0 }",
                "class Derived : Base()",
                "",
                "class UsesHost { private val host = SnackbarHost() }",
                "class UsesInheritedVar { private val derived = Derived() }",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a mutable type argument is mutable state`() {
        val findings =
            lintClassBody(
                "    private val rows: List<MutableList<Int>> = listOf(mutableListOf())",
                "    private val byKey: Map<String, HashMap<Int, Int>> = emptyMap()",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `a lazy val of a mutable type is mutable state`() {
        val findings = lintClassBody("    private val cache by lazy { HashMap<Int, String>() }")

        assertThat(findings).isEmpty()
    }

    @Test
    fun `classes with constructors are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "class WithParameter(private val name: String)",
                "class WithPlainParameter(name: String) { val length = name.length }",
                "class WithSecondary { constructor(name: String) }",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `classes that can't become objects are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "abstract class AbstractThing",
                "open class OpenThing",
                "sealed class SealedThing",
                "enum class Kind { A }",
                "annotation class Marker",
                "class Outer(val x: Int) { inner class Inner }",
                "class Generic<T> { fun none(): T? = null }",
                "interface Source",
                "class Delegating : Source by object : Source {}",
                "fun local() { class Local }",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `classes with a superclass are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "open class ViewModel(val tag: String = \"\")",
                "class BoardViewModel : ViewModel()",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `test classes are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import kotlin.test.BeforeTest",
                "import kotlin.test.Test",
                "",
                "class ParserTest { @Test fun parses() = Unit }",
                "class SetupOnly { @BeforeTest fun setUp() = Unit }",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `implementations of an ignored supertype are not reported, directly or through an interface`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import dev.detekt.api.RuleSetProvider",
                "",
                "interface CustomProvider : RuleSetProvider",
                "class Direct : RuleSetProvider",
                "class Indirect : CustomProvider",
            )

        assertThat(findings).isEmpty()
    }

    @Test
    fun `ignored supertypes come from the config`() {
        val findings =
            lint(
                "package com.example",
                "",
                "import dev.detekt.api.RuleSetProvider",
                "",
                "interface Plugin",
                "class GradlePlugin : Plugin",
                "class Provider : RuleSetProvider",
                config = TestConfig("active" to true, "ignoredSupertypes" to listOf("com.example.Plugin")),
            )

        assertThat(findings.lines()).containsExactly(7)
    }

    @Test
    fun `objects are not reported`() {
        val findings =
            lint(
                "package com.example",
                "",
                "object Already",
                "data object Route",
                "class Host { companion object { const val TAG = \"x\" } ; val name = \"x\"; var count = 0 }",
            )

        assertThat(findings).isEmpty()
    }

    private companion object {
        val FLOW_STUB =
            """
            package kotlinx.coroutines.flow

            interface Flow<out T>
            interface SharedFlow<out T> : Flow<T>
            interface StateFlow<out T> : SharedFlow<T> { val value: T }
            interface MutableSharedFlow<T> : SharedFlow<T>
            interface MutableStateFlow<T> : StateFlow<T>, MutableSharedFlow<T> { override var value: T }
            fun <T> MutableStateFlow(value: T): MutableStateFlow<T> = TODO()
            fun <T> MutableSharedFlow(): MutableSharedFlow<T> = TODO()
            """.trimIndent()

        val CHANNEL_STUB =
            """
            package kotlinx.coroutines.channels

            interface SendChannel<in E>
            interface ReceiveChannel<out E>
            interface Channel<E> : SendChannel<E>, ReceiveChannel<E>
            fun <E> Channel(): Channel<E> = TODO()
            """.trimIndent()

        val SYNC_STUB =
            """
            package kotlinx.coroutines.sync

            interface Mutex
            interface Semaphore
            fun Mutex(): Mutex = TODO()
            fun Semaphore(permits: Int): Semaphore = TODO()
            """.trimIndent()

        val ATOMICFU_STUB =
            """
            package kotlinx.atomicfu

            class AtomicRef<T>(value: T)
            fun <T> atomic(value: T): AtomicRef<T> = TODO()
            """.trimIndent()

        val RULE_SET_STUB =
            """
            package dev.detekt.api

            interface RuleSetProvider
            """.trimIndent()

        val STUBS = arrayOf(FLOW_STUB, CHANNEL_STUB, SYNC_STUB, ATOMICFU_STUB, RULE_SET_STUB)
    }
}
