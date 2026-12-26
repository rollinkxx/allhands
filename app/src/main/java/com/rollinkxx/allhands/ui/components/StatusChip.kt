package com.rollinkxx.allhands.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.repeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rollinkxx.allhands.ui.theme.LocalAnimationsEnabled
import com.rollinkxx.allhands.ui.theme.MotionSpecs
import com.rollinkxx.allhands.ui.theme.allHandsColors

@Composable
fun StatusChip(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    val enabled = LocalAnimationsEnabled.current
    val target = statusColors(tone)
    val background by animateColorAsState(
        targetValue = target.first,
        animationSpec = MotionSpecs.tweenOf(MotionSpecs.statusCrossfade, enabled),
        label = "chip-background",
    )
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = target.second,
        maxLines = 2,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * Liveness dot. It pulses at most [MotionSpecs.CYCLE_LIMIT] times and then holds still, so the
 * screen always reaches idle and a decorative loop never drains the battery. The dot is never
 * the only signal: callers always render a text label next to it.
 */
@Composable
fun ActivityDot(
    working: Boolean,
    modifier: Modifier = Modifier,
    size: Int = 8,
) {
    val enabled = LocalAnimationsEnabled.current
    val colors = MaterialTheme.allHandsColors
    val fill = if (working) colors.statusRunningFg else colors.textSecondary
    val pulse = remember(working, enabled) { Animatable(if (working && enabled) 0.45f else 1f) }

    LaunchedEffect(working, enabled) {
        if (!working || !enabled) {
            pulse.snapTo(1f)
            return@LaunchedEffect
        }
        pulse.snapTo(0.45f)
        pulse.animateTo(
            targetValue = 1f,
            animationSpec = repeatable(
                iterations = MotionSpecs.CYCLE_LIMIT,
                animation = tween(
                    durationMillis = MotionSpecs.workingPulse.durationMillis,
                    easing = MotionSpecs.workingPulse.easing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
        )
        pulse.snapTo(1f)
    }

    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(fill.copy(alpha = pulse.value)),
    )
}

@Composable
private fun statusColors(tone: StatusTone): Pair<Color, Color> {
    val colors = MaterialTheme.allHandsColors
    return when (tone) {
        StatusTone.Running -> colors.statusRunningBg to colors.statusRunningFg
        StatusTone.Idle -> colors.statusIdleBg to colors.statusIdleFg
        StatusTone.Error -> colors.statusErrorBg to colors.statusErrorFg
        StatusTone.Pending -> colors.statusPendingBg to colors.statusPendingFg
    }
}
