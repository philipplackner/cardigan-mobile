package com.plcoding.cardiganapp.feature.labels.presentation.fakes

import com.plcoding.cardiganapp.core.domain.label.Label
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.feature.labels.presentation.LabelUi
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

val api = Label(Uuid.parse("0a000000-0000-4000-8000-000000000001"), "api", LabelColor.Blue)
val bug = Label(Uuid.parse("0b000000-0000-4000-8000-000000000002"), "bug", LabelColor.Red)
val frontend = Label(Uuid.parse("0f000000-0000-4000-8000-000000000003"), "frontend", LabelColor.Green)

fun label(
    name: String,
    color: LabelColor = LabelColor.Red,
) = Label(Uuid.random(), name, color)

/** The row the page shows for this label: same id and name, the palette entry with the same name. */
fun Label.ui() = LabelUi(id, name, PaletteColor.valueOf(color.name))

fun List<Label>.ui() = map { it.ui() }

const val CREATE_FAILED = "Couldn't create the label. Check your connection and try again."
const val REFRESH_FAILED = "Couldn't refresh your labels. Check your connection and try again."
const val ENTER_A_NAME = "Enter a name."
const val INVALID_CHARACTER = "Use a single line without control characters."

fun tooLong(max: Int) = "Use at most $max characters."

fun nameTaken(name: String) = "You already have a label named “$name”."

fun saveFailed(name: String) = "Couldn't save “$name”. Check your connection and try again."

fun deleteFailed(name: String) = "Couldn't delete “$name”. Check your connection and try again."

fun noLongerExists(name: String) = "“$name” no longer exists."
