package com.plcoding.cardiganapp.feature.labels.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.plcoding.cardiganapp.core.designsystem.preview.NoInitialFocus
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import kotlin.uuid.Uuid
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor as PaletteColor

private val previewLabels =
    listOf(
        "api" to PaletteColor.Blue,
        "web" to PaletteColor.Teal,
        "mobile" to PaletteColor.Violet,
        "bug" to PaletteColor.Red,
        "infra" to PaletteColor.Amber,
        "design" to PaletteColor.Pink,
        "docs" to PaletteColor.Slate,
    ).mapIndexed { index, (name, color) -> LabelUi(Uuid.fromLongs(0L, index.toLong() + 1), name, color) }

private val loadedState = LabelsState(labels = previewLabels, isLoading = false)
private val loadingState = LabelsState()
private val emptyState = LabelsState(labels = emptyList(), isLoading = false)
private val errorState = LabelsState(isLoading = false, loadFailed = true)
private val refreshingState = loadedState.copy(isRefreshing = true)
private val editorState =
    loadedState.copy(dialog = LabelDialog.Editor(editingId = null, name = "backend", color = PaletteColor.Violet))
private val editState =
    loadedState.copy(
        dialog = LabelDialog.Editor(editingId = previewLabels[3].id, name = "bug", color = PaletteColor.Red),
    )
private val deleteState = loadedState.copy(dialog = LabelDialog.Delete(previewLabels[3].id, "bug"))

@Composable
private fun LabelsPreview(
    state: LabelsState,
    windowClass: WindowClass,
    darkTheme: Boolean = false,
) {
    AppTheme(darkTheme = darkTheme, windowClass = windowClass) {
        NoInitialFocus {
            LabelsScreen(state = state, onAction = {}, onBack = {})
        }
    }
}

@Preview(name = "Labels · Phone · Loaded · Light", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneLoadedPreview() = LabelsPreview(loadedState, WindowClass.Phone)

@Preview(name = "Labels · Phone · Loaded · Dark", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneLoadedDarkPreview() = LabelsPreview(loadedState, WindowClass.Phone, darkTheme = true)

@Preview(name = "Labels · Phone · Loading", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneLoadingPreview() = LabelsPreview(loadingState, WindowClass.Phone)

@Preview(name = "Labels · Phone · Empty", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneEmptyPreview() = LabelsPreview(emptyState, WindowClass.Phone)

@Preview(name = "Labels · Phone · Error", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneErrorPreview() = LabelsPreview(errorState, WindowClass.Phone)

@Preview(name = "Labels · Phone · Refreshing", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneRefreshingPreview() = LabelsPreview(refreshingState, WindowClass.Phone)

@Preview(name = "Labels · Phone · New label", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneNewLabelPreview() = LabelsPreview(editorState, WindowClass.Phone)

@Preview(name = "Labels · Phone · Edit label", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneEditLabelPreview() = LabelsPreview(editState, WindowClass.Phone)

@Preview(name = "Labels · Phone · Delete label", widthDp = 390, heightDp = 844)
@Composable
private fun LabelsPhoneDeletePreview() = LabelsPreview(deleteState, WindowClass.Phone)

@Preview(name = "Labels · Tablet · Loaded · Light", widthDp = 834, heightDp = 1112)
@Composable
private fun LabelsTabletLoadedPreview() = LabelsPreview(loadedState, WindowClass.Tablet)

@Preview(name = "Labels · Tablet · Loaded · Dark", widthDp = 834, heightDp = 1112)
@Composable
private fun LabelsTabletLoadedDarkPreview() = LabelsPreview(loadedState, WindowClass.Tablet, darkTheme = true)

@Preview(name = "Labels · Tablet · Loading", widthDp = 834, heightDp = 1112)
@Composable
private fun LabelsTabletLoadingPreview() = LabelsPreview(loadingState, WindowClass.Tablet)

@Preview(name = "Labels · Tablet · Empty", widthDp = 834, heightDp = 1112)
@Composable
private fun LabelsTabletEmptyPreview() = LabelsPreview(emptyState, WindowClass.Tablet)

@Preview(name = "Labels · Tablet · Error", widthDp = 834, heightDp = 1112)
@Composable
private fun LabelsTabletErrorPreview() = LabelsPreview(errorState, WindowClass.Tablet)

@Preview(name = "Labels · Desktop · Loaded · Light", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopLoadedPreview() = LabelsPreview(loadedState, WindowClass.Desktop)

@Preview(name = "Labels · Desktop · Loaded · Dark", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopLoadedDarkPreview() = LabelsPreview(loadedState, WindowClass.Desktop, darkTheme = true)

@Preview(name = "Labels · Desktop · Loading", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopLoadingPreview() = LabelsPreview(loadingState, WindowClass.Desktop)

@Preview(name = "Labels · Desktop · Empty", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopEmptyPreview() = LabelsPreview(emptyState, WindowClass.Desktop)

@Preview(name = "Labels · Desktop · Error", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopErrorPreview() = LabelsPreview(errorState, WindowClass.Desktop)

@Preview(name = "Labels · Desktop · New label", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopNewLabelPreview() = LabelsPreview(editorState, WindowClass.Desktop)

@Preview(name = "Labels · Desktop · Edit label", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopEditLabelPreview() = LabelsPreview(editState, WindowClass.Desktop)

@Preview(name = "Labels · Desktop · Delete label", widthDp = 1192, heightDp = 900)
@Composable
private fun LabelsDesktopDeletePreview() = LabelsPreview(deleteState, WindowClass.Desktop)
