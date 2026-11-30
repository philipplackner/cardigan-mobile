package com.plcoding.cardiganapp.core.domain.text

/** Full Unicode default case folding (CaseFolding.txt status C and F), locale-independent. */
fun caseFold(text: String): String {
    val result = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val high = text[index]
        val low = text.getOrNull(index + 1)
        val isPair = high.isHighSurrogate() && low != null && low.isLowSurrogate()
        val codePoint = if (isPair) 0x10000 + ((high.code - 0xD800) shl 10) + (low.code - 0xDC00) else high.code
        val width = if (isPair) 2 else 1
        val found = indexOfSource(codePoint)
        if (found >= 0) {
            result.append(caseFoldingTargets[found])
        } else {
            result.append(text, index, index + width)
        }
        index += width
    }
    return result.toString()
}

private fun indexOfSource(codePoint: Int): Int {
    var low = 0
    var high = caseFoldingSources.size - 1
    while (low <= high) {
        val mid = (low + high) ushr 1
        val value = caseFoldingSources[mid]
        when {
            value < codePoint -> low = mid + 1
            value > codePoint -> high = mid - 1
            else -> return mid
        }
    }
    return -1
}
