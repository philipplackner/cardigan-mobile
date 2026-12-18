package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.plcoding.cardiganapp.core.domain.session.SessionStorageError
import com.plcoding.cardiganapp.core.domain.session.StoredSession
import com.plcoding.cardiganapp.core.domain.session.StoredSessionState
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertFailsWith

class MarkedSessionStorageTest {
    // tests.md: mob-auth-connect C01
    @Test
    fun save_writes_the_encrypted_session_first_and_then_the_marker() =
        runTest {
            val store = FakeSecureStore()

            val result = MarkedSessionStorage(store).save(SESSION)

            assertThat(result).isEqualTo(Result.Success(Unit))
            assertThat(store.writes).hasSize(2)
            val sessionWrite = store.writes[0]
            assertThat(sessionWrite).isInstanceOf<FakeSecureStore.Write.Encrypted>()
            sessionWrite as FakeSecureStore.Write.Encrypted
            assertThat(sessionWrite.key).isEqualTo("session")
            assertThat(Json.parseToJsonElement(sessionWrite.value)).isEqualTo(
                buildJsonObject {
                    put("refreshToken", "RT1")
                    put("email", "ann@example.com")
                },
            )
            assertThat(store.writes[1]).isEqualTo(FakeSecureStore.Write.Flag("session_exists", true))
        }

    // tests.md: mob-auth-connect C02
    @Test
    fun save_returns_the_error_and_writes_no_marker_when_the_session_write_fails() =
        runTest {
            val store = FakeSecureStore().apply { writeEncryptedFailure = FakeSecureStoreException() }

            val result = MarkedSessionStorage(store).save(SESSION)

            assertThat(result).isEqualTo(Result.Error(SessionStorageError))
            assertThat(store.writes).isEmpty()
        }

    // tests.md: mob-auth-connect C02
    @Test
    fun save_returns_the_error_when_the_marker_write_fails() =
        runTest {
            val store = FakeSecureStore().apply { writeFlagFailure = FakeSecureStoreException() }

            val result = MarkedSessionStorage(store).save(SESSION)

            assertThat(result).isEqualTo(Result.Error(SessionStorageError))
        }

    // tests.md: mob-auth-connect C03
    @Test
    fun read_tells_found_unreadable_and_none_apart() =
        runTest {
            val found = StoredSessionState.Found(SESSION)
            val unreadable = StoredSessionState.Unreadable
            val none = StoredSessionState.None
            val cases =
                listOf(
                    ReadCase(Read.Value(VALID_JSON), Read.Value(true), found),
                    ReadCase(Read.Value(VALID_JSON), Read.Value(false), found),
                    ReadCase(Read.Value(VALID_JSON), Read.Throws, found),
                    ReadCase(Read.Value(null), Read.Value(true), unreadable),
                    ReadCase(Read.Value(null), Read.Value(false), none),
                    ReadCase(Read.Value(null), Read.Throws, none),
                    ReadCase(Read.Throws, Read.Value(true), unreadable),
                    ReadCase(Read.Throws, Read.Value(false), none),
                    ReadCase(Read.Throws, Read.Throws, none),
                    ReadCase(Read.Value(""), Read.Value(false), unreadable),
                    ReadCase(Read.Value("""{"refreshToken":"RT1""""), Read.Value(false), unreadable),
                    ReadCase(Read.Value("""{"refreshToken":"RT1"}"""), Read.Value(true), unreadable),
                    ReadCase(Read.Value("null"), Read.Value(false), unreadable),
                )

            cases.forEach { case ->
                assertThat(MarkedSessionStorage(case.store()).read(), name = "$case").isEqualTo(case.expected)
            }
        }

    // tests.md: mob-auth-connect C04
    @Test
    fun token_and_email_survive_storing_unchanged() =
        runTest {
            val session =
                StoredSession(
                    refreshToken = "a\"b\\c/+=.é😀",
                    email = "o'neil\"x\\@example.com",
                )
            val store = FakeSecureStore()

            MarkedSessionStorage(store).save(session)

            assertThat(MarkedSessionStorage(store).read()).isEqualTo(StoredSessionState.Found(session))
        }

    // tests.md: mob-auth-connect C05
    @Test
    fun clear_removes_session_and_marker_without_deleting_the_file() =
        runTest {
            val stores =
                listOf(
                    "saved session" to FakeSecureStore(session = VALID_JSON, marker = true),
                    "only the marker" to FakeSecureStore(session = null, marker = true),
                )

            stores.forEach { (name, store) ->
                MarkedSessionStorage(store).clear()

                assertThat(MarkedSessionStorage(store).read(), name = name).isEqualTo(StoredSessionState.None)
                assertThat(store.deleteFileCalls, name = "deleteFile calls, $name").isEqualTo(0)
            }
        }

    // tests.md: mob-auth-connect C05
    @Test
    fun clear_deletes_the_file_when_clearing_the_store_fails() =
        runTest {
            val store =
                FakeSecureStore(session = VALID_JSON, marker = true).apply {
                    clearFailure = FakeSecureStoreException()
                }

            MarkedSessionStorage(store).clear()

            assertThat(store.deleteFileCalls).isEqualTo(1)
            assertThat(MarkedSessionStorage(store).read()).isEqualTo(StoredSessionState.None)
        }

    // tests.md: mob-auth-connect C05
    @Test
    fun clear_returns_normally_when_clearing_and_deleting_both_fail() =
        runTest {
            val store =
                FakeSecureStore(session = VALID_JSON, marker = true).apply {
                    clearFailure = FakeSecureStoreException()
                    deleteFileFailure = FakeSecureStoreException()
                }

            MarkedSessionStorage(store).clear()
        }

    // tests.md: mob-auth-connect C06
    @Test
    fun cancellation_is_never_swallowed() =
        runTest {
            val cancellation = CancellationException("cancelled")
            val cases =
                listOf(
                    CancellationCase("read, readEncrypted", { readEncryptedFailure = cancellation }) { read() },
                    CancellationCase("read, readFlag", { readFlagFailure = cancellation }) { read() },
                    CancellationCase("save, writeEncrypted", { writeEncryptedFailure = cancellation }) {
                        save(SESSION)
                    },
                    CancellationCase("save, writeFlag", { writeFlagFailure = cancellation }) { save(SESSION) },
                    CancellationCase("clear, clear", { clearFailure = cancellation }) { clear() },
                    CancellationCase(
                        "clear, deleteFile",
                        {
                            clearFailure = FakeSecureStoreException()
                            deleteFileFailure = cancellation
                        },
                    ) { clear() },
                )

            cases.forEach { case ->
                val storage = MarkedSessionStorage(FakeSecureStore().apply(case.arrange))

                assertFailsWith<CancellationException>(case.name) { case.act(storage) }
            }
        }

    private sealed interface Read<out T> {
        data class Value<T>(
            val value: T,
        ) : Read<T>

        data object Throws : Read<Nothing>
    }

    private data class ReadCase(
        val session: Read<String?>,
        val marker: Read<Boolean>,
        val expected: StoredSessionState,
    ) {
        fun store() =
            FakeSecureStore(
                session = (session as? Read.Value)?.value,
                marker = (marker as? Read.Value)?.value,
            ).apply {
                if (session is Read.Throws) readEncryptedFailure = FakeSecureStoreException()
                if (marker is Read.Throws) readFlagFailure = FakeSecureStoreException()
            }
    }

    private class CancellationCase(
        val name: String,
        val arrange: FakeSecureStore.() -> Unit,
        val act: suspend MarkedSessionStorage.() -> Unit,
    )

    private companion object {
        val SESSION = StoredSession(refreshToken = "RT1", email = "ann@example.com")
        const val VALID_JSON = """{"refreshToken":"RT1","email":"ann@example.com"}"""
    }
}
