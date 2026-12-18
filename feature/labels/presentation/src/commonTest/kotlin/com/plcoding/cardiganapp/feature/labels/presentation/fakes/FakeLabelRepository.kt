package com.plcoding.cardiganapp.feature.labels.presentation.fakes

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import kotlinx.coroutines.CompletableDeferred
import kotlin.uuid.Uuid

/**
 * Answers each call with the next queued response, in call order, and records every call. A response
 * can be held open by its gate until the test completes it. When a queue is empty, [labels] repeats
 * its last response (gate included), creates and updates echo their input as the server's label, and
 * deletes succeed.
 */
class FakeLabelRepository(
    initial: List<Label> = emptyList(),
) : LabelRepository {
    private class Response<T>(
        val result: T,
        val gate: CompletableDeferred<Unit>?,
    )

    data class Write(
        val id: Uuid?,
        val name: String,
        val color: LabelColor,
    )

    private val labelsResponses = ArrayDeque<Response<Result<List<Label>, DataError.Network>>>()
    private var lastLabels = Response<Result<List<Label>, DataError.Network>>(Result.Success(initial), null)
    private val createResponses = ArrayDeque<Response<Result<Label, LabelSaveError>>>()
    private val updateResponses = ArrayDeque<Response<Result<Label, LabelSaveError>>>()
    private val deleteResponses = ArrayDeque<Response<EmptyResult<LabelSaveError>>>()

    var labelsCalls = 0
        private set
    val createCalls = mutableListOf<Write>()
    val updateCalls = mutableListOf<Write>()
    val deleteCalls = mutableListOf<Uuid>()

    fun returnLabels(vararg labels: Label) {
        labelsResponses += Response(Result.Success(labels.toList()), null)
    }

    fun failLabels(error: DataError.Network = DataError.Network.NO_INTERNET) {
        labelsResponses += Response(Result.Error(error), null)
    }

    fun gateLabels(vararg labels: Label): CompletableDeferred<Unit> = gateLabels(Result.Success(labels.toList()))

    fun gateLabelsFailure(error: DataError.Network = DataError.Network.NO_INTERNET): CompletableDeferred<Unit> =
        gateLabels(Result.Error(error))

    private fun gateLabels(result: Result<List<Label>, DataError.Network>): CompletableDeferred<Unit> {
        val gate = CompletableDeferred<Unit>()
        labelsResponses += Response(result, gate)
        return gate
    }

    fun returnCreate(result: Result<Label, LabelSaveError>) {
        createResponses += Response(result, null)
    }

    fun gateCreate(result: Result<Label, LabelSaveError>): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { createResponses += Response(result, it) }

    fun returnUpdate(result: Result<Label, LabelSaveError>) {
        updateResponses += Response(result, null)
    }

    fun gateUpdate(result: Result<Label, LabelSaveError>): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { updateResponses += Response(result, it) }

    fun returnDelete(result: EmptyResult<LabelSaveError>) {
        deleteResponses += Response(result, null)
    }

    fun gateDelete(result: EmptyResult<LabelSaveError> = Result.Success(Unit)): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { deleteResponses += Response(result, it) }

    override suspend fun labels(): Result<List<Label>, DataError.Network> {
        labelsCalls++
        val response = labelsResponses.removeFirstOrNull() ?: lastLabels
        lastLabels = response
        response.gate?.await()
        return response.result
    }

    override suspend fun createLabel(
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> {
        createCalls += Write(null, name, color)
        val response = createResponses.removeFirstOrNull() ?: return Result.Success(Label(Uuid.random(), name, color))
        response.gate?.await()
        return response.result
    }

    override suspend fun updateLabel(
        id: Uuid,
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> {
        updateCalls += Write(id, name, color)
        val response = updateResponses.removeFirstOrNull() ?: return Result.Success(Label(id, name, color))
        response.gate?.await()
        return response.result
    }

    override suspend fun deleteLabel(id: Uuid): EmptyResult<LabelSaveError> {
        deleteCalls += id
        val response = deleteResponses.removeFirstOrNull() ?: return Result.Success(Unit)
        response.gate?.await()
        return response.result
    }
}
