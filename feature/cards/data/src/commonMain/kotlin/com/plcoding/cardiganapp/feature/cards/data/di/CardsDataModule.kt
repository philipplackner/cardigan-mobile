package com.plcoding.cardiganapp.feature.cards.data.di

import com.plcoding.cardiganapp.feature.cards.data.NotConnectedCardRepository
import com.plcoding.cardiganapp.feature.cards.domain.CardRepository
import org.koin.dsl.module

val cardsDataModule =
    module {
        // TODO(mob-cards-connect): bind the Ktor card repository.
        single<CardRepository> { NotConnectedCardRepository() }
    }
