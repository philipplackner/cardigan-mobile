package com.plcoding.cardiganapp.core.data.networking

import java.net.UnknownHostException

internal actual fun noConnectionException(): Exception = UnknownHostException("cardigan.local")
