package com.plcoding.cardiganapp.tooling.detekt

import com.intellij.psi.util.PsiTreeUtil
import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtEscapeStringTemplateEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType
import org.jetbrains.kotlin.psi.psiUtil.getStrictParentOfType
import org.jetbrains.kotlin.psi.psiUtil.parents

/**
 * Reports string literals whose literal parts contain a letter, so UI text goes through string resources.
 * Templates count by their literal parts only. Works without type resolution.
 *
 * Always allowed: `const val` initializers, annotation arguments, `key`, `contentType` and `testTag`
 * arguments, `error`/`require`/`check` messages, and the `label` argument of calls imported from
 * `androidx.compose.animation`. Files named `*Preview.kt` or `*Previews.kt`, functions annotated
 * `@Preview`, and private functions and properties of the file that only previews use (directly or through
 * other such helpers) are skipped. Inactive unless the config activates it.
 */
class HardcodedUiText(
    config: Config,
) : Rule(
        config,
        "UI text must come from string resources.",
    ) {
    private var previewOnlyDeclarations: Set<KtNamedDeclaration> = emptySet()

    override fun preVisit(root: KtFile) {
        previewOnlyDeclarations = root.previewOnlyDeclarations()
    }

    override fun visitStringTemplateExpression(expression: KtStringTemplateExpression) {
        super.visitStringTemplateExpression(expression)
        if (!expression.hasLetters() || expression.isAllowed()) return
        val message =
            when {
                expression.isDynamicStringArgument() -> DYNAMIC_STRING_MESSAGE
                expression.nearestNamedFunction()?.hasAnnotation(COMPOSABLE) == true -> COMPOSABLE_MESSAGE
                else -> DEFAULT_MESSAGE
            }
        report(Finding(Entity.from(expression), message))
    }

    private fun KtStringTemplateExpression.hasLetters(): Boolean =
        entries.any { entry ->
            when (entry) {
                is KtLiteralStringTemplateEntry -> entry.text.any(Char::isLetter)
                is KtEscapeStringTemplateEntry -> entry.unescapedValue.any(Char::isLetter)
                else -> false
            }
        }

    private fun KtStringTemplateExpression.isAllowed(): Boolean =
        containingKtFile.isPreviewFile() ||
            parents.filterIsInstance<KtNamedFunction>().any { it.hasAnnotation(PREVIEW) } ||
            parents.any { it in previewOnlyDeclarations } ||
            isConstInitializer() ||
            getStrictParentOfType<KtAnnotationEntry>() != null ||
            isTechnicalArgument() ||
            isDeveloperMessage() ||
            isAnimationLabel()

    private fun KtFile.isPreviewFile(): Boolean = PREVIEW_FILE_SUFFIXES.any { name.endsWith(it) }

    // Matched by name, since private declarations are only visible in their file.
    private fun KtFile.previewOnlyDeclarations(): Set<KtNamedDeclaration> {
        val previews = collectDescendantsOfType<KtNamedFunction> { it.hasAnnotation(PREVIEW) }
        val candidates =
            collectDescendantsOfType<KtNamedDeclaration> {
                (it is KtNamedFunction || it is KtProperty) && it.hasModifier(KtTokens.PRIVATE_KEYWORD) &&
                    previews.none { preview -> PsiTreeUtil.isAncestor(preview, it, false) }
            }.groupBy { it.name }
        val references = collectDescendantsOfType<KtNameReferenceExpression>().groupBy { it.getReferencedName() }
        val previewOnly = mutableSetOf<KtNamedDeclaration>()
        var changed = true
        while (changed) {
            changed = false
            candidates.forEach { (name, declarations) ->
                if (declarations.all { it in previewOnly }) return@forEach
                val outside =
                    references[name].orEmpty().filter { reference ->
                        declarations.none { PsiTreeUtil.isAncestor(it, reference, false) }
                    }
                val usedOnlyByPreviews =
                    outside.isNotEmpty() &&
                        outside.all { reference ->
                            (previews + previewOnly).any { PsiTreeUtil.isAncestor(it, reference, false) }
                        }
                if (usedOnlyByPreviews) {
                    previewOnly += declarations
                    changed = true
                }
            }
        }
        return previewOnly
    }

    private fun KtStringTemplateExpression.isConstInitializer(): Boolean {
        val property = parent as? KtProperty ?: return false
        return property.initializer == this && property.hasModifier(KtTokens.CONST_KEYWORD)
    }

    private fun KtStringTemplateExpression.valueArgument(): KtValueArgument? =
        (parent as? KtValueArgument)?.takeIf { it.getArgumentExpression() == this }

    private fun KtStringTemplateExpression.argumentCall(): KtCallExpression? =
        valueArgument()?.parent?.parent as? KtCallExpression

    private fun KtStringTemplateExpression.isTechnicalArgument(): Boolean {
        val argument = valueArgument() ?: return false
        val name =
            argument
                .getArgumentName()
                ?.asName
                ?.asString()
        if (name in TECHNICAL_ARGUMENTS) return true
        return name == null && argumentCall()?.calleeName() == TEST_TAG
    }

    private fun KtStringTemplateExpression.isDeveloperMessage(): Boolean {
        if (argumentCall()?.calleeName() in DEVELOPER_MESSAGE_CALLS) return true
        val block = parent as? KtBlockExpression ?: return false
        if (block.statements.lastOrNull() != this) return false
        val lambda = (block.parent as? KtFunctionLiteral)?.parent as? KtLambdaExpression ?: return false
        val call = (lambda.parent as? KtLambdaArgument)?.parent as? KtCallExpression ?: return false
        return call.calleeName() in DEVELOPER_MESSAGE_CALLS
    }

    private fun KtStringTemplateExpression.isAnimationLabel(): Boolean {
        if (valueArgument()
                ?.getArgumentName()
                ?.asName
                ?.asString() != LABEL
        ) {
            return false
        }
        val calleeName = argumentCall()?.calleeName() ?: return false
        return containingKtFile.importDirectives.any { import ->
            !import.isAllUnder &&
                import.importedName?.asString() == calleeName &&
                import.importedFqName
                    ?.asString()
                    ?.startsWith(ANIMATION_PACKAGE_PREFIX) == true
        }
    }

    private fun KtStringTemplateExpression.isDynamicStringArgument(): Boolean {
        val call = argumentCall() ?: return false
        if (call.calleeName() != DYNAMIC_STRING) return false
        val qualified = call.parent as? KtDotQualifiedExpression
        return if (qualified != null && qualified.selectorExpression == call) {
            isUiTextReceiver(qualified.receiverExpression.text)
        } else {
            containingKtFile.importDirectives.any { it.importsDynamicString() }
        }
    }

    private fun KtElement.isUiTextReceiver(receiver: String): Boolean =
        when (receiver) {
            UI_TEXT_FQ_NAME -> {
                true
            }

            UI_TEXT -> {
                containingKtFile.packageFqName.asString() == UI_TEXT_PACKAGE ||
                    containingKtFile.importDirectives.any { it.importsUiText() }
            }

            else -> {
                false
            }
        }

    private fun KtImportDirective.importsUiText(): Boolean =
        if (isAllUnder) {
            importedFqName?.asString() == UI_TEXT_PACKAGE
        } else {
            importedName?.asString() == UI_TEXT && importedFqName?.asString() == UI_TEXT_FQ_NAME
        }

    private fun KtImportDirective.importsDynamicString(): Boolean =
        if (isAllUnder) {
            importedFqName?.asString() == UI_TEXT_FQ_NAME
        } else {
            importedName?.asString() == DYNAMIC_STRING &&
                importedFqName?.asString() == "$UI_TEXT_FQ_NAME.$DYNAMIC_STRING"
        }

    private fun KtExpression.nearestNamedFunction(): KtNamedFunction? = getStrictParentOfType<KtNamedFunction>()

    private fun KtNamedFunction.hasAnnotation(shortName: String): Boolean =
        annotationEntries.any { it.shortName?.asString() == shortName }

    private fun KtCallExpression.calleeName(): String? =
        (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

    private companion object {
        const val COMPOSABLE = "Composable"
        const val PREVIEW = "Preview"
        val PREVIEW_FILE_SUFFIXES = listOf("Preview.kt", "Previews.kt")
        val TECHNICAL_ARGUMENTS = setOf("key", "contentType", "testTag")
        const val TEST_TAG = "testTag"
        val DEVELOPER_MESSAGE_CALLS = setOf("error", "require", "check")
        const val LABEL = "label"
        const val ANIMATION_PACKAGE_PREFIX = "androidx.compose.animation."
        const val DYNAMIC_STRING = "DynamicString"
        const val UI_TEXT = "UiText"
        const val UI_TEXT_PACKAGE = "com.plcoding.cardiganapp.core.presentation.util"
        const val UI_TEXT_FQ_NAME = "$UI_TEXT_PACKAGE.$UI_TEXT"

        const val SUPPRESS_HINT =
            "If the text can't be localized, add @Suppress(\"HardcodedUiText\") with a one-line comment saying why."
        const val COMPOSABLE_MESSAGE = "Hardcoded UI text. Use stringResource(Res.string.…). $SUPPRESS_HINT"
        const val DEFAULT_MESSAGE = "Hardcoded UI text. Use UiText.Resource. $SUPPRESS_HINT"
        const val DYNAMIC_STRING_MESSAGE =
            "Hardcoded text in UiText.DynamicString. Use UiText.Resource (or stringResource() in a composable). " +
                "If the text can't be localized, pass it as a plain String and add @Suppress(\"HardcodedUiText\") " +
                "with a one-line comment saying why."
    }
}
