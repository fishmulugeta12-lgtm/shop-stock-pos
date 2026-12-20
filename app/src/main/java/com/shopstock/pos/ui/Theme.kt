package com.shopstock.pos.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeepTeal = Color(0xFF0F766E)
val DeepTealDark = Color(0xFF14B8A6)
val SoftMint = Color(0xFFCCFBF1)
val DarkTealContainer = Color(0xFF115E59)
val EmeraldGreen = Color(0xFF16A34A)
val AmberWarning = Color(0xFFD97706)
val AlertRed = Color(0xFFDC2626)

private val LightColors = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = SoftMint,
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFF0D9488),
    background = Color(0xFFF8FAFC),
    surface = Color.White
)

private val DarkColors = darkColorScheme(
    primary = DeepTealDark,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = SoftMint,
    secondary = Color(0xFF2DD4BF),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B)
)

@Composable
fun ShopStockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
