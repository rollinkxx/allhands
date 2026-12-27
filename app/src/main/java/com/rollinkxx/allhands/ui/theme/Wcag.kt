package com.rollinkxx.allhands.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * WCAG 2.x contrast helpers. Pure Kotlin so the same formula runs in JVM unit tests and in the
 * design notes; the values in docs/design-ui.md come from this code.
 */
object Wcag {
    const val TEXT_MIN_RATIO = 4.5
    const val UI_MIN_RATIO = 3.0

    fun relativeLuminance(color: Color): Double {
        val r = channel(color.red.toDouble())
        val g = channel(color.green.toDouble())
        val b = channel(color.blue.toDouble())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val fg = relativeLuminance(opaque(foreground, background))
        val bg = relativeLuminance(opaque(background, background))
        val lighter = maxOf(fg, bg)
        val darker = minOf(fg, bg)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** Composites [foreground] over [background] the way the screen does, then drops alpha. */
    fun opaque(foreground: Color, background: Color): Color {
        val alpha = foreground.alpha
        if (alpha >= 1f) return foreground
        return background.blendOver(foreground, alpha)
    }

    /** [portion] of [top] over [bottom], used to document the assistant card token. */
    fun blend(top: Color, bottom: Color, portion: Float): Color = when {
        portion <= 0f -> bottom
        portion >= 1f -> top
        else -> bottom.blendOver(top, portion)
    }

    private fun Color.blendOver(top: Color, portion: Float): Color = Color(
        red = top.red * portion + red * (1f - portion),
        green = top.green * portion + green * (1f - portion),
        blue = top.blue * portion + blue * (1f - portion),
        alpha = 1f,
    )

    private fun channel(value: Double): Double =
        if (value <= 0.03928) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
}
