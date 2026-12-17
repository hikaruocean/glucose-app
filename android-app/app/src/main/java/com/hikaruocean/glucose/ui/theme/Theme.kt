package com.hikaruocean.glucose.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Berry = Color(0xFFE45C98)
private val Lavender = Color(0xFFA78BFA)
private val Cream = Color(0xFFFFF8F3)
private val Ink = Color(0xFF4A2B33)
private val MutedInk = Color(0xFF9B7A85)
private val SoftBorder = Color(0xFFFFE0EB)

@Composable
fun GlucoseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Berry,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFD9E6),
            onPrimaryContainer = Ink,
            secondary = Lavender,
            onSecondary = Color.White,
            background = Cream,
            onBackground = Ink,
            surface = Color.White,
            onSurface = Ink,
            surfaceVariant = Color(0xFFFFF1F5),
            onSurfaceVariant = MutedInk,
            outline = SoftBorder,
            error = Color(0xFFD6455D),
        ),
        content = content,
    )
}