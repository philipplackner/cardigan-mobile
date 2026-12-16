package com.plcoding.cardiganapp.core.data.session

import java.net.UnknownHostException

internal actual fun noConnectionException(): Exception = UnknownHostException("cardigan.local")
