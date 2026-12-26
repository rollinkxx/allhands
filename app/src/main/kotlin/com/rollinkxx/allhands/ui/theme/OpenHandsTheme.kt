package com.rollinkxx.allhands.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val OpenHandsColorScheme = lightColorScheme()

@Composable
fun OpenHandsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OpenHandsColorScheme,
        content = content,
    )
}
