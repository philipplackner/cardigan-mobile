package com.plcoding.cardiganapp.feature.auth.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthField
import com.plcoding.cardiganapp.feature.auth.domain.AuthFieldError
import com.plcoding.cardiganapp.feature.auth.domain.FieldErrorCode
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import com.plcoding.cardiganapp.core.domain.util.FieldErrorCode as ApiFieldErrorCode

class AuthErrorMappingTest {
    private fun error(
        type: DataError.Network,
        code: ApiErrorCode? = null,
        fieldErrors: List<ApiFieldError> = emptyList(),
        retryAfter: Duration? = null,
    ) = NetworkError(type, code?.let { ApiProblem(it, fieldErrors) }, retryAfter)

    private fun conflict(
        vararg fieldErrors: ApiFieldError,
        code: ApiErrorCode = ApiErrorCode.CONFLICT,
    ) = error(DataError.Network.CONFLICT, code, fieldErrors.toList())

    private fun invalid(vararg fieldErrors: ApiFieldError) =
        error(DataError.Network.BAD_REQUEST, ApiErrorCode.VALIDATION_FAILED, fieldErrors.toList())

    // tests.md: mob-auth-connect C34
    @Test
    fun top_level_failures_map_to_the_auth_errors_in_the_stated_order() {
        val tooMany = DataError.Network.TOO_MANY_REQUESTS
        val unauthorized = DataError.Network.UNAUTHORIZED
        val emailUsed = ApiFieldError("email", ApiFieldErrorCode.ALREADY_USED)
        val cases =
            listOf(
                error(tooMany, ApiErrorCode.RATE_LIMITED, retryAfter = 12.seconds) to AuthError.RateLimited(12),
                error(tooMany, retryAfter = 24.hours) to AuthError.RateLimited(86_400),
                error(tooMany, ApiErrorCode.RATE_LIMITED) to AuthError.RateLimited(null),
                error(tooMany, ApiErrorCode.INVALID_CREDENTIALS, retryAfter = 5.seconds) to AuthError.RateLimited(5),
                error(unauthorized, ApiErrorCode.INVALID_CREDENTIALS) to AuthError.InvalidCredentials,
                error(unauthorized) to AuthError.Unavailable,
                error(unauthorized, ApiErrorCode.UNAUTHENTICATED) to AuthError.Unavailable,
                conflict(emailUsed) to AuthError.EmailAlreadyUsed,
                conflict(ApiFieldError("name", ApiFieldErrorCode.TOO_LONG), emailUsed) to AuthError.EmailAlreadyUsed,
                conflict(ApiFieldError("name", ApiFieldErrorCode.ALREADY_USED)) to AuthError.Unavailable,
                conflict(ApiFieldError("email", ApiFieldErrorCode.TOO_LONG)) to AuthError.Unavailable,
                conflict() to AuthError.Unavailable,
                conflict(emailUsed, code = ApiErrorCode.UNKNOWN) to AuthError.Unavailable,
                error(DataError.Network.BAD_REQUEST, ApiErrorCode.MALFORMED_REQUEST) to AuthError.Unavailable,
                error(DataError.Network.NO_INTERNET) to AuthError.Unavailable,
                error(DataError.Network.REQUEST_TIMEOUT) to AuthError.Unavailable,
                error(DataError.Network.SERVER_ERROR) to AuthError.Unavailable,
                error(DataError.Network.SERIALIZATION) to AuthError.Unavailable,
            )

        cases.forEach { (failure, expected) ->
            assertThat(failure.toAuthError(), failure.toString()).isEqualTo(expected)
        }
    }

    // tests.md: mob-auth-connect C35
    @Test
    fun validation_errors_keep_their_code() {
        val codes =
            mapOf(
                ApiFieldErrorCode.REQUIRED to FieldErrorCode.Required,
                ApiFieldErrorCode.TOO_SHORT to FieldErrorCode.TooShort,
                ApiFieldErrorCode.TOO_LONG to FieldErrorCode.TooLong,
                ApiFieldErrorCode.INVALID_CHARACTER to FieldErrorCode.InvalidCharacter,
                ApiFieldErrorCode.INVALID_FORMAT to FieldErrorCode.InvalidFormat,
                ApiFieldErrorCode.PASSWORD_TOO_WEAK to FieldErrorCode.PasswordTooWeak,
                ApiFieldErrorCode.UNKNOWN to FieldErrorCode.Other,
                ApiFieldErrorCode.INVALID_VALUE to FieldErrorCode.Other,
                ApiFieldErrorCode.ALREADY_USED to FieldErrorCode.Other,
                ApiFieldErrorCode.OUT_OF_RANGE to FieldErrorCode.Other,
            )

        codes.forEach { (code, expected) ->
            assertThat(invalid(ApiFieldError("email", code)).toAuthError(), code.name)
                .isEqualTo(AuthError.InvalidFields(listOf(AuthFieldError(AuthField.Email, expected))))
        }
    }

    // tests.md: mob-auth-connect C35
    @Test
    fun validation_errors_keep_their_field_and_unknown_ones_are_other() {
        val fields =
            mapOf(
                "email" to AuthField.Email,
                "password" to AuthField.Password,
                "refreshTokenTransport" to AuthField.Other,
                "user.email" to AuthField.Other,
            )

        fields.forEach { (field, expected) ->
            assertThat(invalid(ApiFieldError(field, ApiFieldErrorCode.REQUIRED)).toAuthError(), field)
                .isEqualTo(AuthError.InvalidFields(listOf(AuthFieldError(expected, FieldErrorCode.Required))))
        }
    }

    // tests.md: mob-auth-connect C35
    @Test
    fun all_validation_errors_are_kept_in_the_order_sent() {
        val both =
            invalid(
                ApiFieldError("password", ApiFieldErrorCode.TOO_SHORT),
                ApiFieldError("email", ApiFieldErrorCode.TOO_LONG),
            )

        assertThat(both.toAuthError()).isEqualTo(
            AuthError.InvalidFields(
                listOf(
                    AuthFieldError(AuthField.Password, FieldErrorCode.TooShort),
                    AuthFieldError(AuthField.Email, FieldErrorCode.TooLong),
                ),
            ),
        )
        assertThat(invalid().toAuthError()).isEqualTo(AuthError.InvalidFields(emptyList()))
    }
}
