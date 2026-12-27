package com.rollinkxx.allhands.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/** What a system back press should do in the current screen state. */
enum class BackDisposition { CLOSE_OVERLAY, NAVIGATE_BACK }

fun backDisposition(overlayOpen: Boolean): BackDisposition =
    if (overlayOpen) BackDisposition.CLOSE_OVERLAY else BackDisposition.NAVIGATE_BACK

/**
 * Screens install one of these at their route. A sheet or tab composed above the route adds its
 * own enabled handler, so the overlay closes before the route navigates.
 */
@Composable
fun AppBackHandler(
    overlayOpen: Boolean,
    onCloseOverlay: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    BackHandler {
        when (backDisposition(overlayOpen)) {
            BackDisposition.CLOSE_OVERLAY -> onCloseOverlay()
            BackDisposition.NAVIGATE_BACK -> onNavigateBack()
        }
    }
}
