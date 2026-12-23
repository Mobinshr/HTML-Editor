package com.mobin.html.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeEditorMetricsTest {
    @Test
    fun incrementalIndexTracksInsertedAndRemovedNewLines() {
        val index = EditorLineIndex("a\nb")

        index.update("a\nx\nb", oldSelectionStart = 2, oldSelectionEnd = 2, newCaret = 4)
        assertEquals(3, index.metrics(4, 5).lineCount)
        assertEquals(3, index.metrics(4, 5).cursorLine)
        assertEquals(1, index.metrics(4, 5).cursorColumn)

        index.update("a\nxb", oldSelectionStart = 4, oldSelectionEnd = 4, newCaret = 3)
        assertEquals(2, index.metrics(3, 4).lineCount)
        assertEquals(2, index.metrics(3, 4).cursorLine)
        assertEquals(2, index.metrics(3, 4).cursorColumn)
    }

    @Test
    fun sameLengthReplacementRebuildsTheLineIndex() {
        val index = EditorLineIndex("abc")
        index.update("a\nb", oldSelectionStart = 1, oldSelectionEnd = 2, newCaret = 2)

        assertEquals(2, index.metrics(2, 3).lineCount)
        assertEquals(2, index.metrics(2, 3).cursorLine)
    }
}
