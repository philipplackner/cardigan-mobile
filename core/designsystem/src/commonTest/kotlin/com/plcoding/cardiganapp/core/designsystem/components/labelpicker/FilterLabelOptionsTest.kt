package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor
import kotlin.test.Test

// Break vectors: re-sorting, trimming inner spaces, case-sensitive non-ASCII letters, no NFC, a tab-only query.
class FilterLabelOptionsTest {
    private val bug = LabelPickerOption("1", "bug", LabelColor.Red)
    private val api = LabelPickerOption("2", "api", LabelColor.Blue)
    private val backend = LabelPickerOption("3", "backend", LabelColor.Violet)
    private val apfel = LabelPickerOption("4", "Äpfel", LabelColor.Green)
    private val spaced = LabelPickerOption("5", "a b", LabelColor.Slate)

    // Host order, deliberately not sorted.
    private val options = listOf(bug, api, backend, apfel, spaced)

    // tests.md: add-labels-ui C52
    @Test
    fun blankQueryKeepsAllInOrder() {
        assertThat(filterLabelOptions(options, "")).isEqualTo(options)
        assertThat(filterLabelOptions(options, " \t ")).isEqualTo(options)
    }

    // tests.md: add-labels-ui C52
    @Test
    fun containsIgnoringCaseKeepsOrder() {
        assertThat(filterLabelOptions(options, "B")).containsExactly(bug, backend, spaced)
    }

    // tests.md: add-labels-ui C52
    @Test
    fun nonAsciiCaseAndSurroundingSpaces() {
        assertThat(filterLabelOptions(options, " äpf ")).containsExactly(apfel)
    }

    // tests.md: add-labels-ui C52
    @Test
    fun innerSpaceIsKept() {
        assertThat(filterLabelOptions(options, "a b")).containsExactly(spaced)
    }

    // tests.md: add-labels-ui C52
    @Test
    fun noMatchIsEmpty() {
        assertThat(filterLabelOptions(options, "zzz")).isEmpty()
    }

    // tests.md: add-labels-ui C52
    @Test
    fun decomposedQueryFindsComposedName() {
        val cafe = LabelPickerOption("6", "Café", LabelColor.Amber)
        assertThat(filterLabelOptions(listOf(cafe), "CAFÉ")).containsExactly(cafe)
    }

    // tests.md: add-labels-ui C52
    @Test
    fun noOptionsIsEmpty() {
        assertThat(filterLabelOptions(emptyList(), "a")).isEmpty()
    }
}
