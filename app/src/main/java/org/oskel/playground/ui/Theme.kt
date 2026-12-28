package org.oskel.playground.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * One palette, dark by design: a code editor is read in the dark, and the
 * engine page in `assets/www` uses the same colours so a debug session of the
 * page looks like the app.
 */
private val OskelColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF07101F),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF04140E),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE5E7EB),
    surface = Color(0xFF111A2E),
    onSurface = Color(0xFFE5E7EB),
    surfaceVariant = Color(0xFF16213A),
    onSurfaceVariant = Color(0xFF93A4C3),
    outline = Color(0xFF1F2B45),
    outlineVariant = Color(0xFF17233C),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF1B0A0A),
    errorContainer = Color(0xFF3B1414),
    onErrorContainer = Color(0xFFFFD9D9),
)

@Composable
fun OskelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = OskelColors, content = content)
}
