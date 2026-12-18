package com.plcoding.cardiganapp.feature.cards.presentation.fakes

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.core.presentation.toast.ToastMessage
import com.plcoding.cardiganapp.feature.cards.domain.CardDeleteError
import com.plcoding.cardiganapp.feature.cards.domain.CardDetail
import com.plcoding.cardiganapp.feature.cards.domain.CardLoadError
import com.plcoding.cardiganapp.feature.cards.domain.CardRepository
import com.plcoding.cardiganapp.feature.cards.domain.CardSaveError
import com.plcoding.cardiganapp.feature.cards.domain.CardUpdate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

val sampleCardId: Uuid = Uuid.parse("3f2a8c1e-7b4d-4e6a-9c0f-1d2e3f4a5b6c")

const val SAMPLE_TITLE = "Single-flight token refresh in the Ktor client"

val frontend = Label(Uuid.parse("00000000-0000-4000-8000-000000000001"), "frontend", LabelColor.Blue)
val bugUpper = Label(Uuid.parse("00000000-0000-4000-8000-000000000002"), "Bug", LabelColor.Red)
val api = Label(Uuid.parse("00000000-0000-4000-8000-000000000003"), "api", LabelColor.Green)
val bug = Label(Uuid.parse("00000000-0000-4000-8000-000000000004"), "bug", LabelColor.Rose)
val docs = Label(Uuid.parse("00000000-0000-4000-8000-000000000005"), "docs", LabelColor.Amber)
val zeta = Label(Uuid.parse("00000000-0000-4000-8000-000000000006"), "zeta", LabelColor.Violet)

/** UTC+2, the pinned non-UTC zone of the test plan. */
val plusTwo: TimeZone = UtcOffset(hours = 2).asTimeZone()

/** The sample card of the test plan: CRD-109 in "In progress" of "Cardigan v1". */
fun sampleCard(
    id: Uuid = sampleCardId,
    title: String = SAMPLE_TITLE,
    description: String = "Rotate once.",
    labels: List<Label> = listOf(frontend, bugUpper, api),
    created: String = "2026-10-12T12:03:00Z",
    updated: String = "2026-11-30T09:20:00Z",
) = CardDetail(
    id = id,
    number = 109,
    boardKey = "CRD",
    boardName = "Cardigan v1",
    columnName = "In progress",
    title = title,
    description = description,
    labels = labels,
    createdAt = Instant.parse(created),
    updatedAt = Instant.parse(updated),
)

/**
 * A card store with scripted results. Every call is recorded with its arguments. A queued result
 * answers the next call; without one, load returns [card], update returns the updated card and
 * delete succeeds. A gate set for a call number (1-based) holds that call until it completes.
 */
class FakeCardRepository(
    var card: CardDetail = sampleCard(),
) : CardRepository {
    val loadCalls = mutableListOf<Uuid>()
    val updateCalls = mutableListOf<Pair<Uuid, CardUpdate>>()
    val deleteCalls = mutableListOf<Uuid>()

    val loadResults = ArrayDeque<Result<CardDetail, CardLoadError>>()
    val updateResults = ArrayDeque<Result<CardDetail, CardSaveError>>()
    val deleteResults = ArrayDeque<EmptyResult<CardDeleteError>>()

    private val loadGates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    private val updateGates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    private val deleteGates = mutableMapOf<Int, CompletableDeferred<Unit>>()

    fun gateLoad(call: Int = 1): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { loadGates[call] = it }

    fun gateUpdate(call: Int = 1): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { updateGates[call] = it }

    fun gateDelete(call: Int = 1): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { deleteGates[call] = it }

    override suspend fun loadCard(cardId: Uuid): Result<CardDetail, CardLoadError> {
        loadCalls += cardId
        loadGates[loadCalls.size]?.await()
        return loadResults.removeFirstOrNull() ?: Result.Success(card)
    }

    override suspend fun updateCard(
        cardId: Uuid,
        update: CardUpdate,
    ): Result<CardDetail, CardSaveError> {
        updateCalls += cardId to update
        updateGates[updateCalls.size]?.await()
        return updateResults.removeFirstOrNull()
            ?: Result.Success(card.copy(title = update.title, description = update.description))
    }

    override suspend fun deleteCard(cardId: Uuid): EmptyResult<CardDeleteError> {
        deleteCalls += cardId
        deleteGates[deleteCalls.size]?.await()
        return deleteResults.removeFirstOrNull() ?: Result.Success(Unit)
    }
}

/** The user's labels with queued results, a call count and an optional gate per call number. */
class FakeLabelSource(
    var labels: List<Label> = emptyList(),
) : LabelSource {
    val results = ArrayDeque<Result<List<Label>, DataError>>()
    var calls = 0
        private set
    private val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()

    fun gate(call: Int = 1): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { gates[call] = it }

    override suspend fun labels(): Result<List<Label>, DataError> {
        calls++
        gates[calls]?.await()
        return results.removeFirstOrNull() ?: Result.Success(labels)
    }
}

class FakeToastController : ToastController {
    val messages = mutableListOf<ToastMessage>()

    override fun show(message: ToastMessage) {
        messages += message
    }
}

class FakeClock(
    var now: Instant = Instant.parse("2026-11-30T10:00:00Z"),
) : Clock {
    override fun now(): Instant = now
}
