package com.basil.grocyscanner.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * The one Do Not Buy warning, for a scan on the Scan tab and a +1 on Inventory alike:
 * Cancel is the easy way out, going ahead is in the warning colour.
 */
@Composable
fun DoNotBuyWarningDialog(
    productName: String,
    message: String = "$productName is marked Do Not Buy in Grocy. Purchase it anyway?",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Do Not Buy") },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        },
        dismissButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Purchase anyway") }
        },
    )
}
