package com.rollinkxx.allhands.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** One avatar tone: circle fill plus the initials color that sits on it. */
@Immutable
data class AvatarTone(val fill: Color, val initials: Color)

/**
 * Tokens that Material 3 has no slot for. Values are solid colors, so the contrast test reads
 * exactly what the user sees.
 */
@Immutable
data class AllHandsColors(
    val assistantCard: Color,
    val userBubble: Color,
    val onUserBubble: Color,
    val toolRail: Color,
    val toolRailAccent: Color,
    val toolRailBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val outlineStrong: Color,
    val statusRunningBg: Color,
    val statusRunningFg: Color,
    val statusIdleBg: Color,
    val statusIdleFg: Color,
    val statusErrorBg: Color,
    val statusErrorFg: Color,
    val statusPendingBg: Color,
    val statusPendingFg: Color,
    val avatarTones: List<AvatarTone>,
)

internal object LightPalette {
    val background = Color(0xFFFBFAF8)
    val surface = Color(0xFFFFFFFF)
    val surfaceVariant = Color(0xFFEDEBE5)
    val assistantCard = Color(0xFFF3F1ED)
    val userBubble = Color(0xFFE8EDFB)
    val onUserBubble = Color(0xFF16161A)
    val textPrimary = Color(0xFF16161A)
    val textSecondary = Color(0xFF5C5B57)
    val primary = Color(0xFF1F5AE0)
    val onPrimary = Color(0xFFFFFFFF)
    val toolRail = Color(0xFFF3F1EC)
    val toolRailAccent = Color(0xFF1F5AE0)
    val toolRailBorder = Color(0xFFD8D4CC)
    val outline = Color(0xFFD8D4CC)
    val outlineStrong = Color(0xFF7A756C)
    val error = Color(0xFFB3261E)
    val onError = Color(0xFFFFFFFF)
    val statusRunningBg = Color(0xFFE3F3EC)
    val statusRunningFg = Color(0xFF12664F)
    val statusIdleBg = Color(0xFFEFEDE8)
    val statusIdleFg = Color(0xFF4A463F)
    val statusErrorBg = Color(0xFFFBE9E7)
    val statusErrorFg = Color(0xFF8C1D18)
    val statusPendingBg = Color(0xFFFFF1D6)
    val statusPendingFg = Color(0xFF6B4600)

    val avatarTones = listOf(
        AvatarTone(Color(0xFFDCE6FF), Color(0xFF16357D)),
        AvatarTone(Color(0xFFE4F3E7), Color(0xFF14532D)),
        AvatarTone(Color(0xFFFDE7DC), Color(0xFF7A2E12)),
        AvatarTone(Color(0xFFF3E4FA), Color(0xFF5B2172)),
        AvatarTone(Color(0xFFFFF3D1), Color(0xFF6B4600)),
        AvatarTone(Color(0xFFDDF1F4), Color(0xFF0E4B55)),
        AvatarTone(Color(0xFFF8E1E7), Color(0xFF7A1F35)),
        AvatarTone(Color(0xFFEAE6DE), Color(0xFF3F3A31)),
    )
}

internal object DarkPalette {
    val background = Color(0xFF101012)
    val surface = Color(0xFF17171A)
    val surfaceVariant = Color(0xFF202024)
    val assistantCard = Color(0xFF1A1A1D)
    val userBubble = Color(0xFF1E2A47)
    val onUserBubble = Color(0xFFE8EDFB)
    val textPrimary = Color(0xFFF2F1EE)
    val textSecondary = Color(0xFFA8A6A1)
    val primary = Color(0xFF8FB0FF)
    val onPrimary = Color(0xFF101012)
    val toolRail = Color(0xFF191A1D)
    val toolRailAccent = Color(0xFF8FB0FF)
    val toolRailBorder = Color(0xFF33333A)
    val outline = Color(0xFF33333A)
    val outlineStrong = Color(0xFF6E6B73)
    val error = Color(0xFFF2B8B5)
    val onError = Color(0xFF601410)
    val statusRunningBg = Color(0xFF12312A)
    val statusRunningFg = Color(0xFF7FE0BE)
    val statusIdleBg = Color(0xFF24242A)
    val statusIdleFg = Color(0xFFC9C6C0)
    val statusErrorBg = Color(0xFF3A1B1A)
    val statusErrorFg = Color(0xFFF2B8B5)
    val statusPendingBg = Color(0xFF33290F)
    val statusPendingFg = Color(0xFFF2D79A)

    val avatarTones = listOf(
        AvatarTone(Color(0xFF23335C), Color(0xFFC9D8FF)),
        AvatarTone(Color(0xFF1D3A28), Color(0xFFB7E4C7)),
        AvatarTone(Color(0xFF43241A), Color(0xFFFFC9B0)),
        AvatarTone(Color(0xFF3A2347), Color(0xFFE9C7FF)),
        AvatarTone(Color(0xFF3C2F13), Color(0xFFF2D79A)),
        AvatarTone(Color(0xFF123038), Color(0xFFB4E3EC)),
        AvatarTone(Color(0xFF3D1F28), Color(0xFFFFC2D1)),
        AvatarTone(Color(0xFF302C25), Color(0xFFDCD5C7)),
    )
}

internal val LightAllHandsColors = AllHandsColors(
    assistantCard = LightPalette.assistantCard,
    userBubble = LightPalette.userBubble,
    onUserBubble = LightPalette.onUserBubble,
    toolRail = LightPalette.toolRail,
    toolRailAccent = LightPalette.toolRailAccent,
    toolRailBorder = LightPalette.toolRailBorder,
    textPrimary = LightPalette.textPrimary,
    textSecondary = LightPalette.textSecondary,
    outlineStrong = LightPalette.outlineStrong,
    statusRunningBg = LightPalette.statusRunningBg,
    statusRunningFg = LightPalette.statusRunningFg,
    statusIdleBg = LightPalette.statusIdleBg,
    statusIdleFg = LightPalette.statusIdleFg,
    statusErrorBg = LightPalette.statusErrorBg,
    statusErrorFg = LightPalette.statusErrorFg,
    statusPendingBg = LightPalette.statusPendingBg,
    statusPendingFg = LightPalette.statusPendingFg,
    avatarTones = LightPalette.avatarTones,
)

internal val DarkAllHandsColors = AllHandsColors(
    assistantCard = DarkPalette.assistantCard,
    userBubble = DarkPalette.userBubble,
    onUserBubble = DarkPalette.onUserBubble,
    toolRail = DarkPalette.toolRail,
    toolRailAccent = DarkPalette.toolRailAccent,
    toolRailBorder = DarkPalette.toolRailBorder,
    textPrimary = DarkPalette.textPrimary,
    textSecondary = DarkPalette.textSecondary,
    outlineStrong = DarkPalette.outlineStrong,
    statusRunningBg = DarkPalette.statusRunningBg,
    statusRunningFg = DarkPalette.statusRunningFg,
    statusIdleBg = DarkPalette.statusIdleBg,
    statusIdleFg = DarkPalette.statusIdleFg,
    statusErrorBg = DarkPalette.statusErrorBg,
    statusErrorFg = DarkPalette.statusErrorFg,
    statusPendingBg = DarkPalette.statusPendingBg,
    statusPendingFg = DarkPalette.statusPendingFg,
    avatarTones = DarkPalette.avatarTones,
)
