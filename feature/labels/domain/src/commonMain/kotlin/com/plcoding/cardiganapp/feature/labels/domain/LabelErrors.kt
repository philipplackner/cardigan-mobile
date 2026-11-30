package com.plcoding.cardiganapp.feature.labels.domain

import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Error

/** Why a create, update or delete of a label failed. */
sealed interface LabelSaveError : Error {
    /**
     * No network, a 5xx response, a response that couldn't be read, an error without a field, or a field
     * error for a field other than `name`.
     */
    data class Network(
        val error: DataError.Network,
    ) : LabelSaveError

    data class InvalidName(
        val error: LabelNameFieldError,
    ) : LabelSaveError

    data object NotFound : LabelSaveError
}

/** A server field error for `name`. [Invalid] covers `INVALID_CHARACTER` and unknown codes. */
sealed interface LabelNameFieldError {
    data object Required : LabelNameFieldError

    data class TooLong(
        val max: Int,
    ) : LabelNameFieldError

    data object AlreadyUsed : LabelNameFieldError

    data object Invalid : LabelNameFieldError
}

/** True when a create that failed with this error may have reached the server (D10). */
fun LabelSaveError.mayHaveBeenStored(): Boolean = TODO()
