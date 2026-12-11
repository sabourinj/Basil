package com.basil.grocyscanner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.basil.grocyscanner.data.ProductDetails
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ExpirationDatePrompt(
    product: ProductDetails,
    estimatedPrice: Double?,
    scanErrorTrigger: Long = 0L,
    // Where the date starts: the product's shelf life, or its frozen one going into a freezer
    defaultDays: Int = product.default_best_before_days,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var selectedCalendar by remember {
        mutableStateOf(Calendar.getInstance().apply {
            if (defaultDays > 0) {
                add(Calendar.DAY_OF_YEAR, defaultDays)
            }
        })
    }

    // A scan that can't be used here flashes the sheet's handle
    var isFlashing by remember { mutableStateOf(false) }

    LaunchedEffect(scanErrorTrigger) {
        if (scanErrorTrigger > 0) {
            repeat(10) {
                isFlashing = true
                delay(300)
                isFlashing = false
                delay(200)
            }
        }
    }

    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val monthSdf = SimpleDateFormat("MMMM", Locale.getDefault())
    val yearSdf = SimpleDateFormat("yyyy", Locale.getDefault())

    PromptDialog(onDismissRequest = onCancel, padding = 20.dp, highlight = if (isFlashing) MaterialTheme.colorScheme.error else null, top = {
        Text(
            text = "Set Expiration",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = product.name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Precise Date Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Month
            DatePartSelector(
                value = monthSdf.format(selectedCalendar.time).take(3),
                onIncrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.MONTH, 1) } },
                onDecrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.MONTH, -1) } }
            )
            // Day
            DatePartSelector(
                value = selectedCalendar.get(Calendar.DAY_OF_MONTH).toString(),
                onIncrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) } },
                onDecrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) } }
            )
            // Year
            DatePartSelector(
                value = yearSdf.format(selectedCalendar.time),
                onIncrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.YEAR, 1) } },
                onDecrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.YEAR, -1) } }
            )
        }

    }, bottom = { sideBySide ->
        if (!sideBySide) {
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Quick Adjustment Grid (Smaller)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateAdjustButton("+1d", Modifier.weight(1f)) {
                    selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                }
                DateAdjustButton("+1w", Modifier.weight(1f)) {
                    selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.WEEK_OF_YEAR, 1) }
                }
                DateAdjustButton("+1m", Modifier.weight(1f)) {
                    selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                }
                DateAdjustButton("+1y", Modifier.weight(1f)) {
                    selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.YEAR, 1) }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = { onSubmit(sdf.format(selectedCalendar.time)) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Save")
            }
        }
    })
}

@Composable
fun DatePartSelector(value: String, onIncrement: () -> Unit, onDecrement: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
            fontWeight = FontWeight.Bold
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun DateAdjustButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
