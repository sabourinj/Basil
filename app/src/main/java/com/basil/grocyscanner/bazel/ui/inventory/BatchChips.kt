package com.basil.grocyscanner.bazel.ui.inventory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.TakeoutDining
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.data.StockEntry
import com.basil.grocyscanner.ui.theme.ErrorRed
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How soon a batch is due, which colours its chip. */
enum class BatchUrgency { EXPIRED, SOON, LATER, NEVER }

/**
 * One chip on the product sheet: the stock entries that share a due date, an opened
 * state and a location, added up.
 */
data class BatchChip(
    val amount: Double,
    val isOpen: Boolean,
    val due: LocalDate?,
    val locationId: Int?,
) {
    fun urgency(today: LocalDate): BatchUrgency {
        val days = due?.let { ChronoUnit.DAYS.between(today, it) } ?: return BatchUrgency.NEVER
        return when {
            days < 0 -> BatchUrgency.EXPIRED
            days <= SOON_DAYS -> BatchUrgency.SOON
            else -> BatchUrgency.LATER
        }
    }

    /** "Expired 3d ago", "Due today", "Due Tue", "Due Dec 20", "No due date". */
    fun dueLabel(today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val date = due ?: return "No due date"
        val days = ChronoUnit.DAYS.between(today, date)
        return when {
            days < 0 -> "Expired ${-days}d ago"
            days == 0L -> "Due today"
            days == 1L -> "Due tomorrow"
            days <= 6 -> "Due " + date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            date.year == today.year -> "Due " + date.format(DateTimeFormatter.ofPattern("MMM d", locale))
            else -> "Due " + date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", locale))
        }
    }

    /** "2 sealed", "1 opened", "0.5 opened". */
    val amountLabel: String
        get() {
            val count = if (amount % 1.0 == 0.0) amount.toInt().toString() else amount.toString()
            return "$count ${if (isOpen) "opened" else "sealed"}"
        }

    companion object {
        /** Up to this many days away counts as soon. */
        const val SOON_DAYS = 3L

        /**
         * Folds [entries] into chips, soonest due first, opened before sealed on the same
         * day (it should be used first), no due date last.
         */
        fun of(entries: List<StockEntry>): List<BatchChip> = entries
            .groupBy { Triple(dueDate(it.best_before_date), it.open == 1, it.location_id) }
            .map { (key, group) -> BatchChip(group.sumOf { it.amount }, key.second, key.first, key.third) }
            .sortedWith(compareBy<BatchChip>({ it.due ?: LocalDate.MAX }, { !it.isOpen }))

        private fun dueDate(value: String?): LocalDate? {
            val day = value?.take(10)?.takeIf { it.isNotBlank() && it != "2999-12-31" } ?: return null
            return runCatching { LocalDate.parse(day) }.getOrNull()
        }
    }
}

private val SoonAmber = Color(0xFFFFCC80)

/**
 * The product's batches as a row of chips that scrolls sideways, in place of the old
 * Qty/Expires table. Each chip says when it's due, how many and whether they're
 * opened, and where, when the product is in more than one place.
 */
@Composable
fun BatchChipRow(
    entries: List<StockEntry>,
    locationName: (Int?) -> String?,
    modifier: Modifier = Modifier,
    footnote: String? = null,
) {
    val chips = remember(entries) { BatchChip.of(entries) }
    val today = remember { LocalDate.now() }
    val showLocation = chips.mapNotNull { it.locationId }.distinct().size > 1
    Column(modifier = modifier.fillMaxWidth()) {
        if (chips.isEmpty()) {
            Text("No stock", color = ErrorRed, style = MaterialTheme.typography.titleMedium)
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth().testTag("sheet_batches"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                items(chips) { chip ->
                    BatchChipCard(chip, today, if (showLocation) locationName(chip.locationId) else null)
                }
            }
        }
        footnote?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(it, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BatchChipCard(chip: BatchChip, today: LocalDate, location: String?) {
    val urgency = chip.urgency(today)
    val accent = when (urgency) {
        BatchUrgency.EXPIRED -> ErrorRed
        BatchUrgency.SOON -> SoonAmber
        else -> Color.White
    }
    val container = when (urgency) {
        BatchUrgency.EXPIRED -> ErrorRed.copy(alpha = 0.18f)
        BatchUrgency.SOON -> SoonAmber.copy(alpha = 0.14f)
        else -> Color.Black.copy(alpha = 0.18f)
    }
    Surface(
        color = container,
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = if (urgency == BatchUrgency.EXPIRED || urgency == BatchUrgency.SOON) BorderStroke(1.dp, accent.copy(alpha = 0.6f)) else null,
        modifier = Modifier.widthIn(min = 120.dp, max = 220.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                chip.dueLabel(today),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (urgency == BatchUrgency.NEVER) Color.White.copy(alpha = 0.75f) else accent,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (chip.isOpen) {
                    Icon(Icons.Filled.TakeoutDining, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White.copy(alpha = 0.8f))
                    Spacer(modifier = Modifier.size(4.dp))
                }
                Text(chip.amountLabel, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            }
            location?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
