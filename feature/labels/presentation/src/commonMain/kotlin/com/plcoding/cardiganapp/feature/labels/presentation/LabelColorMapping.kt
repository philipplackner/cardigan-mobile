package com.plcoding.cardiganapp.feature.labels.presentation

import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor
import com.plcoding.cardiganapp.core.domain.label.LabelColor as DomainLabelColor

internal fun DomainLabelColor.toPalette(): PaletteColor = PaletteColor.valueOf(name)

internal fun PaletteColor.toDomain(): DomainLabelColor = DomainLabelColor.valueOf(name)
