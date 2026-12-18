package com.plcoding.cardiganapp.feature.labels.presentation

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.feature.labels.domain.LabelPlacement
import kotlin.uuid.Uuid

internal fun LabelsState.withLoaded(labels: List<Label>): LabelsState =
    copy(labels = labels.map { it.toUi() }, createdWhileUnloaded = emptyList(), loadFailed = false)

internal fun LabelsState.findLabel(id: Uuid): LabelUi? =
    labels?.firstOrNull {
        it.id == id
    } ?: createdWhileUnloaded.firstOrNull { it.id == id }

internal fun LabelsState.replacing(label: LabelUi): LabelsState =
    copy(
        labels =
            labels?.let { list ->
                if (list.any { it.id == label.id }) list.place(label, replace = true) else list
            },
        createdWhileUnloaded =
            if (createdWhileUnloaded.any { it.id == label.id }) {
                createdWhileUnloaded.place(label, replace = true)
            } else {
                createdWhileUnloaded
            },
    )

internal fun LabelsState.removing(id: Uuid): LabelsState =
    copy(
        labels = labels?.filterNot { it.id == id },
        createdWhileUnloaded = createdWhileUnloaded.filterNot { it.id == id },
    )

internal fun List<LabelUi>.place(label: Label): List<LabelUi> = place(label.toUi(), replace = false)

internal fun List<LabelUi>.place(
    label: LabelUi,
    replace: Boolean,
): List<LabelUi> {
    val domain = map { it.toDomain() }
    val placed =
        if (replace) {
            LabelPlacement.replace(
                domain,
                label.toDomain(),
            )
        } else {
            LabelPlacement.insert(domain, label.toDomain())
        }
    return placed.map { it.toUi() }
}

internal fun Label.toUi(): LabelUi = LabelUi(id, name, color.toPalette())

internal fun LabelUi.toDomain(): Label = Label(id, name, color.toDomain())
