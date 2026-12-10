package com.plcoding.cardiganapp.core.data.networking

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.data.BuildKonfig
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test

class SafeCallIntegrationTest {
    @Serializable
    private data class ItemFixture(
        val id: String,
        val name: String,
    )

    @Serializable
    private data class RenameFixture(
        val name: String,
    )

    private val jsonHeaders =
        headersOf(
            HttpHeaders.ContentType,
            ContentType.Application.Json
                .toString(),
        )

    private fun clientWith(handler: MockRequestHandler) = HttpClientFactory.create(MockEngine(handler))

    private fun clientRespondingWith(
        status: HttpStatusCode,
        content: String = "",
    ) = clientWith { respond(content = content, status = status, headers = jsonHeaders) }

    // tests.md: mob-api-client C18
    @Test
    fun every_status_from_the_error_catalog_maps_to_its_network_error() =
        runTest {
            val expected =
                mapOf(
                    400 to DataError.Network.BAD_REQUEST,
                    401 to DataError.Network.UNAUTHORIZED,
                    403 to DataError.Network.FORBIDDEN,
                    404 to DataError.Network.NOT_FOUND,
                    408 to DataError.Network.REQUEST_TIMEOUT,
                    409 to DataError.Network.CONFLICT,
                    413 to DataError.Network.PAYLOAD_TOO_LARGE,
                    415 to DataError.Network.UNSUPPORTED_MEDIA_TYPE,
                    422 to DataError.Network.UNPROCESSABLE_ENTITY,
                    429 to DataError.Network.TOO_MANY_REQUESTS,
                    500 to DataError.Network.SERVER_ERROR,
                    503 to DataError.Network.SERVICE_UNAVAILABLE,
                )

            expected.forEach { (status, error) ->
                val result = clientRespondingWith(HttpStatusCode.fromValue(status)).get<ItemFixture>("/items")

                assertThat(result, name = "status $status").isEqualTo(Result.Error(NetworkError(error)))
            }
        }

    // tests.md: mob-api-client C18
    @Test
    fun other_5xx_statuses_map_to_server_error() =
        runTest {
            listOf(502, 504).forEach { status ->
                val result = clientRespondingWith(HttpStatusCode.fromValue(status)).get<ItemFixture>("/items")

                assertThat(result, name = "status $status")
                    .isEqualTo(Result.Error(NetworkError(DataError.Network.SERVER_ERROR)))
            }
        }

    // tests.md: mob-api-client C18
    @Test
    fun unlisted_4xx_statuses_map_to_unknown() =
        runTest {
            listOf(418, 451).forEach { status ->
                val result = clientRespondingWith(HttpStatusCode.fromValue(status)).get<ItemFixture>("/items")

                assertThat(result, name = "status $status")
                    .isEqualTo(Result.Error(NetworkError(DataError.Network.UNKNOWN)))
            }
        }

    @Test
    fun status_204_without_body_maps_to_unit_success() =
        runTest {
            val client = clientWith { respond(content = "", status = HttpStatusCode.NoContent) }

            val result = client.delete<Unit>("/items/1")

            assertThat(result).isEqualTo(Result.Success(Unit))
        }

    @Test
    fun unknown_fields_in_a_success_body_are_ignored() =
        runTest {
            val client =
                clientRespondingWith(
                    status = HttpStatusCode.OK,
                    content = """{"id":"1","name":"Backlog","position":"a0","nested":{"x":[1,2]}}""",
                )

            val result = client.get<ItemFixture>("/items/1")

            assertThat(result).isEqualTo(Result.Success(ItemFixture(id = "1", name = "Backlog")))
        }

    @Test
    fun malformed_json_in_a_success_body_maps_to_serialization_error() =
        runTest {
            val client = clientRespondingWith(status = HttpStatusCode.OK, content = """{"id":"1","name":""")

            val result = client.get<ItemFixture>("/items/1")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERIALIZATION)))
        }

    @Test
    fun error_body_that_is_not_problem_details_still_maps_by_status() =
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

            val result = client.get<ItemFixture>("/items")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.SERVER_ERROR)))
        }

    // tests.md: mob-api-client C19
    @Test
    fun request_timeout_exception_maps_to_request_timeout() =
        runTest {
            val client = clientWith { request -> throw HttpRequestTimeoutException(request) }

            val result = client.get<ItemFixture>("/items")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.REQUEST_TIMEOUT)))
        }

    // tests.md: mob-api-client C19
    @Test
    fun unexpected_exception_maps_to_unknown() =
        runTest {
            val client = clientWith { throw IllegalStateException("engine broke") }

            val result = client.get<ItemFixture>("/items")

            assertThat(result).isEqualTo(Result.Error(NetworkError(DataError.Network.UNKNOWN)))
        }

    // tests.md: mob-api-client C19
    @Test
    fun cancellation_is_rethrown_instead_of_mapped() =
        runTest {
            val client = clientWith { throw CancellationException("cancelled") }

            assertFailure {
                client.get<ItemFixture>("/items")
            }.isInstanceOf(CancellationException::class)
        }

    @Test
    fun post_patch_and_delete_send_their_method_and_json_body() =
        runTest {
            val requests = mutableListOf<String>()
            val client =
                clientWith { request ->
                    requests +=
                        "${request.method.value} ${request.body.contentType} ${request.body.toByteArray().decodeToString()}"
                    respond(content = "", status = HttpStatusCode.NoContent)
                }

            client.post<RenameFixture, Unit>("/items", RenameFixture("New"))
            client.patch<RenameFixture, Unit>("/items/1", RenameFixture("Renamed"))
            client.delete<Unit>("/items/1")

            assertThat(requests).containsExactly(
                "${HttpMethod.Post.value} application/json {\"name\":\"New\"}",
                "${HttpMethod.Patch.value} application/json {\"name\":\"Renamed\"}",
                "${HttpMethod.Delete.value} null ",
            )
        }

    @Test
    fun routes_are_joined_to_the_base_url_with_exactly_one_slash() =
        runTest {
            val urls = mutableListOf<String>()
            val client =
                clientWith { request ->
                    urls += request.url.toString()
                    respond(content = "", status = HttpStatusCode.NoContent)
                }

            client.get<Unit>("/boards")
            client.get<Unit>("boards")
            client.get<Unit>("${BuildKonfig.BASE_URL}/boards")
            client.get<Unit>("/boards", queryParameters = mapOf("q" to "a b&c", "skip" to null))

            val base = BuildKonfig.BASE_URL
            assertThat(urls).containsExactly(
                "$base/boards",
                "$base/boards",
                "$base/boards",
                "$base/boards?q=a+b%26c",
            )
        }

    @Test
    fun base_url_with_trailing_slash_is_joined_without_a_double_slash() {
        val base = "http://localhost:8080/api/v1"

        assertThat(constructRoute("/boards", baseUrl = "$base/")).isEqualTo("$base/boards")
        assertThat(constructRoute("boards", baseUrl = "$base/")).isEqualTo("$base/boards")
    }
}
