package com.plcoding.cardiganapp.feature.auth.data

import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthField
import com.plcoding.cardiganapp.feature.auth.domain.AuthFieldError
import com.plcoding.cardiganapp.feature.auth.domain.FieldErrorCode
import com.plcoding.cardiganapp.core.domain.util.FieldErrorCode as ApiFieldErrorCode

private const val EMAIL_FIELD = "email"
private const val PASSWORD_FIELD = "password"

internal fun NetworkError.toAuthError(): AuthError =
    if (type == DataError.Network.TOO_MANY_REQUESTS) {
        AuthError.RateLimited(retryAfter?.inWholeSeconds?.toInt())
    } else {
        problem?.toAuthError() ?: AuthError.Unavailable
    }

private fun ApiProblem.toAuthError(): AuthError =
    when (code) {
        ApiErrorCode.INVALID_CREDENTIALS -> AuthError.InvalidCredentials
        ApiErrorCode.CONFLICT -> if (isEmailUsed()) AuthError.EmailAlreadyUsed else AuthError.Unavailable
        ApiErrorCode.VALIDATION_FAILED -> AuthError.InvalidFields(fieldErrors.map { it.toAuthFieldError() })
        else -> AuthError.Unavailable
    }

private fun ApiProblem.isEmailUsed(): Boolean =
    fieldErrors.any { it.field == EMAIL_FIELD && it.code == ApiFieldErrorCode.ALREADY_USED }

private fun ApiFieldError.toAuthFieldError(): AuthFieldError =
    AuthFieldError(
        field =
            when (field) {
                EMAIL_FIELD -> AuthField.Email
                PASSWORD_FIELD -> AuthField.Password
                else -> AuthField.Other
            },
        code = code.toAuthFieldErrorCode(),
    )

private fun ApiFieldErrorCode.toAuthFieldErrorCode(): FieldErrorCode =
    when (this) {
        ApiFieldErrorCode.REQUIRED -> FieldErrorCode.Required

        ApiFieldErrorCode.TOO_SHORT -> FieldErrorCode.TooShort

        ApiFieldErrorCode.TOO_LONG -> FieldErrorCode.TooLong

        ApiFieldErrorCode.INVALID_CHARACTER -> FieldErrorCode.InvalidCharacter

        ApiFieldErrorCode.INVALID_FORMAT -> FieldErrorCode.InvalidFormat

        ApiFieldErrorCode.PASSWORD_TOO_WEAK -> FieldErrorCode.PasswordTooWeak

        ApiFieldErrorCode.INVALID_VALUE,
        ApiFieldErrorCode.ALREADY_USED,
        ApiFieldErrorCode.OUT_OF_RANGE,
        ApiFieldErrorCode.UNKNOWN,
        -> FieldErrorCode.Other
    }
