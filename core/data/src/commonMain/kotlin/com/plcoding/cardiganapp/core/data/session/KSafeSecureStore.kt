package com.plcoding.cardiganapp.core.data.session

import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.KSafeWriteMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** [folder] must be the folder [ksafe] keeps its files in. */
internal class KSafeSecureStore(
    private val ksafe: KSafe,
    private val folder: SessionFolder,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SecureStore {
    override suspend fun readEncrypted(key: String): String? = ksafe.get<String?>(key, null)

    // Not putDirect: it reports a failed write only through a callback.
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

    override suspend fun deleteFile() = withContext(ioDispatcher) { folder.deleteContents() }
}
