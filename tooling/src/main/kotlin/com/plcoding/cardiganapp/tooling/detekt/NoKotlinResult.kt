package com.plcoding.cardiganapp.tooling.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtTypeReference

/**
 * Reports every type reference to `kotlin.Result` and every call of a `kotlin.Result` member,
 * companion function or extension function. The project uses its own `Result` from
 * `com.plcoding.cardiganapp.core.domain.util`. Needs type resolution. Inactive unless the config activates it.
 */
class NoKotlinResult(
    config: Config,
) : Rule(
        config,
        "kotlin.Result is not allowed. Use the project's Result instead.",
    ),
    RequiresAnalysisApi {
    override fun visitTypeReference(typeReference: KtTypeReference) {
        super.visitTypeReference(typeReference)
        val isKotlinResult = analyze(typeReference) { typeReference.type.isKotlinResult() }
        if (isKotlinResult) reportAt(typeReference)
    }

    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val callsKotlinResult =
            analyze(expression) {
                val signature =
                    expression
                        .resolveToCall()
                        ?.singleFunctionCallOrNull()
                        ?.signature
                        ?: return@analyze false
                signature.symbol.callableId
                    ?.classId in RESULT_CLASSES ||
                    signature.symbol.receiverParameter
                        ?.returnType
                        ?.isKotlinResult() == true
            }
        if (callsKotlinResult) reportAt(expression)
    }

    private fun KaType.isKotlinResult(): Boolean = this is KaClassType && classId == RESULT

    private fun reportAt(element: KtElement) {
        report(Finding(Entity.from(element), MESSAGE))
    }

    private companion object {
        const val MESSAGE =
            "kotlin.Result is not allowed. Use the project's Result from com.plcoding.cardiganapp.core.domain.util."
        val RESULT = ClassId.topLevel(FqName("kotlin.Result"))
        val RESULT_CLASSES = setOf(RESULT, RESULT.createNestedClassId(Name.identifier("Companion")))
    }
}
