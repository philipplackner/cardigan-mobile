package com.plcoding.cardiganapp.feature.labels.domain

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelOrder

/** Places one label into a list sorted by [LabelOrder]. */
object LabelPlacement {
    fun insert(
        labels: List<Label>,
        label: Label,
    ): List<Label> = TODO()

    /** Removes the label with [label]'s id, then inserts [label]. */
    fun replace(
        labels: List<Label>,
        label: Label,
    ): List<Label> = TODO()
}
