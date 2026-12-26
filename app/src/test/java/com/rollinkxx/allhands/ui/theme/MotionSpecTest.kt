package com.rollinkxx.allhands.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the motion contract: nothing loops forever, every named motion is short, and the source
 * contains no infinite animation API. The source scan is a guard, not a style check: an infinite
 * transition makes Compose tests never idle and keeps drawing while the screen is open.
 */
class MotionSpecTest {

    @Test
    fun `every motion is finite and short`() {
        assertTrue("motion table is empty", MotionSpecs.all.isNotEmpty())
        MotionSpecs.all.forEach { spec ->
            assertTrue(
                "${spec.name} has an unexpected duration ${spec.durationMillis}",
                spec.durationMillis in 1..1_000,
            )
        }
    }

    @Test
    fun `disabling animations collapses every duration to zero`() {
        MotionSpecs.all.forEach { spec ->
            assertEquals(0, spec.duration(animationsEnabled = false))
        }
    }

    @Test
    fun `looping cues are capped at three cycles`() {
        assertEquals(3, MotionSpecs.CYCLE_LIMIT)
        // A cue may not run longer than its cycle budget, even at the slowest setting.
        val workingBudget = MotionSpecs.workingPulse.durationMillis * MotionSpecs.CYCLE_LIMIT
        val skeletonBudget = MotionSpecs.skeletonPulse.durationMillis * MotionSpecs.CYCLE_LIMIT
        assertTrue("working cue budget $workingBudget ms", workingBudget <= 2_500)
        assertTrue("skeleton cue budget $skeletonBudget ms", skeletonBudget <= 2_500)
    }

    @Test
    fun `source does not use infinite repetition`() {
        val roots = listOf(
            File("src/main/java/com/rollinkxx/allhands"),
            File("app/src/main/java/com/rollinkxx/allhands"),
        )
        val root = roots.firstOrNull { it.isDirectory }
            ?: error("main source tree not found from ${File(".").absolutePath}")
        val forbidden = listOf("rememberInfiniteTransition", "infiniteRepeatable")
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                val text = file.readText()
                forbidden.filter { text.contains(it) }.map { "${file.name}: $it" }
            }
            .toList()
        assertTrue("infinite animation API found: $offenders", offenders.isEmpty())
    }
}
