package com.plcoding.cardiganapp.core.data.di

import co.touchlab.kermit.Logger
import com.plcoding.cardiganapp.core.data.session.KSafeSecureStore
import com.plcoding.cardiganapp.core.data.session.SessionFolder
import eu.anifantakis.lib.ksafe.KSafe
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

actual val coreDataPlatformModule: Module =
    module {
        single<HttpClientEngine> { Darwin.create() }
        single { createSessionFolder() }
        single { KSafe(fileName = KSafeSecureStore.FILE_NAME, directory = get<SessionFolder>().path) }
    }

@OptIn(ExperimentalForeignApi::class)
private fun createSessionFolder(): SessionFolder {
    val applicationSupport =
        NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first()
    val path = "$applicationSupport/${KSafeSecureStore.FOLDER_NAME}"
    NSFileManager.defaultManager.createDirectoryAtPath(
        path = path,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    // Set on the folder, because DataStore replaces the file on every write and the flag would go with it.
    val excluded =
        NSURL
            .fileURLWithPath(path, isDirectory = true)
            .setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    if (!excluded) Logger.w { "The session folder could not be excluded from backups" }
    return SessionFolder(path)
}
