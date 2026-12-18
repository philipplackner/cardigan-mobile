package com.plcoding.cardiganapp.feature.labels.domain

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import kotlin.uuid.Uuid

/** Reads and writes the user's labels. */
interface LabelRepository {
    /** All labels of the user, in the server's order. */
    suspend fun labels(): Result<List<Label>, DataError.Network>

    suspend fun createLabel(
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError>

    suspend fun updateLabel(
        id: Uuid,
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError>

    suspend fun deleteLabel(id: Uuid): EmptyResult<LabelSaveError>
}
