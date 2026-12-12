package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** One choice in [ChoiceChips]: what it picks, what it says, and an optional icon. */
data class ChoiceChip<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
)

/**
 * Basil's way of choosing one option: the chips the Stock screen picks its product group
 * with, wrapping onto as many lines as they need.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<ChoiceChip<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "choice",
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, option ->
            FilterChip(
                selected = option.value == selected,
                onClick = { onSelect(option.value) },
                label = { Text(option.label) },
                leadingIcon = option.icon?.let { icon ->
                    { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
                },
                modifier = Modifier.testTag("${testTagPrefix}_$index"),
            )
        }
    }
}
