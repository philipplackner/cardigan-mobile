package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.lifecycle.ViewModel
import com.plcoding.cardiganapp.core.presentation.toast.ToastController
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import kotlinx.coroutines.flow.StateFlow

/** Owns the Labels page: the list, refresh and the New, Edit and Delete label dialogs. */
class LabelsViewModel(
    private val repository: LabelRepository,
    private val toastController: ToastController,
) : ViewModel() {
    val state: StateFlow<LabelsState>
        get() = TODO()

    fun onAction(action: LabelsAction): Unit = TODO()
}
