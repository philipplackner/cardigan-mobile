package com.plcoding.cardiganapp.tooling.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.psiUtil.getStrictParentOfType

/**
 * Reports a composable that collects a ViewModel's one-time event flow without `ObserveAsEvents`:
 * inside a `@Composable` function or its lambdas, a `collect`, `collectLatest`, `collectAsState` or
 * `collectAsStateWithLifecycle` call on `x.property`, where `x` is a `ViewModel` subclass and the
 * property is a `Flow` but not a `StateFlow`. Needs type resolution. Inactive unless the config activates it.
 */
class ObserveEventsWithObserveAsEvents(
    config: Config,
) : Rule(
        config,
        "A ViewModel's one-time event flow must be collected with ObserveAsEvents.",
    ),
    RequiresAnalysisApi {
    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val calleeName = (expression.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
        if (calleeName !in COLLECT_CALLS) return
        val call = expression.parent as? KtQualifiedExpression ?: return
        if (call.selectorExpression != expression) return
        val flowAccess = call.receiverExpression as? KtQualifiedExpression ?: return
        val property = flowAccess.selectorExpression as? KtNameReferenceExpression ?: return
        if (!expression.isInComposable()) return

        val isEventFlow =
            analyze(expression) {
                val ownerType = flowAccess.receiverExpression.expressionType ?: return@analyze false
                val flowType = flowAccess.expressionType ?: return@analyze false
                ownerType.isSubtypeOf(VIEW_MODEL) && flowType.isSubtypeOf(FLOW) && !flowType.isSubtypeOf(STATE_FLOW)
            }
        if (!isEventFlow) return

        val name = property.getReferencedName()
        report(Finding(Entity.from(expression), "'$name' is a one-time event flow. Collect it with ObserveAsEvents."))
    }

    private fun KtCallExpression.isInComposable(): Boolean =
        getStrictParentOfType<KtNamedFunction>()
            ?.annotationEntries
            ?.any { it.shortName?.asString() == COMPOSABLE } == true

    private companion object {
        val COLLECT_CALLS = setOf("collect", "collectLatest", "collectAsState", "collectAsStateWithLifecycle")
        const val COMPOSABLE = "Composable"
        val VIEW_MODEL = ClassId.topLevel(FqName("androidx.lifecycle.ViewModel"))
        val FLOW = ClassId.topLevel(FqName("kotlinx.coroutines.flow.Flow"))
        val STATE_FLOW = ClassId.topLevel(FqName("kotlinx.coroutines.flow.StateFlow"))
    }
}
