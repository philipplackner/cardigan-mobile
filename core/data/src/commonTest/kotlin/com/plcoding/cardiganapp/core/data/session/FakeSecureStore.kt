package com.plcoding.cardiganapp.core.data.session

/** In-memory store. Set a failure to make that function throw it before it changes anything. */
internal class FakeSecureStore(
    session: String? = null,
    marker: Boolean? = null,
) : SecureStore {
    sealed interface Write {
        data class Encrypted(
            val key: String,
            val value: String,
        ) : Write

        data class Flag(
            val key: String,
            val value: Boolean,
        ) : Write
    }

    private val encrypted = mutableMapOf<String, String>()
    private val flags = mutableMapOf<String, Boolean>()

    /** The successful writes, oldest first. */
    val writes = mutableListOf<Write>()

    var deleteFileCalls = 0
        private set

    var readEncryptedFailure: Exception? = null
    var writeEncryptedFailure: Exception? = null
    var readFlagFailure: Exception? = null
    var writeFlagFailure: Exception? = null
    var clearFailure: Exception? = null
    var deleteFileFailure: Exception? = null

    init {
        session?.let { encrypted["session"] = it }
        marker?.let { flags["session_exists"] = it }
    }

    override suspend fun readEncrypted(key: String): String? {
        readEncryptedFailure?.let { throw it }
        return encrypted[key]
    }

    override suspend fun writeEncrypted(
        key: String,
        value: String,
    ) {
        writeEncryptedFailure?.let { throw it }
        encrypted[key] = value
        writes += Write.Encrypted(key, value)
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
        writes += Write.Flag(key, value)
    }

    override suspend fun clear() {
        clearFailure?.let { throw it }
        encrypted.clear()
        flags.clear()
    }

    override suspend fun deleteFile() {
        deleteFileCalls++
        deleteFileFailure?.let { throw it }
        encrypted.clear()
        flags.clear()
    }
}

internal class FakeSecureStoreException : Exception("The fake store failed")
