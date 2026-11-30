package com.plcoding.cardiganapp.feature.labels.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import kotlin.test.Test
import kotlin.uuid.Uuid

// Break vectors: appending, raw or lowercased compare, replacing in place, duplicate id, matching by name.
class LabelPlacementTest {
    private fun label(
        name: String,
        color: LabelColor = LabelColor.Blue,
    ) = Label(Uuid.random(), name, color)

    private val api = label("api")
    private val backend = label("backend")
    private val bug = label("bug", LabelColor.Red)
    private val frontend = label("frontend")
    private val zeta = label("zeta")

    // tests.md: add-labels-ui C08
    @Test
    fun insertIntoEmpty() {
        assertThat(LabelPlacement.insert(emptyList(), bug)).containsExactly(bug)
    }

    // tests.md: add-labels-ui C08
    @Test
    fun insertFirst() {
        assertThat(LabelPlacement.insert(listOf(bug, frontend), api)).containsExactly(api, bug, frontend)
    }

    // tests.md: add-labels-ui C08
    @Test
    fun insertInTheMiddle() {
        assertThat(LabelPlacement.insert(listOf(api, bug), backend)).containsExactly(api, backend, bug)
    }

    // tests.md: add-labels-ui C08
    @Test
    fun insertLast() {
        assertThat(LabelPlacement.insert(listOf(api, bug), zeta)).containsExactly(api, bug, zeta)
    }

    // tests.md: add-labels-ui C08
    @Test
    fun insertComparesCaseFoldedNames() {
        val strasse2 = label("STRASSE2")
        val strasse1 = label("straße1")
        assertThat(LabelPlacement.insert(listOf(strasse2), strasse1)).containsExactly(strasse1, strasse2)
    }

    // tests.md: add-labels-ui C09
    @Test
    fun replaceMovesARenamedLabel() {
        val renamed = Label(api.id, "zeta", LabelColor.Blue)
        assertThat(LabelPlacement.replace(listOf(api, bug, frontend), renamed)).containsExactly(bug, frontend, renamed)
    }

    // tests.md: add-labels-ui C09
    @Test
    fun replaceKeepsOneEntryForARecoloredLabel() {
        val orange = bug.copy(color = LabelColor.Orange)
        val result = LabelPlacement.replace(listOf(api, bug), orange)
        assertThat(result).containsExactly(api, orange)
        assertThat(result).hasSize(2)
    }

    // tests.md: add-labels-ui C09
    @Test
    fun replaceWithAnUnknownIdInserts() {
        assertThat(LabelPlacement.replace(listOf(api), bug)).containsExactly(api, bug)
    }
}
