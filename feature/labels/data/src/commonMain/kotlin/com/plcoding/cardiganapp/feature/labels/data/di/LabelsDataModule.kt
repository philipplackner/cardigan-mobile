package com.plcoding.cardiganapp.feature.labels.data.di

import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.feature.labels.data.NotConnectedLabelRepository
import com.plcoding.cardiganapp.feature.labels.data.RepositoryLabelSource
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import org.koin.dsl.module

val labelsDataModule =
    module {
        // TODO(mob-labels-connect): bind the Ktor label repository.
        single<LabelRepository> { NotConnectedLabelRepository() }
        single<LabelSource> { RepositoryLabelSource(get()) }
    }
