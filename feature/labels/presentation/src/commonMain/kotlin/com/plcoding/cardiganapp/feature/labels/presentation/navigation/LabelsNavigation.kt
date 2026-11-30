package com.plcoding.cardiganapp.feature.labels.presentation.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.plcoding.cardiganapp.feature.labels.presentation.LabelsRoot
import kotlinx.serialization.Serializable

@Serializable
data object LabelsRoute

/** Registers the Labels page. [onBack] leaves it. */
fun NavGraphBuilder.labelsDestination(onBack: () -> Unit) {
    composable<LabelsRoute> { LabelsRoot(onBack = onBack) }
}

/** Opens the Labels page. A second call while it is on top doesn't open another one. */
fun NavController.navigateToLabels() {
    navigate(LabelsRoute) { launchSingleTop = true }
}
