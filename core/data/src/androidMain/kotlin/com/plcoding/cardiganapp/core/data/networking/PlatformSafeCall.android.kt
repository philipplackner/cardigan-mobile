package com.plcoding.cardiganapp.core.data.networking

import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.NetworkError
import com.plcoding.cardiganapp.core.domain.util.Result
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.CancellationException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException

actual suspend fun <T> platformSafeCall(
    execute: suspend () -> HttpResponse,
    handleResponse: suspend (HttpResponse) -> Result<T, NetworkError>,
): Result<T, NetworkError> =
    try {
        handleResponse(execute())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val error =
            when (e) {
                // Ktor's ConnectTimeoutException extends ConnectException, so it has to match first.
                is ConnectTimeoutException -> DataError.Network.REQUEST_TIMEOUT

                is UnknownHostException,
                is UnresolvedAddressException,
                is ConnectException,
                -> DataError.Network.NO_INTERNET

                is SocketTimeoutException -> DataError.Network.REQUEST_TIMEOUT

                else -> e.toCommonNetworkError()
            }
        Result.Error(NetworkError(error))
    }
