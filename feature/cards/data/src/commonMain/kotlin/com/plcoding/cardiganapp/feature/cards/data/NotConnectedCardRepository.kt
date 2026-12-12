package com.plcoding.cardiganapp.feature.cards.data

import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.domain.CardDeleteError
import com.plcoding.cardiganapp.feature.cards.domain.CardDetail
import com.plcoding.cardiganapp.feature.cards.domain.CardLoadError
import com.plcoding.cardiganapp.feature.cards.domain.CardRepository
import com.plcoding.cardiganapp.feature.cards.domain.CardSaveError
import com.plcoding.cardiganapp.feature.cards.domain.CardUpdate
import kotlin.uuid.Uuid

/** Stands in for the card endpoints until `mob-cards-connect` binds the Ktor repository. Every call fails. */
object NotConnectedCardRepository : CardRepository {
    override suspend fun loadCard(cardId: Uuid): Result<CardDetail, CardLoadError> =
        Result.Error(CardLoadError.Failed(DataError.Network.UNKNOWN))

    override suspend fun updateCard(
        cardId: Uuid,
        update: CardUpdate,
    ): Result<CardDetail, CardSaveError> = Result.Error(CardSaveError.Failed(DataError.Network.UNKNOWN))

    override suspend fun deleteCard(cardId: Uuid): EmptyResult<CardDeleteError> =
        Result.Error(CardDeleteError.Failed(DataError.Network.UNKNOWN))
}
