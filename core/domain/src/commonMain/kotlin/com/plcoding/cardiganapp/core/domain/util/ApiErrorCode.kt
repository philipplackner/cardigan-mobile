package com.plcoding.cardiganapp.core.domain.util

/** Top-level problem `code`, as listed in shared api-errors. */
enum class ApiErrorCode {
    VALIDATION_FAILED,
    MALFORMED_REQUEST,
    UNAUTHENTICATED,
    INVALID_CREDENTIALS,
    INVALID_REFRESH_TOKEN,
    NOT_FOUND,
    ROUTE_NOT_FOUND,
    CONFLICT,
    PAYLOAD_TOO_LARGE,
    UNSUPPORTED_MEDIA_TYPE,
    INVALID_EXPORT_FILE,
    RATE_LIMITED,
    INTERNAL_ERROR,
    UNKNOWN,
    ;

    companion object {
        /** Exact, case-sensitive match on the constant name; anything else is [UNKNOWN]. */
        fun fromWire(code: String): ApiErrorCode = entries.firstOrNull { it.name == code } ?: UNKNOWN
    }
}
