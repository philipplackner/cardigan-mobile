package com.plcoding.cardiganapp.feature.labels.presentation.di

import com.plcoding.cardiganapp.feature.labels.presentation.LabelsViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val labelsPresentationModule =
    module {
        viewModelOf(::LabelsViewModel)
    }
