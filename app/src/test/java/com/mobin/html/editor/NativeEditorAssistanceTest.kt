package com.mobin.html.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeEditorAssistanceTest {
    @Test
    fun typingExistingClosingParenthesisSkipsItWithoutDuplicating() {
        val previous = TextFieldValue("()", selection = TextRange(1))
        val proposed = TextFieldValue("())", selection = TextRange(2))

        val result = assistEditorInput(previous, proposed)

        assertEquals("()", result.text)
        assertEquals(2, result.selection.start)
    }

    @Test
    fun typingExistingClosingBraceSkipsItWithoutDuplicating() {
        val previous = TextFieldValue("{}", selection = TextRange(1))
        val proposed = TextFieldValue("{}}", selection = TextRange(2))

        val result = assistEditorInput(previous, proposed)

        assertEquals("{}", result.text)
        assertEquals(2, result.selection.start)
    }

    @Test
    fun openingParenthesisStillAddsItsPair() {
        val previous = TextFieldValue("")
        val proposed = TextFieldValue("(", selection = TextRange(1))

        val result = assistEditorInput(previous, proposed)

        assertEquals("()", result.text)
        assertEquals(1, result.selection.start)
    }

    @Test
    fun htmlAngleBracketPairProducesCompleteTag() {
        val empty = TextFieldValue("")
        val typedLessThan = TextFieldValue("<", selection = TextRange(1))

        val afterOpen = assistEditorInput(empty, typedLessThan, "index.html")

        assertEquals("<>", afterOpen.text)
        assertEquals(1, afterOpen.selection.start)

        val beforeClosing = TextFieldValue("<Html>", selection = TextRange(5))
        val typedClosing = TextFieldValue("<Html>>", selection = TextRange(6))
        val afterClose = assistEditorInput(beforeClosing, typedClosing, "index.html")

        assertEquals("<Html>", afterClose.text)
        assertEquals(6, afterClose.selection.start)
    }

    @Test
    fun angleBracketsAreNotAutoPairedInJavaScript() {
        val result = assistEditorInput(
            TextFieldValue(""),
            TextFieldValue("<", selection = TextRange(1)),
            "app.js"
        )

        assertEquals("<", result.text)
    }

    @Test
    fun cursorMetricsHandleEmptyAndSingleLineText() {
        assertEquals(
            EditorCursorMetrics(lineCount = 1, cursorLine = 1, cursorColumn = 1),
            calculateEditorCursorMetrics("", 0)
        )
        assertEquals(
            EditorCursorMetrics(lineCount = 1, cursorLine = 1, cursorColumn = 4),
            calculateEditorCursorMetrics("abc", 3)
        )
    }

    @Test
    fun cursorMetricsHandleMultipleLinesAndTrailingNewline() {
        assertEquals(
            EditorCursorMetrics(lineCount = 3, cursorLine = 2, cursorColumn = 2),
            calculateEditorCursorMetrics("abc\ndef\n", 5)
        )
        assertEquals(
            EditorCursorMetrics(lineCount = 3, cursorLine = 3, cursorColumn = 1),
            calculateEditorCursorMetrics("abc\ndef\n", 8)
        )
    }

    @Test
    fun mimeTypeFollowsFileExtension() {
        assertEquals("text/html", mimeTypeForFileName("page.html"))
        assertEquals("text/css", mimeTypeForFileName("styles.css"))
        assertEquals("application/javascript", mimeTypeForFileName("app.js"))
        assertEquals("application/json", mimeTypeForFileName("data.json"))
        assertEquals("text/plain", mimeTypeForFileName("notes.txt"))
    }

    @Test
    fun htmlCompletionSuggestsMatchingTags() {
        val value = TextFieldValue("di", selection = TextRange(2))
        assertEquals(listOf("div"), editorCompletionSuggestions("index.html", value).take(1))
    }

    @Test
    fun javascriptCompletionCanBeInsertedAtTheCaret() {
        val value = TextFieldValue("con", selection = TextRange(3))
        val suggestions = editorCompletionSuggestions("app.js", value)
        assertEquals("const", suggestions.first())
        val completed = applyEditorCompletion(value, suggestions.first())
        assertEquals("const", completed.text)
        assertEquals(5, completed.selection.start)
    }

    @Test
    fun completionWorksAtTheEndOfALargeSingleLineDocument() {
        val source = "x".repeat(200_000) + " con"
        val value = TextFieldValue(source, selection = TextRange(source.length))

        assertEquals("const", editorCompletionSuggestions("app.js", value).first())
        val completed = applyEditorCompletion(value, "const")
        assertEquals("x".repeat(200_000) + " const", completed.text)
    }

    @Test
    fun completionIsHiddenForShortPrefixesOrSelections() {
        assertEquals(
            emptyList<String>(),
            editorCompletionSuggestions("index.html", TextFieldValue("<", selection = TextRange(1)))
        )
        assertEquals(
            emptyList<String>(),
            editorCompletionSuggestions("index.html", TextFieldValue("di", selection = TextRange(0, 2)))
        )
    }
    @Test
    fun multiCharacterPasteIsNotAlteredByTypingAssistance() {
        val previous = TextFieldValue("const value = ")
        val pastedText = "const value = <div>" + '\n' + "</div>"
        val pasted = TextFieldValue(pastedText, selection = TextRange(pastedText.length))

        val result = assistEditorInput(previous, pasted, "index.html")

        assertEquals(pasted.text, result.text)
        assertEquals(pasted.selection, result.selection)
    }

    @Test
    fun languageDetectionHandlesSupportedExtensionsCaseInsensitively() {
        assertEquals("HTML", languageName("index.HTML"))
        assertEquals("CSS", languageName("styles.css"))
        assertEquals("JavaScript", languageName("app.mjs"))
        assertEquals("JSON", languageName("data.json"))
        assertEquals("XML", languageName("icon.svg"))
        assertEquals("Markdown", languageName("README.md"))
        assertEquals("Text", languageName("notes.unknown"))
    }

    @Test
    fun highlighterAddsStylesToHtmlTokens() {
        val result = NativeCodeHighlighter("index.html")
            .filter(AnnotatedString("<main class=\"page\">Hello</main>"))

        assertTrue("HTML tags and attributes should be highlighted", result.text.spanStyles.isNotEmpty())
    }

    @Test
    fun unsupportedFilesAndVeryLargeDocumentsStayPlainText() {
        val plain = NativeCodeHighlighter("notes.txt")
            .filter(AnnotatedString("just text"))
        assertTrue(plain.text.spanStyles.isEmpty())

        val largeSource = "x".repeat(120_001)
        val large = NativeCodeHighlighter("app.js")
            .filter(AnnotatedString(largeSource))
        assertEquals(largeSource, large.text.text)
        assertTrue(large.text.spanStyles.isEmpty())
    }

    @Test
    fun repeatedHighlightRequestReusesCachedTransformation() {
        val highlighter = NativeCodeHighlighter("app.js")
        val source = AnnotatedString("const total = 42;")
        val first = highlighter.filter(source)
        val second = highlighter.filter(source)

        assertSame(first, second)
    }

}
