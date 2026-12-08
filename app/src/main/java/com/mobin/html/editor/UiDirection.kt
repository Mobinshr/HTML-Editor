package com.mobin.html.editor

import androidx.compose.ui.unit.LayoutDirection

/**
 * Converts Android's locale-derived RTL flag into Compose's layout direction.
 * The code editor overrides this to LTR because source code must retain its order.
 */
internal fun resolveAppLayoutDirection(isRightToLeft: Boolean): LayoutDirection =
    if (isRightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr


/**
 * Keeps the line-number gutter compact while allowing wider line numbers
 * in large documents. Values are density-independent Compose dp units.
 */
internal fun editorGutterWidthDp(lineNumberWidth: Int): Int =
    maxOf(36, 16 + lineNumberWidth.coerceAtLeast(1) * 8)
