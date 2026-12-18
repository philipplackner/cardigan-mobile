package com.plcoding.cardiganapp.tooling.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFinallySection
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtReferenceExpression
import org.jetbrains.kotlin.psi.psiUtil.parents

/**
 * Reports every use of `NonCancellable` that is not inside a `finally` block of the same function.
 * `NonCancellable` is only for cleanup in `finally`; work that must outlive a cancelled caller runs in an
 * injected application scope. Matches by name, so it needs no type resolution and also covers iOS-only
 * source sets. Inactive unless the config activates it.
 */
class NonCancellableOutsideFinally(
    config: Config,
) : Rule(
        config,
        "NonCancellable is only allowed for cleanup in a finally block.",
    ) {
    override fun visitReferenceExpression(expression: KtReferenceExpression) {
        super.visitReferenceExpression(expression)
        if (expression !is KtNameReferenceExpression) return
        if (expression.getReferencedName() != NON_CANCELLABLE) return
        if (expression.isInDirective() || expression.isInFinally()) return
        report(Finding(Entity.from(expression), MESSAGE))
    }

    private fun KtNameReferenceExpression.isInDirective(): Boolean =
        parents.any { it is KtImportDirective || it is KtPackageDirective }

    private fun KtNameReferenceExpression.isInFinally(): Boolean =
        parents
            .takeWhile { it !is KtNamedFunction && it !is KtClassOrObject }
            .any { it is KtFinallySection }

    private companion object {
        const val NON_CANCELLABLE = "NonCancellable"
        const val MESSAGE =
            "NonCancellable is only for cleanup in a finally block. " +
                "For work that must outlive the caller, run it in an injected application scope."
    }
}
