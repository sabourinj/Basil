package com.basil.grocyscanner.ui

import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.ChoiceChip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.GeminiModelOption
import com.basil.grocyscanner.data.GeminiModels

// Short name for the Settings row
fun modelLabel(id: String): String =
    if (id == GeminiConfig.LATEST_FLASH_ALIAS) GeminiModels.latestOption.label else id

@Composable
fun GeminiModelPicker(
    current: String,
    loadModels: suspend () -> List<GeminiModelOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var fetched by remember { mutableStateOf<List<GeminiModelOption>?>(null) }
    var loadError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            fetched = loadModels()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            loadError = true
            fetched = emptyList()
        }
    }

    // The auto option first, then the fetched list. The default and the current
    // pick are always there, even if the fetch failed or no longer lists them.
    val options = remember(fetched, current) {
        val list = mutableListOf(GeminiModels.latestOption)
        fetched?.let { list += it }
        listOf(GeminiConfig.DEFAULT_MODEL, current).forEach { id ->
            if (list.none { it.id == id }) list += GeminiModelOption(id, id)
        }
        list.distinctBy { it.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini model") },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "Used for every Gemini call in Basil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                // The default (see GeminiConfig.DEFAULT_MODEL)
                Text(
                    "${GeminiModels.latestOption.label} is the default: it follows Google's newest Flash, so it can change without notice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                ChoiceChips(
                    options = options.map { ChoiceChip(it.id, it.label) },
                    selected = current,
                    onSelect = onSelect,
                    testTagPrefix = "gemini_model",
                )

                if (fetched == null) {
                    Row(modifier = Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Loading models…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (loadError) {
                    Text(
                        "Couldn't load the model list. Check your connection or Gemini key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
