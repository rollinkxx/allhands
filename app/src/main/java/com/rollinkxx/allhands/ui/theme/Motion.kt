package com.rollinkxx.allhands.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable

/**
 * One named motion from docs/design-ui.md section 5. Every entry is finite: no spec may repeat
 * forever, so a Compose test can always reach an idle state.
 */
@Immutable
data class MotionSpec(
    val name: String,
    val durationMillis: Int,
    val easing: Easing,
) {
    fun duration(animationsEnabled: Boolean): Int = if (animationsEnabled) durationMillis else 0
}

object MotionSpecs {
    /** Looping cues run at most this many cycles, then hold a static frame. */
    const val CYCLE_LIMIT = 3

    val emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    val screenEnter = MotionSpec("screen_enter", 180, emphasized)
    val screenExit = MotionSpec("screen_exit", 120, FastOutLinearInEasing)
    val messageEnter = MotionSpec("message_enter", 160, FastOutSlowInEasing)
    val sendState = MotionSpec("send_state", 150, FastOutSlowInEasing)
    val pressDown = MotionSpec("press_down", 90, LinearEasing)
    val pressUp = MotionSpec("press_up", 150, LinearEasing)
    val expandSize = MotionSpec("expand_size", 180, FastOutSlowInEasing)
    val expandChevron = MotionSpec("expand_chevron", 160, FastOutSlowInEasing)
    val workingPulse = MotionSpec("working_pulse", 700, LinearEasing)
    val skeletonPulse = MotionSpec("skeleton_pulse", 600, LinearEasing)
    val fabEnter = MotionSpec("fab_enter", 150, FastOutSlowInEasing)
    val statusCrossfade = MotionSpec("status_crossfade", 120, LinearEasing)

    val all: List<MotionSpec> = listOf(
        screenEnter,
        screenExit,
        messageEnter,
        sendState,
        pressDown,
        pressUp,
        expandSize,
        expandChevron,
        workingPulse,
        skeletonPulse,
        fabEnter,
        statusCrossfade,
    )

    fun <T> tweenOf(spec: MotionSpec, animationsEnabled: Boolean) =
        tween<T>(durationMillis = spec.duration(animationsEnabled), easing = spec.easing)

    fun fabEnterSpring() = spring<Float>(dampingRatio = 0.85f, stiffness = 700f)
}
