package com.rollinkxx.allhands.ui.components

/**
 * Repository avatar derivation: initials plus a tone slot. Pure functions so the same repository
 * always gets the same tone on every device and in every test.
 */
object AvatarModel {
    /** Stable hash; [String.hashCode] is specified but an explicit one keeps it obvious. */
    fun toneIndex(value: String?, paletteSize: Int): Int {
        if (paletteSize <= 0) return 0
        val seed = value?.trim().orEmpty()
        if (seed.isEmpty()) return 0
        var hash = 7
        for (char in seed) {
            hash = (hash * 31 + char.code) and 0x7fffffff
        }
        return hash % paletteSize
    }

    /** Up to two initials from the repository name, or "@" when there is no repository. */
    fun initials(repository: String?): String {
        val name = repository?.trim()?.substringAfterLast('/')?.substringBefore('?').orEmpty()
        val cleaned = name.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (cleaned.isEmpty()) return "@"
        val parts = cleaned.split('-', '_').filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 -> (parts[0].take(1) + parts[1].take(1)).uppercase()
            else -> cleaned.take(2).uppercase()
        }
    }
}
