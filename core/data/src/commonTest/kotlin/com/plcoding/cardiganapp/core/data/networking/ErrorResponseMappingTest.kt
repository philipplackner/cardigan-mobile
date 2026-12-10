package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.data.generated.dto.BoardDto
import com.plcoding.cardiganapp.core.data.generated.dto.CreateBoardRequest
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.generated.dto.UpdateBoardRequest
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.FieldErrorCode
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class ErrorResponseMappingTest {
    @Serializable
    private data class LoginFixture(
        val email: String,
        val password: String,
    )

    private val boardId = "6a1f3c2e-4b5d-4e6f-8a7b-9c0d1e2f3a4b"

    private fun clientWith(handler: MockRequestHandler) = HttpClientFactory.create(MockEngine(handler))

    // tests.md: mob-api-client C11
    @Test
    fun the_problem_is_parsed_whatever_the_content_type_says() =
        runTest {
            val body = problemJson(status = 404, code = "NOT_FOUND").toString()
            val contentTypes =
                listOf(
                    "application/json" to
                        headersOf(
                            HttpHeaders.ContentType,
                            ContentType.Application.Json
                                .toString(),
                        ),
                    "text/plain" to
                        headersOf(
                            HttpHeaders.ContentType,
                            ContentType.Text.Plain
                                .toString(),
                        ),
                    "no content type" to headersOf(),
                )

            contentTypes.forEach { (name, headers) ->
                val client = clientWith { respond(content = body, status = HttpStatusCode.NotFound, headers = headers) }

                val result = client.get<CurrentUserDto>("/users/me")

                assertThat(result, name = name).isEqualTo(
                    Result.Error(
                        NetworkError(DataError.Network.NOT_FOUND, ApiProblem(ApiErrorCode.NOT_FOUND, emptyList())),
                    ),
                )
            }
        }

    // tests.md: mob-api-client C12
    @Test
    fun the_category_comes_from_the_http_status_not_from_the_body() =
        runTest {
            val client =
                clientWith {
                    respondProblem(HttpStatusCode.Conflict, problemJson(status = 400, code = "VALIDATION_FAILED"))
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(DataError.Network.CONFLICT, ApiProblem(ApiErrorCode.VALIDATION_FAILED, emptyList())),
                ),
            )
        }

    // tests.md: mob-api-client C13
    @Test
    fun retry_after_is_ignored_on_statuses_other_than_429() =
        runTest {
            val client =
                clientWith {
                    respondProblem(
                        HttpStatusCode.ServiceUnavailable,
                        problemJson(status = 503, code = "INTERNAL_ERROR"),
                        headersOf(HttpHeaders.RetryAfter, "30"),
                    )
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.SERVICE_UNAVAILABLE,
                        ApiProblem(ApiErrorCode.INTERNAL_ERROR, emptyList()),
                        retryAfter = null,
                    ),
                ),
            )
        }

    // tests.md: mob-api-client C14
    @Test
    fun a_429_keeps_its_delay_when_the_body_is_not_problem_details() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content = "Too Many Requests",
                        status = HttpStatusCode.TooManyRequests,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType to
                                    listOf(
                                        ContentType.Text.Plain
                                            .toString(),
                                    ),
                                HttpHeaders.RetryAfter to listOf("30"),
                            ),
                    )
                }

            val result = client.post<LoginFixture, Unit>("/auth/login", LoginFixture("ann@example.com", "secret"))

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(DataError.Network.TOO_MANY_REQUESTS, problem = null, retryAfter = 30.seconds),
                ),
            )
        }

    // tests.md: mob-api-client C15
    @Test
    fun post_patch_and_delete_failures_carry_the_problem_too() =
        runTest {
            val client =
                clientWith {
                    respondProblem(
                        HttpStatusCode.Conflict,
                        problemJson(
                            status = 409,
                            code = "CONFLICT",
                            fieldErrors = listOf(fieldErrorJson("key", "ALREADY_USED")),
                        ),
                    )
                }
            val expected =
                Result.Error(
                    NetworkError(
                        DataError.Network.CONFLICT,
                        ApiProblem(ApiErrorCode.CONFLICT, listOf(ApiFieldError("key", FieldErrorCode.ALREADY_USED))),
                    ),
                )

            val results =
                listOf(
                    "post" to
                        client.post<CreateBoardRequest, BoardDto>(
                            "/boards",
                            CreateBoardRequest(key = "CRD", name = "Cardigan"),
                        ),
                    "patch" to
                        client.patch<UpdateBoardRequest, BoardDto>(
                            "/boards/$boardId",
                            UpdateBoardRequest(name = "Renamed"),
                        ),
                    "delete" to client.delete<Unit>("/boards/$boardId"),
                )

            results.forEach { (helper, result) ->
                assertThat(result, name = helper).isEqualTo(expected)
            }
        }

    // tests.md: mob-api-client C16
    @Test
    fun a_2xx_body_shaped_like_a_problem_is_still_a_decoding_failure() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content = problemJson(status = 404, code = "NOT_FOUND").toString(),
                        status = HttpStatusCode.OK,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Application.Json
                                    .toString(),
                            ),
                    )
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERIALIZATION)))
        }

    // tests.md: mob-api-client C17
    @Test
    fun an_error_body_that_is_not_valid_text_gives_the_status_category() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content = byteArrayOf(0xC3.toByte(), 0x28),
                        status = HttpStatusCode.InternalServerError,
                        headers = headersOf(HttpHeaders.ContentType, PROBLEM_JSON),
                    )
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERVER_ERROR)))
        }
}
