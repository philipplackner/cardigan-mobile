package com.plcoding.cardiganapp.core.domain.util

/** One entry of a problem's `fieldErrors`. [field] is the JSON path as sent, e.g. `labelIds[2]`. */
data class ApiFieldError(
    val field: String,
    val code: FieldErrorCode,
    val min: Long? = null,
    val max: Long? = null,
)

/** The parts of a problem details response that features map to their own errors. [fieldErrors] keep the response order. */
data class ApiProblem(
    val code: ApiErrorCode,
    val fieldErrors: List<ApiFieldError>,
)
