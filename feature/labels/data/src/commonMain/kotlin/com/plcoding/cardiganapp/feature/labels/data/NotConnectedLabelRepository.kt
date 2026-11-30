package com.plcoding.cardiganapp.feature.labels.data

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import kotlin.uuid.Uuid

/** Stands in for the Ktor label data source until `mob-labels-connect`. Every call fails. */
class NotConnectedLabelRepository : LabelRepository {
    override suspend fun labels(): Result<List<Label>, DataError.Network> = Result.Error(DataError.Network.UNKNOWN)

    override suspend fun createLabel(
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> = notConnected

    override suspend fun updateLabel(
        id: Uuid,
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> = notConnected

    override suspend fun deleteLabel(id: Uuid): EmptyResult<LabelSaveError> = notConnected

    private companion object {
        val notConnected = Result.Error(LabelSaveError.Network(DataError.Network.UNKNOWN))
    }
}
