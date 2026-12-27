package com.rollinkxx.allhands.ui.format

/** Hard character limits for chat text. See docs/design-ui.md section 4.4. */
object ChatTextLimits {
    const val TOOL_BODY_CHARS = 2000
    const val COMPACT_LINE_CHARS = 200
    const val MESSAGE_PARAGRAPH_CHARS = 8000
    const val STEP_BODY_CLOSED_CHARS = 2000
    const val STEP_BODY_OPEN_CHARS = 8000
}

fun shouldShowDraftCounter(length: Int, maxLength: Int): Boolean =
    maxLength > 0 && length >= maxLength * 8 / 10

data class CutText(val text: String, val truncated: Boolean)

/**
 * Cuts on a character boundary (not only a line boundary) so a single 20k-character minified
 * string never reaches layout as one measure-heavy node.
 */
fun hardCut(text: String, limit: Int): CutText {
    if (limit <= 0) return CutText("", text.isNotEmpty())
    if (text.length <= limit) return CutText(text, false)
    val end = if (Character.isHighSurrogate(text[limit - 1])) limit - 1 else limit
    return CutText(text.substring(0, end.coerceAtLeast(1)) + "…", true)
}

/** Splits a very long message at newlines into paragraphs under [ChatTextLimits.MESSAGE_PARAGRAPH_CHARS]. */
fun splitLongParagraphs(text: String, limit: Int = ChatTextLimits.MESSAGE_PARAGRAPH_CHARS): List<String> {
    if (text.length <= limit) return listOf(text)
    val paragraphs = ArrayList<String>()
    val current = StringBuilder()
    for (line in text.lineSequence()) {
        if (current.length + line.length + 1 > limit && current.isNotEmpty()) {
            paragraphs += current.toString()
            current.clear()
        }
        if (line.length > limit) {
            var start = 0
            while (start < line.length) {
                val end = (start + limit).coerceAtMost(line.length)
                paragraphs += line.substring(start, end)
                start = end
            }
        } else {
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
    }
    if (current.isNotEmpty()) paragraphs += current.toString()
    return paragraphs
}
