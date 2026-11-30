package com.plcoding.cardiganapp.core.domain.text

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

/*
 * Break vectors: status C mappings that lowercase() misses (Kelvin sign, final sigma, Cherokee small
 * letters folding to uppercase), a supplementary-plane mapping, length-changing status F mappings, text
 * after a surrogate pair, Turkic (T) rows, unmapped text (empty, CJK, emoji, combining mark), unpaired
 * surrogates at either end, and the first, last and a Unicode 16.0-only row of CaseFolding.txt.
 */
class CaseFoldTest {
    private fun assertFolds(
        input: String,
        expected: String,
    ) {
        assertThat(caseFold(input), "caseFold of ${input.codes()}").isEqualTo(expected)
    }

    private fun String.codes(): String = map { it.code.toString(16) }.toString()

    // tests.md: add-labels-ui C01
    @Test
    fun appliesStatusCMappings() {
        assertFolds("ABC", "abc")
        assertFolds("K", "k")
        assertFolds("ς", "σ")
        assertFolds("ᏸ", "Ᏸ")
        assertFolds("𐐀", "𐐨")
    }

    // tests.md: add-labels-ui C02
    @Test
    fun appliesStatusFFullMappings() {
        assertFolds("Straße", "strasse")
        assertFolds("ẞ", "ss")
        assertFolds("ﬃ", "ffi")
        assertFolds("İ", "i̇")
        assertFolds("😀Straße", "😀strasse")
    }

    // tests.md: add-labels-ui C03
    @Test
    fun ignoresTurkicMappings() {
        assertFolds("I", "i")
        assertFolds("ı", "ı")
    }

    // tests.md: add-labels-ui C04
    @Test
    fun leavesUnmappedTextUnchanged() {
        listOf(
            "",
            "123 _-",
            "看板",
            "👍",
            "strasse",
            "é",
            "a\uD83D",
            "\uDC00b",
        ).forEach { assertFolds(it, it) }
    }

    // tests.md: add-labels-ui C05
    @Test
    fun matchesTheFirstLastAndANewRowOfCaseFolding16() {
        // 0041; C; 0061 is the first C/F row, 1E921; C; 1E943 the last, 1C89; C; 1C8A new in 16.0.
        assertFolds("A", "a")
        assertFolds("𞤡", "𞥃")
        assertFolds("Ᲊ", "ᲊ")
    }
}
