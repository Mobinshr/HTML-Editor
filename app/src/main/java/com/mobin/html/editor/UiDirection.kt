package com.mobin.html.editor

import androidx.compose.ui.unit.LayoutDirection

/**
 * Converts Android's locale-derived RTL flag into Compose's layout direction.
 * The code editor overrides this to LTR because source code must retain its order.
 */
internal fun resolveAppLayoutDirection(isRightToLeft: Boolean): LayoutDirection =
    if (isRightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
