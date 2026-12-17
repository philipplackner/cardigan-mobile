package com.plcoding.cardiganapp.core.data.networking

import okhttp3.Interceptor
import okhttp3.Response

/** Turns off OkHttp's own resend after a connection failure for the auth endpoints. */
internal object AndroidAuthNoResendInterceptor : Interceptor {
    private const val AUTH_PATH = "/api/v1/auth/"

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // A refresh token works only once, so resending a refresh the server already got ends the session.
        val authChain =
            if (AUTH_PATH in request.url.encodedPath) chain.withRetryOnConnectionFailure(false) else chain
        return authChain.proceed(request)
    }
}
