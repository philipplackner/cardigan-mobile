package com.plcoding.cardiganapp.feature.auth.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError.Network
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
    private fun problem(
        type: Network,
        code: ApiErrorCode,
        vararg fieldErrors: Pair<String, ApiFieldErrorCode>,
        retryAfter: Duration? = null,
    ) = NetworkError(
        type,
        ApiProblem(
            code,
            fieldErrors.map { (field, error) ->
                ApiFieldError(field, error)
            },
        ),
        retryAfter,
    )

    private fun validationFailed(vararg fieldErrors: Pair<String, ApiFieldErrorCode>) =
        problem(Network.BAD_REQUEST, ApiErrorCode.VALIDATION_FAILED, *fieldErrors)

    // tests.md: mob-auth-connect C34
    @Test
    fun a_429_is_rate_limited_before_anything_else_is_checked() {
        listOf(
            problem(Network.TOO_MANY_REQUESTS, ApiErrorCode.RATE_LIMITED, retryAfter = 12.seconds) to 12,
            NetworkError(Network.TOO_MANY_REQUESTS, retryAfter = 24.hours) to 86_400,
            problem(Network.TOO_MANY_REQUESTS, ApiErrorCode.RATE_LIMITED) to null,
            problem(Network.TOO_MANY_REQUESTS, ApiErrorCode.INVALID_CREDENTIALS, retryAfter = 5.seconds) to 5,
        ).forEach { (error, seconds) ->
            assertThat(error.toAuthError(), name = "$error").isEqualTo(AuthError.RateLimited(seconds))
        }
    }

    // tests.md: mob-auth-connect C34
    @Test
    fun only_the_matching_code_means_wrong_credentials_or_a_used_email() {
        val alreadyUsed = "email" to ApiFieldErrorCode.ALREADY_USED
        val conflict = ApiErrorCode.CONFLICT
        listOf(
            problem(Network.UNAUTHORIZED, ApiErrorCode.INVALID_CREDENTIALS) to AuthError.InvalidCredentials,
            problem(Network.CONFLICT, conflict, alreadyUsed) to AuthError.EmailAlreadyUsed,
            problem(Network.CONFLICT, conflict, "name" to ApiFieldErrorCode.TOO_LONG, alreadyUsed) to
                AuthError.EmailAlreadyUsed,
        ).forEach { (error, expected) ->
            assertThat(error.toAuthError(), name = "$error").isEqualTo(expected)
        }
    }

    // tests.md: mob-auth-connect C34
    @Test
    fun every_other_failure_is_unavailable() {
        val alreadyUsed = ApiFieldErrorCode.ALREADY_USED
        listOf(
            NetworkError(Network.UNAUTHORIZED),
            problem(Network.UNAUTHORIZED, ApiErrorCode.UNAUTHENTICATED),
            problem(Network.CONFLICT, ApiErrorCode.CONFLICT, "name" to alreadyUsed),
            problem(Network.CONFLICT, ApiErrorCode.CONFLICT, "email" to ApiFieldErrorCode.TOO_LONG),
            problem(Network.CONFLICT, ApiErrorCode.CONFLICT),
            problem(Network.CONFLICT, ApiErrorCode.UNKNOWN, "email" to alreadyUsed),
            problem(Network.BAD_REQUEST, ApiErrorCode.MALFORMED_REQUEST),
            NetworkError(Network.NO_INTERNET),
            NetworkError(Network.REQUEST_TIMEOUT),
            NetworkError(Network.SERVER_ERROR),
            NetworkError(Network.SERIALIZATION),
        ).forEach { error ->
            assertThat(error.toAuthError(), name = "$error").isEqualTo(AuthError.Unavailable)
        }
    }

    // tests.md: mob-auth-connect C35
    @Test
    fun every_validation_code_maps_to_its_counterpart_or_other() {
        mapOf(
            ApiFieldErrorCode.REQUIRED to FieldErrorCode.Required,
            ApiFieldErrorCode.TOO_SHORT to FieldErrorCode.TooShort,
            ApiFieldErrorCode.TOO_LONG to FieldErrorCode.TooLong,
            ApiFieldErrorCode.INVALID_CHARACTER to FieldErrorCode.InvalidCharacter,
            ApiFieldErrorCode.INVALID_FORMAT to FieldErrorCode.InvalidFormat,
            ApiFieldErrorCode.PASSWORD_TOO_WEAK to FieldErrorCode.PasswordTooWeak,
            ApiFieldErrorCode.INVALID_VALUE to FieldErrorCode.Other,
            ApiFieldErrorCode.ALREADY_USED to FieldErrorCode.Other,
            ApiFieldErrorCode.OUT_OF_RANGE to FieldErrorCode.Other,
            ApiFieldErrorCode.UNKNOWN to FieldErrorCode.Other,
        ).forEach { (code, expected) ->
            assertThat(validationFailed("email" to code).toAuthError(), name = "$code")
                .isEqualTo(AuthError.InvalidFields(listOf(AuthFieldError(AuthField.Email, expected))))
        }
    }

    // tests.md: mob-auth-connect C35
    @Test
    fun every_field_is_kept_and_unknown_ones_become_other() {
        mapOf(
            "email" to AuthField.Email,
            "password" to AuthField.Password,
            "refreshTokenTransport" to AuthField.Other,
            "user.email" to AuthField.Other,
        ).forEach { (field, expected) ->
            assertThat(validationFailed(field to ApiFieldErrorCode.REQUIRED).toAuthError(), name = field)
                .isEqualTo(AuthError.InvalidFields(listOf(AuthFieldError(expected, FieldErrorCode.Required))))
        }
    }

    // tests.md: mob-auth-connect C35
    @Test
    fun all_validation_errors_are_kept_in_the_order_sent() {
        val two =
            validationFailed(
                "password" to ApiFieldErrorCode.TOO_SHORT,
                "email" to ApiFieldErrorCode.TOO_LONG,
            )

        assertThat(two.toAuthError()).isEqualTo(
            AuthError.InvalidFields(
                listOf(
                    AuthFieldError(AuthField.Password, FieldErrorCode.TooShort),
                    AuthFieldError(AuthField.Email, FieldErrorCode.TooLong),
                ),
            ),
        )
        assertThat(validationFailed().toAuthError()).isEqualTo(AuthError.InvalidFields(emptyList()))
    }
}
