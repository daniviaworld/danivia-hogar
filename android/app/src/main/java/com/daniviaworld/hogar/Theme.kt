package com.daniviaworld.hogar

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ColAlta = Color(0xFFDC2626)
val ColMedia = Color(0xFFD97706)
val ColBaja = Color(0xFF2563EB)

fun colorPrio(p: Int): Color = when (p) {
    1 -> ColAlta
    3 -> ColBaja
    else -> ColMedia
}

fun nombrePrio(p: Int): String = when (p) {
    1 -> "Alta"
    3 -> "Baja"
    else -> "Media"
}

private val Claro = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCEFEA),
    onPrimaryContainer = Color(0xFF053B37),
    secondaryContainer = Color(0xFFD9F1EE),
    onSecondaryContainer = Color(0xFF053B37),
    background = Color(0xFFF6F8F8),
    onBackground = Color(0xFF16201F),
    surface = Color.White,
    onSurface = Color(0xFF16201F),
    surfaceVariant = Color(0xFFE8EEEE),
    onSurfaceVariant = Color(0xFF55615F),
    outline = Color(0xFFC3CCCB),
    error = ColAlta
)

private val Oscuro = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2B),
    primaryContainer = Color(0xFF0F4F49),
    onPrimaryContainer = Color(0xFFCCEFEA),
    secondaryContainer = Color(0xFF16403C),
    onSecondaryContainer = Color(0xFFCCEFEA),
    background = Color(0xFF0E1514),
    onBackground = Color(0xFFE4ECEB),
    surface = Color(0xFF172120),
    onSurface = Color(0xFFE4ECEB),
    surfaceVariant = Color(0xFF243230),
    onSurfaceVariant = Color(0xFF9FB0AE),
    outline = Color(0xFF3B4C4A),
    error = Color(0xFFF87171)
)

@Composable
fun HogarTheme(oscuro: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (oscuro) Oscuro else Claro, content = content)
}
