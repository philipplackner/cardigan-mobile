package com.plcoding.cardiganapp.feature.cards.domain

import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlin.uuid.Uuid

/** Loads, updates and deletes single cards. */
interface CardRepository {
    suspend fun loadCard(cardId: Uuid): Result<CardDetail, CardLoadError>

    suspend fun updateCard(
        cardId: Uuid,
        update: CardUpdate,
    ): Result<CardDetail, CardSaveError>

    suspend fun deleteCard(cardId: Uuid): EmptyResult<CardDeleteError>
}
