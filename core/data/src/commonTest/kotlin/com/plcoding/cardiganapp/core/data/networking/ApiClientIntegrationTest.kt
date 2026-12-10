package com.plcoding.cardiganapp.core.data.networking

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.BuildKonfig
import com.plcoding.cardiganapp.core.data.generated.dto.BoardDto
import com.plcoding.cardiganapp.core.data.generated.dto.CreateBoardRequest
import com.plcoding.cardiganapp.core.data.generated.dto.CurrentUserDto
import com.plcoding.cardiganapp.core.data.generated.dto.LabelDto
import com.plcoding.cardiganapp.core.data.generated.dto.LabelListDto
import com.plcoding.cardiganapp.core.data.generated.dto.UpdateLabelRequest
import com.plcoding.cardiganapp.core.domain.util.ApiErrorCode
import com.plcoding.cardiganapp.core.domain.util.ApiFieldError
import com.plcoding.cardiganapp.core.domain.util.ApiProblem
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.FieldErrorCode
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

class ApiClientIntegrationTest {
    @Serializable
    private data class LoginFixture(
        val email: String,
        val password: String,
    )

    private val boardId = "6a1f3c2e-4b5d-4e6f-8a7b-9c0d1e2f3a4b"
    private val labelId = "9b2e4d6f-1a3c-4e5f-8d7b-0a1c2e3f4b5d"
    private val login = LoginFixture(email = "ann@example.com", password = "correct horse")
    private val createBoard = CreateBoardRequest(key = "CRD", name = "x")

    private val currentUserJson =
        buildJsonObject {
            put("id", "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43")
            put("email", "ann@example.com")
            put("createdAt", "2026-11-04T09:15:30.123Z")
        }
    private val currentUser =
        CurrentUserDto(
            id = "3f2b8c1e-9a4d-4e2f-8b1a-0c9d7e6f5a43",
            email = "ann@example.com",
            createdAt = "2026-11-04T09:15:30.123Z",
        )

    private fun labelJson(
        id: String,
        name: String,
        color: String,
    ): JsonObject =
        buildJsonObject {
            put("id", id)
            put("name", name)
            put("color", color)
            put("createdAt", "2026-11-04T09:15:30.123Z")
            put("updatedAt", "2026-11-05T10:00:00Z")
        }

    private val jsonHeaders =
        headersOf(
            HttpHeaders.ContentType,
            ContentType.Application.Json
                .toString(),
        )

    private fun clientWith(handler: MockRequestHandler): HttpClient = HttpClientFactory.create(MockEngine(handler))

    private fun clientAnsweringProblem(
        status: HttpStatusCode,
        body: JsonObject,
        extraHeaders: Headers = Headers.Empty,
    ): HttpClient = clientWith { respondProblem(status, body, extraHeaders) }

    /** Runs the engine on the test scheduler, so handler delays and the client's timeouts use virtual time. */
    private fun TestScope.clientOnTestTime(handler: MockRequestHandler): HttpClient =
        HttpClientFactory.create(
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = StandardTestDispatcher(testScheduler)
                    addHandler(handler)
                },
            ),
        )

    private fun rateLimited(retryAfter: String?): HttpClient =
        clientAnsweringProblem(
            HttpStatusCode.TooManyRequests,
            problemJson(status = 429, code = "RATE_LIMITED"),
            if (retryAfter == null) Headers.Empty else headersOf(HttpHeaders.RetryAfter, retryAfter),
        )

    // tests.md: mob-api-client A01
    @Test
    fun a_validation_failure_carries_its_code_and_every_field_error_in_order() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.BadRequest,
                    problemJson(
                        status = 400,
                        code = "VALIDATION_FAILED",
                        title = "Validation failed",
                        detail = "Some fields are invalid.",
                        fieldErrors =
                            listOf(
                                fieldErrorJson("name", "TOO_LONG", max = 100),
                                fieldErrorJson("key", "REQUIRED"),
                            ),
                    ),
                )

            val result = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        type = DataError.Network.BAD_REQUEST,
                        problem =
                            ApiProblem(
                                ApiErrorCode.VALIDATION_FAILED,
                                listOf(
                                    ApiFieldError("name", FieldErrorCode.TOO_LONG, max = 100),
                                    ApiFieldError("key", FieldErrorCode.REQUIRED),
                                ),
                            ),
                        retryAfter = null,
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A02
    @Test
    fun a_conflict_carries_the_clashing_field() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.Conflict,
                    problemJson(
                        status = 409,
                        code = "CONFLICT",
                        fieldErrors = listOf(fieldErrorJson("key", "ALREADY_USED")),
                    ),
                )

            val result = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.CONFLICT,
                        ApiProblem(ApiErrorCode.CONFLICT, listOf(ApiFieldError("key", FieldErrorCode.ALREADY_USED))),
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A03
    @Test
    fun problems_with_empty_field_errors_keep_their_code() =
        runTest {
            val notFound =
                clientAnsweringProblem(HttpStatusCode.NotFound, problemJson(status = 404, code = "NOT_FOUND"))
                    .get<BoardDto>("/boards/$boardId")
            val unauthenticated =
                clientAnsweringProblem(HttpStatusCode.Unauthorized, problemJson(status = 401, code = "UNAUTHENTICATED"))
                    .get<CurrentUserDto>("/users/me")
            val internalError =
                clientAnsweringProblem(
                    HttpStatusCode.InternalServerError,
                    problemJson(status = 500, code = "INTERNAL_ERROR"),
                ).get<CurrentUserDto>("/users/me")

            assertThat(notFound, name = "404").isEqualTo(
                Result.Error(
                    NetworkError(DataError.Network.NOT_FOUND, ApiProblem(ApiErrorCode.NOT_FOUND, emptyList())),
                ),
            )
            assertThat(unauthenticated, name = "401").isEqualTo(
                Result.Error(
                    NetworkError(DataError.Network.UNAUTHORIZED, ApiProblem(ApiErrorCode.UNAUTHENTICATED, emptyList())),
                ),
            )
            assertThat(internalError, name = "500").isEqualTo(
                Result.Error(
                    NetworkError(DataError.Network.SERVER_ERROR, ApiProblem(ApiErrorCode.INTERNAL_ERROR, emptyList())),
                ),
            )
        }

    // tests.md: mob-api-client A04
    @Test
    fun an_unknown_top_level_code_keeps_the_conflict_category_and_the_rest_of_the_problem() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.Conflict,
                    problemJson(
                        status = 409,
                        code = "BOARD_ARCHIVED",
                        fieldErrors = listOf(fieldErrorJson("key", "ALREADY_USED")),
                    ),
                )

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.CONFLICT,
                        ApiProblem(ApiErrorCode.UNKNOWN, listOf(ApiFieldError("key", FieldErrorCode.ALREADY_USED))),
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A05
    @Test
    fun an_unknown_field_code_is_reported_as_unknown_on_its_field() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.BadRequest,
                    problemJson(
                        status = 400,
                        code = "VALIDATION_FAILED",
                        fieldErrors = listOf(fieldErrorJson("name", "NO_EMOJI")),
                    ),
                )

            val result = client.patch<UpdateLabelRequest, LabelDto>("/labels/$labelId", UpdateLabelRequest(name = "x"))

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.BAD_REQUEST,
                        ApiProblem(
                            ApiErrorCode.VALIDATION_FAILED,
                            listOf(ApiFieldError("name", FieldErrorCode.UNKNOWN)),
                        ),
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A06
    @Test
    fun a_proxy_html_page_falls_back_to_the_server_error_category() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content = "<html><body>Bad Gateway</body></html>",
                        status = HttpStatusCode.BadGateway,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType,
                                ContentType.Text.Html
                                    .toString(),
                            ),
                    )
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERVER_ERROR)))
        }

    // tests.md: mob-api-client A07
    @Test
    fun a_truncated_problem_body_falls_back_to_the_server_error_category() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content = """{"type":"about:blank","title":"Internal","status":500,"code":"INTER""",
                        status = HttpStatusCode.InternalServerError,
                        headers = headersOf(HttpHeaders.ContentType, PROBLEM_JSON),
                    )
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERVER_ERROR)))
        }

    // tests.md: mob-api-client A08
    @Test
    fun a_401_without_a_body_is_unauthorized_with_no_problem() =
        runTest {
            val client = clientWith { respond(content = "", status = HttpStatusCode.Unauthorized) }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.UNAUTHORIZED)))
        }

    // tests.md: mob-api-client A09
    @Test
    fun a_429_with_a_valid_retry_after_carries_the_delay() =
        runTest {
            val result = rateLimited(retryAfter = "30").post<LoginFixture, Unit>("/auth/login", login)

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.TOO_MANY_REQUESTS,
                        ApiProblem(ApiErrorCode.RATE_LIMITED, emptyList()),
                        retryAfter = 30.seconds,
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A10
    @Test
    fun a_429_without_retry_after_has_no_delay() =
        runTest {
            val result = rateLimited(retryAfter = null).post<LoginFixture, Unit>("/auth/login", login)

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.TOO_MANY_REQUESTS,
                        ApiProblem(ApiErrorCode.RATE_LIMITED, emptyList()),
                        retryAfter = null,
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A11
    @Test
    fun a_429_with_an_unusable_retry_after_has_no_delay() =
        runTest {
            listOf("0", "-5", "1.5", "Wed, 21 Oct 2026 07:28:00 GMT").forEach { value ->
                val result = rateLimited(retryAfter = value).post<LoginFixture, Unit>("/auth/login", login)

                assertThat(result, name = "Retry-After: $value").isEqualTo(
                    Result.Error(
                        NetworkError(
                            DataError.Network.TOO_MANY_REQUESTS,
                            ApiProblem(ApiErrorCode.RATE_LIMITED, emptyList()),
                            retryAfter = null,
                        ),
                    ),
                )
            }
        }

    // tests.md: mob-api-client A12
    @Test
    fun the_sample_call_succeeds_when_the_response_has_an_unknown_field() =
        runTest {
            val engine =
                MockEngine {
                    respond(
                        content = JsonObject(currentUserJson + ("displayName" to JsonPrimitive("Ann"))).toString(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders,
                    )
                }

            val result = HttpClientFactory.create(engine).get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Success(currentUser))
            assertThat(engine.requestHistory.map { "${it.method.value} ${it.url}" })
                .containsExactly("${HttpMethod.Get.value} ${BuildKonfig.BASE_URL}/users/me")
        }

    // tests.md: mob-api-client A13
    @Test
    fun a_label_with_an_unknown_color_reaches_the_data_layer_unchanged() =
        runTest {
            val body =
                buildJsonObject {
                    put(
                        "labels",
                        JsonArray(
                            listOf(
                                labelJson(labelId, "Bug", "AMBER"),
                                labelJson("1c3e5a7b-2d4f-4a6b-8c0d-2e4f6a8b0c1d", "Spike", "ULTRAVIOLET"),
                            ),
                        ),
                    )
                }
            val client =
                clientWith { respond(content = body.toString(), status = HttpStatusCode.OK, headers = jsonHeaders) }

            val result = client.get<LabelListDto>("/labels")

            assertThat(result).isInstanceOf<Result.Success<LabelListDto>>()
            val labels = (result as Result.Success<LabelListDto>).data.labels
            assertThat(labels.map { it.color }).containsExactly("AMBER", "ULTRAVIOLET")
        }

    // tests.md: mob-api-client A14
    @Test
    fun a_success_body_missing_a_required_field_is_a_decoding_failure() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content = JsonObject(currentUserJson - "email").toString(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders,
                    )
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERIALIZATION)))
        }

    // tests.md: mob-api-client A15
    @Test
    fun a_partial_update_sends_only_the_field_that_was_set() =
        runTest {
            val bodies = mutableListOf<String>()
            val client =
                clientWith { request ->
                    bodies +=
                        request.body
                            .toByteArray()
                            .decodeToString()
                    respond(
                        content = labelJson(labelId, "Bug", "AMBER").toString(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders,
                    )
                }

            client.patch<UpdateLabelRequest, LabelDto>("/labels/$labelId", UpdateLabelRequest(name = "Bug"))

            val sent = bodies.single()
            assertThat(Json.parseToJsonElement(sent)).isEqualTo(JsonObject(mapOf("name" to JsonPrimitive("Bug"))))
            assertThat(sent).doesNotContain("color")
            assertThat(sent).doesNotContain("null")
        }

    // tests.md: mob-api-client A16
    @Test
    fun a_response_that_takes_longer_than_30_seconds_times_out() =
        runTest {
            val client =
                clientOnTestTime {
                    delay(31.seconds)
                    respond(content = currentUserJson.toString(), status = HttpStatusCode.OK, headers = jsonHeaders)
                }

            val result = client.get<CurrentUserDto>("/users/me")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.REQUEST_TIMEOUT)))
        }

    // tests.md: mob-api-client A17
    @Test
    fun one_call_can_set_a_longer_limit() =
        runTest {
            val client =
                clientOnTestTime {
                    delay(45.seconds)
                    respond(content = currentUserJson.toString(), status = HttpStatusCode.OK, headers = jsonHeaders)
                }

            val result = client.get<CurrentUserDto>("/users/me", requestTimeout = 120.seconds)

            assertThat(result).isEqualTo(Result.Success(currentUser))
        }

    // tests.md: mob-api-client A20
    @Test
    fun a_top_level_code_in_another_case_is_unknown() =
        runTest {
            val client = clientAnsweringProblem(HttpStatusCode.NotFound, problemJson(status = 404, code = "not_found"))

            val result = client.get<BoardDto>("/boards/$boardId")

            assertThat(result).isEqualTo(
                Result.Error(NetworkError(DataError.Network.NOT_FOUND, ApiProblem(ApiErrorCode.UNKNOWN, emptyList()))),
            )
        }

    // tests.md: mob-api-client A21
    @Test
    fun a_field_code_in_another_case_with_surrounding_spaces_is_recognized() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.BadRequest,
                    problemJson(
                        status = 400,
                        code = "VALIDATION_FAILED",
                        fieldErrors = listOf(fieldErrorJson("name", " required ")),
                    ),
                )

            val result = client.patch<UpdateLabelRequest, LabelDto>("/labels/$labelId", UpdateLabelRequest(name = ""))

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.BAD_REQUEST,
                        ApiProblem(
                            ApiErrorCode.VALIDATION_FAILED,
                            listOf(ApiFieldError("name", FieldErrorCode.REQUIRED)),
                        ),
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A22
    @Test
    fun a_problem_without_title_falls_back_to_the_conflict_category() =
        runTest {
            val client =
                clientWith {
                    respond(
                        content =
                            """{"type":"about:blank","status":409,"detail":"Key used","code":"CONFLICT",""" +
                                """"fieldErrors":[{"field":"key","code":"ALREADY_USED"}]}""",
                        status = HttpStatusCode.Conflict,
                        headers = headersOf(HttpHeaders.ContentType, PROBLEM_JSON),
                    )
                }

            val result = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.CONFLICT)))
        }

    // tests.md: mob-api-client A23
    @Test
    fun a_field_error_without_field_drops_the_whole_problem() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.BadRequest,
                    problemJson(
                        status = 400,
                        code = "VALIDATION_FAILED",
                        fieldErrors = listOf(buildJsonObject { put("code", "REQUIRED") }),
                    ),
                )

            val result = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.BAD_REQUEST)))
        }

    // tests.md: mob-api-client A24
    @Test
    fun a_retry_after_above_24_hours_gives_no_delay() =
        runTest {
            val result = rateLimited(retryAfter = "86401").post<LoginFixture, Unit>("/auth/login", login)

            assertThat(result).isEqualTo(
                Result.Error(
                    NetworkError(
                        DataError.Network.TOO_MANY_REQUESTS,
                        ApiProblem(ApiErrorCode.RATE_LIMITED, emptyList()),
                        retryAfter = null,
                    ),
                ),
            )
        }

    // tests.md: mob-api-client A25
    @Test
    fun a_null_field_error_drops_the_whole_problem() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.BadRequest,
                    problemJson(
                        status = 400,
                        code = "VALIDATION_FAILED",
                        fieldErrors = listOf(JsonNull),
                    ),
                )

            val result = client.post<CreateBoardRequest, BoardDto>("/boards", createBoard)

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.BAD_REQUEST)))
        }

    // tests.md: mob-api-client A26
    @Test
    fun retry_after_on_a_status_other_than_429_gives_no_delay() =
        runTest {
            val client =
                clientAnsweringProblem(
                    HttpStatusCode.ServiceUnavailable,
                    problemJson(status = 503, code = "INTERNAL_ERROR"),
                    headersOf(HttpHeaders.RetryAfter, "30"),
                )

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

    // tests.md: mob-api-client A27
    @Test
    fun a_connect_or_socket_timeout_from_the_engine_is_reported_as_a_timeout() =
        runTest {
            val exceptions =
                listOf<Pair<String, () -> Exception>>(
                    "ConnectTimeoutException" to { ConnectTimeoutException("connect", null) },
                    "SocketTimeoutException" to { SocketTimeoutException("read", null) },
                )

            exceptions.forEach { (name, exception) ->
                val result = clientWith { throw exception() }.get<CurrentUserDto>("/users/me")

                assertThat(result, name = name).isEqualTo(Result.Error(NetworkError(DataError.Network.REQUEST_TIMEOUT)))
            }
        }
}
