package com.plcoding.cardiganapp.core.data.session

import co.touchlab.kermit.Logger
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import kotlin.experimental.ExperimentalNativeApi

/** Creates the folder in Application Support and excludes it from backups. A failure is only logged. */
@OptIn(ExperimentalForeignApi::class)
internal fun createSessionFolder(): SessionFolder {
    val applicationSupport =
        NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    val path = "$applicationSupport/session"
    warnOnFailure("The session folder can't be created") { error ->
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = path,
            withIntermediateDirectories = true,
            attributes = null,
            error = error,
        )
    }
    // On the folder, because DataStore replaces the file on every write, which drops a flag on the file.
    warnOnFailure("The session folder can't be excluded from backups") { error ->
        NSURL
            .fileURLWithPath(path, isDirectory = true)
            .setResourceValue(value = true, forKey = NSURLIsExcludedFromBackupKey, error = error)
    }
    return SessionFolder(path)
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalNativeApi::class)
private fun warnOnFailure(
    message: String,
    action: (CPointer<ObjCObjectVar<NSError?>>) -> Boolean,
) = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    val succeeded = action(error.ptr)
    if (!succeeded && Platform.isDebugBinary) {
        Logger.withTag("Session").w { "$message: ${error.value?.localizedDescription}" }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun SessionFolder.deleteContents() {
    val fileManager = NSFileManager.defaultManager
    val entries =
        checkNotNull(fileManager.contentsOfDirectoryAtPath(path, error = null)) { "The session folder can't be read" }
    val remaining = entries.filterNot { fileManager.removeItemAtPath("$path/$it", error = null) }
    check(remaining.isEmpty()) { "${remaining.size} session files couldn't be deleted" }
}
