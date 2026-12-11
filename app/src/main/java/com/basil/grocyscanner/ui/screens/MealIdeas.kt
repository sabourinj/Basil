package com.basil.grocyscanner.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.ui.MealIdeasUiState
import com.basil.grocyscanner.ui.sheetBelowStatusBar
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The Plan tab's way in to meal ideas: Gemini, from what's in stock. */
@Composable
fun MealIdeasCard(aiAvailable: Boolean, isLoading: Boolean, onSuggest: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column(modifier = Modifier.weight(1f)) {
                Text("What can I make?", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (aiAvailable) "Meal ideas from your stock, using what's expiring first" else "Turn on Gemini AI in Settings for meal ideas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onSuggest,
                enabled = aiAvailable && !isLoading,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("plan_suggest_meals"),
            ) {
                Text("Suggest")
            }
        }
    }
}

/** Gemini's ideas, each with what it uses and a day to put it on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealIdeasSheet(
    state: MealIdeasUiState,
    days: List<LocalDate>,
    today: LocalDate,
    onAdd: (MealSuggestion, LocalDate) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.sheetBelowStatusBar(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Meal ideas", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "From your stock, expiring items first",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.isLoading) {
                    TextButton(onClick = onRetry, modifier = Modifier.testTag("meal_ideas_retry")) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.error != null) "Try again" else "New ideas")
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            when {
                state.isLoading -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Looking through your stock…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.error != null -> Text(
                    state.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(state.suggestions, key = { it.title }) { suggestion ->
                        SuggestionCard(
                            suggestion = suggestion,
                            days = days,
                            today = today,
                            isAdding = state.adding == suggestion.title,
                            isAdded = suggestion.title in state.added,
                            busy = state.adding != null,
                            onAdd = { day -> onAdd(suggestion, day) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(
    suggestion: MealSuggestion,
    days: List<LocalDate>,
    today: LocalDate,
    isAdding: Boolean,
    isAdded: Boolean,
    busy: Boolean,
    onAdd: (LocalDate) -> Unit,
) {
    var showSteps by remember { mutableStateOf(false) }
    var pickingDay by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(suggestion.title, style = MaterialTheme.typography.titleLarge)
            if (suggestion.summary.isNotBlank()) {
                Text(suggestion.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // What it uses, the expiring ones picked out
            if (suggestion.uses.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val expiring = suggestion.usesExpiring.map { it.lowercase() }.toSet()
                    suggestion.uses.forEach { name ->
                        val isExpiring = name.lowercase() in expiring
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isExpiring) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isExpiring) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            if (suggestion.missing.isNotEmpty()) {
                Text(
                    "Also needs: ${suggestion.missing.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (showSteps && suggestion.steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    suggestion.steps.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${index + 1}.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(step, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (suggestion.steps.isNotEmpty()) {
                    TextButton(onClick = { showSteps = !showSteps }) {
                        Text(if (showSteps) "Hide steps" else "How to make it")
                        Icon(if (showSteps) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                when {
                    isAdded -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("Planned", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    }
                    isAdding -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else -> FilledTonalButton(onClick = { pickingDay = !pickingDay }, enabled = !busy) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add to plan")
                    }
                }
            }

            // Which day: a chip each
            if (pickingDay && !isAdded && !isAdding) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { day ->
                        val label = when (day) {
                            today -> "Today"
                            today.plusDays(1) -> "Tomorrow"
                            else -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " " +
                                day.format(DateTimeFormatter.ofPattern("d", Locale.getDefault()))
                        }
                        OutlinedButton(
                            onClick = {
                                pickingDay = false
                                onAdd(day)
                            },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.height(40.dp),
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }
    }
}
