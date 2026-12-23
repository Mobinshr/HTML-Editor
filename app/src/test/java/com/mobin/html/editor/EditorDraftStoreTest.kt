package com.mobin.html.editor

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorDraftStoreTest {
    @Test
    fun draftCanBeSavedAndRestoredWithItsFileName() {
        val directory = Files.createTempDirectory("html-editor-draft").toFile()
        try {
            val store = EditorDraftStore(directory)
            val draft = EditorDraft("index.html", "<main>سلام</main>")

            store.save(draft)

            assertEquals(draft, store.read())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun clearingDraftRemovesRecoverableContent() {
        val directory = Files.createTempDirectory("html-editor-draft").toFile()
        try {
            val store = EditorDraftStore(directory)
            store.save(EditorDraft("style.css", "body { color: red; }"))

            store.clear()

            assertNull(store.read())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun invalidDraftIsDiscardedInsteadOfCrashingStartup() {
        val directory = Files.createTempDirectory("html-editor-draft").toFile()
        try {
            directory.resolve("html-editor-draft.bin").writeBytes(byteArrayOf(1, 2, 3))

            assertNull(EditorDraftStore(directory).read())
        } finally {
            directory.deleteRecursively()
        }
    }
}
