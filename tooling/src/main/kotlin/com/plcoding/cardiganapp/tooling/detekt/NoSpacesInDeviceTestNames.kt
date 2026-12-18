package com.plcoding.cardiganapp.tooling.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtNamedDeclaration

/**
 * Reports declarations whose name contains whitespace, such as test functions with backtick names
 * like `` `loads the board` ``. Android's dex format only accepts spaces in names from API 30, so
 * these names break the device test build at minSdk 26. Meant for the source sets that are dexed
 * into the device test APK. Inactive unless the config activates it.
 */
class NoSpacesInDeviceTestNames(
    config: Config,
) : Rule(
        config,
        "Names with spaces can't be dexed for the device tests below API 30.",
    ) {
    override fun visitNamedDeclaration(declaration: KtNamedDeclaration) {
        super.visitNamedDeclaration(declaration)
        val name = declaration.name ?: return
        if (name.none { it.isWhitespace() }) return
        report(
            Finding(
                Entity.atName(declaration),
                "'$name' contains spaces, which the device test build can't dex below API 30. " +
                    "Use snake_case, e.g. '${name.toSnakeCase()}'.",
            ),
        )
    }

    private fun String.toSnakeCase(): String = trim().split(WHITESPACE).joinToString("_")

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}
