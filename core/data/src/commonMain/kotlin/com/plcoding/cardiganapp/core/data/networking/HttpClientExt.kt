package com.plcoding.cardiganapp.core.data.networking

import com.plcoding.cardiganapp.core.data.BuildKonfig
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlin.reflect.typeOf
import kotlin.time.Duration

@Suppress("UnusedParameter")
suspend inline fun <reified Response> HttpClient.get(
    route: String,
    queryParameters: Map<String, Any?> = mapOf(),
    requestTimeout: Duration? = null,
): Result<Response, DataError.Network> =
    safeCall {
        get {
            url(constructRoute(route))
            queryParameters.forEach { (key, value) ->
                parameter(key, value)
            }
        }
    }

@Suppress("UnusedParameter")
suspend inline fun <reified Request, reified Response> HttpClient.post(
    route: String,
    body: Request,
    requestTimeout: Duration? = null,
): Result<Response, DataError.Network> =
    safeCall {
        post {
            url(constructRoute(route))
            setBody(body)
        }
    }

@Suppress("UnusedParameter")
suspend inline fun <reified Request, reified Response> HttpClient.patch(
    route: String,
    body: Request,
    requestTimeout: Duration? = null,
): Result<Response, DataError.Network> =
    safeCall {
        patch {
            url(constructRoute(route))
            setBody(body)
        }
    }

@Suppress("UnusedParameter")
suspend inline fun <reified Response> HttpClient.delete(
    route: String,
    queryParameters: Map<String, Any?> = mapOf(),
    requestTimeout: Duration? = null,
): Result<Response, DataError.Network> =
    safeCall {
        delete {
            url(constructRoute(route))
            queryParameters.forEach { (key, value) ->
                parameter(key, value)
            }
        }
    }

suspend inline fun <reified T> safeCall(noinline execute: suspend () -> HttpResponse): Result<T, DataError.Network> =
    platformSafeCall(
        execute = execute,
        handleResponse = { response -> responseToResult(response) },
    )

/**
 * Runs the request and maps exceptions to [DataError.Network]. Connectivity exceptions differ
 * per engine (OkHttp on Android, Darwin on iOS), so each platform adds its own mapping on top of
 * [toCommonNetworkError]. [CancellationException] is always rethrown.
 */
expect suspend fun <T> platformSafeCall(
    execute: suspend () -> HttpResponse,
    handleResponse: suspend (HttpResponse) -> Result<T, DataError.Network>,
): Result<T, DataError.Network>

/**
 * Maps a response to a [Result] by HTTP status only. Error bodies are never parsed, so bodies
 * that aren't problem details (e.g. from a proxy) are handled the same way.
 */
suspend inline fun <reified T> responseToResult(response: HttpResponse): Result<T, DataError.Network> =
    if (response.status.isSuccess()) {
        if (typeOf<T>() == typeOf<Unit>()) {
            Result.Success(Unit as T)
        } else {
            Result.Success(response.body<T>())
        }
    } else {
        Result.Error(response.status.toNetworkError())
    }

/** Reads the received error body of [this] non-2xx response. Never throws except CancellationException. */
@PublishedApi
@Suppress("RedundantSuspendModifier")
internal suspend fun HttpResponse.toNetworkError(): NetworkError = TODO()

private val SERVER_ERROR_STATUSES = 500..599

@PublishedApi
internal fun HttpStatusCode.toNetworkError(): DataError.Network =
    when (this) {
        HttpStatusCode.BadRequest -> DataError.Network.BAD_REQUEST
        HttpStatusCode.Unauthorized -> DataError.Network.UNAUTHORIZED
        HttpStatusCode.Forbidden -> DataError.Network.FORBIDDEN
        HttpStatusCode.NotFound -> DataError.Network.NOT_FOUND
        HttpStatusCode.RequestTimeout -> DataError.Network.REQUEST_TIMEOUT
        HttpStatusCode.Conflict -> DataError.Network.CONFLICT
        HttpStatusCode.PayloadTooLarge -> DataError.Network.PAYLOAD_TOO_LARGE
        HttpStatusCode.UnsupportedMediaType -> DataError.Network.UNSUPPORTED_MEDIA_TYPE
        HttpStatusCode.UnprocessableEntity -> DataError.Network.UNPROCESSABLE_ENTITY
        HttpStatusCode.TooManyRequests -> DataError.Network.TOO_MANY_REQUESTS
        HttpStatusCode.ServiceUnavailable -> DataError.Network.SERVICE_UNAVAILABLE
        else -> if (value in SERVER_ERROR_STATUSES) DataError.Network.SERVER_ERROR else DataError.Network.UNKNOWN
    }

/**
 * Joins [baseUrl] and [route]. A route that already starts with [baseUrl] is returned unchanged.
 */
fun constructRoute(
    route: String,
    baseUrl: String = BuildKonfig.BASE_URL,
): String {
    val base = baseUrl.trimEnd('/')
    return when {
        route.startsWith(base) -> route
        route.startsWith("/") -> base + route
        else -> "$base/$route"
    }
}

internal fun Exception.toCommonNetworkError(): DataError.Network =
    when (this) {
        is CancellationException -> throw this

        is HttpRequestTimeoutException -> DataError.Network.REQUEST_TIMEOUT

        // Ktor wraps body decoding failures in JsonConvertException, not SerializationException.
        is SerializationException, is ContentConvertException -> DataError.Network.SERIALIZATION

        else -> DataError.Network.UNKNOWN
    }
