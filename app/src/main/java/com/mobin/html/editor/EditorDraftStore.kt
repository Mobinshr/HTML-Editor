package com.mobin.html.editor

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal data class EditorDraft(
    val fileName: String,
    val content: String
)

/**
 * Stores a recoverable unsaved document in app-private storage.
 * Writes use a temporary file and an atomic rename so a process death
 * cannot leave a half-written draft in place.
 */
internal class EditorDraftStore(private val directory: File) {
    private val draftFile = File(directory, "html-editor-draft.bin")
    private val temporaryFile = File(directory, "html-editor-draft.tmp")

    @Synchronized
    fun save(draft: EditorDraft) {
        require(draft.content.length <= MAX_DRAFT_CHARACTERS) {
            "Draft exceeds the editor document limit"
        }
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create draft directory")
        }

        val contentBytes = draft.content.toByteArray(Charsets.UTF_8)
        FileOutputStream(temporaryFile).use { fileOutput ->
            DataOutputStream(BufferedOutputStream(fileOutput)).use { output ->
                output.writeInt(DRAFT_MAGIC)
                output.writeUTF(draft.fileName.take(MAX_FILE_NAME_LENGTH))
                output.writeInt(contentBytes.size)
                output.write(contentBytes)
                output.flush()
                fileOutput.fd.sync()
            }
        }

        try {
            Files.move(
                temporaryFile.toPath(),
                draftFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporaryFile.toPath(),
                draftFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    @Synchronized
    fun read(): EditorDraft? {
        if (!draftFile.isFile) return null
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(draftFile))).use { input ->
                if (input.readInt() != DRAFT_MAGIC) throw IOException("Invalid draft header")
                val fileName = input.readUTF()
                val byteCount = input.readInt()
                if (byteCount < 0 || byteCount > MAX_DRAFT_BYTES) {
                    throw IOException("Invalid draft length")
                }
                val bytes = ByteArray(byteCount)
                input.readFully(bytes)
                val content = String(bytes, Charsets.UTF_8)
                if (content.length > MAX_DRAFT_CHARACTERS) {
                    throw IOException("Draft exceeds the editor document limit")
                }
                EditorDraft(fileName, content)
            }
        } catch (_: Exception) {
            clear()
            null
        }
    }

    @Synchronized
    fun clear() {
        temporaryFile.delete()
        draftFile.delete()
    }

    private companion object {
        const val DRAFT_MAGIC = 0x48454431
        const val MAX_FILE_NAME_LENGTH = 512
        const val MAX_DRAFT_CHARACTERS = 512_000
        const val MAX_DRAFT_BYTES = MAX_DRAFT_CHARACTERS * 4
    }
}
