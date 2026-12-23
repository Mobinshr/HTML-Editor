package com.mobin.html.editor

internal data class EditorCursorMetrics(
    val lineCount: Int,
    val cursorLine: Int,
    val cursorColumn: Int
)

/**
 * Indexes line starts once for a document revision. Cursor movement then uses
 * binary search instead of rescanning the entire document on every caret change.
 */
internal class EditorLineIndex(text: String) {
    private val lineStarts: IntArray

    init {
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
        lineStarts = starts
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
}

/** Compatibility helper retained for focused unit tests and callers outside Compose. */
internal fun calculateEditorCursorMetrics(text: String, cursorOffset: Int): EditorCursorMetrics =
    EditorLineIndex(text).metrics(cursorOffset, text.length)
