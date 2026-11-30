package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun LabelsRoot(
    onBack: () -> Unit,
    viewModel: LabelsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LabelsScreen(state = state, onAction = viewModel::onAction, onBack = onBack)
}
