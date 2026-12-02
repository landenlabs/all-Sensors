package com.landenlabs.all_sensors.ui.theme

// Palettes copied from all-DevPages (teal brand + WCAG AAA high contrast) so the two apps match.
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal val LightBrand = lightColorScheme(
    primary = Color(0xFF0E6B60), onPrimary = Color.White,
    primaryContainer = Color(0xFFB9E5DD), onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A635F), secondaryContainer = Color(0xFFCDE8E2), onSecondaryContainer = Color(0xFF06201C),
    tertiary = Color(0xFF46617A), tertiaryContainer = Color(0xFFCDE5FF), onTertiaryContainer = Color(0xFF001D32),
    background = Color(0xFFF6FAF9), onBackground = Color(0xFF172322),
    surface = Color(0xFFF6FAF9), onSurface = Color(0xFF172322),
    surfaceVariant = Color(0xFFDAE5E2), onSurfaceVariant = Color(0xFF3F4947),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F5F4),
    surfaceContainer = Color(0xFFEAF0EE), surfaceContainerHigh = Color(0xFFE4EAE9), surfaceContainerHighest = Color(0xFFDEE4E3),
    outline = Color(0xFF6F7977), outlineVariant = Color(0xFFBEC9C6),
)
internal val DarkBrand = darkColorScheme(
    primary = Color(0xFF84D5C7), onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047), onPrimaryContainer = Color(0xFFA0F2E3),
    secondary = Color(0xFFB1CCC6), secondaryContainer = Color(0xFF334B47), onSecondaryContainer = Color(0xFFCDE8E2),
    tertiary = Color(0xFFADCAE6), tertiaryContainer = Color(0xFF2E4961), onTertiaryContainer = Color(0xFFCDE5FF),
    background = Color(0xFF0F1514), onBackground = Color(0xFFDDE4E2),
    surface = Color(0xFF0F1514), onSurface = Color(0xFFDDE4E2),
    surfaceVariant = Color(0xFF3F4947), onSurfaceVariant = Color(0xFFBEC9C6),
    surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF171D1C),
    surfaceContainer = Color(0xFF1B2120), surfaceContainerHigh = Color(0xFF252B2A), surfaceContainerHighest = Color(0xFF303635),
    outline = Color(0xFF889391), outlineVariant = Color(0xFF3F4947),
)

// ---- High contrast palettes (targets 7:1 for text) --------------------------------------------

internal val LightHighContrast = lightColorScheme(
    primary = Color(0xFF00307F), onPrimary = Color.White,
    primaryContainer = Color(0xFF00307F), onPrimaryContainer = Color.White,
    secondary = Color(0xFF1A1A1A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0DCFF), onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF5A1A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0B2), onTertiaryContainer = Color.Black,
    error = Color(0xFF8C0009), onError = Color.White, errorContainer = Color(0xFF8C0009), onErrorContainer = Color.White,
    // Light grey page so white cards have visible edges.
    background = Color(0xFFE6E6E6), onBackground = Color.Black,
    surface = Color(0xFFE6E6E6), onSurface = Color.Black,
    surfaceVariant = Color(0xFFDADADA), onSurfaceVariant = Color(0xFF1A1A1A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F5),
    surfaceContainer = Color(0xFFF0F0F0), surfaceContainerHigh = Color(0xFFDCDCDC), surfaceContainerHighest = Color(0xFFD0D0D0),
    outline = Color(0xFF000000), outlineVariant = Color(0xFF4D4D4D),
    inverseSurface = Color.Black, inverseOnSurface = Color.White, inversePrimary = Color(0xFFFFE24D),
)
internal val DarkHighContrast = darkColorScheme(
    primary = Color(0xFFFFE24D), onPrimary = Color.Black,
    primaryContainer = Color(0xFFFFE24D), onPrimaryContainer = Color.Black,
    secondary = Color(0xFFF2F2F2), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF3D3D3D), onSecondaryContainer = Color.White,
    tertiary = Color(0xFF8CE9FF), onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF003747), onTertiaryContainer = Color.White,
    error = Color(0xFFFFB4AB), onError = Color.Black, errorContainer = Color(0xFFFFB4AB), onErrorContainer = Color.Black,
    background = Color.Black, onBackground = Color.White,
    surface = Color.Black, onSurface = Color.White,
    surfaceVariant = Color(0xFF262626), onSurfaceVariant = Color(0xFFF0F0F0),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF121212),
    surfaceContainer = Color(0xFF202020), surfaceContainerHigh = Color(0xFF2C2C2C), surfaceContainerHighest = Color(0xFF383838),
    outline = Color.White, outlineVariant = Color(0xFFB3B3B3),
    inverseSurface = Color.White, inverseOnSurface = Color.Black, inversePrimary = Color(0xFF00307F),
)
