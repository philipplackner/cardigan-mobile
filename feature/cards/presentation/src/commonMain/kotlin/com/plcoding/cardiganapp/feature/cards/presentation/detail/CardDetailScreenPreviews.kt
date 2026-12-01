package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_created
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_title_required
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_updated
import cardiganapp.feature.cards.presentation.generated.resources.card_time_date_10
import cardiganapp.feature.cards.presentation.generated.resources.card_time_today
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.domain.label.LabelColor
import com.plcoding.cardiganapp.core.presentation.util.UiText
import kotlin.uuid.Uuid

private val previewLabels =
    listOf(
        LabelUi(Uuid.random(), "api", LabelColor.Blue),
        LabelUi(Uuid.random(), "Bug", LabelColor.Red),
        LabelUi(Uuid.random(), "frontend", LabelColor.Teal),
    )

private val loadedState =
    CardDetailState(
        content = CardContent.Loaded,
        displayId = "CRD-109",
        columnName = "In progress",
        boardName = "Cardigan v1",
        createdText =
            UiText.Resource(
                Res.string.card_detail_created,
                arrayOf(UiText.Resource(Res.string.card_time_date_10, arrayOf(12, 2026, "14:03"))),
            ),
        updatedText =
            UiText.Resource(
                Res.string.card_detail_updated,
                arrayOf(UiText.Resource(Res.string.card_time_today, arrayOf("11:20"))),
            ),
        title = "Single-flight token refresh in the Ktor client",
        description = "When several requests get a 401 at the same time, only one refresh call runs.",
        labels = previewLabels,
    )

@Composable
private fun PreviewHost(
    windowClass: WindowClass,
    state: CardDetailState,
) {
    AppTheme(darkTheme = false, windowClass = windowClass) {
        Box(
            modifier = Modifier.fillMaxSize().background(AppTheme.colors.background.app),
            contentAlignment = Alignment.TopEnd,
        ) {
            CardDetailScreen(state = state, onAction = {})
        }
    }
}

@Preview(name = "Card detail · Loaded · Phone", widthDp = 390, heightDp = 844)
@Composable
private fun LoadedPhonePreview() {
    PreviewHost(WindowClass.Phone, loadedState)
}

@Preview(name = "Card detail · Loaded · Tablet", widthDp = 834, heightDp = 1194)
@Composable
private fun LoadedTabletPreview() {
    PreviewHost(WindowClass.Tablet, loadedState)
}

@Preview(name = "Card detail · Loaded · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun LoadedDesktopPreview() {
    PreviewHost(WindowClass.Desktop, loadedState)
}

@Preview(name = "Card detail · No labels · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun NoLabelsPreview() {
    PreviewHost(WindowClass.Desktop, loadedState.copy(labels = emptyList(), description = ""))
}

@Preview(name = "Card detail · Loading · Phone", widthDp = 390, heightDp = 844)
@Composable
private fun LoadingPhonePreview() {
    PreviewHost(WindowClass.Phone, CardDetailState())
}

@Preview(name = "Card detail · Loading · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun LoadingDesktopPreview() {
    PreviewHost(WindowClass.Desktop, CardDetailState())
}

@Preview(name = "Card detail · Load failed · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun LoadFailedPreview() {
    PreviewHost(WindowClass.Desktop, CardDetailState(content = CardContent.LoadFailed))
}

@Preview(name = "Card detail · Empty title · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun EmptyTitlePreview() {
    PreviewHost(
        WindowClass.Desktop,
        loadedState.copy(
            title = "",
            isChanged = true,
            titleError = UiText.Resource(Res.string.card_detail_title_required),
        ),
    )
}

@Preview(name = "Card detail · Saving · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun SavingPreview() {
    PreviewHost(WindowClass.Desktop, loadedState.copy(isChanged = true, isSaving = true))
}

@Preview(name = "Card detail · Unsaved changes · Desktop", widthDp = 1440, heightDp = 900)
@Composable
private fun DiscardPreview() {
    PreviewHost(WindowClass.Desktop, loadedState.copy(isChanged = true, dialog = CardDialog.Discard))
}

@Preview(name = "Card detail · Delete card · Phone", widthDp = 390, heightDp = 844)
@Composable
private fun DeletePreview() {
    PreviewHost(WindowClass.Phone, loadedState.copy(dialog = CardDialog.Delete(title = loadedState.title)))
}
