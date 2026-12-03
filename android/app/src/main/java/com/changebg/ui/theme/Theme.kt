package com.changebg.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = lightColorScheme(
    primary = Pink,
    onPrimary = Color.White,
    primaryContainer = PinkPale,
    onPrimaryContainer = PinkDeep,
    secondary = Mint,
    onSecondary = Color.White,
    secondaryContainer = MintPale,
    onSecondaryContainer = MintInk,
    tertiary = Lav,
    tertiaryContainer = LavPale,
    onTertiaryContainer = LavInk,
    background = Bg,
    onBackground = Ink,
    surface = Card,
    onSurface = Ink,
    surfaceVariant = PinkPale,
    onSurfaceVariant = Ink2,
    outline = PinkSoft,
    outlineVariant = Line,
    error = Color(0xFFE86A8A),
)

@Composable
fun CherryTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = CherryTypography, content = content)
}
