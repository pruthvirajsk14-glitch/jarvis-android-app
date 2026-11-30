package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val JarvisDarkColorScheme = darkColorScheme(
    primary = JarvisCyan,
    onPrimary = JarvisDeepBlack,
    primaryContainer = JarvisElectricBlue,
    onPrimaryContainer = JarvisTextPrimary,
    secondary = JarvisSkyAccent,
    onSecondary = JarvisDeepBlack,
    secondaryContainer = JarvisSurfaceElevated,
    onSecondaryContainer = JarvisTextPrimary,
    tertiary = JarvisEmerald,
    onTertiary = JarvisDeepBlack,
    background = JarvisDeepBlack,
    onBackground = JarvisTextPrimary,
    surface = JarvisMidnightNavy,
    onSurface = JarvisTextPrimary,
    surfaceVariant = JarvisSurfaceNavy,
    onSurfaceVariant = JarvisTextSecondary,
    outline = JarvisOutlineBlue,
    error = JarvisCrimson,
    onError = Color.White
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisDarkColorScheme,
        typography = JarvisTypography,
        content = content
    )
}
