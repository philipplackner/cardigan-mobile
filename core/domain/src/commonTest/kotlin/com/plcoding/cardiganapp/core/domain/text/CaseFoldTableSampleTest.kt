package com.plcoding.cardiganapp.core.domain.text

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

/*
 * Break vectors: a generated table that keeps its first and last rows but loses or garbles rows in
 * between (method-size workaround, a broken generator, a mis-sorted source array that breaks the
 * binary search). Every 37th C or F row of the checked-in CaseFolding.txt 16.0.0, across all planes.
 */
class CaseFoldTableSampleTest {
    // adversary: add-labels-ui design.md §1, expected values copied from CaseFolding.txt 16.0.0 (status C and F)
    @Test
    fun foldsASpreadOfRowsFromTheUnicodeData() {
        val rows =
            listOf(
                "\u0041" to "\u0061", // 0041; 0061
                "\u00CA" to "\u00EA", // 00CA; 00EA
                "\u0120" to "\u0121", // 0120; 0121
                "\u016A" to "\u016B", // 016A; 016B
                "\u01A9" to "\u0283", // 01A9; 0283
                "\u01F4" to "\u01F5", // 01F4; 01F5
                "\u0241" to "\u0242", // 0241; 0242
                "\u03A0" to "\u03C0", // 03A0; 03C0
                "\u03FD" to "\u037B", // 03FD; 037B
                "\u0422" to "\u0442", // 0422; 0442
                "\u0496" to "\u0497", // 0496; 0497
                "\u04E0" to "\u04E1", // 04E0; 04E1
                "\u052A" to "\u052B", // 052A; 052B
                "\u0553" to "\u0583", // 0553; 0583
                "\u10C0" to "\u2D20", // 10C0; 2D20
                "\u1C9D" to "\u10DD", // 1C9D; 10DD
                "\u1E08" to "\u1E09", // 1E08; 1E09
                "\u1E52" to "\u1E53", // 1E52; 1E53
                "\u1E99" to "\u0079\u030A", // 1E99; 0079 030A
                "\u1EE2" to "\u1EE3", // 1EE2; 1EE3
                "\u1F38" to "\u1F30", // 1F38; 1F30
                "\u1F87" to "\u1F07\u03B9", // 1F87; 1F07 03B9
                "\u1FAC" to "\u1F64\u03B9", // 1FAC; 1F64 03B9
                "\u1FE7" to "\u03C5\u0308\u0342", // 1FE7; 03C5 0308 0342
                "\u24B6" to "\u24D0", // 24B6; 24D0
                "\u2C0B" to "\u2C3B", // 2C0B; 2C3B
                "\u2C60" to "\u2C61", // 2C60; 2C61
                "\u2CAC" to "\u2CAD", // 2CAC; 2CAD
                "\uA64C" to "\uA64D", // A64C; A64D
                "\uA72E" to "\uA72F", // A72E; A72F
                "\uA782" to "\uA783", // A782; A783
                "\uA7C7" to "\uA7C8", // A7C7; A7C8
                "\uAB8B" to "\u13BB", // AB8B; 13BB
                "\uABB0" to "\u13E0", // ABB0; 13E0
                "\uFF2A" to "\uFF4A", // FF2A; FF4A
                "\uD801\uDC14" to "\uD801\uDC3C", // 10414; 1043C
                "\uD801\uDCC1" to "\uD801\uDCE9", // 104C1; 104E9
                "\uD801\uDD83" to "\uD801\uDDAA", // 10583; 105AA
                "\uD803\uDC94" to "\uD803\uDCD4", // 10C94; 10CD4
                "\uD803\uDD56" to "\uD803\uDD76", // 10D56; 10D76
                "\uD806\uDCB5" to "\uD806\uDCD5", // 118B5; 118D5
                "\uD81B\uDE5A" to "\uD81B\uDE7A", // 16E5A; 16E7A
                "\uD83A\uDD1F" to "\uD83A\uDD41", // 1E91F; 1E941
            )
        rows.forEach { (source, target) ->
            assertThat(caseFold(source), "caseFold of ${source.map { it.code.toString(16) }}").isEqualTo(target)
        }
    }
}
