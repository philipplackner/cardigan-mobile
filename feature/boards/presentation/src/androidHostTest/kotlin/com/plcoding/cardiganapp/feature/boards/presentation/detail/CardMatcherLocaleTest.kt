package com.plcoding.cardiganapp.feature.boards.presentation.detail

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** In Turkish, `I` lowercases to a dotless `ı`, so a match that follows the device language breaks here. */
class CardMatcherLocaleTest {
    private val deviceLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() = Locale.setDefault(Locale.forLanguageTag("tr"))

    @AfterTest
    fun tearDown() = Locale.setDefault(deviceLocale)

    // tests.md: mob-card-dnd-search-filter C31
    @Test
    fun theDeviceLanguageChangesNoMatch() {
        assertThat(matches(title = "ISPARTA", text = "isparta")).isTrue()
        assertThat(matches(title = "İstanbul", text = "istanbul")).isFalse()
    }
}
