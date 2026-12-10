package com.plcoding.cardiganapp.core.data.networking

import kotlinx.serialization.json.Json

/** JSON settings of the API client, shared by the HTTP client and the error body parser. */
internal val apiJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
