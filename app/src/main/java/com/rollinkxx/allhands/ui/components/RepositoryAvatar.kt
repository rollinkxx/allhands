package com.rollinkxx.allhands.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rollinkxx.allhands.ui.theme.allHandsColors

/**
 * Circle avatar with repository initials. The text size is derived from the avatar size in pixels
 * rather than from the user font scale, so two initials never overflow the circle at 2.0 scale.
 */
@Composable
fun RepositoryAvatar(
    repository: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    labelOverride: String? = null,
    toneKey: String? = repository,
) {
    val colors = MaterialTheme.allHandsColors
    val tone = colors.avatarTones[AvatarModel.toneIndex(toneKey, colors.avatarTones.size)]
    val initials = labelOverride ?: AvatarModel.initials(repository)
    val fontSize = with(LocalDensity.current) { (size.toPx() * 0.34f).toSp() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tone.fill)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = tone.initials,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
