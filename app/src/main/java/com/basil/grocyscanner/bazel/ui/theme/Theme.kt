package com.basil.grocyscanner.bazel.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.ErrorRed
import com.basil.grocyscanner.ui.theme.SuccessGreen

// Basil's look on Bazel's screens: always dark, deep purple, white buttons with purple
// text, green accents. No light theme, like the rest of Basil.
private val BasilPlumCard = Color(0xFF6B4860)
private val BasilPlumCardHigh = Color(0xFF775370)
private val BasilPlumSunken = Color(0xFF4E3043)
private val BasilInk = Color(0xFFF7EEF3)
private val BasilInkMuted = Color(0xFFD9C6D1)
private val BasilHairline = Color(0xFF8E6E83)

private val BasilColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = DeepPurple,
    primaryContainer = BasilPlumCardHigh,
    onPrimaryContainer = Color.White,
    inversePrimary = DeepPurple,
    secondary = SuccessGreen,
    onSecondary = Color(0xFF0D3816),
    secondaryContainer = BasilPlumSunken,
    onSecondaryContainer = SuccessGreen,
    tertiary = SuccessGreen,
    onTertiary = Color(0xFF0D3816),
    tertiaryContainer = Color(0xFF2E5236),
    onTertiaryContainer = SuccessGreen,
    background = DeepPurple,
    onBackground = Color.White,
    surface = BasilPlumCard,
    onSurface = BasilInk,
    surfaceVariant = BasilPlumSunken,
    onSurfaceVariant = BasilInkMuted,
    surfaceTint = Color.Transparent,
    surfaceDim = DarkerHeaderPurple,
    surfaceBright = BasilPlumCardHigh,
    surfaceContainerLowest = DarkerHeaderPurple,
    surfaceContainerLow = BasilPlumSunken,
    surfaceContainer = DarkerHeaderPurple,
    surfaceContainerHigh = BasilPlumCard,
    surfaceContainerHighest = BasilPlumCardHigh,
    inverseSurface = Color.White,
    inverseOnSurface = DeepPurple,
    outline = BasilHairline,
    outlineVariant = BasilPlumSunken,
    error = ErrorRed,
    onError = Color(0xFF5C1515),
    errorContainer = Color(0xFF7D2424),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color.Black,
)

@Composable
fun BazelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BasilColorScheme,
        typography = BazelTypography,
        content = content,
    )
}

/** Dark green text on SuccessGreen chips */
val BasilGreenDarkText = Color(0xFF0D3816)
