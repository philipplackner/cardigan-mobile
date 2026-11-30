package com.plcoding.cardiganapp.feature.labels.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.EmptyResult
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

/** Answers [labels] with [result]; the writes are never called by a `LabelSource`. */
private class ListOnlyLabelRepository(
    private val result: Result<List<Label>, DataError.Network>,
) : LabelRepository {
    override suspend fun labels(): Result<List<Label>, DataError.Network> = result

    override suspend fun createLabel(
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> = error("not used")

    override suspend fun updateLabel(
        id: Uuid,
        name: String,
        color: LabelColor,
    ): Result<Label, LabelSaveError> = error("not used")

    override suspend fun deleteLabel(id: Uuid): EmptyResult<LabelSaveError> = error("not used")
}

// Break vectors: re-sorting, dropping labels, mapping every failure to UNKNOWN.
class RepositoryLabelSourceTest {
    // Deliberately not in label order, so a re-sort shows.
    private val bug = Label(Uuid.random(), "bug", LabelColor.Red)
    private val api = Label(Uuid.random(), "api", LabelColor.Blue)

    // tests.md: add-labels-ui C12
    @Test
    fun passesTheLabelsThroughInTheirOrder() =
        runTest {
            val source = RepositoryLabelSource(ListOnlyLabelRepository(Result.Success(listOf(bug, api))))
            assertThat(source.labels()).isEqualTo(Result.Success(listOf(bug, api)))
        }

    // tests.md: add-labels-ui C12
    @Test
    fun passesTheFailureThrough() =
        runTest {
            val source = RepositoryLabelSource(ListOnlyLabelRepository(Result.Error(DataError.Network.NO_INTERNET)))
            assertThat(source.labels()).isEqualTo(Result.Error(DataError.Network.NO_INTERNET))
        }
}
