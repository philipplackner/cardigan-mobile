package com.plcoding.cardiganapp.feature.labels.data

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository

/** Read-only access to the labels of [repository] for other features. */
class RepositoryLabelSource(
    private val repository: LabelRepository,
) : LabelSource {
    override suspend fun labels(): Result<List<Label>, DataError> = repository.labels()
}
