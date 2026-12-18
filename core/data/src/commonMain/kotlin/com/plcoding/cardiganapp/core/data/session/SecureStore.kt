package com.plcoding.cardiganapp.core.data.session

/** The few store operations the session needs. Every function may throw. */
internal interface SecureStore {
    /** Null when the value is missing or can't be decrypted. */
    suspend fun readEncrypted(key: String): String?

    suspend fun writeEncrypted(
        key: String,
        value: String,
    )

    suspend fun readFlag(key: String): Boolean

    suspend fun writeFlag(
        key: String,
        value: Boolean,
    )

    suspend fun clear()

    /** Deletes the files of the store. Used only when [clear] failed, for example on a full disk. */
    suspend fun deleteFile()
}
