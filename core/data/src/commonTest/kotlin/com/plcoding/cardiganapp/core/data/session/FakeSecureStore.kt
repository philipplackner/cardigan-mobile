package com.plcoding.cardiganapp.core.data.session

internal sealed interface StoreWrite {
    data class Encrypted(
        val key: String,
        val value: String,
    ) : StoreWrite

    data class Flag(
        val key: String,
        val value: Boolean,
    ) : StoreWrite
}

/** In-memory [SecureStore] that records its successful writes in order. Each function can be made to throw. */
internal class FakeSecureStore : SecureStore {
    val values = mutableMapOf<String, String>()
    val flags = mutableMapOf<String, Boolean>()
    val writes = mutableListOf<StoreWrite>()
    var deleteFileCalls = 0
        private set

    var readEncryptedFailure: Exception? = null
    var writeEncryptedFailure: Exception? = null
    var readFlagFailure: Exception? = null
    var writeFlagFailure: Exception? = null
    var clearFailure: Exception? = null
    var deleteFileFailure: Exception? = null

    override suspend fun readEncrypted(key: String): String? {
        readEncryptedFailure?.let { throw it }
        return values[key]
    }

    override suspend fun writeEncrypted(
        key: String,
        value: String,
    ) {
        writeEncryptedFailure?.let { throw it }
        values[key] = value
        writes += StoreWrite.Encrypted(key, value)
    }

    override suspend fun readFlag(key: String): Boolean {
        readFlagFailure?.let { throw it }
        return flags[key] ?: false
    }

    override suspend fun writeFlag(
        key: String,
        value: Boolean,
    ) {
        writeFlagFailure?.let { throw it }
        flags[key] = value
        writes += StoreWrite.Flag(key, value)
    }

    override suspend fun clear() {
        clearFailure?.let { throw it }
        removeEverything()
    }

    override suspend fun deleteFile() {
        deleteFileCalls++
        deleteFileFailure?.let { throw it }
        removeEverything()
    }

    private fun removeEverything() {
        values.clear()
        flags.clear()
    }
}
