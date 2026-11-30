package com.plcoding.cardiganapp.feature.labels.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.labels.domain.LabelSaveError
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

// Break vectors: any call that succeeds, for example an empty list that would show the empty state.
class NotConnectedLabelRepositoryTest {
    private val repository = NotConnectedLabelRepository()
    private val id = Uuid.random()
    private val notConnected = Result.Error(LabelSaveError.Network(DataError.Network.UNKNOWN))

    // tests.md: add-labels-ui C11
    @Test
    fun labelsFailWithUnknown() =
        runTest {
            assertThat(repository.labels()).isEqualTo(Result.Error(DataError.Network.UNKNOWN))
        }

    // tests.md: add-labels-ui C11
    @Test
    fun createFails() =
        runTest {
            assertThat(repository.createLabel("bug", LabelColor.Red)).isEqualTo(notConnected)
        }

    // tests.md: add-labels-ui C11
    @Test
    fun updateFails() =
        runTest {
            assertThat(repository.updateLabel(id, "bug", LabelColor.Red)).isEqualTo(notConnected)
        }

    // tests.md: add-labels-ui C11
    @Test
    fun deleteFails() =
        runTest {
            assertThat(repository.deleteLabel(id)).isEqualTo(notConnected)
        }
}
