package com.thekaveman.myshifts.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Pallet Shifts colors: navy as the main color, brand red as the accent, cool neutrals.
 * Fixed rather than wallpaper-based (dynamic color), so the app matches its logo and intro.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF1B2F5E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE3F5),
    onPrimaryContainer = Color(0xFF0E1B3D),
    secondary = Color(0xFFC62F3A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD7),
    onSecondaryContainer = Color(0xFF410007),
    tertiary = Color(0xFF7A5430),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDBE),
    onTertiaryContainer = Color(0xFF2B1700),
    background = Color(0xFFF7F8FB),
    onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFF7F8FB),
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFE1E4EC),
    onSurfaceVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F3F8),
    surfaceContainer = Color(0xFFECEEF4),
    surfaceContainerHigh = Color(0xFFE6E8EF),
    surfaceContainerHighest = Color(0xFFE0E3EA),
    surfaceBright = Color(0xFFF7F8FB),
    surfaceDim = Color(0xFFD8DAE2),
    // Popups (the snackbar after a sync): brand navy, not Material's default purple-gray.
    inverseSurface = Color(0xFF1B2F5E),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFFB3C5FF),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB3C5FF),
    onPrimary = Color(0xFF0E2A61),
    primaryContainer = Color(0xFF24427F),
    onPrimaryContainer = Color(0xFFDCE3F5),
    // True brand red in dark mode too (a pastel would read as pink). Used only for large things:
    // the calendar button, today's date, holiday flags and shift bars. White on it is 5.3:1.
    secondary = Color(0xFFC62F3A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF8F1B26),
    onSecondaryContainer = Color(0xFFFFDAD7),
    tertiary = Color(0xFFEBBE8F),
    onTertiary = Color(0xFF452B0A),
    tertiaryContainer = Color(0xFF5F4120),
    onTertiaryContainer = Color(0xFFFFDDBE),
    background = Color(0xFF111319),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111319),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191B21),
    surfaceContainer = Color(0xFF1D1F25),
    surfaceContainerHigh = Color(0xFF282A30),
    surfaceContainerHighest = Color(0xFF33353B),
    surfaceBright = Color(0xFF37393F),
    surfaceDim = Color(0xFF111319),
    // Popups stay navy in dark mode too (the default is a pale pinkish gray that clashes).
    inverseSurface = Color(0xFF24427F),
    inverseOnSurface = Color(0xFFDCE3F5),
    inversePrimary = Color(0xFFB3C5FF),
    outline = Color(0xFF8F909A),
    outlineVariant = Color(0xFF44474F),
)

@Composable
fun PalletShiftsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
