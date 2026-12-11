package com.basil.grocyscanner.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.domain.model.ExpirationHelper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.StockAudit
import com.basil.grocyscanner.ui.StockAuditUiState
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.sign

/**
 * The stock audit: every row of stock as a card, swiped right if it's still here and left
 * if it's gone. Nothing changes in Grocy until the review, where the gone pile is checked
 * over and removed in one go.
 */
@Composable
fun AuditScreen(
    state: StockAuditUiState,
    onSwipe: (gone: Boolean) -> Unit,
    onUndo: () -> Unit,
    onReview: (Boolean) -> Unit,
    onToggle: (itemId: String) -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.session ?: return
    // Back steps out of the review before it leaves the audit
    BackHandler(enabled = session.reviewing && !session.isFinished && state.outcome == null) { onReview(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val outcome = state.outcome
            when {
                outcome != null -> DoneView(
                    icon = if (outcome.failed.isEmpty()) Icons.Default.CheckCircle else Icons.Default.Close,
                    title = if (outcome.removed == 1) "Removed 1 item from Grocy" else "Removed ${outcome.removed} items from Grocy",
                    body = if (outcome.failed.isEmpty()) {
                        "Your stock now matches the shelves. ${session.keptCount} confirmed still here."
                    } else {
                        "Grocy didn't take: ${outcome.failed.joinToString()}. Check them in Grocy."
                    },
                    onDone = onClose,
                )
                session.deck.isEmpty() -> DoneView(
                    icon = Icons.Default.Inventory2,
                    title = "Nothing to audit",
                    body = state.scope?.let { "Nothing is in stock in $it." } ?: "Grocy has nothing in stock yet.",
                    onDone = onClose,
                )
                session.isFinished && session.goneCount == 0 -> DoneView(
                    icon = Icons.Default.CheckCircle,
                    title = "All ${session.deck.size} still here",
                    body = "Every card was swiped still here, so Grocy already matches the shelves.",
                    onDone = onClose,
                )
                session.reviewing || session.isFinished -> ReviewView(
                    session = session,
                    isApplying = state.isApplying,
                    onToggle = onToggle,
                    onKeepGoing = { onReview(false) },
                    onUndo = onUndo,
                    onApply = onApply,
                )
                else -> SwipeView(
                    session = session,
                    auditScope = state.scope,
                    onSwipe = onSwipe,
                    onReview = { onReview(true) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Swiping

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SwipeView(
    session: StockAudit,
    auditScope: String?,
    onSwipe: (gone: Boolean) -> Unit,
    onReview: () -> Unit,
) {
    val current = session.current ?: return
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // A new card for each item; "Back to last card" brings the last one back to the middle
    val offsetX = remember(current.id, session.position) { Animatable(0f) }

    // Progress and the running score
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${session.position + 1} of ${session.deck.size}",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                auditScope ?: "All stock",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ScoreChip(Icons.Default.Check, "${session.keptCount}", MaterialTheme.colorScheme.secondary)
        Spacer(modifier = Modifier.width(8.dp))
        ScoreChip(Icons.Default.Close, "${session.goneCount}", MaterialTheme.colorScheme.error)
        // Up with the score, so the cards and buttons keep the rest of the screen.
        // No undo: a card swiped gone by mistake is unticked in the review
        if (session.goneCount > 0) {
            TextButton(
                onClick = onReview,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .padding(start = 4.dp)
                    .testTag("audit_review"),
            ) {
                Text("Review ${session.goneCount} gone")
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { session.position.toFloat() / session.deck.size.coerceAtLeast(1) },
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50)),
        drawStopIndicator = {},
    )
    Spacer(modifier = Modifier.height(16.dp))

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val threshold = widthPx * 0.3f

        fun fling(gone: Boolean) {
            scope.launch {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                offsetX.animateTo(if (gone) -widthPx * 1.4f else widthPx * 1.4f, tween(durationMillis = 220))
                onSwipe(gone)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // The next card waits underneath
                session.next?.let { next ->
                    AuditCard(
                        item = next,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val pull = (abs(offsetX.value) / threshold).coerceIn(0f, 1f)
                                scaleX = 0.94f + 0.06f * pull
                                scaleY = 0.94f + 0.06f * pull
                                alpha = 0.6f + 0.4f * pull
                            },
                    )
                }
                AuditCard(
                    item = current,
                    swipeAmount = (offsetX.value / threshold).coerceIn(-1f, 1f),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("audit_card")
                        .graphicsLayer {
                            translationX = offsetX.value
                            rotationZ = offsetX.value / widthPx * 14f
                        }
                        .pointerInput(current.id, session.position) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (abs(offsetX.value) > threshold) {
                                        fling(gone = offsetX.value.sign < 0)
                                    } else {
                                        scope.launch { offsetX.animateTo(0f, spring()) }
                                    }
                                },
                                onDragCancel = { scope.launch { offsetX.animateTo(0f, spring()) } },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                                },
                            )
                        },
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            // The buttons do what the swipes do, for one hand or no swiping
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { fling(gone = true) },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("audit_gone"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gone")
                }
                Button(
                    onClick = { fling(gone = false) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("audit_keep"),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Still here")
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
}

@Composable
private fun ScoreChip(icon: ImageVector, text: String, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AuditCard(item: InventoryItem, modifier: Modifier = Modifier, swipeAmount: Float = 0f) {
    val today = remember { LocalDate.now() }
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            2.dp,
            when {
                swipeAmount < 0f -> MaterialTheme.colorScheme.error.copy(alpha = abs(swipeAmount))
                swipeAmount > 0f -> MaterialTheme.colorScheme.secondary.copy(alpha = swipeAmount)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            },
        ),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // The picture, or a plain box when Grocy has none
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val placeholder: @Composable () -> Unit = {
                        Icon(
                            Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(72.dp),
                        )
                    }
                    if (!item.imageUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = item.imageUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            loading = { Box(contentAlignment = Alignment.Center) { placeholder() } },
                            error = { Box(contentAlignment = Alignment.Center) { placeholder() } },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        placeholder()
                    }
                }
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Fact(Icons.Default.Place, "${item.effectiveLocationName} · ${item.quantity} ${item.unitFor(item.quantity)}")
                    purchasedLine(item.purchasedDate, today)?.let { Fact(Icons.Default.ShoppingBasket, it) }
                    dueLine(item.bestBeforeDate, today)?.let { (text, overdue) ->
                        Fact(
                            Icons.Default.Event,
                            text,
                            color = if (overdue) MaterialTheme.colorScheme.error else null,
                        )
                    }
                }
            }

            // What letting go would do
            if (swipeAmount != 0f) {
                val gone = swipeAmount < 0f
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (gone) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
                        .copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(if (gone) Alignment.TopEnd else Alignment.TopStart)
                        .padding(20.dp)
                        .graphicsLayer {
                            alpha = abs(swipeAmount)
                            rotationZ = if (gone) 12f else -12f
                        },
                ) {
                    Text(
                        if (gone) "GONE" else "STILL HERE",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (gone) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Fact(icon: ImageVector, text: String, color: Color? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = color ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun parseDate(raw: String?): LocalDate? =
    ExpirationHelper.normalizeIsoDate(raw)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun purchasedLine(raw: String?, today: LocalDate): String? {
    val date = parseDate(raw) ?: return null
    val days = ChronoUnit.DAYS.between(date, today)
    val age = when {
        days <= 0 -> "today"
        days == 1L -> "yesterday"
        days < 60 -> "$days days ago"
        else -> "${days / 30} months ago"
    }
    return "Bought ${date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))} ($age)"
}

/** The due date line, and whether it's passed. */
private fun dueLine(raw: String?, today: LocalDate): Pair<String, Boolean>? {
    val date = parseDate(raw) ?: return null
    val days = ChronoUnit.DAYS.between(today, date)
    return when {
        days < -1 -> "Expired ${-days} days ago" to true
        days == -1L -> "Expired yesterday" to true
        days == 0L -> "Due today" to true
        days == 1L -> "Due tomorrow" to false
        else -> "Due ${date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}" to false
    }
}

// ---------------------------------------------------------------- Review

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ReviewView(
    session: StockAudit,
    isApplying: Boolean,
    onToggle: (String) -> Unit,
    onKeepGoing: () -> Unit,
    onUndo: () -> Unit,
    onApply: () -> Unit,
) {
    val toRemove = session.toRemove.size
    Text("Remove from Grocy?", style = MaterialTheme.typography.headlineSmall)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        if (session.isFinished) {
            "That's the whole deck. You swiped these gone; untick anything that's actually still there."
        } else {
            "You swiped these gone so far. Untick anything that's actually still there."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(12.dp))
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        items(session.goneItems, key = { it.id }) { item ->
            val checked = item.id !in session.excluded
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (checked) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = !isApplying) { onToggle(item.id) },
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(horizontal = 12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${item.effectiveLocationName} · ${item.quantity} ${item.unitFor(item.quantity)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    Text(
        "Each is consumed in Grocy at its location, so it stays in Grocy's history.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = if (session.isFinished) onUndo else onKeepGoing,
            enabled = !isApplying,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
        ) {
            Text(if (session.isFinished) "Back to last card" else "Keep auditing")
        }
        Button(
            onClick = onApply,
            enabled = toRemove > 0 && !isApplying,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("audit_apply"),
        ) {
            if (isApplying) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onError)
            } else {
                Text("Remove $toRemove")
            }
        }
    }
}

// ---------------------------------------------------------------- Done

@Composable
private fun DoneView(icon: ImageVector, title: String, body: String, onDone: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(72.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onDone, modifier = Modifier.height(48.dp)) { Text("Done") }
    }
}
