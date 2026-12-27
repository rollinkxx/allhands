package com.rollinkxx.allhands.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private val LightColorScheme = lightColorScheme(
    primary = LightPalette.primary,
    onPrimary = LightPalette.onPrimary,
    primaryContainer = LightPalette.userBubble,
    onPrimaryContainer = LightPalette.onUserBubble,
    secondary = LightPalette.textSecondary,
    onSecondary = LightPalette.surface,
    secondaryContainer = LightPalette.surfaceVariant,
    onSecondaryContainer = LightPalette.textPrimary,
    tertiary = LightPalette.toolRailAccent,
    onTertiary = LightPalette.onPrimary,
    tertiaryContainer = LightPalette.toolRail,
    onTertiaryContainer = LightPalette.textPrimary,
    background = LightPalette.background,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceVariant,
    onSurfaceVariant = LightPalette.textSecondary,
    surfaceContainer = LightPalette.assistantCard,
    surfaceContainerHigh = LightPalette.surfaceVariant,
    outline = LightPalette.outline,
    outlineVariant = LightPalette.outline,
    error = LightPalette.error,
    onError = LightPalette.onError,
    errorContainer = LightPalette.statusErrorBg,
    onErrorContainer = LightPalette.statusErrorFg,
    scrim = Color(0x99000000),
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPalette.primary,
    onPrimary = DarkPalette.onPrimary,
    primaryContainer = DarkPalette.userBubble,
    onPrimaryContainer = DarkPalette.onUserBubble,
    secondary = DarkPalette.textSecondary,
    onSecondary = DarkPalette.surface,
    secondaryContainer = DarkPalette.surfaceVariant,
    onSecondaryContainer = DarkPalette.textPrimary,
    tertiary = DarkPalette.toolRailAccent,
    onTertiary = DarkPalette.onPrimary,
    tertiaryContainer = DarkPalette.toolRail,
    onTertiaryContainer = DarkPalette.textPrimary,
    background = DarkPalette.background,
    onBackground = DarkPalette.textPrimary,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.textPrimary,
    surfaceVariant = DarkPalette.surfaceVariant,
    onSurfaceVariant = DarkPalette.textSecondary,
    surfaceContainer = DarkPalette.assistantCard,
    surfaceContainerHigh = DarkPalette.surfaceVariant,
    outline = DarkPalette.outline,
    outlineVariant = DarkPalette.outline,
    error = DarkPalette.error,
    onError = DarkPalette.onError,
    errorContainer = DarkPalette.statusErrorBg,
    onErrorContainer = DarkPalette.statusErrorFg,
    scrim = Color(0xCC000000),
)

val LocalAllHandsColors = staticCompositionLocalOf { LightAllHandsColors }

/**
 * Second gate for motion. The system "remove animations" setting turns finite Compose
 * animations off by itself, but it is read here as well so looping cues can fall back to a
 * static frame instead of spinning.
 */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/** `true` unless the device asks for reduced motion. */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(animatorsEnabled()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) enabled = animatorsEnabled()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return enabled
}

private fun animatorsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

@Composable
fun AllHandsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    animationsEnabled: Boolean = rememberAnimationsEnabled(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkAllHandsColors else LightAllHandsColors
    CompositionLocalProvider(
        LocalAllHandsColors provides colors,
        LocalAnimationsEnabled provides animationsEnabled,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = AllHandsTypography,
            content = content,
        )
    }
}

/** Extra tokens that Material 3 has no slot for. */
val MaterialTheme.allHandsColors: AllHandsColors
    @Composable get() = LocalAllHandsColors.current
