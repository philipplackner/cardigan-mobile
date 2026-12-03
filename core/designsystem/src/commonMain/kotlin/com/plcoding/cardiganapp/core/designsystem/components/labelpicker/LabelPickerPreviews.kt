package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelColor
import com.plcoding.cardiganapp.core.designsystem.components.overlays.BottomSheetPreviewSurface
import com.plcoding.cardiganapp.core.designsystem.components.overlays.PopoverSurface
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass

private val previewOptions =
    listOf(
        LabelPickerOption("api", "api", LabelColor.Blue),
        LabelPickerOption("web", "web", LabelColor.Teal),
        LabelPickerOption("mobile", "mobile", LabelColor.Indigo),
        LabelPickerOption("bug", "bug", LabelColor.Red),
        LabelPickerOption("infra", "infra", LabelColor.Amber),
        LabelPickerOption("design", "design", LabelColor.Pink),
        LabelPickerOption("docs", "docs", LabelColor.Slate),
    )

private enum class PickerPreviewState { Loaded, Loading, Failed, Empty, NoMatch }

private fun PickerPreviewState.options(): List<LabelPickerOption>? =
    when (this) {
        PickerPreviewState.Loaded, PickerPreviewState.NoMatch -> previewOptions
        PickerPreviewState.Empty -> emptyList()
        PickerPreviewState.Loading, PickerPreviewState.Failed -> null
    }

private fun PickerPreviewState.loadState(): LabelPickerLoadState =
    when (this) {
        PickerPreviewState.Loading -> LabelPickerLoadState.Loading
        PickerPreviewState.Failed -> LabelPickerLoadState.Failed
        else -> LabelPickerLoadState.Idle
    }

@Composable
private fun PickerPreview(
    state: PickerPreviewState,
    windowClass: WindowClass,
    darkTheme: Boolean,
) {
    AppTheme(darkTheme = darkTheme, windowClass = windowClass) {
        PickerPreviewFrame(windowClass = windowClass) {
            LabelPickerContent(
                options = state.options(),
                selectedIds = setOf("api", "mobile"),
                query = if (state == PickerPreviewState.NoMatch) "zzz" else "",
                loadState = state.loadState(),
                onQueryChange = {},
                onToggle = {},
                onRetry = {},
                onDismiss = {},
                onManageLabels = {},
                onGoToLabels = {},
            )
        }
    }
}

@Composable
private fun PickerPreviewFrame(
    windowClass: WindowClass,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.background(AppTheme.colors.background.app).padding(top = AppTheme.space.s32)) {
        if (windowClass == WindowClass.Phone) {
            BottomSheetPreviewSurface(modifier = Modifier.width(390.dp)) { content() }
        } else {
            Box(modifier = Modifier.padding(AppTheme.space.s24)) {
                PopoverSurface(modifier = Modifier.width(300.dp)) { content() }
            }
        }
    }
}

@Preview(name = "Label picker · Phone · Loaded · Light", widthDp = 390)
@Composable
private fun PickerPhoneLoadedLightPreview() =
    PickerPreview(PickerPreviewState.Loaded, WindowClass.Phone, darkTheme = false)

@Preview(name = "Label picker · Phone · Loaded · Dark", widthDp = 390)
@Composable
private fun PickerPhoneLoadedDarkPreview() =
    PickerPreview(PickerPreviewState.Loaded, WindowClass.Phone, darkTheme = true)

@Preview(name = "Label picker · Phone · Loading · Light", widthDp = 390)
@Composable
private fun PickerPhoneLoadingLightPreview() =
    PickerPreview(PickerPreviewState.Loading, WindowClass.Phone, darkTheme = false)

@Preview(name = "Label picker · Phone · Loading · Dark", widthDp = 390)
@Composable
private fun PickerPhoneLoadingDarkPreview() =
    PickerPreview(PickerPreviewState.Loading, WindowClass.Phone, darkTheme = true)

@Preview(name = "Label picker · Phone · Error · Light", widthDp = 390)
@Composable
private fun PickerPhoneErrorLightPreview() =
    PickerPreview(PickerPreviewState.Failed, WindowClass.Phone, darkTheme = false)

@Preview(name = "Label picker · Phone · Error · Dark", widthDp = 390)
@Composable
private fun PickerPhoneErrorDarkPreview() =
    PickerPreview(PickerPreviewState.Failed, WindowClass.Phone, darkTheme = true)

@Preview(name = "Label picker · Phone · Empty · Light", widthDp = 390)
@Composable
private fun PickerPhoneEmptyLightPreview() =
    PickerPreview(PickerPreviewState.Empty, WindowClass.Phone, darkTheme = false)

@Preview(name = "Label picker · Phone · Empty · Dark", widthDp = 390)
@Composable
private fun PickerPhoneEmptyDarkPreview() = PickerPreview(PickerPreviewState.Empty, WindowClass.Phone, darkTheme = true)

@Preview(name = "Label picker · Phone · No match · Light", widthDp = 390)
@Composable
private fun PickerPhoneNoMatchLightPreview() =
    PickerPreview(PickerPreviewState.NoMatch, WindowClass.Phone, darkTheme = false)

@Preview(name = "Label picker · Phone · No match · Dark", widthDp = 390)
@Composable
private fun PickerPhoneNoMatchDarkPreview() =
    PickerPreview(PickerPreviewState.NoMatch, WindowClass.Phone, darkTheme = true)

@Preview(name = "Label picker · Popover · Loaded · Light", widthDp = 360)
@Composable
private fun PickerWideLoadedLightPreview() =
    PickerPreview(PickerPreviewState.Loaded, WindowClass.Desktop, darkTheme = false)

@Preview(name = "Label picker · Popover · Loaded · Dark", widthDp = 360)
@Composable
private fun PickerWideLoadedDarkPreview() =
    PickerPreview(PickerPreviewState.Loaded, WindowClass.Desktop, darkTheme = true)

@Preview(name = "Label picker · Popover · Loading · Light", widthDp = 360)
@Composable
private fun PickerWideLoadingLightPreview() =
    PickerPreview(PickerPreviewState.Loading, WindowClass.Desktop, darkTheme = false)

@Preview(name = "Label picker · Popover · Loading · Dark", widthDp = 360)
@Composable
private fun PickerWideLoadingDarkPreview() =
    PickerPreview(PickerPreviewState.Loading, WindowClass.Desktop, darkTheme = true)

@Preview(name = "Label picker · Popover · Error · Light", widthDp = 360)
@Composable
private fun PickerWideErrorLightPreview() =
    PickerPreview(PickerPreviewState.Failed, WindowClass.Desktop, darkTheme = false)

@Preview(name = "Label picker · Popover · Error · Dark", widthDp = 360)
@Composable
private fun PickerWideErrorDarkPreview() =
    PickerPreview(PickerPreviewState.Failed, WindowClass.Desktop, darkTheme = true)

@Preview(name = "Label picker · Popover · Empty · Light", widthDp = 360)
@Composable
private fun PickerWideEmptyLightPreview() =
    PickerPreview(PickerPreviewState.Empty, WindowClass.Desktop, darkTheme = false)

@Preview(name = "Label picker · Popover · Empty · Dark", widthDp = 360)
@Composable
private fun PickerWideEmptyDarkPreview() =
    PickerPreview(PickerPreviewState.Empty, WindowClass.Desktop, darkTheme = true)

@Preview(name = "Label picker · Popover · No match · Light", widthDp = 360)
@Composable
private fun PickerWideNoMatchLightPreview() =
    PickerPreview(PickerPreviewState.NoMatch, WindowClass.Desktop, darkTheme = false)

@Preview(name = "Label picker · Popover · No match · Dark", widthDp = 360)
@Composable
private fun PickerWideNoMatchDarkPreview() =
    PickerPreview(PickerPreviewState.NoMatch, WindowClass.Desktop, darkTheme = true)
