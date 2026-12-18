package com.plcoding.cardiganapp.feature.cards.presentation.di

import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val cardsPresentationModule =
    module {
        viewModelOf(::CardDetailViewModel)
    }
