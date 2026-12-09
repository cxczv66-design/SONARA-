package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val SonaraDarkColorScheme = darkColorScheme(
    primary = SonaraElectricBlue,
    onPrimary = Color.White,
    primaryContainer = SonaraDeepCyan,
    onPrimaryContainer = Color.White,
    secondary = SonaraCrimson,
    onSecondary = Color.White,
    secondaryContainer = SonaraCrimsonWarm,
    onSecondaryContainer = Color.White,
    tertiary = SonaraCyanGlow,
    onTertiary = SonaraObsidian,
    background = SonaraObsidian,
    onBackground = SonaraTextPrimary,
    surface = SonaraObsidianDeep,
    onSurface = SonaraTextPrimary,
    surfaceVariant = Color(0xFF131B26),
    onSurfaceVariant = SonaraTextSecondary,
    outline = SonaraGlassBorder,
    outlineVariant = SonaraGlassSubtleBorder,
    error = SonaraDanger,
    onError = Color.White
)

private val SonaraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SonaraTheme(
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = SonaraDarkColorScheme,
            typography = sonaraTypography(isArabic),
            shapes = SonaraShapes,
            content = content
        )
    }
}
