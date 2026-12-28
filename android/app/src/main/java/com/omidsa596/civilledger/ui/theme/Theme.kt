package com.omidsa596.civilledger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BrandNavy = Color(0xFF0F3D5E)
val BrandNavyDeep = Color(0xFF071E33)
val BrandAmber = Color(0xFFD97706)
val BrandAmberBright = Color(0xFFF59E0B)
val BrandEmerald = Color(0xFF0E7A5F)
val BrandCrimson = Color(0xFFB91C1C)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F3D5E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E7F5),
    onPrimaryContainer = Color(0xFF072338),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE7EEF5),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF67B4E8),
    onPrimary = Color(0xFF051C2E),
    primaryContainer = Color(0xFF123B5C),
    onPrimaryContainer = Color(0xFFD6ECFC),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF3A1E00),
    secondaryContainer = Color(0xFF543004),
    onSecondaryContainer = Color(0xFFFDE68A),
    background = Color(0xFF0A1220),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111C2D),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1B2940),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF5C1515),
    onErrorContainer = Color(0xFFFECACA)
)

@Composable
fun CivilLedgerTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
