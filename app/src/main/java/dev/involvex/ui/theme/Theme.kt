package dev.involvex.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.involvex.data.local.ThemeMode

private val RepoPulseDarkScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = OnEmerald,
    primaryContainer = SignalEmeraldContainer,
    onPrimaryContainer = SignalEmerald,
    secondary = ElectricCyan,
    onSecondary = OnCyan,
    secondaryContainer = ElectricCyanContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = WarmAmber,
    onTertiary = OnAmber,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = WarmAmber,
    error = CoralRed,
    onError = OnCoral,
    errorContainer = CoralRedContainer,
    onErrorContainer = CoralRed,
    background = OledBlack,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianContainer,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianContainerLow,
    surfaceContainerHigh = ObsidianContainer,
    surfaceContainerHighest = ObsidianContainerHigh,
    outline = HairlineStrong,
    outlineVariant = HairlineBorder
)

private val RepoPulseLightScheme = lightColorScheme(
    primary = LightEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = LightCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = LightAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = LightCoral,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightContainer,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightContainer,
    surfaceContainerHigh = LightContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutline
)

val RepoPulseShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun RepoPulseTheme(
    themeMode: ThemeMode = ThemeMode.OLED_DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.OLED_DARK -> true
        ThemeMode.DYNAMIC -> systemDark
        ThemeMode.SYSTEM -> systemDark
    }
    val context = LocalContext.current
    val colorScheme = when {
        themeMode == ThemeMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> RepoPulseDarkScheme
        else -> RepoPulseLightScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = RepoPulseShapes,
        content = content
    )
}
