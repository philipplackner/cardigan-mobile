package com.plcoding.cardiganapp.core.designsystem.components.labelpicker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import cardiganapp.core.designsystem.generated.resources.Res
import cardiganapp.core.designsystem.generated.resources.label_filter_any
import cardiganapp.core.designsystem.generated.resources.label_filter_clear
import cardiganapp.core.designsystem.generated.resources.label_filter_hint
import cardiganapp.core.designsystem.generated.resources.label_filter_show
import cardiganapp.core.designsystem.generated.resources.label_filter_title
import com.plcoding.cardiganapp.core.designsystem.components.actions.ButtonStyle
import com.plcoding.cardiganapp.core.designsystem.components.actions.CardiganButton
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The label filter's content without a container: the phone layout in the Phone window class, the
 * wide layout otherwise. The host shows it in a `BottomSheet` (Phone) or `Popover` (Tablet, Desktop).
 * [options] is the full, unfiltered list. [matchCount] is the number of cards that match the filter.
 * Only the wide layout has the search field, so only it applies [query].
 */
@Composable
fun LabelFilterContent(
    options: List<LabelPickerOption>,
    selectedIds: Set<String>,
    onToggle: (id: String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    matchCount: Int,
    onClear: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (AppTheme.windowClass == WindowClass.Phone) {
        PhoneFilter(
            matchCount = matchCount,
            onClear = onClear,
            onClose = onClose,
            modifier = modifier,
        ) { listModifier ->
            PickerList(PickerBody.Rows(options), selectedIds, onToggle, onRetry = {}, modifier = listModifier)
        }
    } else {
        WideFilter(
            query = query,
            onQueryChange = onQueryChange,
            onClear = onClear,
            modifier = modifier,
        ) { listModifier ->
            PickerList(optionsBody(options, query), selectedIds, onToggle, onRetry = {}, modifier = listModifier)
        }
    }
}

@Composable
private fun PhoneFilter(
    matchCount: Int,
    onClear: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    list: @Composable (Modifier) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppTheme.space.s12),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterTitle(style = AppTheme.textStyles.sans16Bold145, modifier = Modifier.weight(1f))
            Text(
                text = stringResource(Res.string.label_filter_any),
                style = AppTheme.textStyles.sans13Regular145,
                color = AppTheme.colors.text.muted,
            )
        }
        list(Modifier.weight(1f, fill = false))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
        ) {
            CardiganButton(
                text = stringResource(Res.string.label_filter_clear),
                onClick = onClear,
                modifier = Modifier.weight(1f),
                style = ButtonStyle.Secondary,
            )
            CardiganButton(
                text = pluralStringResource(Res.plurals.label_filter_show, matchCount, matchCount),
                onClick = onClose,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WideFilter(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    list: @Composable (Modifier) -> Unit,
) {
    val divider = AppTheme.colors.border.default
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .dividerAt(divider, top = false)
                    .padding(
                        start = AppTheme.space.s12,
                        end = AppTheme.space.s12,
                        top = AppTheme.space.s10,
                        bottom = AppTheme.space.s11,
                    ),
            verticalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
        ) {
            FilterTitle(style = AppTheme.textStyles.sans13Bold145)
            SearchField(query = query, onQueryChange = onQueryChange)
        }
        list(Modifier.weight(1f, fill = false).padding(AppTheme.space.s4))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .dividerAt(divider, top = true)
                    .padding(
                        start = AppTheme.space.s12,
                        end = AppTheme.space.s12,
                        top = AppTheme.space.s10,
                        bottom = AppTheme.space.s9,
                    ),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.space.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.label_filter_hint),
                modifier = Modifier.weight(1f),
                style = AppTheme.textStyles.sans12_5Regular145,
                color = AppTheme.colors.text.muted,
            )
            TextLink(
                text = stringResource(Res.string.label_filter_clear),
                onClick = onClear,
                style = AppTheme.textStyles.sans12_5Medium145,
            )
        }
    }
}

@Composable
private fun FilterTitle(
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(Res.string.label_filter_title),
        modifier = modifier.semantics { heading() },
        style = style,
        color = AppTheme.colors.text.primary,
    )
}
