package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds

/** [MarkedSessionStorage] over a store that suspends in every call, as a store on disk does. */
class SlowSecureStoreTest {
    // adversary: mob-auth-connect design.md §2 (save writes the session first, then the marker), tests.md C01, C05
    @Test
    fun every_step_waits_for_the_store() =
        runTest {
            val store = FakeSecureStore()
            val storage = MarkedSessionStorage(SlowSecureStore(store))

            assertThat(storage.save(SESSION)).isEqualTo(Result.Success(Unit))
            assertThat(store.writes.map { it::class }).containsExactly(
                FakeSecureStore.Write.Encrypted::class,
                FakeSecureStore.Write.Flag::class,
            )
            assertThat(storage.read()).isEqualTo(StoredSessionState.Found(SESSION))

            storage.clear()
            assertThat(MarkedSessionStorage(store).read()).isEqualTo(StoredSessionState.None)
        }

    // adversary: mob-auth-connect design.md §2 (a failed write returns the error), tests.md C02
    @Test
    fun a_write_that_fails_late_is_still_reported() =
        runTest {
            val sessionFails = FakeSecureStore().apply { writeEncryptedFailure = FakeSecureStoreException() }
            val markerFails = FakeSecureStore().apply { writeFlagFailure = FakeSecureStoreException() }

            assertThat(MarkedSessionStorage(SlowSecureStore(sessionFails)).save(SESSION))
                .isEqualTo(Result.Error(SessionStorageError))
            assertThat(sessionFails.writes).isEmpty()
            assertThat(MarkedSessionStorage(SlowSecureStore(markerFails)).save(SESSION))
                .isEqualTo(Result.Error(SessionStorageError))
        }

    // adversary: mob-auth-connect session-lifecycle > Unreadable stored session at start, design.md §2
    @Test
    fun a_read_that_fails_late_still_asks_the_marker() =
        runTest {
            val marked =
                FakeSecureStore(session = "x", marker = true).apply {
                    readEncryptedFailure = FakeSecureStoreException()
                }
            val damaged =
                FakeSecureStore(session = "x", marker = true).apply {
                    readEncryptedFailure = FakeSecureStoreException()
                    readFlagFailure = FakeSecureStoreException()
                }

            assertThat(MarkedSessionStorage(SlowSecureStore(marked)).read()).isEqualTo(StoredSessionState.Unreadable)
            assertThat(MarkedSessionStorage(SlowSecureStore(damaged)).read()).isEqualTo(StoredSessionState.None)
        }

    // adversary: mob-auth-connect session-tokens > An ended session leaves nothing behind > Stored session can't be cleared
    @Test
    fun a_clear_that_fails_late_still_deletes_the_file() =
        runTest {
            val store =
                FakeSecureStore(session = "x", marker = true).apply { clearFailure = FakeSecureStoreException() }

            MarkedSessionStorage(SlowSecureStore(store)).clear()

            assertThat(store.deleteFileCalls).isEqualTo(1)
            assertThat(MarkedSessionStorage(store).read()).isEqualTo(StoredSessionState.None)
        }

    private class SlowSecureStore(
        private val store: SecureStore,
    ) : SecureStore {
        override suspend fun readEncrypted(key: String): String? = later { store.readEncrypted(key) }

        override suspend fun writeEncrypted(
            key: String,
            value: String,
        ) = later { store.writeEncrypted(key, value) }

        override suspend fun readFlag(key: String): Boolean = later { store.readFlag(key) }

        override suspend fun writeFlag(
            key: String,
            value: Boolean,
        ) = later { store.writeFlag(key, value) }

        override suspend fun clear() = later { store.clear() }

        override suspend fun deleteFile() = later { store.deleteFile() }

        private suspend fun <T> later(call: suspend () -> T): T {
            delay(1.milliseconds)
            return call()
        }
    }

    private companion object {
        val SESSION = StoredSession(refreshToken = "RT1", email = "ann@example.com")
    }
}
