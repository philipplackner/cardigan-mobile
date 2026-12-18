package com.plcoding.cardiganapp.tooling.detekt

import dev.detekt.api.Config
import dev.detekt.api.Configuration
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtDelegatedSuperTypeEntry
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtSuperTypeCallEntry

/**
 * Reports a class that could be an `object`: it has no constructor parameters, no secondary constructor and
 * no mutable state. Mutable state is a `var`, a `lateinit` property, a delegated property other than
 * `by lazy`, or a `val` whose type (or one of its type arguments) is a known mutable type or declares a `var`.
 * Known mutable types are mutable collections and maps with all their subtypes (`ArrayList`, `HashMap`,
 * `HashSet`, ...), arrays, `StringBuilder`, `MutableSharedFlow`, `SendChannel`, `Mutex`, `Semaphore` and atomics.
 *
 * Skips classes that can't or shouldn't become objects: abstract, open, sealed, data, value, enum, annotation,
 * inner, expect, actual and local classes, classes with type parameters, a superclass or interface delegation,
 * test classes, and classes with a supertype listed in [ignoredSupertypes]. Needs type resolution.
 * Inactive unless the config activates it.
 */
class ClassCouldBeObject(
    config: Config,
) : Rule(
        config,
        "A class without constructor parameters and without mutable state should be an object.",
    ),
    RequiresAnalysisApi {
    @Configuration("fully qualified supertypes whose implementations are created by reflection and must stay classes")
    private val ignoredSupertypes: List<String> by config(listOf("dev.detekt.api.RuleSetProvider"))

    override fun visitClass(klass: KtClass) {
        super.visitClass(klass)
        if (!klass.isStructurallyObjectLike()) return
        val couldBeObject =
            analyze(klass) {
                !hasIgnoredSupertype(klass) &&
                    klass.declarations
                        .filterIsInstance<KtProperty>()
                        .none { holdsMutableState(it) }
            }
        if (couldBeObject) {
            report(
                Finding(
                    Entity.atName(klass),
                    "'${klass.name}' has no constructor parameters and no mutable state. Make it an object.",
                ),
            )
        }
    }

    private fun KtClass.isStructurallyObjectLike(): Boolean =
        this !is KtEnumEntry &&
            !isInterface() &&
            !isEnum() &&
            !isAnnotation() &&
            !isData() &&
            !isSealed() &&
            !isInner() &&
            !isValue() &&
            !isInline() &&
            !isLocal &&
            EXCLUDING_MODIFIERS.none { hasModifier(it) } &&
            typeParameters.isEmpty() &&
            primaryConstructorParameters.isEmpty() &&
            secondaryConstructors.isEmpty() &&
            superTypeListEntries.none { it is KtSuperTypeCallEntry || it is KtDelegatedSuperTypeEntry } &&
            !hasTestFunctions()

    private fun KtClass.hasTestFunctions(): Boolean =
        declarations.filterIsInstance<KtNamedFunction>().any { function ->
            function.annotationEntries.any { it.shortName?.asString() in TEST_ANNOTATIONS }
        }

    private fun KaSession.hasIgnoredSupertype(klass: KtClass): Boolean =
        klass.superTypeListEntries
            .mapNotNull { it.typeReference?.type }
            .flatMap { sequenceOf(it) + it.allSupertypes }
            .any { (it as? KaClassType)?.classId?.asFqNameString() in ignoredSupertypes }

    private fun KaSession.holdsMutableState(property: KtProperty): Boolean {
        if (property.isVar || property.hasModifier(KtTokens.LATEINIT_KEYWORD)) return true
        val delegate = property.delegateExpression
        if (delegate != null && !delegate.isLazyCall()) return true
        if (property.initializer == null && delegate == null) return false
        return isMutable(property.returnType, depth = 0)
    }

    private fun KtExpression.isLazyCall(): Boolean =
        ((this as? KtCallExpression)?.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() == "lazy"

    private fun KaSession.isKnownMutable(type: KaClassType): Boolean =
        (sequenceOf<KaType>(type) + type.allSupertypes)
            .mapNotNull { (it as? KaClassType)?.classId }
            .any { it.isKnownMutable() }

    private fun KaSession.declaresVar(type: KaClassType): Boolean {
        val symbol = type.symbol as? KaClassSymbol ?: return false
        return symbol.memberScope.callables
            .any { it is KaPropertySymbol && !it.isVal }
    }

    private fun KaSession.isMutable(
        kaType: KaType,
        depth: Int,
    ): Boolean {
        val type = kaType.lowerBoundIfFlexible() as? KaClassType ?: return false
        if (isKnownMutable(type) || declaresVar(type)) return true
        return depth < MAX_TYPE_ARGUMENT_DEPTH &&
            type.typeArguments.any { argument -> argument.type?.let { isMutable(it, depth + 1) } == true }
    }

    private fun ClassId.isKnownMutable(): Boolean {
        val fqName = asFqNameString()
        val packageName = packageFqName.asString()
        return fqName in MUTABLE_TYPES ||
            packageName in ATOMIC_PACKAGES ||
            (packageName == "kotlin" && shortClassName.asString().endsWith("Array"))
    }

    private companion object {
        const val MAX_TYPE_ARGUMENT_DEPTH = 3
        val EXCLUDING_MODIFIERS =
            listOf(KtTokens.ABSTRACT_KEYWORD, KtTokens.OPEN_KEYWORD, KtTokens.EXPECT_KEYWORD, KtTokens.ACTUAL_KEYWORD)
        val TEST_ANNOTATIONS = setOf("Test", "BeforeTest", "AfterTest", "BeforeEach", "AfterEach", "ParameterizedTest")
        val MUTABLE_TYPES =
            setOf(
                "kotlin.collections.MutableIterable",
                "kotlin.collections.MutableMap",
                "kotlin.collections.MutableIterator",
                "kotlin.text.StringBuilder",
                "java.lang.StringBuilder",
                "kotlinx.coroutines.flow.MutableSharedFlow",
                "kotlinx.coroutines.channels.SendChannel",
                "kotlinx.coroutines.sync.Mutex",
                "kotlinx.coroutines.sync.Semaphore",
            )
        val ATOMIC_PACKAGES = setOf("kotlin.concurrent.atomics", "kotlinx.atomicfu", "java.util.concurrent.atomic")
    }
}
