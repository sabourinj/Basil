package com.basil.grocyscanner.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.ui.theme.SuccessGreen

/**
 * A product action as an outlined pill: an icon and a word in white, like the Scan
 * screen's mode selector. It lights up green, pulsing, while its action runs. Used by the
 * stock quick card and the Scan result sheet, so the two look alike.
 */
@Composable
fun ActionPill(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    large: Boolean = false,
    // Spoken instead of the label, when the label alone is too terse (e.g. "×2")
    description: String = label,
) {
    val accent = SuccessGreen
    val pulse = if (busy) {
        val transition = rememberInfiniteTransition(label = "pillPulse")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(400, easing = LinearEasing), RepeatMode.Reverse),
            label = "pillPulseAlpha",
        )
        alpha
    } else 1f
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        // Barely any padding of its own: the content centres itself, and on a narrow screen
        // it can use the pill's whole width
        contentPadding = PaddingValues(horizontal = 4.dp),
        border = BorderStroke(
            1.dp,
            when {
                !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                busy -> accent.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outline
            },
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (busy) accent.copy(alpha = 0.22f * pulse) else Color.Transparent,
            contentColor = if (busy) accent else Color.White,
        ),
        modifier = modifier.semantics { contentDescription = description },
    ) {
        val style = (if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge)
            .copy(fontWeight = if (busy) FontWeight.Bold else FontWeight.Medium)
        val iconSize = if (large) 24.dp else 18.dp
        val iconGap = if (large) 8.dp else 6.dp
        // The icon and the whole word always: on a narrow screen they use the pill's padding,
        // then sit closer, then the word shrinks a little to fit
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val wordWidth = remember(label, style, density) {
                with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() }
            }
            val fits = icon == null || wordWidth + iconSize + iconGap <= maxWidth
            val gap = if (fits) iconGap else 3.dp
            val roomForWord = if (icon == null) maxWidth else maxWidth - iconSize - gap
            val fitted = if (wordWidth <= roomForWord || wordWidth.value <= 0f) style else {
                style.copy(fontSize = style.fontSize * (roomForWord / wordWidth).coerceIn(0.7f, 1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
                    Spacer(modifier = Modifier.width(gap))
                }
                Text(label, maxLines = 1, softWrap = false, style = fitted)
            }
        }
    }
}
