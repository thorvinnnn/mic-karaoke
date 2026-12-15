package com.karaoke.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = darkColorScheme(
    primary = Color(0xFFC9A8FF),
    onPrimary = Color(0xFF2B0A5E),
    primaryContainer = Color(0xFF4A2A8A),
    onPrimaryContainer = Color(0xFFEBDDFF),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF00382F),
    background = Color(0xFF0F0B1A),
    onBackground = Color(0xFFEDE7F6),
    surface = Color(0xFF181226),
    onSurface = Color(0xFFEDE7F6),
    surfaceVariant = Color(0xFF241B38),
    onSurfaceVariant = Color(0xFFC9BEDC),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0A0A),
    outline = Color(0xFF5B4F75),
)

@Composable
fun KaraokeTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = Scheme, content = content)

val Good = Color(0xFF4ADE80)
val Warn = Color(0xFFFBBF24)
val Idle = Color(0xFF9CA3AF)
