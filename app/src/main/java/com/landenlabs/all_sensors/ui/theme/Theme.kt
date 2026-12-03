package com.landenlabs.all_sensors.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.landenlabs.all_sensors.data.Contrast
import com.landenlabs.all_sensors.data.Metric
import com.landenlabs.all_sensors.data.Settings
import com.landenlabs.all_sensors.data.ThemeMode

/** Colours outside the Material scheme: one per sensor series, tile tints, chart line weight. */
@Immutable
data class SensorColors(
    val dark: Boolean,
    val highContrast: Boolean,
    val series: Map<Metric, Color>,
    val tiles: Map<Metric, Color>,
    val lineWidth: Dp,
    val dashed: Boolean,
    val rec: Color,
    val warnBg: Color,
    val onWarn: Color,
    /** Combined system × in-app text scale, so layouts can switch shape at large sizes. */
    val textScale: Float,
    /** Battery tile value: 40–60 % (yellow) and below 40 % (red), dark enough to read on the light tiles. */
    val battMid: Color = Color(0xFF8A6100),
    val battLow: Color = Color(0xFFB3261E),
) {
    fun of(m: Metric) = series.getValue(m)
}

private val darkSeries = mapOf(
    Metric.PRESSURE to Color(0xFFFFB74D), Metric.BATT_TEMP to Color(0xFFEF7A85), Metric.BATT_PCT to Color(0xFF81C784),
    Metric.LIGHT to Color(0xFFFFF176), Metric.SOUND to Color(0xFFC3A6FF), Metric.SPEED to Color(0xFF64B5F6),
    Metric.ELEVATION to Color(0xFF4DD0E1), Metric.SLOPE to Color(0xFFBCAAA4),
)
private val lightSeries = mapOf(
    Metric.PRESSURE to Color(0xFFB35C00), Metric.BATT_TEMP to Color(0xFFC2185B), Metric.BATT_PCT to Color(0xFF2E7D32),
    Metric.LIGHT to Color(0xFF8D6E00), Metric.SOUND to Color(0xFF6A3FC1), Metric.SPEED to Color(0xFF1565C0),
    Metric.ELEVATION to Color(0xFF00838F), Metric.SLOPE to Color(0xFF6D4C41),
)
private val hcDarkSeries = mapOf(
    Metric.PRESSURE to Color(0xFFFFE24D), Metric.BATT_TEMP to Color(0xFFFF8A80), Metric.BATT_PCT to Color(0xFF69F0AE),
    Metric.LIGHT to Color.White, Metric.SOUND to Color(0xFFEA80FC), Metric.SPEED to Color(0xFF80D8FF),
    Metric.ELEVATION to Color(0xFF84FFFF), Metric.SLOPE to Color(0xFFFFD180),
)
private val hcLightSeries = mapOf(
    Metric.PRESSURE to Color(0xFF00307F), Metric.BATT_TEMP to Color(0xFF8C0009), Metric.BATT_PCT to Color(0xFF005A00),
    Metric.LIGHT to Color(0xFF5A3D00), Metric.SOUND to Color(0xFF4A0080), Metric.SPEED to Color(0xFF003C8F),
    Metric.ELEVATION to Color(0xFF005662), Metric.SLOPE to Color(0xFF3E2723),
)
private val darkTiles = mapOf(
    Metric.PRESSURE to Color(0xFF3A2F1C), Metric.BATT_PCT to Color(0xFF213326), Metric.BATT_TEMP to Color(0xFF213326),
    Metric.LIGHT to Color(0xFF36341D), Metric.SOUND to Color(0xFF2D2440), Metric.SPEED to Color(0xFF1C2D3D),
    Metric.ELEVATION to Color(0xFF1C2D3D), Metric.SLOPE to Color(0xFF1C2D3D),
)
private val lightTiles = mapOf(
    Metric.PRESSURE to Color(0xFFFFE9CC), Metric.BATT_PCT to Color(0xFFD7F0E0), Metric.BATT_TEMP to Color(0xFFD7F0E0),
    Metric.LIGHT to Color(0xFFF4ECC8), Metric.SOUND to Color(0xFFEADFFF), Metric.SPEED to Color(0xFFD5E8F7),
    Metric.ELEVATION to Color(0xFFD5E8F7), Metric.SLOPE to Color(0xFFD5E8F7),
)

val LocalSensorColors = staticCompositionLocalOf {
    SensorColors(false, false, lightSeries, lightTiles, 2.dp, true, Color(0xFFC62828), Color(0xFFFFDAD6), Color(0xFF410002), 1f)
}

val Mono = FontFamily.Monospace

@Composable
fun SensorsTheme(s: Settings, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = when (s.theme) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val hc = s.contrast == Contrast.HIGH
    val scheme = remember(dark, hc, s.dynamicColor) {
        when {
            hc -> if (dark) DarkHighContrast else LightHighContrast
            s.dynamicColor && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            else -> if (dark) DarkBrand else LightBrand
        }
    }
    val base = LocalDensity.current
    val density = Density(base.density, base.fontScale * s.textScale)
    val colors = SensorColors(
        dark = dark, highContrast = hc,
        series = when { hc && dark -> hcDarkSeries; hc -> hcLightSeries; dark -> darkSeries; else -> lightSeries },
        tiles = if (hc) Metric.entries.associateWith { scheme.surface } else if (dark) darkTiles else lightTiles,
        lineWidth = if (hc || s.thickLines) 3.5.dp else 2.dp,
        dashed = s.dashedSeries || hc,
        rec = if (dark) Color(0xFFFF6E6E) else Color(0xFFC62828),
        warnBg = if (hc) (if (dark) Color(0xFFFF8A80) else Color(0xFF8C0009)) else if (dark) Color(0xFF4A2A1E) else Color(0xFFFFDAD6),
        onWarn = if (hc) (if (dark) Color.Black else Color.White) else if (dark) Color(0xFFFFB59E) else Color(0xFF410002),
        textScale = density.fontScale,
        battMid = when { hc && dark -> Color(0xFFFFEB3B); hc -> Color(0xFF5C4300); dark -> Color(0xFFFFD54F); else -> Color(0xFF8A6100) },
        battLow = when { hc && dark -> Color(0xFFFF8A80); hc -> Color(0xFF8C0009); dark -> Color(0xFFFF6E6E); else -> Color(0xFFB3261E) },
    )
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    CompositionLocalProvider(LocalSensorColors provides colors, LocalDensity provides density) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}
