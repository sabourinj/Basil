package com.basil.grocyscanner.ui.screens

import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.domain.model.MealPlanDay
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.ui.MealPlanUiState
import com.basil.grocyscanner.ui.MealIdeasUiState
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.ui.components.StockIcons
import com.basil.grocyscanner.ui.currentWeekStart
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Grocy's meal planner, a week at a time: what's planned each day and whether stock covers it. */
@Composable
fun PlanScreen(
    state: MealPlanUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
    onRetry: () -> Unit,
    mealIdeas: MealIdeasUiState,
    // Gemini is on, with a key: meal ideas can be asked for
    aiAvailable: Boolean,
    onSuggestMeals: () -> Unit,
    onAddMealIdea: (MealSuggestion, LocalDate, MealPlanSection?) -> Unit,
    onDismissMealIdeas: () -> Unit,
    // Plan on screen with Basil in front (true) or not: meal idea news is shown here or notified
    onPlanOnScreen: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> onPlanOnScreen(true)
                Lifecycle.Event.ON_PAUSE -> onPlanOnScreen(false)
                else -> Unit
            }
        }
        // Adding catches up to the current state, so an open app reports Plan straight away
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            onPlanOnScreen(false)
        }
    }
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "week_switcher") {
                WeekSwitcher(
                    weekStart = state.weekStart,
                    onPreviousWeek = onPreviousWeek,
                    onNextWeek = onNextWeek,
                    onThisWeek = onThisWeek,
                )
            }
            item(key = "meal_ideas") {
                MealIdeasCard(aiAvailable = aiAvailable, isLoading = mealIdeas.isLoading, onSuggest = onSuggestMeals)
            }

            val week = state.week
            when {
                week != null -> {
                    if (week.mealCount == 0 && !state.isLoading) {
                        item(key = "empty_week") {
                            Text(
                                "Nothing planned this week. Plan meals in Grocy's meal planner and they show up here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                    week.days.forEach { day ->
                        item(key = "day_${day.date}") { DayHeader(day = day, today = today) }
                        day.sections.forEachIndexed { index, section ->
                            if (section.name != null) {
                                item(key = "section_${day.date}_$index") {
                                    SectionLabel(name = section.name, timeInfo = section.timeInfo)
                                }
                            }
                            items(section.entries, key = { "entry_${it.id}" }) { entry -> EntryCard(entry) }
                        }
                    }
                }
                state.error != null -> item(key = "error") { ErrorCard(message = state.error, onRetry = onRetry) }
                else -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
            }
            // A failed reload of a week that's already showing: say so, keep the week
            if (week != null && state.error != null) {
                item(key = "reload_error") { ErrorCard(message = state.error, onRetry = onRetry) }
            }
            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (mealIdeas.isOpen) {
        // Today, tomorrow and the day after, whichever week is on screen
        MealIdeasSheet(
            state = mealIdeas,
            days = (0L..2L).map { today.plusDays(it) },
            today = today,
            sections = state.week?.sections.orEmpty(),
            onAdd = onAddMealIdea,
            onRetry = onSuggestMeals,
            onDismiss = onDismissMealIdeas,
        )
    }
}

@Composable
private fun WeekSwitcher(
    weekStart: LocalDate,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
) {
    val thisWeek = currentWeekStart()
    val title = when (weekStart) {
        thisWeek -> "This week"
        thisWeek.plusWeeks(1) -> "Next week"
        thisWeek.minusWeeks(1) -> "Last week"
        else -> "Week of ${weekStart.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}"
    }
    val end = weekStart.plusDays(6)
    val sameMonth = weekStart.month == end.month
    val range = weekStart.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) + " – " +
        end.format(DateTimeFormatter.ofPattern(if (sameMonth) "d" else "MMM d", Locale.getDefault()))

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onPreviousWeek, modifier = Modifier.testTag("plan_prev_week")) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous week")
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = weekStart != thisWeek, onClick = onThisWeek)
                    .padding(vertical = 6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (weekStart != thisWeek) "$range · tap for this week" else range,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNextWeek, modifier = Modifier.testTag("plan_next_week")) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next week")
            }
        }
    }
}

@Composable
private fun DayHeader(day: MealPlanDay, today: LocalDate) {
    val isToday = day.date == today
    val relative = when (day.date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> null
    }
    val name = relative ?: day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    // The weekday is already the name unless it's Today, Tomorrow or Yesterday
    val date = day.date.format(DateTimeFormatter.ofPattern(if (relative != null) "EEE, MMM d" else "MMM d", Locale.getDefault()))
    // An empty day is one line, so a week of them doesn't fill the screen
    Row(
        modifier = Modifier.padding(start = 6.dp, top = if (day.isEmpty) 2.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = when {
                isToday -> MaterialTheme.colorScheme.secondary
                day.isEmpty -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onBackground
            },
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            if (day.isEmpty) "$date · Nothing planned" else date,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun SectionLabel(name: String, timeInfo: String?) {
    Text(
        text = listOfNotNull(name, timeInfo).joinToString(" · ").uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp),
    )
}

@Composable
private fun EntryCard(entry: MealPlanEntry) {
    // A meal idea's instructions open under it with a tap
    var showInstructions by rememberSaveable(entry.id) { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (entry.instructions != null) Modifier.clickable { showInstructions = !showInstructions } else Modifier,
            )
            .testTag("plan_entry_${entry.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EntryPicture(entry)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    entry.title,
                    style = if (entry.kind == MealPlanKind.NOTE) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                    maxLines = if (entry.kind == MealPlanKind.NOTE) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                    color = if (entry.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val chips = buildList {
                    if (entry.done) add(Chip("DONE", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant))
                    else when {
                        entry.missingCount == 0 -> add(Chip("IN STOCK", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer))
                        (entry.missingCount ?: 0) > 0 -> add(Chip("MISSING ${entry.missingCount}", MissingContainer, MissingContent))
                    }
                }
                if (entry.detail != null || chips.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        entry.detail?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        chips.forEach { chip ->
                            Surface(color = chip.container, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    chip.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = chip.content,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (entry.instructions != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = if (showInstructions) 4.dp else 10.dp),
            ) {
                Text(
                    if (showInstructions) "Hide instructions" else "Instructions",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Icon(
                    if (showInstructions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (showInstructions) {
                Text(
                    entry.instructions,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                )
            }
        }
    }
}

private class Chip(val label: String, val container: Color, val content: Color)

private val MissingContainer = Color(0xFF5A4317)
private val MissingContent = Color(0xFFFFD08A)

@Composable
private fun EntryPicture(entry: MealPlanEntry) {
    val icon: ImageVector = when (entry.kind) {
        MealPlanKind.RECIPE -> Icons.Default.Restaurant
        MealPlanKind.PRODUCT -> StockIcons.Filled
        MealPlanKind.NOTE -> Icons.AutoMirrored.Filled.StickyNote2
    }
    // A plain note gets a small icon; anything with a picture, a meal idea's included, full size
    val size = if (entry.kind == MealPlanKind.NOTE && entry.imageUrl == null) 36.dp else 52.dp
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size / 2))
        }
    }
    if (entry.imageUrl != null) {
        SubcomposeAsyncImage(
            model = entry.imageUrl,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            loading = { fallback() },
            error = { fallback() },
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    } else {
        fallback()
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}
