package com.plcoding.cardiganapp.core.data.session

import assertk.assertThat
import assertk.assertions.containsExactly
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test

class MarkedSessionStorageTest {
    private val sessionKey = "session"
    private val markerKey = "session_exists"
    private val ann = StoredSession(refreshToken = "RT1", email = "ann@example.com")
    private val annJson = """{"refreshToken":"RT1","email":"ann@example.com"}"""

    private data class ReadCase(
        val name: String,
        val value: String?,
        val marker: Boolean,
        val expected: StoredSessionState,
        val valueThrows: Boolean = false,
        val markerThrows: Boolean = false,
    )

    private fun failure() = IllegalStateException("store failed")

    // tests.md: mob-auth-connect C01
    @Test
    fun save_writes_the_encrypted_session_first_and_then_the_marker() =
        runTest {
            val store = FakeSecureStore()

            val result = MarkedSessionStorage(store).save(ann)

            assertThat(result).isEqualTo(Result.Success(Unit))
            assertThat(store.writes).hasSize(2)
            val session = store.writes[0]
            assertThat(session).isInstanceOf<StoreWrite.Encrypted>()
            session as StoreWrite.Encrypted
            assertThat(session.key).isEqualTo(sessionKey)
            assertThat(Json.parseToJsonElement(session.value)).isEqualTo(
                buildJsonObject {
                    put("refreshToken", "RT1")
                    put("email", "ann@example.com")
                },
            )
            assertThat(store.writes[1]).isEqualTo(StoreWrite.Flag(markerKey, true))
        }

    // tests.md: mob-auth-connect C02
    @Test
    fun save_reports_a_failure_of_either_write() =
        runTest {
            val sessionFails = FakeSecureStore().apply { writeEncryptedFailure = failure() }
            val markerFails = FakeSecureStore().apply { writeFlagFailure = failure() }

            assertThat(MarkedSessionStorage(sessionFails).save(ann), name = "session write fails")
                .isEqualTo(Result.Error(SessionStorageError))
            assertThat(sessionFails.writes, name = "writes after the session write failed").isEmpty()
            assertThat(MarkedSessionStorage(markerFails).save(ann), name = "marker write fails")
                .isEqualTo(Result.Error(SessionStorageError))
        }

    // tests.md: mob-auth-connect C03
    @Test
    fun read_tells_found_unreadable_and_none_apart() =
        runTest {
            val found = StoredSessionState.Found(ann)
            val unreadable = StoredSessionState.Unreadable
            val none = StoredSessionState.None
            val cases =
                listOf(
                    ReadCase("valid, marker", annJson, marker = true, expected = found),
                    ReadCase("valid, no marker", annJson, marker = false, expected = found),
                    ReadCase("valid, marker throws", annJson, marker = true, expected = found, markerThrows = true),
                    ReadCase("missing, marker", null, marker = true, expected = unreadable),
                    ReadCase("missing, no marker", null, marker = false, expected = none),
                    ReadCase("missing, marker throws", null, marker = true, expected = none, markerThrows = true),
                    ReadCase("read throws, marker", annJson, marker = true, expected = unreadable, valueThrows = true),
                    ReadCase("read throws, no marker", annJson, marker = false, expected = none, valueThrows = true),
                    ReadCase(
                        "read throws, marker throws",
                        annJson,
                        marker = true,
                        expected = none,
                        valueThrows = true,
                        markerThrows = true,
                    ),
                    ReadCase("empty", "", marker = false, expected = unreadable),
                    ReadCase("cut off", """{"refreshToken":"RT1"""", marker = false, expected = unreadable),
                    ReadCase("no email", """{"refreshToken":"RT1"}""", marker = true, expected = unreadable),
                    ReadCase("JSON null", "null", marker = false, expected = unreadable),
                )

            cases.forEach { case ->
                val store =
                    FakeSecureStore().apply {
                        case.value?.let { values[sessionKey] = it }
                        if (case.marker) flags[markerKey] = true
                        if (case.valueThrows) readEncryptedFailure = failure()
                        if (case.markerThrows) readFlagFailure = failure()
                    }

                assertThat(MarkedSessionStorage(store).read(), name = case.name).isEqualTo(case.expected)
            }
        }

    // tests.md: mob-auth-connect C04
    @Test
    fun token_and_email_survive_storing_unchanged() =
        runTest {
            val store = FakeSecureStore()
            val session = StoredSession(refreshToken = "a\"b\\c/+=.é😀", email = "o'neil\"x\\@example.com")

            MarkedSessionStorage(store).save(session)

            assertThat(MarkedSessionStorage(store).read()).isEqualTo(StoredSessionState.Found(session))
        }

    // tests.md: mob-auth-connect C05
    @Test
    fun clear_removes_the_session_and_the_marker() =
        runTest {
            val saved = FakeSecureStore()
            MarkedSessionStorage(saved).save(ann)
            val markerOnly = FakeSecureStore().apply { flags[markerKey] = true }

            listOf("saved session" to saved, "marker only" to markerOnly).forEach { (name, store) ->
                MarkedSessionStorage(store).clear()

                assertThat(MarkedSessionStorage(store).read(), name = name).isEqualTo(StoredSessionState.None)
                assertThat(store.deleteFileCalls, name = "$name: deleteFile calls").isEqualTo(0)
            }
        }

    // tests.md: mob-auth-connect C05
    @Test
    fun clear_deletes_the_file_when_the_store_cannot_be_cleared() =
        runTest {
            val store = FakeSecureStore()
            MarkedSessionStorage(store).save(ann)
            store.clearFailure = failure()

            MarkedSessionStorage(store).clear()

            assertThat(store.deleteFileCalls).isEqualTo(1)
            assertThat(MarkedSessionStorage(store).read()).isEqualTo(StoredSessionState.None)
        }

    // tests.md: mob-auth-connect C05
    @Test
    fun clear_returns_normally_when_the_file_cannot_be_deleted_either() =
        runTest {
            val store =
                FakeSecureStore().apply {
                    clearFailure = failure()
                    deleteFileFailure = failure()
                }

            MarkedSessionStorage(store).clear()

            assertThat(store.deleteFileCalls).isEqualTo(1)
        }

    // tests.md: mob-auth-connect C06
    @Test
    fun cancellation_is_never_swallowed() =
        runTest {
            val cancelled = CancellationException("cancelled")
            val calls =
                listOf<Triple<String, FakeSecureStore.() -> Unit, suspend (MarkedSessionStorage) -> Unit>>(
                    Triple("read, session", { readEncryptedFailure = cancelled }, { it.read() }),
                    Triple("read, marker", { readFlagFailure = cancelled }, { it.read() }),
                    Triple("save, session", { writeEncryptedFailure = cancelled }, { it.save(ann) }),
                    Triple("save, marker", { writeFlagFailure = cancelled }, { it.save(ann) }),
                    Triple("clear", { clearFailure = cancelled }, { it.clear() }),
                    Triple(
                        "clear, file",
                        {
                            clearFailure = failure()
                            deleteFileFailure = cancelled
                        },
                        { it.clear() },
                    ),
                )

            val outcomes =
                calls.map { (name, arrange, act) ->
                    val storage = MarkedSessionStorage(FakeSecureStore().apply(arrange))
                    name to
                        try {
                            act(storage)
                            "returned"
                        } catch (_: CancellationException) {
                            "cancelled"
                        }
                }

            assertThat(outcomes).containsExactly(*calls.map { it.first to "cancelled" }.toTypedArray())
        }
}
