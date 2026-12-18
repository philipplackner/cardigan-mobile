package com.plcoding.cardiganapp.core.data.di

import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.session.KSafeSecureStore
import com.plcoding.cardiganapp.core.data.session.MarkedSessionStorage
import com.plcoding.cardiganapp.core.data.session.SecureStore
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Provides the platform [io.ktor.client.engine.HttpClientEngine] and the [eu.anifantakis.lib.ksafe.KSafe] of the
 * session, with the folder it stores its files in.
 */
expect val coreDataPlatformModule: Module

/** [logHttp] turns on full HTTP logging; pass `true` in debug builds only. */
fun coreDataModule(logHttp: Boolean): Module =
    module {
        includes(coreDataPlatformModule)
        single { HttpClientFactory.create(get(), logHttp) }
        single<SecureStore> { KSafeSecureStore(get(), get()) }
        single<SessionStorage> { MarkedSessionStorage(get()) }
    }
