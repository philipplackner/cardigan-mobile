package com.plcoding.cardiganapp.core.data.session

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

/** Creates the folder in Application Support and excludes it from backups. */
@OptIn(ExperimentalForeignApi::class)
internal fun createSessionFolder(): SessionFolder {
    val applicationSupport =
        NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    val path = "$applicationSupport/session"
    NSFileManager.defaultManager.createDirectoryAtPath(
        path = path,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    // On the folder, because DataStore replaces the file on every write, which drops a flag on the file.
    NSURL
        .fileURLWithPath(path, isDirectory = true)
        .setResourceValue(value = true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return SessionFolder(path)
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun SessionFolder.deleteContents() {
    val fileManager = NSFileManager.defaultManager
    val entries =
        checkNotNull(fileManager.contentsOfDirectoryAtPath(path, error = null)) { "The session folder can't be read" }
    val remaining = entries.filterNot { fileManager.removeItemAtPath("$path/$it", error = null) }
    check(remaining.isEmpty()) { "${remaining.size} session files couldn't be deleted" }
}
