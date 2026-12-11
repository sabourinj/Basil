package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
            .heightIn(min = 64.dp)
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
            Image(
                painter = painterResource(R.drawable.basil_logo),
                contentDescription = null,
                modifier = Modifier.size(width = LOGO_HEIGHT * LOGO_ASPECT, height = LOGO_HEIGHT),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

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
