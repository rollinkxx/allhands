package com.rollinkxx.allhands.ui.components

import com.rollinkxx.allhands.ui.theme.DarkAllHandsColors
import com.rollinkxx.allhands.ui.theme.LightAllHandsColors
import com.rollinkxx.allhands.ui.theme.Wcag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarPaletteTest {

    @Test
    fun `initials come from the repository name`() {
        assertEquals("AL", AvatarModel.initials("rollinkxx/allhands"))
        assertEquals("AB", AvatarModel.initials("owner/a-b"))
        assertEquals("AL", AvatarModel.initials("allhands"))
        assertEquals("@", AvatarModel.initials(null))
        assertEquals("@", AvatarModel.initials("   "))
        assertEquals("@", AvatarModel.initials("owner/"))
    }

    @Test
    fun `tone is stable for the same repository`() {
        val first = AvatarModel.toneIndex("rollinkxx/allhands", 8)
        val second = AvatarModel.toneIndex("rollinkxx/allhands", 8)
        assertEquals(first, second)
        assertTrue(first in 0..7)
    }

    @Test
    fun `different repositories can get different tones`() {
        val tones = (1..40).map { AvatarModel.toneIndex("repo-$it", 8) }.toSet()
        assertTrue("expected more than one tone, got $tones", tones.size > 1)
    }

    @Test
    fun `tone index never leaves the palette`() {
        assertEquals(0, AvatarModel.toneIndex("anything", 1))
        assertEquals(0, AvatarModel.toneIndex(null, 8))
        for (name in listOf("a", "b", "🦾", "owner/name-with-a-very-long-suffix", "")) {
            assertTrue(AvatarModel.toneIndex(name, 8) in 0..7)
        }
        assertNotEquals(-1, AvatarModel.toneIndex("a", 8))
    }

    @Test
    fun `palette tones keep initials readable`() {
        listOf(LightAllHandsColors, DarkAllHandsColors).forEach { colors ->
            colors.avatarTones.forEach { tone ->
                assertTrue(Wcag.contrastRatio(tone.initials, tone.fill) >= Wcag.TEXT_MIN_RATIO)
            }
        }
    }

    @Test
    fun `status tones never turn unknown into success`() {
        assertEquals(StatusTone.Running, StatusTones.toneFor("RUNNING"))
        assertEquals(StatusTone.Running, StatusTones.toneFor("running"))
        assertEquals(StatusTone.Error, StatusTones.toneFor("error"))
        assertEquals(StatusTone.Error, StatusTones.toneFor("stopped"))
        assertEquals(StatusTone.Pending, StatusTones.toneFor("starting"))
        assertEquals(StatusTone.Idle, StatusTones.toneFor("idle"))
        assertEquals(StatusTone.Idle, StatusTones.toneFor(null))
        assertEquals(StatusTone.Idle, StatusTones.toneFor("weird-new-status"))
    }
}
