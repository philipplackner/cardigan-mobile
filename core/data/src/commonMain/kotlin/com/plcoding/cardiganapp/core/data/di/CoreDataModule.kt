package com.plcoding.cardiganapp.core.data.di

import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import com.plcoding.cardiganapp.core.data.session.AccessTokens
import com.plcoding.cardiganapp.core.data.session.DefaultSessionManager
import com.plcoding.cardiganapp.core.data.session.KSafeSecureStore
import com.plcoding.cardiganapp.core.data.session.MarkedSessionStorage
import com.plcoding.cardiganapp.core.data.session.SecureStore
import com.plcoding.cardiganapp.core.data.session.SessionApi
import com.plcoding.cardiganapp.core.data.session.SessionStore
import com.plcoding.cardiganapp.core.data.session.TokenRefresher
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/** Provides the platform [io.ktor.client.engine.HttpClientEngine] and the encrypted store of the session. */
expect val coreDataPlatformModule: Module

private val SessionScope = named("session")

/**
 * Provides the session and two [io.ktor.client.HttpClient]s: the normal one, which sends the access
 * token and refreshes it, and [PublicHttpClient].
 *
 * [logHttp] turns on full HTTP logging; pass `true` in debug builds only.
 */
fun coreDataModule(logHttp: Boolean): Module =
    module {
        includes(coreDataPlatformModule)
        single<SecureStore> { KSafeSecureStore(get(), get()) }
        single<SessionStorage> { MarkedSessionStorage(get()) }
        single(PublicHttpClient) { HttpClientFactory.create(get(), logHttp) }
        single { SessionApi(get(PublicHttpClient)) }
        single(SessionScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
        single { SessionStore(get()) }
        single { TokenRefresher(get(), get(), get(SessionScope)) } bind AccessTokens::class
        single<SessionManager> { DefaultSessionManager(get(), get(), get(), get(SessionScope)) }
        single { HttpClientFactory.create(get(), logHttp, accessTokens = get()) }
    }
