package com.plcoding.cardiganapp.feature.labels.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import com.plcoding.cardiganapp.core.domain.util.DataError
import kotlin.test.Test

// Break vectors: SERIALIZATION and UNKNOWN left out, every Network error counted, field errors or NotFound counted.
class MayHaveBeenStoredTest {
    private val stored =
        setOf(
            DataError.Network.NO_INTERNET,
            DataError.Network.REQUEST_TIMEOUT,
            DataError.Network.SERVER_ERROR,
            DataError.Network.SERVICE_UNAVAILABLE,
            DataError.Network.SERIALIZATION,
            DataError.Network.UNKNOWN,
        )

    // tests.md: add-labels-ui C10
    @Test
    fun networkErrorsWithoutAResponseOrWithAServerErrorMayHaveBeenStored() {
        DataError.Network.entries.forEach { error ->
            assertThat(LabelSaveError.Network(error).mayHaveBeenStored(), "Network($error)")
                .isEqualTo(error in stored)
        }
    }

    // tests.md: add-labels-ui C10
    @Test
    fun nameErrorsAndNotFoundWereNotStored() {
        listOf(
            LabelNameFieldError.Required,
            LabelNameFieldError.TooLong(30),
            LabelNameFieldError.AlreadyUsed,
            LabelNameFieldError.Invalid,
        ).forEach { error ->
            assertThat(LabelSaveError.InvalidName(error).mayHaveBeenStored(), "InvalidName($error)").isFalse()
        }
        assertThat(LabelSaveError.NotFound.mayHaveBeenStored()).isFalse()
    }
}
