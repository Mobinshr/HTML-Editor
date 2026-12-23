package com.mobin.html.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdaterTest {
    private val notes = """
        ## تغییرات
        - رفع اشکال ذخیره‌سازی

        ## Changes
        - Fix document saving

        App version: 2.0.4
        Version code: 31
        Package: com.mobin.html.editor
    """.trimIndent()

    @Test
    fun releaseNotesUseEnglishSectionForEnglishDevices() {
        assertEquals(
            "- Fix document saving",
            AppUpdateClient.extractReleaseNotes(notes, preferPersian = false, fallback = "Fallback")
        )
    }

    @Test
    fun releaseNotesUsePersianSectionForPersianDevices() {
        assertEquals(
            "- رفع اشکال ذخیره‌سازی",
            AppUpdateClient.extractReleaseNotes(notes, preferPersian = true, fallback = "پیش‌فرض")
        )
    }

    @Test
    fun releaseNotesUseFallbackWhenNoChangeSectionExists() {
        assertEquals(
            "Fallback",
            AppUpdateClient.extractReleaseNotes(
                "App version: 2.0.4\nVersion code: 31",
                preferPersian = false,
                fallback = "Fallback"
            )
        )
    }
}
