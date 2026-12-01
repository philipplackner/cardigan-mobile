package com.plcoding.cardiganapp.feature.cards.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.domain.CardDeleteError
import com.plcoding.cardiganapp.feature.cards.domain.CardLoadError
import com.plcoding.cardiganapp.feature.cards.domain.CardSaveError
import com.plcoding.cardiganapp.feature.cards.domain.CardUpdate
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

// Break vectors: NotFound, which would close the detail with "This card no longer exists.", or any success.
class NotConnectedCardRepositoryTest {
    private val repository = NotConnectedCardRepository()
    private val id = Uuid.random()

    // tests.md: mob-card-detail-ui C09
    @Test
    fun loadFailsWithUnknown() =
        runTest {
            assertThat(repository.loadCard(id))
                .isEqualTo(Result.Error(CardLoadError.Failed(DataError.Network.UNKNOWN)))
        }

    // tests.md: mob-card-detail-ui C09
    @Test
    fun updateFailsWithUnknown() =
        runTest {
            assertThat(repository.updateCard(id, CardUpdate("Title", "", emptySet())))
                .isEqualTo(Result.Error(CardSaveError.Failed(DataError.Network.UNKNOWN)))
        }

    // tests.md: mob-card-detail-ui C09
    @Test
    fun deleteFailsWithUnknown() =
        runTest {
            assertThat(repository.deleteCard(id))
                .isEqualTo(Result.Error(CardDeleteError.Failed(DataError.Network.UNKNOWN)))
        }
}
