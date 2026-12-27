package com.rollinkxx.allhands.ui.conversation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Picks one bottom inset source. Scaffold already includes the input bar height, so adding the
 * IME or navigation inset on top would double-pad the list.
 */
internal fun inputBarPadding(
    scaffoldBottom: Dp,
    imeBottom: Dp,
    navigationBottom: Dp,
): PaddingValues {
    val bottom = when {
        scaffoldBottom > 0.dp -> scaffoldBottom
        imeBottom > 0.dp -> imeBottom
        else -> navigationBottom
    }
    return PaddingValues(bottom = bottom)
}
