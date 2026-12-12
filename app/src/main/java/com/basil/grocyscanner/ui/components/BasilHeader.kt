package com.basil.grocyscanner.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.R

/**
 * The one header every screen shares: Basil's name and logo, and that screen's
 * own actions on the right. [screenTitle] is announced, not shown.
 */
@Composable
fun BasilHeader(
    screenTitle: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(BasilHeaderHeight)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The wordmark leads and the logo follows it, as the mark was drawn. The
        // screen's name isn't shown (the bottom bar already says it) but is still
        // read out, so the header stays the screen's heading for TalkBack.
        Row(
            modifier = Modifier
                .weight(1f)
                .clearAndSetSemantics {
                    contentDescription = "Basil, $screenTitle"
                    heading()
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The wordmark's capitals stand a little shorter than the leaf. Its size is set in dp,
            // not sp, so the two stay matched whatever the system font scale.
            val wordmarkSize = with(LocalDensity.current) { (LOGO_HEIGHT / CAP_HEIGHT_EM).toSp() }
            Text(
                text = "Basil",
                style = basilWordmark(MaterialTheme.typography.titleLarge)
                    .copy(fontSize = wordmarkSize, lineHeight = TextUnit.Unspecified),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
            // An easter egg: a tap, or shaking the phone, sends a gust through the sprig,
            // each leaf swaying on its own
            val wind = remember { Animatable(1f) }
            val scope = rememberCoroutineScope()
            val blow: () -> Unit = {
                scope.launch {
                    wind.snapTo(0f)
                    wind.animateTo(1f, tween(durationMillis = WIND_MILLIS, easing = LinearEasing))
                }
            }
            OnPhoneShake(onShake = blow)
            Box(
                modifier = Modifier
                    .size(width = LOGO_HEIGHT * LOGO_ASPECT, height = LOGO_HEIGHT)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = blow,
                    )
                    .testTag("basil_leaf"),
            ) {
                Leaves.forEach { leaf ->
                    Image(
                        painter = painterResource(leaf.drawable),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                val t = wind.value
                                if (t < 1f) {
                                    val gust = leaf.gust(t)
                                    val swing = sin(2f * PI.toFloat() * leaf.cycles * t + leaf.phase)
                                    rotationZ = (leaf.lean + leaf.sway * swing) * gust
                                    // A leaf turning over in the wind
                                    rotationY = 22f * sin(2f * PI.toFloat() * leaf.cycles * 1.6f * t + leaf.phase * 2f) * gust
                                    cameraDistance = 12f * density
                                }
                                transformOrigin = leaf.base
                            },
                    )
                }
                // The bud and stem stay put, over where the leaves meet
                Image(
                    painter = painterResource(R.drawable.basil_leaf_core),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

private const val WIND_MILLIS = 3200

/**
 * One leaf of the logo, cut from it so it can move alone: where it joins the stem, which
 * way the wind leans it, how far and how fast it swings, and how late the gust reaches it.
 */
private class Leaf(
    val drawable: Int,
    val base: TransformOrigin,
    val lean: Float,
    val sway: Float,
    val cycles: Float,
    val phase: Float,
    val delay: Float,
) {
    // Rises as the gust arrives and dies away by the end
    fun gust(t: Float): Float {
        val local = ((t - delay) / (1f - delay)).coerceIn(0f, 1f)
        return sin(PI.toFloat() * local) * (1f - local * 0.35f)
    }
}

// Back to front, as the logo stacks them; the wind comes from the left
private val Leaves = listOf(
    Leaf(R.drawable.basil_leaf_top_left, TransformOrigin(0.373f, 0.585f), lean = 6f, sway = 9f, cycles = 6.5f, phase = 0f, delay = 0f),
    Leaf(R.drawable.basil_leaf_top, TransformOrigin(0.417f, 0.626f), lean = 5f, sway = 11f, cycles = 8f, phase = 1.3f, delay = 0.08f),
    Leaf(R.drawable.basil_leaf_right, TransformOrigin(0.442f, 0.715f), lean = -1f, sway = 7f, cycles = 5.5f, phase = 2.1f, delay = 0.12f),
    Leaf(R.drawable.basil_leaf_bottom_left, TransformOrigin(0.373f, 0.667f), lean = -5f, sway = 10f, cycles = 7.2f, phase = 0.7f, delay = 0.03f),
)

/** The header's height below the status bar; sheets stop under it, so it stays in view. */
val BasilHeaderHeight = 76.dp

/** The leaf's height; the logo image is the leaf edge to edge, 804 by 615. */
private val LOGO_HEIGHT = 28.dp
private const val LOGO_ASPECT = 804f / 615f

/**
 * The wordmark's size against the leaf: Roboto Bold's capitals are 0.72 of its size, so
 * dividing by more than that sets the capitals a little shorter than the leaf, which
 * keeps the name from outweighing it.
 */
private const val CAP_HEIGHT_EM = 0.82f

/** Basil's original wordmark: the system font in bold, not the screen type. */
fun basilWordmark(base: TextStyle): TextStyle =
    base.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold)
