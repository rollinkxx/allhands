package com.rollinkxx.allhands.ui.format

import java.util.Locale

/** Human-readable binary size with one decimal above bytes. Never uses a locale-specific comma. */
fun formatFileSize(bytes: Long): String {
    if (bytes < 0L) return "unknown"
    if (bytes < 1_024L) return "$bytes B"
    val kib = bytes / 1_024.0
    if (kib < 1_024.0) return String.format(Locale.US, "%.1f KiB", kib)
    val mib = kib / 1_024.0
    return String.format(Locale.US, "%.1f MiB", mib)
}
