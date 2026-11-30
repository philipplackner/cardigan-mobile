package com.plcoding.cardiganapp.fakes

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import kotlin.uuid.Uuid

/** Returns [labels] on every load and echoes writes back as the server's label. Counts the loads. */
class FakeLabelRepository(
    private val labels: List<Label>,
) : LabelRepository {
    var labelsCalls = 0
        private set

    override suspend fun labels(): Result<List<Label>, DataError.Network> {
        labelsCalls++
        return Result.Success(labels)
    }

    override suspend fun createLabel(
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> = Result.Success(Label(Uuid.random(), name, color))

    override suspend fun updateLabel(
        id: Uuid,
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> = Result.Success(Label(id, name, color))

    override suspend fun deleteLabel(id: Uuid): EmptyResult<LabelSaveError> = Result.Success(Unit)
}
