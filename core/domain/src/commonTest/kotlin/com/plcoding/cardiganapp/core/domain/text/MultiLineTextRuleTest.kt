package com.plcoding.cardiganapp.core.domain.text

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test

/*
 * Break vectors:
 * - length: empty, one below, at and one above the max; the max reported, not the length
 * - allowed in multi-line text: tab, LF, CR, DEL (U+007F), a valid surrogate pair
 * - rejected: U+0000, U+0007, U+001F, an unpaired high surrogate at the end, an unpaired low surrogate at the start
 * - order: an invalid character wins over too long
 * - code points: emoji, a ZWJ family of 5 code points, CJK
 */
class MultiLineTextRuleTest {
    // tests.md: mob-card-detail-ui C01
    @Test
    fun emptyTextIsValid() {
        assertThat(validateMultiLineText("", 10)).isNull()
    }

    // tests.md: mob-card-detail-ui C01
    @Test
    fun lengthAtTheMaxIsValid() {
        assertThat(validateMultiLineText("a".repeat(10), 10)).isNull()
    }

    // tests.md: mob-card-detail-ui C01
    @Test
    fun oneBelowTheMaxIsValid() {
        assertThat(validateMultiLineText("a".repeat(9), 10)).isNull()
    }

    // tests.md: mob-card-detail-ui C01
    @Test
    fun oneAboveTheMaxReportsTheMax() {
        assertThat(validateMultiLineText("a".repeat(11), 10)).isEqualTo(MultiLineTextError.TooLong(10))
    }

    // tests.md: mob-card-detail-ui C02
    @Test
    fun tabLineFeedAndCarriageReturnAreAllowed() {
        assertThat(validateMultiLineText("a\tb", 100)).isNull()
        assertThat(validateMultiLineText("a\nb", 100)).isNull()
        assertThat(validateMultiLineText("a\rb", 100)).isNull()
    }

    // tests.md: mob-card-detail-ui C02
    @Test
    fun otherControlCharactersAreInvalid() {
        assertThat(validateMultiLineText("a\u0000b", 100)).isEqualTo(MultiLineTextError.InvalidCharacter)
        assertThat(validateMultiLineText("a\u001Fb", 100)).isEqualTo(MultiLineTextError.InvalidCharacter)
        assertThat(validateMultiLineText("a\u0007b", 100)).isEqualTo(MultiLineTextError.InvalidCharacter)
    }

    // tests.md: mob-card-detail-ui C02
    @Test
    fun unpairedSurrogatesAreInvalid() {
        assertThat(validateMultiLineText("a\uD83D", 100)).isEqualTo(MultiLineTextError.InvalidCharacter)
        assertThat(validateMultiLineText("\uDC00a", 100)).isEqualTo(MultiLineTextError.InvalidCharacter)
    }

    // tests.md: mob-card-detail-ui C02
    @Test
    fun deleteAndAValidPairAreAllowed() {
        assertThat(validateMultiLineText("a\u007Fb", 100)).isNull()
        assertThat(validateMultiLineText("👍", 100)).isNull()
    }

    // tests.md: mob-card-detail-ui C03
    @Test
    fun invalidCharacterWinsOverTooLong() {
        assertThat(validateMultiLineText("a".repeat(11) + "\u0000", 10)).isEqualTo(MultiLineTextError.InvalidCharacter)
    }

    // tests.md: mob-card-detail-ui C04
    @Test
    fun emojiCountAsOneCodePointEach() {
        assertThat(validateMultiLineText("👍".repeat(10), 10)).isNull()
    }

    // tests.md: mob-card-detail-ui C04
    @Test
    fun zwjFamilyCountsItsFiveCodePoints() {
        val family = "👨‍👩‍👧"
        assertThat(validateMultiLineText(family, 4)).isEqualTo(MultiLineTextError.TooLong(4))
        assertThat(validateMultiLineText(family, 5)).isNull()
    }

    // tests.md: mob-card-detail-ui C04
    @Test
    fun cjkCountsOneCodePointPerCharacter() {
        assertThat(validateMultiLineText("看板", 2)).isNull()
    }
}
