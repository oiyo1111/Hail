package com.aistra.hail.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.aistra.hail.utils.HTarget

private val lightScheme = lightColorScheme(
    primary = primaryLight,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = secondaryLight,
    onSecondary = onSecondaryLight,
    secondaryContainer = secondaryContainerLight,
    onSecondaryContainer = onSecondaryContainerLight,
    tertiary = tertiaryLight,
    onTertiary = onTertiaryLight,
    tertiaryContainer = tertiaryContainerLight,
    onTertiaryContainer = onTertiaryContainerLight,
    error = errorLight,
    onError = onErrorLight,
    errorContainer = errorContainerLight,
    onErrorContainer = onErrorContainerLight,
    background = backgroundLight,
    onBackground = onBackgroundLight,
    surface = surfaceLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = outlineLight,
    outlineVariant = outlineVariantLight,
    scrim = scrimLight,
    inverseSurface = inverseSurfaceLight,
    inverseOnSurface = inverseOnSurfaceLight,
    inversePrimary = inversePrimaryLight,
    surfaceDim = surfaceDimLight,
    surfaceBright = surfaceBrightLight,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainer = surfaceContainerLight,
    surfaceContainerHigh = surfaceContainerHighLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
)

private val darkScheme = darkColorScheme(
    primary = primaryDark,
    onPrimary = onPrimaryDark,
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = onPrimaryContainerDark,
    secondary = secondaryDark,
    onSecondary = onSecondaryDark,
    secondaryContainer = secondaryContainerDark,
    onSecondaryContainer = onSecondaryContainerDark,
    tertiary = tertiaryDark,
    onTertiary = onTertiaryDark,
    tertiaryContainer = tertiaryContainerDark,
    onTertiaryContainer = onTertiaryContainerDark,
    error = errorDark,
    onError = onErrorDark,
    errorContainer = errorContainerDark,
    onErrorContainer = onErrorContainerDark,
    background = backgroundDark,
    onBackground = onBackgroundDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineDark,
    outlineVariant = outlineVariantDark,
    scrim = scrimDark,
    inverseSurface = inverseSurfaceDark,
    inverseOnSurface = inverseOnSurfaceDark,
    inversePrimary = inversePrimaryDark,
    surfaceDim = surfaceDimDark,
    surfaceBright = surfaceBrightDark,
    surfaceContainerLowest = surfaceContainerLowestDark,
    surfaceContainerLow = surfaceContainerLowDark,
    surfaceContainer = surfaceContainerDark,
    surfaceContainerHigh = surfaceContainerHighDark,
    surfaceContainerHighest = surfaceContainerHighestDark,
)

@Composable
fun AppTheme(darkTheme: Boolean = isSystemInDarkTheme(), dynamicColor: Boolean = true, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val base = com.aistra.hail.app.ThemeCustomizer.getCustomBaseColor(ctx)
    val dark = if (com.aistra.hail.app.ThemeCustomizer.isWallpaperActive(ctx)) { val p = ctx.getSharedPreferences("hail_theme_prefs", android.content.Context.MODE_PRIVATE); !(p.getBoolean("wallpaper_light", false) && p.getInt("wallpaper_dim", 45) < 55) } else base?.let { androidx.core.graphics.ColorUtils.calculateLuminance(it) <= 0.5 } ?: darkTheme
    val dyn = dynamicColor && com.aistra.hail.app.ThemeCustomizer.isDynamicColorEnabled(ctx)
    val scheme = when { dyn && HTarget.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx); dark -> darkScheme; else -> lightScheme }
    val finalScheme = if (base != null) {
        val bg = androidx.compose.ui.graphics.Color(base); val sf = androidx.compose.ui.graphics.Color(com.aistra.hail.app.ThemeCustomizer.getSurfaceColor(ctx)); val hi = androidx.compose.ui.graphics.Color(com.aistra.hail.app.ThemeCustomizer.getElevatedSurfaceColor(ctx))
        scheme.copy(background = bg, surface = bg, surfaceContainerLowest = bg, surfaceContainerLow = sf, surfaceContainer = sf, surfaceContainerHigh = hi, surfaceContainerHighest = hi)
    } else scheme
    MaterialTheme(colorScheme = finalScheme, typography = AppTypography, content = content)
}