package com.mobin.html.editor

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange

/**
 * Small editing helpers for the native Compose editor.
 *
 * The hot path only inspects the character at the old caret and a short local
 * line. It avoids comparing the complete old/new document on each keystroke.
 * Multi-character paste and replacement operations are left untouched.
 */
internal fun assistEditorInput(
    previous: TextFieldValue,
    proposed: TextFieldValue,
    fileName: String = ""
): TextFieldValue {
    if (!previous.selection.collapsed || !proposed.selection.collapsed) return proposed

    val oldText = previous.text
    val newText = proposed.text
    val oldCaret = previous.selection.start.coerceIn(0, oldText.length)
    val newCaret = proposed.selection.start.coerceIn(0, newText.length)

    // Pairing is deliberately limited to a single typed character at the caret.
    if (newText.length == oldText.length + 1 && newCaret == oldCaret + 1) {
        val typed = newText.getOrNull(oldCaret) ?: return proposed
        val extension = fileName.substringAfterLast('.', "").lowercase()
        val supportsAngleBrackets = extension == "html" || extension == "htm" ||
            extension == "xml" || extension == "svg"

        // Skip a closing character that is already immediately under the caret.
        val isSkippableClosing = typed == ')' || typed == ']' || typed == '}' ||
            typed == '"' || typed == '\'' || typed == 96.toChar() ||
            (supportsAngleBrackets && typed == '>')
        if (isSkippableClosing && oldText.getOrNull(oldCaret) == typed) {
            return TextFieldValue(oldText, selection = TextRange(oldCaret + 1))
        }

        val closing = when (typed) {
            '(' -> ')'
            '[' -> ']'
            '{' -> '}'
            '"' -> '"'
            '\'' -> '\''
            else -> if (typed == 96.toChar()) typed else if (supportsAngleBrackets && typed == '<') '>' else null
        }
        if (closing != null) {
            if (newText.getOrNull(newCaret) == closing) {
                return proposed.copy(selection = TextRange(newCaret + 1))
            }
            val completed = StringBuilder(newText.length + 1)
                .append(newText, 0, newCaret)
                .append(closing)
                .append(newText, newCaret, newText.length)
                .toString()
            return TextFieldValue(completed, selection = TextRange(newCaret))
        }

        if (typed == '\n') {
            val lineStart = newText.lastIndexOf('\n', oldCaret - 1) + 1
            val currentLine = newText.substring(lineStart, oldCaret)
            val baseIndent = currentLine.takeWhile { it == ' ' || it == '\t' }
            val lastContent = currentLine.trimEnd().lastOrNull()
            val extraIndent = if (lastContent == '{' || lastContent == '[' || lastContent == '(') "    " else ""
            val innerIndent = baseIndent + extraIndent
            val nextContent = newText.substring(newCaret).takeWhile { it == ' ' || it == '\t' }
                .let { whitespace -> newText.getOrNull(newCaret + whitespace.length) }
            val closingAhead = nextContent == '}' || nextContent == ']' || nextContent == ')'
            val insertion = if (closingAhead) "$innerIndent\n$baseIndent" else innerIndent
            val completed = StringBuilder(newText.length + insertion.length)
                .append(newText, 0, newCaret)
                .append(insertion)
                .append(newText, newCaret, newText.length)
                .toString()
            return TextFieldValue(completed, selection = TextRange(newCaret + innerIndent.length))
        }
    }

    return proposed
}

/** Returns a useful MIME type for the selected filename extension. */
internal fun mimeTypeForFileName(fileName: String): String {
    return when (fileName.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs", "cjs" -> "application/javascript"
        "json" -> "application/json"
        "xml" -> "text/xml"
        "svg" -> "image/svg+xml"
        "md", "markdown" -> "text/markdown"
        "txt" -> "text/plain"
        else -> "text/plain"
    }
}


/**
 * Returns small, local completion suggestions for the current language.
 * Suggestions are deliberately bounded and require at least two typed characters.
 */
internal fun editorCompletionSuggestions(
    fileName: String,
    value: TextFieldValue,
    limit: Int = 6
): List<String> {
    if (!value.selection.collapsed || limit <= 0) return emptyList()
    val cursor = value.selection.start.coerceIn(0, value.text.length)
    // Only scan a bounded suffix; a single-line/minified file must not cause
    // a full-document walk every time the caret moves.
    val prefixStart = (cursor - 64).coerceAtLeast(0)
    val prefix = value.text.substring(prefixStart, cursor)
        .takeLastWhile { it.isLetterOrDigit() || it == '_' || it == '-' }
    if (prefix.length < 2) return emptyList()

    val candidates = when (fileName.substringAfterLast('.', "").lowercase()) {
        "html", "htm", "xml", "svg" -> listOf(
            "article", "aside", "audio", "body", "button", "canvas", "div", "footer",
            "form", "header", "h1", "h2", "head", "html", "iframe", "img", "input",
            "label", "li", "link", "main", "meta", "nav", "ol", "option", "p",
            "script", "section", "select", "small", "source", "span", "style",
            "table", "tbody", "td", "textarea", "th", "thead", "title", "tr", "ul", "video"
        )
        "css" -> listOf(
            "align-items", "background", "background-color", "border", "border-radius",
            "box-shadow", "color", "display", "flex", "flex-direction", "font-family",
            "font-size", "font-weight", "gap", "grid", "height", "justify-content",
            "margin", "max-width", "min-height", "padding", "position", "text-align",
            "transform", "transition", "width", "z-index"
        )
        "js", "mjs", "cjs" -> listOf(
            "async", "await", "break", "catch", "class", "const", "console", "console.log",
            "document", "else", "export", "fetch", "finally", "for", "function", "if",
            "import", "let", "new", "Promise", "return", "setTimeout", "throw", "try",
            "var", "while", "window"
        )
        "json", "map" -> listOf("false", "null", "true")
        else -> emptyList()
    }

    return candidates.asSequence()
        .filter { it.startsWith(prefix, ignoreCase = true) && !it.equals(prefix, ignoreCase = true) }
        .distinct()
        .take(limit)
        .toList()
}

internal fun applyEditorCompletion(value: TextFieldValue, suggestion: String): TextFieldValue {
    if (!value.selection.collapsed || suggestion.isBlank()) return value
    val cursor = value.selection.start.coerceIn(0, value.text.length)
    val prefixStart = (cursor - 64).coerceAtLeast(0)
    val prefix = value.text.substring(prefixStart, cursor)
        .takeLastWhile { it.isLetterOrDigit() || it == '_' || it == '-' }
    if (prefix.isEmpty()) return value
    val start = cursor - prefix.length
    val completed = value.text.replaceRange(start, cursor, suggestion)
    return TextFieldValue(completed, selection = TextRange(start + suggestion.length))
}
