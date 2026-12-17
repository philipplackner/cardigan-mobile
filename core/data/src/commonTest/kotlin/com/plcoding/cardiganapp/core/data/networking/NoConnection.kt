package com.plcoding.cardiganapp.core.data.networking

/** The exception the platform's engine throws without a connection. It maps to `NO_INTERNET`. */
internal expect fun noConnectionException(): Exception
