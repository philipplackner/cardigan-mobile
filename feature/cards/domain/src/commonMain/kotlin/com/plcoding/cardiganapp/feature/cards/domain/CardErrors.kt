package com.plcoding.cardiganapp.feature.cards.domain

import com.plcoding.cardiganapp.core.domain.text.MultiLineTextError
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Error

/** Why loading a card failed. */
sealed interface CardLoadError : Error {
    data object NotFound : CardLoadError

    data class Failed(
        val error: DataError.Network,
    ) : CardLoadError
}

/** Why saving a card failed. */
sealed interface CardSaveError : Error {
    data object NotFound : CardSaveError

    /**
     * Field errors from the server. A `TooLong` rule carries the server's maximum.
     * [hasUnknownRule] is true when the server named a field rule the app doesn't know.
     */
    data class InvalidFields(
        val title: NameError?,
        val description: MultiLineTextError?,
        val hasUnknownRule: Boolean = false,
    ) : CardSaveError

    data class Failed(
        val error: DataError.Network,
    ) : CardSaveError
}

/** Why deleting a card failed. [NotFound] means the card is already gone. */
sealed interface CardDeleteError : Error {
    data object NotFound : CardDeleteError

    data class Failed(
        val error: DataError.Network,
    ) : CardDeleteError
}
