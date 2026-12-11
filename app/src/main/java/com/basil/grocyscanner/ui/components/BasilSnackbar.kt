package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen

/** A snackbar message that says outright whether it's an error, rather than leaving it to [isErrorMessage]. */
class BasilSnackbarVisuals(
    override val message: String,
    val isError: Boolean,
    override val duration: SnackbarDuration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
}

/**
 * Shows a message in the app's snackbar. The shell provides it; anything drawn outside the
 * shell (first-run setup) gets null and [rememberBasilMessage] falls back to a Toast.
 */
val LocalBasilMessage = staticCompositionLocalOf<((String, Boolean) -> Unit)?> { null }

/** A way to show a message (`isError` tints it red): the Basil snackbar, or a Toast outside the shell. */
@Composable
fun rememberBasilMessage(): (message: String, isError: Boolean) -> Unit {
    val show = LocalBasilMessage.current
    val context = LocalContext.current
    return show ?: { message, isError ->
        Toast.makeText(context, message, if (isError) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }
}

/** Whether a snackbar message reports a failure, which gets the red treatment and stays up longer. */
fun isErrorMessage(message: String): Boolean =
    message.contains("failed", ignoreCase = true) ||
        message.contains("error", ignoreCase = true) ||
        message.contains("HTTP ", ignoreCase = false) ||
        message.contains("could not", ignoreCase = true) ||
        message.contains("couldn't", ignoreCase = true) ||
        message.contains("rejected", ignoreCase = true)

/**
 * Snackbar in the same style as the Scan screen's result cards (dark card, tinted outline and
 * icon), instead of Material's default inverted white bar.
 */
@Composable
fun BasilSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    val message = data.visuals.message
    val isError = (data.visuals as? BasilSnackbarVisuals)?.isError ?: isErrorMessage(message)
    val accent = if (isError) ErrorRed else SuccessGreen
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shadowElevation = 12.dp,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .testTag("basil_snackbar"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Icon(
                if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp),
            )
            Text(
                message,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            data.visuals.actionLabel?.let { label ->
                TextButton(onClick = { data.performAction() }) { Text(label) }
            }
        }
    }
}
