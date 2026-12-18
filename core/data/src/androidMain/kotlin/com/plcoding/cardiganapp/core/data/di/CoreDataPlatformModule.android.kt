package com.plcoding.cardiganapp.core.data.di

import com.plcoding.cardiganapp.core.data.networking.AndroidAuthNoResendInterceptor
import com.plcoding.cardiganapp.core.data.session.SessionFolder
import eu.anifantakis.lib.ksafe.KSafe
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

actual val coreDataPlatformModule: Module =
    module {
        single<HttpClientEngine> { OkHttp.create { addInterceptor(AndroidAuthNoResendInterceptor) } }
        single { SessionFolder(File(androidContext().noBackupFilesDir, "session").path) }
        single {
            KSafe(
                context = androidContext(),
                fileName = "session",
                baseDir = File(get<SessionFolder>().path),
            )
        }
    }
