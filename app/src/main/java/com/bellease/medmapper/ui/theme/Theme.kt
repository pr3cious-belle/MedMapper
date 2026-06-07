package com.bellease.medmapper.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val Primary = Color(0xFF1D1F77)
val Secondary = Color(0xFF5BC0BC)
val Tertiary = Color(0xFFE5F7F5)

private val LightColorScheme = lightColorScheme(
    primary = Primary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0FF),
    secondary = Secondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4F5F3),
    tertiary = Tertiary,
    onTertiary = Primary,
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF1C1B1F),
    surfaceVariant = Tertiary,
    onSurfaceVariant = Color(0xFF2D2D3A),
    background = Color(0xFFF8F8FC),
    onBackground = Color(0xFF1C1B1F),
    outline = Color(0xFFCAC4D0),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFBEB8FF),
    onPrimary = Color(0xFF1D1F77),
    primaryContainer = Primary,
    secondary = Secondary,
    onSecondary = Color(0xFF003735),
    secondaryContainer = Color(0xFF00504D),
    tertiary = Color(0xFF1A3B39),
    onTertiary = Color(0xFFA8EAE6),
    surface = Color(0xFF1C1B1F),
    onSurface = Color(0xFFE6E1E5),
    surfaceVariant = Color(0xFF2A2A3C),
    onSurfaceVariant = Color(0xFFCAC4D0),
    background = Color(0xFF1C1B1F),
    onBackground = Color(0xFFE6E1E5),
    outline = Color(0xFF49454F),
)

@Composable
fun MedMapperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        @Suppress("DEPRECATION")
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
