package com.plcoding.cardiganapp.core.data.di

import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.session.AccessTokens
import com.plcoding.cardiganapp.core.data.session.DefaultSessionManager
import com.plcoding.cardiganapp.core.data.session.KSafeSecureStore
import com.plcoding.cardiganapp.core.data.session.MarkedSessionStorage
import com.plcoding.cardiganapp.core.data.session.SecureStore
import com.plcoding.cardiganapp.core.data.session.SessionApi
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * Provides the platform [io.ktor.client.engine.HttpClientEngine] and the [eu.anifantakis.lib.ksafe.KSafe] of the
 * session, with the folder it stores its files in.
 */
expect val coreDataPlatformModule: Module

private val AppScope = named("app")

/**
 * Binds the signed-in [io.ktor.client.HttpClient], and the one for the public auth endpoints under [PublicHttpClient].
 * [logHttp] turns on full HTTP logging; pass `true` in debug builds only.
 */
fun coreDataModule(logHttp: Boolean): Module =
    module {
        includes(coreDataPlatformModule)
        single { HttpClientFactory.create(get(), logHttp, accessTokens = get()) }
        single(PublicHttpClient) { HttpClientFactory.create(get(), logHttp) }
        single<CoroutineScope>(AppScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
        single<SecureStore> { KSafeSecureStore(get(), get()) }
        single<SessionStorage> { MarkedSessionStorage(get()) }
        single { SessionApi(get(PublicHttpClient)) }
        single { DefaultSessionManager(get(), get(), get(AppScope)) } binds
            arrayOf(SessionManager::class, SessionStarter::class, AccessTokens::class)
    }
