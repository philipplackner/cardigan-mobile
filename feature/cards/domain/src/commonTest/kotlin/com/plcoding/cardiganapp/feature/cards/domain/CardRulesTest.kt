package com.plcoding.cardiganapp.feature.cards.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.text.MultiLineTextError
import com.plcoding.cardiganapp.core.domain.text.NameError
import kotlin.test.Test

/*
 * Break vectors:
 * - title: empty, whitespace only (tab, U+3000), 1, 200, 201, 200 after trimming, emoji at and above the limit
 * - title characters: LF, CRLF, tab, NUL inside; a trailing LF that normalization trims
 * - title NFC: 200 decomposed é count 400 before NFC and 200 after
 * - description: empty, whitespace only, 10,000, 10,001, CRLF counted after it becomes LF, NUL
 */
class CardRulesTest {
    private val decomposedE = "é"

    // tests.md: mob-card-detail-ui C05
    @Test
    fun emptyTitleIsRequired() {
        assertThat(validateCardTitle("")).isEqualTo(NameError.Required)
    }

    // tests.md: mob-card-detail-ui C05
    @Test
    fun whitespaceOnlyTitleIsRequired() {
        assertThat(validateCardTitle(" \t　 ")).isEqualTo(NameError.Required)
    }

    // tests.md: mob-card-detail-ui C05
    @Test
    fun titleOfOneToTwoHundredIsValid() {
        assertThat(validateCardTitle("a")).isNull()
        assertThat(validateCardTitle("a".repeat(200))).isNull()
    }

    // tests.md: mob-card-detail-ui C05
    @Test
    fun titleOfTwoHundredAndOneIsTooLong() {
        assertThat(validateCardTitle("a".repeat(201))).isEqualTo(NameError.TooLong(200))
    }

    // tests.md: mob-card-detail-ui C05
    @Test
    fun paddedTitleIsMeasuredAfterTrimming() {
        assertThat(validateCardTitle("  " + "a".repeat(200) + "  ")).isNull()
    }

    // tests.md: mob-card-detail-ui C05
    @Test
    fun emojiTitleCountsCodePoints() {
        assertThat(validateCardTitle("👍".repeat(200))).isNull()
        assertThat(validateCardTitle("👍".repeat(201))).isEqualTo(NameError.TooLong(200))
    }

    // tests.md: mob-card-detail-ui C06
    @Test
    fun lineBreaksTabsAndControlCharactersInsideTheTitleAreInvalid() {
        assertThat(validateCardTitle("a\nb")).isEqualTo(NameError.InvalidCharacter)
        assertThat(validateCardTitle("a\r\nb")).isEqualTo(NameError.InvalidCharacter)
        assertThat(validateCardTitle("a\tb")).isEqualTo(NameError.InvalidCharacter)
        assertThat(validateCardTitle("a\u0000b")).isEqualTo(NameError.InvalidCharacter)
    }

    // tests.md: mob-card-detail-ui C06
    @Test
    fun trailingLineFeedIsTrimmed() {
        assertThat(validateCardTitle("Fix\n")).isNull()
    }

    // tests.md: mob-card-detail-ui C06
    @Test
    fun decomposedTitleIsMeasuredAfterNfc() {
        assertThat(validateCardTitle(decomposedE.repeat(200))).isNull()
    }

    // tests.md: mob-card-detail-ui C07
    @Test
    fun emptyAndWhitespaceOnlyDescriptionsAreValid() {
        assertThat(validateCardDescription("")).isNull()
        assertThat(validateCardDescription(" \n\t ")).isNull()
    }

    // tests.md: mob-card-detail-ui C07
    @Test
    fun descriptionOfTenThousandIsValid() {
        assertThat(validateCardDescription("a".repeat(10_000))).isNull()
    }

    // tests.md: mob-card-detail-ui C07
    @Test
    fun descriptionOfTenThousandAndOneIsTooLong() {
        assertThat(validateCardDescription("a".repeat(10_001))).isEqualTo(MultiLineTextError.TooLong(10_000))
    }

    // tests.md: mob-card-detail-ui C07
    @Test
    fun crlfCountsAsOneCharacterAfterNormalization() {
        assertThat(validateCardDescription("a".repeat(5_000) + "\r\n" + "a".repeat(4_999))).isNull()
    }

    // tests.md: mob-card-detail-ui C07
    @Test
    fun nulInTheDescriptionIsInvalid() {
        assertThat(validateCardDescription("a\u0000")).isEqualTo(MultiLineTextError.InvalidCharacter)
    }
}
