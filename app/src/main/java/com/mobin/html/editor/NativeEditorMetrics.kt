package com.mobin.html.editor

internal data class EditorCursorMetrics(
    val lineCount: Int,
    val cursorLine: Int,
    val cursorColumn: Int
)

/**
 * Maintains line starts incrementally for ordinary insertions and deletions.
 * Cursor movement uses binary search, so it does not scan the document.
 * Multi-range replacements rebuild the index once as a safe fallback.
 */
internal class EditorLineIndex(initialText: String) {
    private var indexedLength: Int = initialText.length
    private var lineStarts: IntArray = buildLineStarts(initialText)
    var revision: Long = 0L
        private set

    fun rebuild(text: String) {
        indexedLength = text.length
        lineStarts = buildLineStarts(text)
        revision++
    }

    fun update(
        newText: String,
        oldSelectionStart: Int,
        oldSelectionEnd: Int,
        newCaret: Int
    ) {
        if (newText.length == indexedLength && lineStartsContentMatches(newText)) return

        val delta = newText.length - indexedLength
        if (oldSelectionStart != oldSelectionEnd || delta == 0) {
            rebuild(newText)
            return
        }

        val oldCaret = oldSelectionStart.coerceIn(0, indexedLength)
        val start = if (delta > 0) oldCaret else minOf(oldCaret, newCaret.coerceAtLeast(0))
        val removedLength = if (delta < 0) -delta else 0
        val end = start + removedLength
        if (start > indexedLength || end > indexedLength || start > newText.length ||
            (delta > 0 && start + delta > newText.length)
        ) {
            rebuild(newText)
            return
        }

        val inserted = if (delta > 0) newText.substring(start, start + delta) else ""
        val updated = ArrayList<Int>(lineStarts.size + inserted.count { it == '\n' })
        for (lineStart in lineStarts) {
            when {
                lineStart <= start -> updated += lineStart
                lineStart <= end -> Unit
                else -> updated += lineStart + delta
            }
        }
        inserted.forEachIndexed { index, character ->
            if (character == '\n') updated += start + index + 1
        }
        updated.sort()
        lineStarts = updated.distinct().toIntArray()
        indexedLength = newText.length
        revision++
    }

    fun metrics(cursorOffset: Int, textLength: Int): EditorCursorMetrics {
        val cursor = cursorOffset.coerceIn(0, textLength)
        var low = 0
        var high = lineStarts.lastIndex
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (lineStarts[middle] <= cursor) {
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        val lineIndex = high.coerceAtLeast(0)
        return EditorCursorMetrics(
            lineCount = lineStarts.size,
            cursorLine = lineIndex + 1,
            cursorColumn = cursor - lineStarts[lineIndex] + 1
        )
    }

    private fun lineStartsContentMatches(text: String): Boolean {
        // The text length alone cannot detect same-length replacements. The editor
        // explicitly calls rebuild for those operations, so unchanged-length updates
        // are considered identical only when they are not reported as content edits.
        return false
    }

    private companion object {
        fun buildLineStarts(text: String): IntArray {
            var count = 1
            for (character in text) if (character == '\n') count++
            val starts = IntArray(count)
            var line = 1
            for (index in text.indices) {
                if (text[index] == '\n') {
                    starts[line] = index + 1
                    line++
                }
            }
            return starts
        }
    }
}

/** Compatibility helper retained for focused unit tests and callers outside Compose. */
internal fun calculateEditorCursorMetrics(text: String, cursorOffset: Int): EditorCursorMetrics =
    EditorLineIndex(text).metrics(cursorOffset, text.length)
