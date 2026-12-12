package com.basil.grocyscanner.ui.screens

import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.IconButton
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxScope
import androidx.activity.compose.BackHandler
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.ui.components.ForwardScannerKeys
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
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealSlot
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.ui.MealIdeasUiState
import com.basil.grocyscanner.ui.sheetBelowHeader
import java.time.LocalDate
import java.time.LocalTime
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
                    .widthIn(min = MealCardButtonWidth)
                    .testTag("plan_suggest_meals"),
            ) {
                Text("Suggest")
            }
        }
    }
}

// The buttons on the Plan tab's cards (Suggest, Plan, Done) share one width, so they line up
internal val MealCardButtonWidth = 104.dp

/**
 * Cooked leftovers still good for the open meal, soonest due first: Plan puts one there.
 */
@Composable
fun LeftoversCard(
    leftovers: List<com.basil.grocyscanner.domain.model.InventoryItem>,
    today: LocalDate,
    // Product keys already sent to the plan, whose buttons stay off
    planned: Set<String>,
    onPlan: (com.basil.grocyscanner.domain.model.InventoryItem) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_leftovers"),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.SoupKitchen, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Text("Leftovers to eat", style = MaterialTheme.typography.titleMedium)
            }
            leftovers.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 36.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.bodyLarge)
                        com.basil.grocyscanner.domain.model.Leftovers.dueDate(item)?.let { due ->
                            Text(
                                goodUntil(due, today),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // Styled like the Suggest button beside it
                    FilledTonalButton(
                        onClick = { onPlan(item) },
                        enabled = item.productKey !in planned,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .height(40.dp)
                            .widthIn(min = MealCardButtonWidth)
                            .testTag("plan_leftover_${item.productKey}"),
                    ) { Text("Plan") }
                }
            }
        }
    }
}

internal fun goodUntil(due: LocalDate, today: LocalDate): String = when (due) {
    today -> "Good through today"
    today.plusDays(1) -> "Good through tomorrow"
    else -> "Good until " + due.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
}

/**
 * Gemini's ideas, each with what it uses and a day to put it on. A card floating at the
 * bottom of the Plan tab, above the tab bar, over the dimmed plan: a tap outside it,
 * Back or its X closes it. Put it in a Box filling the tab's area.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.MealIdeasSheet(
    state: MealIdeasUiState,
    days: List<LocalDate>,
    today: LocalDate,
    // Grocy's meal plan sections, its user config; none skips that question
    sections: List<MealPlanSection>,
    onAdd: (MealSuggestion, LocalDate, MealPlanSection?) -> Unit,
    // The open meal they were asked from: Add to plan puts them there
    slot: MealSlot? = null,
    // Gemini, for the meal and eaters picked
    onSuggest: (MealRequest) -> Unit,
    // Back to the question, to change the meal or who's eating
    onAsk: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    // The plan behind it dims, and a tap there closes the card
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(SheetScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    )
    Surface(
        color = SheetPurple,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 8.dp,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(12.dp)
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.86f)
            .wrapContentHeight(Alignment.Bottom)
            // Scrolling to the end of the ideas stops here, not at the plan's pull to refresh
            .nestedScroll(ConsumeLeftoverScroll)
            .testTag("meal_ideas_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Meal ideas", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when {
                            state.asking -> "From your stock, expiring items first"
                            state.request != null -> "${state.request.label} · expiring items first"
                            else -> "From your stock, expiring items first"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.asking && !state.isLoading && state.adding == null) {
                    TextButton(onClick = onAsk, modifier = Modifier.testTag("meal_ideas_change")) {
                        Text("Change")
                    }
                    state.request?.let { request ->
                        TextButton(onClick = { onSuggest(request) }, modifier = Modifier.testTag("meal_ideas_retry")) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.error != null) "Try again" else "New ideas")
                        }
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("meal_ideas_close")) {
                    Icon(Icons.Default.Close, contentDescription = "Close meal ideas")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // The 8dp the X sits in on the right, given back to the content below it
            Column(modifier = Modifier.padding(end = 12.dp).weight(1f, fill = false)) { when {
                state.asking -> MealRequestForm(
                    initial = state.request,
                    sections = sections,
                    onSubmit = onSuggest,
                )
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "This takes a little while. Feel free to leave: Basil will notify you when they're ready.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
                            sections = sections,
                            slot = slot,
                            isAdding = state.adding == suggestion.title,
                            addingStep = state.addingStep,
                            isAdded = suggestion.title in state.added,
                            busy = state.adding != null,
                            onAdd = { day, section -> onAdd(suggestion, day, section) },
                        )
                    }
                }
            } }
        }
    }
}

/** Takes whatever scroll a list inside the card didn't use, so it goes no further up. */
private val ConsumeLeftoverScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/**
 * The question before Gemini is asked: which meal, who's eating, and anything else to
 * bear in mind. A kids' dinner and a breakfast want different ideas.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MealRequestForm(
    initial: MealRequest?,
    sections: List<MealPlanSection>,
    onSubmit: (MealRequest) -> Unit,
) {
    // The usual meals, and any other meal Grocy's plan has a section for
    val meals = remember(sections, initial) {
        val known = MealRequest.MEALS.map { it.lowercase() }.toSet()
        MealRequest.MEALS + (sections.map { it.name.trim() } + listOfNotNull(initial?.meal))
            .filter { it.isNotEmpty() && it.lowercase() !in known }
            .distinctBy { it.lowercase() }
    }
    var meal by rememberSaveable(initial) { mutableStateOf(initial?.meal ?: MealRequest.mealFor(LocalTime.now())) }
    var eaters by rememberSaveable(initial) { mutableStateOf(initial?.eaters ?: MealRequest.EVERYONE) }
    var note by rememberSaveable(initial) { mutableStateOf(initial?.note.orEmpty()) }
    val submit = { onSubmit(MealRequest(meal = meal, eaters = eaters, note = note.trim())) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("What are you planning?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                meals.forEach { option ->
                    FilterChip(
                        selected = meal == option,
                        onClick = { meal = option },
                        label = { Text(option) },
                        modifier = Modifier.testTag("meal_request_meal_$option"),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Who's eating?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealRequest.EATERS.forEach { option ->
                    FilterChip(
                        selected = eaters == option,
                        onClick = { eaters = option },
                        label = { Text(option) },
                        modifier = Modifier.testTag("meal_request_eaters_$option"),
                    )
                }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(200) },
            label = { Text("Anything else? (optional)") },
            placeholder = { Text("e.g. quick, vegetarian, no nuts") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { submit() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("meal_request_note"),
        )
        Button(
            onClick = submit,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("meal_request_submit"),
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Suggest ${meal.lowercase()} ideas")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(
    suggestion: MealSuggestion,
    days: List<LocalDate>,
    today: LocalDate,
    sections: List<MealPlanSection>,
    slot: MealSlot?,
    isAdding: Boolean,
    addingStep: String?,
    isAdded: Boolean,
    busy: Boolean,
    onAdd: (LocalDate, MealPlanSection?) -> Unit,
) {
    var showSteps by remember { mutableStateOf(false) }
    var pickingDay by remember { mutableStateOf(false) }
    // The day picked, while its meal is picked
    var pickedDay by remember { mutableStateOf<LocalDate?>(null) }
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
                    isAdding -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        addingStep?.let {
                            Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> FilledTonalButton(
                        onClick = {
                            // Straight into the meal it was asked for, unless another's being picked
                            if (slot != null && !pickingDay) {
                                onAdd(slot.date, slot.section)
                            } else {
                                pickingDay = !pickingDay
                                pickedDay = null
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("meal_idea_add"),
                    ) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add to plan")
                    }
                }
            }

            // Where Add to plan puts it, and a way to choose somewhere else
            if (slot != null && !pickingDay && !isAdded && !isAdding) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "For " + slotLabel(slot, today),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            pickingDay = true
                            pickedDay = null
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("meal_idea_change_slot"),
                    ) { Text("Change") }
                }
            }

            // Which day, then which meal: a chip each
            if (pickingDay && !isAdded && !isAdding) {
                val day = pickedDay
                if (day == null) {
                    PickLabel("Which day?")
                    ChipRow {
                        days.forEach { option ->
                            val label = when (option) {
                                today -> "Today"
                                today.plusDays(1) -> "Tomorrow"
                                else -> option.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
                            }
                            PickChip(label, enabled = !busy, highlighted = option == slot?.date) {
                                if (sections.isEmpty()) {
                                    pickingDay = false
                                    onAdd(option, null)
                                } else {
                                    pickedDay = option
                                }
                            }
                        }
                    }
                } else {
                    PickLabel("Which meal?")
                    ChipRow {
                        sections.forEach { section ->
                            PickChip(section.name, enabled = !busy, highlighted = section.id == slot?.section?.id) {
                                pickingDay = false
                                pickedDay = null
                                onAdd(day, section)
                            }
                        }
                    }
                }
            }
        }
    }
}

// "breakfast tomorrow", "dinner on Monday", or just "Saturday" without sections
private fun slotLabel(slot: MealSlot, today: LocalDate): String {
    val day = when (slot.date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> slot.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    val section = slot.section?.name ?: return day.replaceFirstChar { it.uppercase() }
    return if (slot.date == today || slot.date == today.plusDays(1)) "${section.lowercase()} $day" else "${section.lowercase()} on $day"
}

@Composable
private fun PickLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        content()
    }
}

@Composable
private fun PickChip(label: String, enabled: Boolean, highlighted: Boolean = false, onClick: () -> Unit) {
    // The one it was asked for stands out, so keeping it is one tap
    if (highlighted) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(40.dp),
        ) { Text(label) }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(40.dp),
        ) { Text(label) }
    }
}
