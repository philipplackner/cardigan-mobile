package com.plcoding.cardiganapp.core.data.di

import com.plcoding.cardiganapp.core.data.session.SessionFolder
import com.plcoding.cardiganapp.core.data.session.createSessionFolder
import eu.anifantakis.lib.ksafe.KSafe
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import org.koin.core.module.Module
import org.koin.dsl.module

actual val coreDataPlatformModule: Module =
    module {
        single<HttpClientEngine> { Darwin.create() }
        single { createSessionFolder() }
        single { KSafe(fileName = "session", directory = get<SessionFolder>().path) }
    }
