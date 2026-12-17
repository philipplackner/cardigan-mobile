package com.plcoding.cardiganapp.feature.auth.data.di

import com.plcoding.cardiganapp.core.data.di.PublicHttpClient
import com.plcoding.cardiganapp.feature.auth.data.KtorAuthRepository
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import org.koin.dsl.module

val authDataModule =
    module {
        single<AuthRepository> { KtorAuthRepository(get(PublicHttpClient), get()) }
    }
