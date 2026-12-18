package com.structuratwin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SlateBg = Color(0xFF090D16)
val SlateSurface = Color(0xFF111827)
val SlateCard = Color(0xFF162033)
val CyanAccent = Color(0xFF38BDF8)
val TealAccent = Color(0xFF06B6D4)
val EmeraldOk = Color(0xFF22C55E)
val AmberWarn = Color(0xFFF59E0B)
val RoseDanger = Color(0xFFF43F5E)

private val DarkColors = darkColorScheme(
    primary = CyanAccent,
    onPrimary = Color(0xFF06131F),
    secondary = TealAccent,
    onSecondary = Color(0xFF041418),
    background = SlateBg,
    onBackground = Color(0xFFF1F5F9),
    surface = SlateSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = SlateCard,
    onSurfaceVariant = Color(0xFF94A3B8),
    error = RoseDanger,
    outline = Color(0xFF283548)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    background = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    error = Color(0xFFE11D48),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun StructuraTwinTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
