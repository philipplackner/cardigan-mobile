package com.plcoding.cardiganapp.feature.labels.domain

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelOrder

/**
 * Places one label into a list sorted by [LabelOrder]. A label whose case-folded name equals an
 * existing label's goes directly after that label.
 */
object LabelPlacement {
    fun insert(
        labels: List<Label>,
        label: Label,
    ): List<Label> {
        val index = labels.indexOfFirst { LabelOrder.compare(it, label) > 0 }
        return if (index < 0) {
            labels + label
        } else {
            labels.subList(0, index) + label + labels.subList(index, labels.size)
        }
    }

    /** Removes the label with [label]'s id, then inserts [label]. */
    fun replace(
        labels: List<Label>,
        label: Label,
    ): List<Label> = insert(labels.filterNot { it.id == label.id }, label)
}
