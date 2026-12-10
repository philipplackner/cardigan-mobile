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
        @Suppress("UnusedParameter")
        fun fromWire(code: String): FieldErrorCode = TODO()
    }
}
