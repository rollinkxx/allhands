package com.rollinkxx.allhands.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reads the final token values and checks the WCAG contract from docs/design-ui.md. No hex value
 * is duplicated here: if a token changes, this test recomputes the ratio.
 */
class ColorContrastTest {

    private fun assertText(name: String, foreground: Color, background: Color) {
        val ratio = Wcag.contrastRatio(foreground, background)
        assertTrue(
            "%s contrast %.2f is below %.1f".format(name, ratio, Wcag.TEXT_MIN_RATIO),
            ratio >= Wcag.TEXT_MIN_RATIO,
        )
    }

    @Test
    fun `light theme text tokens reach AA on their own backgrounds`() {
        val p = LightPalette
        val c = LightAllHandsColors
        assertText("textPrimary/background", c.textPrimary, p.background)
        assertText("textPrimary/surface", c.textPrimary, p.surface)
        assertText("textPrimary/assistantCard", c.textPrimary, c.assistantCard)
        assertText("textSecondary/background", c.textSecondary, p.background)
        assertText("textSecondary/assistantCard", c.textSecondary, c.assistantCard)
        assertText("textSecondary/toolRail", c.textSecondary, c.toolRail)
        assertText("textPrimary/toolRail", c.textPrimary, c.toolRail)
        assertText("onUserBubble/userBubble", c.onUserBubble, c.userBubble)
        assertText("primary/background", p.primary, p.background)
        assertText("onPrimary/primary", p.onPrimary, p.primary)
        assertText("error/background", p.error, p.background)
        assertText("onError/error", p.onError, p.error)
    }

    @Test
    fun `dark theme text tokens reach AA on their own backgrounds`() {
        val p = DarkPalette
        val c = DarkAllHandsColors
        assertText("textPrimary/background", c.textPrimary, p.background)
        assertText("textPrimary/surface", c.textPrimary, p.surface)
        assertText("textPrimary/assistantCard", c.textPrimary, c.assistantCard)
        assertText("textSecondary/background", c.textSecondary, p.background)
        assertText("textSecondary/assistantCard", c.textSecondary, c.assistantCard)
        assertText("textSecondary/toolRail", c.textSecondary, c.toolRail)
        assertText("textPrimary/toolRail", c.textPrimary, c.toolRail)
        assertText("onUserBubble/userBubble", c.onUserBubble, c.userBubble)
        assertText("primary/background", p.primary, p.background)
        assertText("onPrimary/primary", p.onPrimary, p.primary)
        assertText("error/background", p.error, p.background)
        assertText("onError/error", p.onError, p.error)
    }

    @Test
    fun `status chip pairs reach AA in both themes`() {
        listOf(LightAllHandsColors, DarkAllHandsColors).forEach { c ->
            assertText("running", c.statusRunningFg, c.statusRunningBg)
            assertText("idle", c.statusIdleFg, c.statusIdleBg)
            assertText("error", c.statusErrorFg, c.statusErrorBg)
            assertText("pending", c.statusPendingFg, c.statusPendingBg)
        }
    }

    @Test
    fun `control boundaries reach three to one`() {
        listOf(
            LightAllHandsColors to LightPalette.background,
            DarkAllHandsColors to DarkPalette.background,
        ).forEach { (c, background) ->
            val ratio = Wcag.contrastRatio(c.outlineStrong, background)
            assertTrue("outlineStrong %.2f < 3.0".format(ratio), ratio >= Wcag.UI_MIN_RATIO)
        }
    }

    @Test
    fun `assistant card is sixty percent surface variant over background`() {
        listOf(
            Triple(LightAllHandsColors, LightPalette.surfaceVariant, LightPalette.background),
            Triple(DarkAllHandsColors, DarkPalette.surfaceVariant, DarkPalette.background),
        ).forEach { (colors, variant, background) ->
            val expected = Wcag.blend(variant, background, 0.6f)
            val actual = colors.assistantCard
            assertTrue(
                "assistantCard %s is not the 60%% blend %s".format(actual, expected),
                abs(expected.red - actual.red) < 0.02f &&
                    abs(expected.green - actual.green) < 0.02f &&
                    abs(expected.blue - actual.blue) < 0.02f,
            )
        }
    }

    @Test
    fun `avatar initials reach AA on their fill in both themes`() {
        listOf(LightAllHandsColors, DarkAllHandsColors).forEach { colors ->
            assertTrue("expected at least one avatar tone", colors.avatarTones.isNotEmpty())
            colors.avatarTones.forEach { tone ->
                val ratio = Wcag.contrastRatio(tone.initials, tone.fill)
                assertTrue("avatar contrast %.2f < 4.5".format(ratio), ratio >= Wcag.TEXT_MIN_RATIO)
            }
        }
    }

    @Test
    fun `text on coloured chrome stays readable in dark mode`() {
        val c = DarkAllHandsColors
        assertText("textSecondary/surface", c.textSecondary, DarkPalette.surface)
        assertText("textPrimary/surface", c.textPrimary, DarkPalette.surface)
    }
}
