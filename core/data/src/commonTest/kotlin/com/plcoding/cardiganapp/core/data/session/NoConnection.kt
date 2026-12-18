package com.plcoding.cardiganapp.core.data.session

/** What the platform's engine throws without a connection. The safe call helpers map it to `NO_INTERNET`. */
internal expect fun noConnectionException(): Exception
