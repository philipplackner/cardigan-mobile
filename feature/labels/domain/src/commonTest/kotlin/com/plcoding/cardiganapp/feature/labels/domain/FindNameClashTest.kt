package com.plcoding.cardiganapp.feature.labels.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import kotlin.test.Test
import kotlin.uuid.Uuid

// Break vectors: exact compare, lowercase() instead of folding, prefix match, ignored exceptId, first element returned.
class FindNameClashTest {
    private fun label(name: String) = Label(Uuid.random(), name, LabelColor.Blue)

    private val api = label("api")
    private val bugUpper = label("Bug")
    private val bug = label("bug")
    private val frontend = label("frontend")
    private val strasse = label("Straße")

    // tests.md: add-labels-ui C07
    @Test
    fun emptyListHasNoClash() {
        assertThat(findNameClash(emptyList(), "bug")).isNull()
    }

    // tests.md: add-labels-ui C07
    @Test
    fun differentCaseClashes() {
        assertThat(findNameClash(listOf(bugUpper), "bug")).isEqualTo(bugUpper)
    }

    // tests.md: add-labels-ui C07
    @Test
    fun fullCaseFoldingClashes() {
        assertThat(findNameClash(listOf(strasse), "STRASSE")).isEqualTo(strasse)
    }

    // tests.md: add-labels-ui C07
    @Test
    fun prefixIsNoClash() {
        assertThat(findNameClash(listOf(bugUpper), "bugs")).isNull()
    }

    // tests.md: add-labels-ui C07
    @Test
    fun theExceptedLabelIsNoClash() {
        assertThat(findNameClash(listOf(bug), "Bug", exceptId = bug.id)).isNull()
    }

    // tests.md: add-labels-ui C07
    @Test
    fun otherLabelsStillClashWhenOneIsExcepted() {
        assertThat(findNameClash(listOf(api, bug), "API", exceptId = bug.id)).isEqualTo(api)
    }

    // tests.md: add-labels-ui C07
    @Test
    fun returnsTheMatchingLabelNotTheFirst() {
        assertThat(findNameClash(listOf(api, bugUpper, frontend), "FRONTEND")).isEqualTo(frontend)
    }
}
