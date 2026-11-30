/*
 * Adapted from AndroidLiquidGlass by kyant0.
 * Source: https://github.com/Kyant0/AndroidLiquidGlass
 * Licensed under the Apache License, Version 2.0.
 */

package com.kyant.backdrop

import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect

internal fun DrawScope.clipOutline(outline: Outline, path: Path?, block: DrawScope.() -> Unit) {
    when (outline) {
        is Outline.Rectangle -> clipRect(
            left = outline.rect.left,
            top = outline.rect.top,
            right = outline.rect.right,
            bottom = outline.rect.bottom,
            block = block,
        )
        is Outline.Rounded -> {
            val clip = path ?: Path()
            clip.rewind()
            clip.addRoundRect(outline.roundRect)
            clipPath(clip, block = block)
        }
        is Outline.Generic -> clipPath(outline.path, block = block)
    }
}
