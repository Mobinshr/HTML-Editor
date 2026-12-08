package com.mobin.html.editor

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class UiDirectionTest {
    @Test
    fun rightToLeftSystemConfigurationMapsToRtlComposeLayout() {
        assertEquals(LayoutDirection.Rtl, resolveAppLayoutDirection(isRightToLeft = true))
    }

    @Test
    fun leftToRightSystemConfigurationMapsToLtrComposeLayout() {
        assertEquals(LayoutDirection.Ltr, resolveAppLayoutDirection(isRightToLeft = false))
    }
}
