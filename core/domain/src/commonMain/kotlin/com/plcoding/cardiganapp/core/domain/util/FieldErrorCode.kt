package com.plcoding.cardiganapp.core.domain.util

/** Field error `code`, as listed in shared api-errors. */
enum class FieldErrorCode {
    REQUIRED,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARACTER,
    INVALID_FORMAT,
    INVALID_VALUE,
    PASSWORD_TOO_WEAK,
    ALREADY_USED,
    OUT_OF_RANGE,
    UNKNOWN,
    ;

    companion object {
        /** Trims whitespace and matches the constant name ignoring case; anything else is [UNKNOWN]. */
        fun fromWire(code: String): FieldErrorCode {
            val normalized =
                code
                    .trim()
                    .map { it.asciiUppercase() }
                    .joinToString("")
            return entries.firstOrNull { it.name == normalized } ?: UNKNOWN
        }

        // Unicode case mapping would let e.g. the dotless `ı` match `I`, so only ASCII letters fold.
        private fun Char.asciiUppercase(): Char = if (this in 'a'..'z') this - ('a' - 'A') else this
    }
}
