package com.plcoding.cardiganapp.tooling.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtUserType
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Reports properties typed `StringResource` or `PluralStringResource` (nullable, or as a type argument)
 * in classes named `<Name>State` or `<Name>Event`, and in classes whose supertype list names such a class.
 * Screens get text as `UiText`. Types referenced from those properties are not followed. Works without
 * type resolution: a type counts when its name resolves to `org.jetbrains.compose.resources` through the
 * file's imports or a fully qualified reference. Inactive unless the config activates it.
 */
class NoStringResourceInUiState(
    config: Config,
) : Rule(
        config,
        "Screen state and events must not hold string resource IDs. Use UiText instead.",
    ) {
    override fun visitClassOrObject(classOrObject: KtClassOrObject) {
        super.visitClassOrObject(classOrObject)
        if (!classOrObject.isStateOrEvent()) return
        val className = classOrObject.name ?: return
        val file = classOrObject.containingKtFile

        val properties: List<KtCallableDeclaration> =
            classOrObject.primaryConstructorParameters.filter { it.hasValOrVar() } +
                classOrObject.declarations.filterIsInstance<KtProperty>()
        properties
            .filter { it.typeReference?.holdsStringResource(file) == true }
            .forEach { property ->
                report(
                    Finding(
                        Entity.from(property),
                        "'$className.${property.name}' exposes a string resource ID. Use UiText instead.",
                    ),
                )
            }
    }

    private fun KtClassOrObject.isStateOrEvent(): Boolean =
        name.isStateOrEventName() ||
            superTypeListEntries.any { entry ->
                (entry.typeReference?.typeElement as? KtUserType)?.referencedName.isStateOrEventName()
            }

    private fun String?.isStateOrEventName(): Boolean =
        this != null && SUFFIXES.any { endsWith(it) && length > it.length }

    private fun KtTypeReference.holdsStringResource(file: KtFile): Boolean =
        collectDescendantsOfType<KtUserType>()
            .filter { it.parent !is KtUserType }
            .any { it.resolvedFqName(file) in STRING_RESOURCE_TYPES }

    private fun KtUserType.resolvedFqName(file: KtFile): String? {
        val name = referencedName ?: return null
        qualifier?.let { return "${it.text}.$name" }
        val imports = file.importDirectives
        imports
            .firstOrNull { !it.isAllUnder && it.importedName?.asString() == name }
            ?.let { return it.importedFqName?.asString() }
        val fromStarImport = imports.any { it.isAllUnder && it.importedFqName?.asString() == RESOURCES_PACKAGE }
        return if (fromStarImport || file.packageFqName.asString() == RESOURCES_PACKAGE) {
            "$RESOURCES_PACKAGE.$name"
        } else {
            null
        }
    }

    private companion object {
        val SUFFIXES = listOf("State", "Event")
        const val RESOURCES_PACKAGE = "org.jetbrains.compose.resources"
        val STRING_RESOURCE_TYPES =
            setOf("$RESOURCES_PACKAGE.StringResource", "$RESOURCES_PACKAGE.PluralStringResource")
    }
}
