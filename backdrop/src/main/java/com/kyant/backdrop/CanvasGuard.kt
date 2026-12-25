/*
 * Adapted from AndroidLiquidGlass by kyant0.
 * Licensed under the Apache License, Version 2.0.
 */

package com.kyant.backdrop

import android.util.Log
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Runs [block] with one spare save on the canvas in place, then puts the canvas back to the depth
 * it had on entry.
 *
 * Compose records each glass layer into its own RenderNode; Android throws "Underflow in restore -
 * more restores than saves" when that recording ends up one restore short (a stray restore in the
 * middle of the layer's content). The spare save sits below the content, so a single stray restore
 * consumes it instead of the enclosing recorder's save, and [Canvas.restoreToCount] always gives
 * the caller back exactly the depth it handed in. The depth is only logged, never thrown: a missed
 * restore must not take the app down mid-frame.
 */
inline fun DrawScope.guardCanvas(block: () -> Unit) {
    val canvas = drawContext.canvas.nativeCanvas
    val depth = canvas.saveCount
    canvas.save()
    try {
        block()
    } finally {
        val now = canvas.saveCount
        if (now != depth + 1) {
            Log.w("SavelinCanvas", "unbalanced draw: save depth $depth -> $now")
        }
        canvas.restoreToCount(depth)
    }
}