package com.basil.grocyscanner.ui.screens

import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import com.basil.grocyscanner.domain.model.MealSlot
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import java.time.LocalTime
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.FilledTonalButton
import com.basil.grocyscanner.domain.model.parseMealTime
import kotlin.math.abs
import kotlinx.coroutines.launch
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
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.ui.components.StockIcons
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
    // Opens meal ideas on their question; [onRequestMeals] then asks Gemini
    // The open meal the card sits in, which the ideas default to
    onSuggestMeals: (MealSlot?) -> Unit,
    onRequestMeals: (MealRequest) -> Unit,
    onAddMealIdea: (MealSuggestion, LocalDate, MealPlanSection?) -> Unit,
    onDismissMealIdeas: () -> Unit,
    // Plan on screen with Basil in front (true) or not: meal idea news is shown here or notified
    onPlanOnScreen: (Boolean) -> Unit = {},
    onSetMealDone: (MealPlanEntry, Boolean) -> Unit = { _, _ -> },
    onDeleteMeal: (MealPlanEntry) -> Unit = {},
    // The entry, its new day, and its new section (null: leave it be)
    onMoveMeal: (MealPlanEntry, LocalDate, Int?) -> Unit = { _, _, _ -> },
    // What's in stock, for the leftovers the open meal offers
    stock: List<com.basil.grocyscanner.domain.model.InventoryItem> = emptyList(),
    onPlanLeftover: (com.basil.grocyscanner.domain.model.InventoryItem, MealSlot) -> Unit = { _, _ -> },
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
    var moving by remember { mutableStateOf<MealPlanEntry?>(null) }
    // A leftover being planned, and the open meal it was offered in
    var placingLeftover by remember { mutableStateOf<Pair<com.basil.grocyscanner.domain.model.InventoryItem, MealSlot>?>(null) }
    // Leftovers sent to Grocy: their buttons stay off until the plan reloads without them
    var plannedLeftovers by remember { mutableStateOf(setOf<String>()) }
    var deleting by remember { mutableStateOf<MealPlanEntry?>(null) }

    // A swipe across the screen turns the week: left for the next, right for the last
    val scope = rememberCoroutineScope()
    val swipe = remember { Animatable(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val canSwipe = !mealIdeas.isOpen && moving == null && deleting == null && placingLeftover == null

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(canSwipe) {
                    if (!canSwipe) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val x = swipe.value
                            scope.launch {
                                if (abs(x) > widthPx * 0.2f) {
                                    val next = x < 0
                                    swipe.animateTo(if (next) -widthPx else widthPx, tween(140))
                                    if (next) onNextWeek() else onPreviousWeek()
                                    // The new week comes in from the side the finger came from
                                    swipe.snapTo(if (next) widthPx * 0.3f else -widthPx * 0.3f)
                                    swipe.animateTo(0f, tween(220))
                                } else {
                                    swipe.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { swipe.animateTo(0f, spring()) } },
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch { swipe.snapTo(swipe.value + dragAmount) }
                    }
                }
                .graphicsLayer {
                    translationX = swipe.value
                    alpha = 1f - (abs(swipe.value) / widthPx).coerceAtMost(0.6f)
                }
                .testTag("plan_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "week_switcher") {
                WeekSwitcher(
                    start = state.start,
                    today = today,
                    onPreviousWeek = onPreviousWeek,
                    onNextWeek = onNextWeek,
                    onThisWeek = onThisWeek,
                )
            }

            val week = state.week
            // Yesterday's meals nobody ticked off, so it needn't be swiped back to
            val unfinished = week?.takeIf { state.start == today }?.unfinishedBefore.orEmpty()
            if (unfinished.isNotEmpty()) {
                item(key = "not_done") {
                    NotDoneCard(entries = unfinished, onDone = { onSetMealDone(it, true) })
                }
            }
            when {
                week != null -> {
                    if (week.mealCount == 0 && !state.isLoading) {
                        item(key = "empty_week") {
                            Text(
                                "Nothing planned for these 7 days. Plan meals here or in Grocy's meal planner.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                    // Leftovers wait in the next meal with nothing planned, and meal ideas
                    // in the open meal after that (or alongside, when there isn't one)
                    val sectionOrder = week.sections.withIndex().associate { it.value.id to it.index }
                    // Leftovers already on this week's plan aren't offered again
                    val plannedTitles = week.days.flatMap { day -> day.sections.flatMap { s -> s.entries.map { it.title } } }
                    val openMeals = week.openMeals(today, LocalTime.now()).take(2).toList()
                    val placed = placeOpenMeals(openMeals) { open ->
                        com.basil.grocyscanner.domain.model.Leftovers.stillGood(stock, open.date, plannedTitles)
                    }
                    val slotItems: LazyListScope.(OpenMealCards) -> Unit = { cards ->
                        val open = cards.slot
                        val key = "${open.date}_${open.section?.id}"
                        open.section?.let { section ->
                            item(key = "slot_label_$key") { SectionLabel(name = section.name, timeInfo = section.timeInfo) }
                        }
                        if (cards.leftovers.isNotEmpty()) {
                            item(key = "leftovers") {
                                LeftoversCard(
                                    leftovers = cards.leftovers,
                                    today = today,
                                    planned = plannedLeftovers,
                                    onPlan = { placingLeftover = it to open },
                                )
                            }
                        }
                        if (cards.suggest) {
                            item(key = "meal_ideas") {
                                MealIdeasCard(aiAvailable = aiAvailable, isLoading = mealIdeas.isLoading, onSuggest = { onSuggestMeals(open) })
                            }
                        }
                    }
                    week.days.forEach { day ->
                        item(key = "day_${day.date}") { DayHeader(day = day, today = today) }
                        // This day's open meals, each before the first planned section that comes after it
                        val waiting = placed
                            .filter { it.slot.date == day.date }
                            .sortedBy { cards -> cards.slot.section?.let { sectionOrder[it.id] } ?: Int.MAX_VALUE }
                            .toMutableList()
                        day.sections.forEachIndexed { index, section ->
                            val order = section.id?.let(sectionOrder::get) ?: -1
                            while (waiting.isNotEmpty()) {
                                val before = waiting.first().slot.section?.let { sectionOrder[it.id] } ?: break
                                if (order <= before) break
                                slotItems(waiting.removeAt(0))
                            }
                            if (section.name != null) {
                                item(key = "section_${day.date}_$index") {
                                    SectionLabel(name = section.name, timeInfo = section.timeInfo)
                                }
                            }
                            // Gone by: an earlier day, or today's meal whose time has passed
                            val past = day.date.isBefore(today) || (
                                day.date == today &&
                                    section.timeInfo?.let(::parseMealTime)?.let { LocalTime.now().isAfter(it) } == true
                                )
                            items(section.entries, key = { "entry_${it.id}" }) { entry ->
                                EntryCard(
                                    entry = entry,
                                    past = past,
                                    onToggleDone = { onSetMealDone(entry, !entry.done) },
                                    onMove = { moving = entry },
                                    onDelete = { deleting = entry },
                                )
                            }
                        }
                        waiting.forEach { slotItems(it) }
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

        // Floats at the bottom of the tab, above the tab bar
        AnimatedVisibility(
            visible = mealIdeas.isOpen,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier.matchParentSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Today, tomorrow and the day after, whichever week is on screen
                MealIdeasSheet(
                    state = mealIdeas,
                    days = (0L..2L).map { today.plusDays(it) },
                    today = today,
                    sections = state.week?.sections.orEmpty(),
                    onAdd = onAddMealIdea,
                    onSuggest = onRequestMeals,
                    slot = mealIdeas.slot,
                    onAsk = { onSuggestMeals(mealIdeas.slot) },
                    onDismiss = onDismissMealIdeas,
                )
            }
        }
    }

    placingLeftover?.let { (item, open) ->
        val sections = state.week?.sections.orEmpty()
        MealSlotSheet(
            title = "Plan ${item.name}",
            note = com.basil.grocyscanner.domain.model.Leftovers.dueDate(item)?.let { goodUntil(it, today) },
            startDay = open.date,
            startSectionId = open.section?.id,
            sections = sections,
            today = today,
            actionLabel = "Plan",
            onPick = { day, sectionId ->
                placingLeftover = null
                plannedLeftovers = plannedLeftovers + item.productKey
                onPlanLeftover(item, MealSlot(day, sections.firstOrNull { it.id == sectionId }))
            },
            onDismiss = { placingLeftover = null },
        )
    }

    moving?.let { entry ->
        MoveMealSheet(
            entry = entry,
            sections = state.week?.sections.orEmpty(),
            today = today,
            onMove = { day, sectionId ->
                moving = null
                onMoveMeal(entry, day, sectionId)
            },
            onDismiss = { moving = null },
        )
    }
    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${entry.title}?") },
            text = { Text("It comes off the meal plan in Grocy.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        onDeleteMeal(entry)
                    },
                    modifier = Modifier.testTag("plan_delete_confirm"),
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MoveMealSheet(
    entry: MealPlanEntry,
    sections: List<MealPlanSection>,
    today: LocalDate,
    onMove: (LocalDate, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    MealSlotSheet(
        title = "Move ${entry.title}",
        startDay = entry.day ?: today,
        startSectionId = entry.sectionId,
        sections = sections,
        today = today,
        actionLabel = "Move",
        isChange = { day, sectionId -> day != entry.day || sectionId != entry.sectionId },
        onPick = onMove,
        onDismiss = onDismiss,
    )
}

/** Where a meal goes: a day, a week at a time, and which meal of it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealSlotSheet(
    title: String,
    startDay: LocalDate,
    startSectionId: Int?,
    sections: List<MealPlanSection>,
    today: LocalDate,
    actionLabel: String,
    onPick: (LocalDate, Int?) -> Unit,
    onDismiss: () -> Unit,
    // A line under the title, e.g. how long a leftover keeps
    note: String? = null,
    // Whether the pick differs from where it is now; the button waits for one
    isChange: (LocalDate, Int?) -> Boolean = { _, _ -> true },
) {
    var day by remember(title) { mutableStateOf(startDay) }
    var sectionId by remember(title) { mutableStateOf(startSectionId?.takeIf { id -> sections.any { it.id == id } }) }
    // Pages of 7 days from today, like the plan itself, on the one holding [startDay]
    var weekStart by remember(title) {
        mutableStateOf(today.plusWeeks(Math.floorDiv(java.time.temporal.ChronoUnit.DAYS.between(today, startDay), 7L)))
    }
    val dayFormat = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())
    val rangeFormat = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text("Day", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { weekStart = weekStart.minusWeeks(1) }, modifier = Modifier.testTag("move_prev_week")) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous week")
                }
                Text(
                    weekStart.format(rangeFormat) + " – " + weekStart.plusDays(6).format(rangeFormat),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { weekStart = weekStart.plusWeeks(1) }, modifier = Modifier.testTag("move_next_week")) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next week")
                }
            }
            ChoiceChips(
                options = (0L..6L).map { offset ->
                    val date = weekStart.plusDays(offset)
                    ChoiceChip(date, if (date == today) "Today" else date.format(dayFormat))
                },
                selected = day,
                onSelect = { day = it },
                testTagPrefix = "move_day",
            )
            if (sections.isNotEmpty()) {
                Text("Meal", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChoiceChips(
                    options = sections.map { ChoiceChip<Int?>(it.id, it.name) },
                    selected = sectionId,
                    onSelect = { sectionId = it },
                    testTagPrefix = "move_section",
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                Button(
                    onClick = { onPick(day, sectionId) },
                    enabled = isChange(day, sectionId),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("move_save"),
                ) { Text(actionLabel) }
            }
        }
    }
}

/** Yesterday's meals that weren't marked done, each with a Done button. */
@Composable
private fun NotDoneCard(entries: List<MealPlanEntry>, onDone: (MealPlanEntry) -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_not_done"),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Text("Yesterday · not marked done", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            entries.forEach { entry ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { onDone(entry) },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .height(40.dp)
                            .widthIn(min = MealCardButtonWidth)
                            .testTag("plan_not_done_${entry.id}"),
                    ) { Text("Done") }
                }
            }
        }
    }
}

/** The 7 days on screen: from today by default, a week back or on with the arrows. */
@Composable
private fun WeekSwitcher(
    start: LocalDate,
    today: LocalDate,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
) {
    val title = when (start) {
        today -> "Next 7 days"
        today.minusWeeks(1) -> "Last 7 days"
        today.plusWeeks(1) -> "The 7 days after"
        else -> "From ${start.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))}"
    }
    val end = start.plusDays(6)
    val sameMonth = start.month == end.month
    val range = start.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) + " – " +
        end.format(DateTimeFormatter.ofPattern(if (sameMonth) "d" else "MMM d", Locale.getDefault()))

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onPreviousWeek, modifier = Modifier.testTag("plan_prev_week")) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous 7 days")
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = start != today, onClick = onThisWeek)
                    .padding(vertical = 6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (start != today) "$range · tap for today" else range,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNextWeek, modifier = Modifier.testTag("plan_next_week")) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next 7 days")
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
private fun EntryCard(
    entry: MealPlanEntry,
    // A meal that's gone by is shown faded
    past: Boolean = false,
    onToggleDone: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    // A meal idea's instructions open under it with a tap
    var showInstructions by rememberSaveable(entry.id) { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (past) 0.55f else 1f)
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
            if (entry.aiGenerated) {
                // The same sparkle as the Suggest card's
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "AI generated",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp).testTag("plan_entry_ai_${entry.id}"),
                )
            }
            EntryMenu(done = entry.done, entryId = entry.id, onToggleDone = onToggleDone, onMove = onMove, onDelete = onDelete)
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

// Done, move or delete: behind the three dots, so a tap on the card still opens its instructions
@Composable
private fun EntryMenu(done: Boolean, entryId: Int, onToggleDone: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp).testTag("plan_entry_menu_$entryId")) {
            Icon(Icons.Default.MoreVert, contentDescription = "Meal options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (done) "Mark not done" else "Mark done") },
                leadingIcon = { Icon(if (done) Icons.AutoMirrored.Filled.Undo else Icons.Default.CheckCircle, contentDescription = null) },
                onClick = {
                    open = false
                    onToggleDone()
                },
                modifier = Modifier.testTag("plan_entry_done"),
            )
            DropdownMenuItem(
                text = { Text("Change day or meal") },
                leadingIcon = { Icon(Icons.Default.EditCalendar, contentDescription = null) },
                onClick = {
                    open = false
                    onMove()
                },
                modifier = Modifier.testTag("plan_entry_move"),
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    open = false
                    onDelete()
                },
                modifier = Modifier.testTag("plan_entry_delete"),
            )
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

/** What an open meal on the plan shows: leftovers to eat, the meal ideas card, or both. */
internal data class OpenMealCards(
    val slot: MealSlot,
    val leftovers: List<com.basil.grocyscanner.domain.model.InventoryItem>,
    val suggest: Boolean,
)

/**
 * Leftovers go in the first of [openMeals] when any are still good then; meal ideas go in
 * the next open meal, or share the first when there's no other (or no leftovers).
 */
internal fun placeOpenMeals(
    openMeals: List<MealSlot>,
    leftoversFor: (MealSlot) -> List<com.basil.grocyscanner.domain.model.InventoryItem>,
): List<OpenMealCards> {
    val first = openMeals.firstOrNull() ?: return emptyList()
    val leftovers = leftoversFor(first)
    val second = openMeals.getOrNull(1)
    return when {
        leftovers.isEmpty() -> listOf(OpenMealCards(first, emptyList(), suggest = true))
        second == null -> listOf(OpenMealCards(first, leftovers, suggest = true))
        else -> listOf(OpenMealCards(first, leftovers, suggest = false), OpenMealCards(second, emptyList(), suggest = true))
    }
}
