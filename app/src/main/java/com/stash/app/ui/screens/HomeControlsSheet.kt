package com.stash.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stash.app.data.settings.HomeLayoutOption
import com.stash.app.data.settings.HomeSortOption
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.subtleBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeControlsSheet(
    sort: HomeSortOption,
    typeFilter: String?,
    types: List<String>,
    layout: HomeLayoutOption,
    favouritesOnly: Boolean,
    onSortChange: (HomeSortOption) -> Unit,
    onTypeChange: (String?) -> Unit,
    onLayoutChange: (HomeLayoutOption) -> Unit,
    onFavouritesOnlyChange: (Boolean) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        shape = RoundedCornerShape(topStart = StashRadius.sheet, topEnd = StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = StashSpacing.lg, end = StashSpacing.lg, bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sort & view",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onClearAll,
                    shape = RoundedCornerShape(StashRadius.pill),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    border = MaterialTheme.colorScheme.subtleBorder,
                ) {
                    Text(
                        text = "Clear all",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
            Spacer(Modifier.height(StashSpacing.xl))

            SectionLabel("SORT BY")
            Spacer(Modifier.height(StashSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
            ) {
                HomeSortOption.entries.forEach { option ->
                    ChoiceOption(
                        label = option.label,
                        selected = sort == option,
                        onClick = { onSortChange(option) },
                    )
                }
            }

            Spacer(Modifier.height(StashSpacing.xl))
            SectionLabel("LAYOUT")
            Spacer(Modifier.height(StashSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
            ) {
                HomeLayoutOption.entries.forEach { option ->
                    ChoiceOption(
                        label = option.label,
                        selected = layout == option,
                        onClick = { onLayoutChange(option) },
                    )
                }
            }

            Spacer(Modifier.height(StashSpacing.xl))
            SectionLabel("TYPE")
            Spacer(Modifier.height(StashSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StashSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
            ) {
                ChoiceOption(
                    label = "All types",
                    selected = typeFilter == null,
                    onClick = { onTypeChange(null) },
                )
                types.forEach { type ->
                    ChoiceOption(
                        label = type,
                        selected = typeFilter.equals(type, ignoreCase = true),
                        onClick = { onTypeChange(type) },
                    )
                }
            }

            Spacer(Modifier.height(StashSpacing.xl))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(StashRadius.media),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = MaterialTheme.colorScheme.subtleBorder,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Favourites only",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Show only starred saves",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = favouritesOnly,
                        onCheckedChange = onFavouritesOnlyChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.6.sp,
    )
}

@Composable
private fun ChoiceOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(StashRadius.pill),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (selected) null else MaterialTheme.colorScheme.subtleBorder,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
        )
    }
}
