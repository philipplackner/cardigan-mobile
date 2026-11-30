package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import cardiganapp.feature.cards.presentation.generated.resources.Res
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_description_helper
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_description_label
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_edit_labels
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_edit_labels_description
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_label_chip_description
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_labels_label
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_load_failed_body
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_load_failed_title
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_no_labels
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_title_label
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_title_placeholder
import cardiganapp.feature.cards.presentation.generated.resources.card_detail_try_again
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.components.feedback.EmptyState
import com.plcoding.cardiganapp.core.designsystem.components.feedback.EmptyStateType
import com.plcoding.cardiganapp.core.designsystem.components.feedback.Skeleton
import com.plcoding.cardiganapp.core.designsystem.components.inputs.ErrorMessage
import com.plcoding.cardiganapp.core.designsystem.components.inputs.Field
import com.plcoding.cardiganapp.core.designsystem.components.inputs.TextArea
import com.plcoding.cardiganapp.core.designsystem.components.inputs.TextAreaType
import com.plcoding.cardiganapp.core.designsystem.components.labels.LabelChip
import com.plcoding.cardiganapp.core.designsystem.components.overlays.Popover
import com.plcoding.cardiganapp.core.designsystem.components.overlays.PopupAlignment
import com.plcoding.cardiganapp.core.designsystem.icons.CardiganIcons
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import com.plcoding.cardiganapp.core.presentation.util.UiText
import org.jetbrains.compose.resources.stringResource

private val PickerPopoverWidth = 300.dp
private val SkeletonLabelHeight = 12.dp
private val SkeletonTitleHeight = 36.dp
private val SkeletonChipHeight = 22.dp
private val SkeletonChipWidth = 64.dp
private val SkeletonDescriptionHeight = 120.dp

@Composable
internal fun CardDetailFields(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    val titleError = state.titleError?.asNestedString()
    val descriptionError = state.descriptionError?.asNestedString()
    Field(label = stringResource(Res.string.card_detail_title_label)) {
        TextArea(
            value = state.title,
            onValueChange = { onAction(CardDetailAction.TitleChange(it)) },
            type = TextAreaType.Title,
            isError = titleError != null,
            enabled = !state.isSaving,
            placeholder = stringResource(Res.string.card_detail_title_placeholder),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.None),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter },
        )
        if (titleError != null) ErrorMessage(text = titleError)
    }
    LabelField(state, onAction)
    Field(label = stringResource(Res.string.card_detail_description_label)) {
        TextArea(
            value = state.description,
            onValueChange = { onAction(CardDetailAction.DescriptionChange(it)) },
            type = TextAreaType.Description,
            isError = descriptionError != null,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        if (descriptionError != null) {
            ErrorMessage(text = descriptionError)
        } else {
            Text(
                text = stringResource(Res.string.card_detail_description_helper),
                style = AppTheme.textStyles.sans12_5Regular145,
                color = AppTheme.colors.text.muted,
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.space.s4)) {
        listOfNotNull(state.createdText, state.updatedText).forEach { text ->
            Text(
                text = text.asNestedString(),
                style = AppTheme.textStyles.sans12_5Regular145,
                color = AppTheme.colors.text.muted,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelField(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    Field(label = stringResource(Res.string.card_detail_labels_label)) {
        if (state.labels.isEmpty()) {
            Text(
                text = stringResource(Res.string.card_detail_no_labels),
                style = AppTheme.textStyles.sans13_5Regular145,
                color = AppTheme.colors.text.faint,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s6),
                verticalArrangement = Arrangement.spacedBy(AppTheme.space.s6),
            ) {
                state.labels.forEach { label ->
                    val description = stringResource(Res.string.card_detail_label_chip_description, label.name)
                    LabelChip(
                        name = label.name,
                        color = label.color.toPalette(),
                        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                    )
                }
            }
        }
        EditLabelsButton(state, onAction)
    }
}

@Composable
private fun EditLabelsButton(
    state: CardDetailState,
    onAction: (CardDetailAction) -> Unit,
) {
    val description = stringResource(Res.string.card_detail_edit_labels_description)
    Box {
        CardiganButton(
            text = stringResource(Res.string.card_detail_edit_labels),
            onClick = { onAction(CardDetailAction.EditLabelsClick) },
            style = ButtonStyle.Ghost,
            enabled = !state.isSaving,
            leadingIcon = CardiganIcons.Label,
            modifier = Modifier.contentDescription(description),
        )
        val picker = state.picker
        if (AppTheme.windowClass != WindowClass.Phone && picker != null) {
            Popover(
                expanded = true,
                onDismissRequest = { onAction(CardDetailAction.PickerClose) },
                alignment = PopupAlignment.Start,
                modifier = Modifier.width(PickerPopoverWidth).testTag(CardDetailTestTags.PICKER_POPOVER),
            ) {
                CardLabelPicker(picker, state.labels, onAction)
            }
        }
    }
}

@Composable
internal fun CardDetailSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppTheme.space.s20)) {
        SkeletonField { Skeleton(modifier = Modifier.fillMaxWidth().height(SkeletonTitleHeight)) }
        SkeletonField {
            Box(contentAlignment = Alignment.CenterStart) {
                Skeleton(modifier = Modifier.width(SkeletonChipWidth).height(SkeletonChipHeight))
            }
        }
        SkeletonField { Skeleton(modifier = Modifier.fillMaxWidth().height(SkeletonDescriptionHeight)) }
    }
}

@Composable
private fun SkeletonField(control: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.space.s8)) {
        Skeleton(modifier = Modifier.width(SkeletonChipWidth).height(SkeletonLabelHeight))
        control()
    }
}

@Composable
internal fun CardDetailLoadError(onRetry: () -> Unit) {
    EmptyState(
        icon = CardiganIcons.CloudOff,
        title = stringResource(Res.string.card_detail_load_failed_title),
        description = stringResource(Res.string.card_detail_load_failed_body),
        type = EmptyStateType.Error,
        modifier = Modifier.fillMaxWidth(),
        actions = {
            CardiganButton(
                text = stringResource(Res.string.card_detail_try_again),
                onClick = onRetry,
                style = ButtonStyle.Secondary,
                leadingIcon = CardiganIcons.Refresh,
            )
        },
    )
}

internal fun Modifier.contentDescription(description: String): Modifier =
    semantics { contentDescription = description }

/** Like [UiText.asString], but also resolves arguments that are [UiText] themselves. */
@Composable
internal fun UiText.asNestedString(): String =
    when (this) {
        is UiText.Resource -> {
            val resolved = args.map { if (it is UiText) it.asNestedString() else it }
            stringResource(id, *resolved.toTypedArray())
        }

        else -> {
            asString()
        }
    }
