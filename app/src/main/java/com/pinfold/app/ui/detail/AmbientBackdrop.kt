package com.pinfold.app.ui.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pinfold.app.ui.glass.IosMotion
import kotlin.math.cos
import kotlin.math.sin

internal const val MESH_SEAM_ANIM_MS = 320
internal const val MESH_AMBIENT_LOOP_MS = 28_000
internal const val MESH_AMBIENT_OVERSCAN = 1.08f

@Composable
private fun rememberAmbientDrift(enabled: Boolean): State<Float> = if (enabled) {
    val transition = rememberInfiniteTransition(label = "ambientMesh")
    transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(MESH_AMBIENT_LOOP_MS, easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "ambientDrift",
    )
} else {
    remember { mutableStateOf(0f) }
}

@Composable
internal fun AmbientBackdrop(
    ambience: ArtworkAmbience,
    seamPx: Float,
    reduceMotion: Boolean,
    floor: Color,
    modifier: Modifier = Modifier,
    drawScrim: Boolean = true,
    ambientMotion: Boolean = true,
) {
    val drift by rememberAmbientDrift(enabled = ambientMotion && !reduceMotion)
    var incoming by remember { mutableStateOf(ambience) }
    var outgoing by remember { mutableStateOf<ArtworkAmbience?>(null) }
    val fade = remember { Animatable(1f) }
    val seam = remember { Animatable(0f) }

    DisposableEffect(ambience.id) {
        logArtwork("Mesh backdrop enter source=${ambience.source.name}")
        onDispose { logArtwork("Mesh backdrop disposed source=${ambience.source.name}") }
    }

    LaunchedEffect(ambience, reduceMotion) {
        if (ambience === incoming) {
            if (reduceMotion && fade.value < 1f) fade.snapTo(1f)
            return@LaunchedEffect
        }
        outgoing = incoming
        incoming = ambience
        fade.snapTo(0f)
        if (reduceMotion) {
            fade.snapTo(1f)
        } else {
            fade.animateTo(
                targetValue = 1f,
                animationSpec = IosMotion.alpha(IosMotion.LayoutStiffness),
            )
        }
    }

    LaunchedEffect(seamPx, reduceMotion) {
        if (seamPx <= 0f) {
            seam.snapTo(0f)
        } else if (seam.value <= 0f || reduceMotion) {
            seam.snapTo(seamPx)
        } else {
            seam.animateTo(seamPx, IosMotion.spec(IosMotion.LayoutDamping, IosMotion.LayoutStiffness))
        }
    }

    Canvas(modifier.fillMaxSize().background(floor)) {
        val split = seam.value.coerceIn(0f, size.height)
        val angle = 2f * Math.PI.toFloat() * drift
        val overscanWidth = size.width * MESH_AMBIENT_OVERSCAN
        val overscanHeight = size.height * MESH_AMBIENT_OVERSCAN
        val driftX = (sin(angle) * 0.016f + sin(angle * 0.47f) * 0.008f) * size.width
        val driftY = (cos(angle * 0.83f) * 0.014f + sin(angle * 1.7f) * 0.006f) * size.height
        val offsetX = (driftX - (overscanWidth - size.width) / 2f).toInt()
        val offsetY = (driftY - (overscanHeight - size.height) / 2f).toInt()
        val targetWidth = overscanWidth.toInt().coerceAtLeast(1)
        fun drawMeshLayer(mesh: ImageBitmap?, alpha: Float) {
            if (mesh == null || alpha <= 0f) return
            if (split > 0.5f) {
                drawImage(
                    image = mesh,
                    srcSize = IntSize(MESH_TEX, 1),
                    dstOffset = IntOffset(offsetX, offsetY),
                    dstSize = IntSize(targetWidth, split.toInt()),
                    alpha = alpha,
                    filterQuality = FilterQuality.Low,
                )
            }
            val belowHeight = size.height - split
            if (belowHeight > 0.5f) {
                drawImage(
                    image = mesh,
                    srcSize = IntSize(MESH_TEX, MESH_TEX),
                    dstOffset = IntOffset(offsetX, split.toInt() + offsetY),
                    dstSize = IntSize(targetWidth, belowHeight.toInt()),
                    alpha = alpha,
                    filterQuality = FilterQuality.Low,
                )
            }
        }
        val progress = fade.value.coerceIn(0f, 1f)
        drawMeshLayer(outgoing?.mesh, 1f - progress)
        drawMeshLayer(incoming.mesh, progress)
        if (drawScrim && (incoming.mesh != null || outgoing?.mesh != null)) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.06f),
                        Color.Black.copy(alpha = 0.30f),
                    ),
                ),
            )
        }
    }
}
