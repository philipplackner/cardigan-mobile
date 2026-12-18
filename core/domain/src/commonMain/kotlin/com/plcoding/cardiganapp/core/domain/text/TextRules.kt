package com.plcoding.cardiganapp.core.domain.text

import com.plcoding.cardiganapp.core.domain.util.Error

private const val LAST_C0_CONTROL = 0x1F
private const val SUPPLEMENTARY_PLANE_START = 0x10000
private const val SURROGATE_PAYLOAD_BITS = 10

/** The code point that the surrogate pair [high] and [low] encode. */
fun codePointOf(
    high: Char,
    low: Char,
): Int =
    SUPPLEMENTARY_PLANE_START +
        ((high.code - Char.MIN_HIGH_SURROGATE.code) shl SURROGATE_PAYLOAD_BITS) +
        (low.code - Char.MIN_LOW_SURROGATE.code)

/** The number of UTF-16 code units [codePoint] takes. */
fun utf16Length(codePoint: Int): Int = if (codePoint >= SUPPLEMENTARY_PLANE_START) 2 else 1

/** Name field errors from cardigan-shared-specs `text-length`, shared by board, column and label names. */
sealed interface NameError : Error {
    data object Required : NameError

    data object InvalidCharacter : NameError

    data class TooLong(
        val max: Int,
    ) : NameError
}

/** Multi-line text field errors from cardigan-shared-specs `text-length`, such as a card description. */
sealed interface MultiLineTextError : Error {
    data object InvalidCharacter : MultiLineTextError

    data class TooLong(
        val max: Int,
    ) : MultiLineTextError
}

/**
 * Normalizes user text per cardigan-shared-specs `text-length`: CRLF and lone CR become LF, then
 * NFC, then leading and trailing Unicode White_Space is removed. Not for passwords. The steps are
 * the same for single- and multi-line fields; [multiLine] states the field type at the call site,
 * and which control characters are allowed is decided by validation.
 */
@Suppress("UNUSED_PARAMETER")
fun normalizeText(
    input: String,
    multiLine: Boolean = false,
): String {
    val lineFeeds = input.replace("\r\n", "\n").replace('\r', '\n')
    return lineFeeds.toNfc().trim(::isUnicodeWhiteSpace)
}

/** Number of Unicode code points. A valid surrogate pair counts as one, an unpaired surrogate as one. */
fun codePointLength(text: String): Int {
    var count = 0
    var index = 0
    while (index < text.length) {
        val char = text[index]
        index += if (char.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()) 2 else 1
        count++
    }
    return count
}

/**
 * Normalizes a password per cardigan-shared-specs `text-length` "Passwords are normalized without
 * trimming": NFC only. Line breaks and surrounding whitespace are kept.
 */
fun normalizePassword(input: String): String = input.toNfc()

/**
 * Calls [action] with every Unicode code point of [text]. A valid surrogate pair gives one code
 * point; an unpaired surrogate is passed on as its own code unit value.
 */
inline fun forEachCodePoint(
    text: String,
    action: (codePoint: Int) -> Unit,
) {
    var index = 0
    while (index < text.length) {
        val high = text[index]
        if (high.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()) {
            action(codePointOf(high, text[index + 1]))
            index += 2
        } else {
            action(high.code)
            index++
        }
    }
}

/**
 * True when [text] holds a character that cardigan-shared-specs `text-length` "Invalid characters
 * are rejected" forbids: an unpaired surrogate or U+0000–U+001F. Tab, LF and CR are allowed only
 * when [multiLine] is true.
 */
fun hasInvalidCharacter(
    text: String,
    multiLine: Boolean,
): Boolean {
    var index = 0
    while (index < text.length) {
        val char = text[index]
        val isPair = char.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()
        if (!isPair && char.isInvalidOnItsOwn(multiLine)) return true
        index += if (isPair) 2 else 1
    }
    return false
}

private fun Char.isInvalidOnItsOwn(multiLine: Boolean): Boolean =
    isSurrogate() || (code <= LAST_C0_CONTROL && !(multiLine && isAllowedMultiLineControl()))

private fun Char.isAllowedMultiLineControl(): Boolean = this == '\t' || this == '\n' || this == '\r'

/**
 * Validates an already normalized single-line name and returns the first broken rule in the
 * cardigan-shared-specs `api-errors` order: required, invalid character, too long.
 */
fun validateName(
    normalized: String,
    max: Int,
): NameError? =
    when {
        normalized.isEmpty() -> NameError.Required
        hasInvalidCharacter(normalized, multiLine = false) -> NameError.InvalidCharacter
        codePointLength(normalized) > max -> NameError.TooLong(max)
        else -> null
    }

/**
 * Validates already normalized multi-line text and returns the first broken rule: invalid
 * character, then too long in code points. Empty text is valid.
 */
fun validateMultiLineText(
    normalized: String,
    max: Int,
): MultiLineTextError? =
    when {
        hasInvalidCharacter(normalized, multiLine = true) -> MultiLineTextError.InvalidCharacter
        codePointLength(normalized) > max -> MultiLineTextError.TooLong(max)
        else -> null
    }

// Kotlin's isWhitespace() differs from the Unicode White_Space property that the shared spec names.
private fun isUnicodeWhiteSpace(char: Char): Boolean = char.code in UNICODE_WHITE_SPACE

private val UNICODE_WHITE_SPACE: Set<Int> =
    (0x0009..0x000D).toSet() + (0x2000..0x200A) +
        setOf(0x0020, 0x0085, 0x00A0, 0x1680, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000)
