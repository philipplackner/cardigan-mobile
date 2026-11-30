package com.plcoding.cardiganapp.feature.labels.presentation.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import kotlinx.serialization.Serializable

@Serializable
data object LabelsRoute

/** Registers the Labels page. [onBack] leaves it. */
fun NavGraphBuilder.labelsDestination(onBack: () -> Unit): Unit = TODO()

/** Opens the Labels page. A second call while it is on top doesn't open another one. */
fun NavController.navigateToLabels(): Unit = TODO()
