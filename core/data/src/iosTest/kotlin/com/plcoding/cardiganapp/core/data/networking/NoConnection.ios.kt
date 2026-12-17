package com.plcoding.cardiganapp.core.data.networking

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSError
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorNotConnectedToInternet

internal actual fun noConnectionException(): Exception =
    DarwinHttpRequestException(
        NSError(domain = NSURLErrorDomain, code = NSURLErrorNotConnectedToInternet, userInfo = null),
    )
