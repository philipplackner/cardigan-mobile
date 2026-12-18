package com.plcoding.cardiganapp.feature.boards.data.detail

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.boards.domain.detail.CardMoveError
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.uuid.Uuid

class NotConnectedCardMoveRepositoryTest {
    // tests.md: mob-card-dnd-search-filter C11
    @Test
    fun everyMoveFails() =
        runTest {
            assertThat(
                NotConnectedCardMoveRepository.moveCard(Uuid.random(), Uuid.random(), Uuid.random(), position = 0),
            ).isEqualTo(Result.Error(CardMoveError.Failed))
        }
}
