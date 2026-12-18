package com.plcoding.cardiganapp.core.data.session

import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeWriteMode
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/** The folder that holds only the session store. It is left out of device backups. */
internal data class SessionFolder(
    val path: String,
)

/** Keeps the session in [ksafe], whose file lives in [folder]. */
internal class KSafeSecureStore(
    private val ksafe: KSafe,
    private val folder: SessionFolder,
) : SecureStore {
    override suspend fun readEncrypted(key: String): String? = ksafe.get<String?>(key, null)

    override suspend fun writeEncrypted(
        key: String,
        value: String,
    ) = ksafe.put(key, value)

    override suspend fun readFlag(key: String): Boolean = ksafe.get(key, false)

    override suspend fun writeFlag(
        key: String,
        value: Boolean,
    ) = ksafe.put(key, value, KSafeWriteMode.Plain)

    override suspend fun clear() = ksafe.clearAll()

    override suspend fun deleteFile() {
        SystemFileSystem.list(Path(folder.path)).forEach { SystemFileSystem.delete(it) }
    }

    companion object {
        const val FILE_NAME = "session"
        const val FOLDER_NAME = "session"
    }
}
