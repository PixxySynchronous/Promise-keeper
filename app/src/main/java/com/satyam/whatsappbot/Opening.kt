package com.satyam.whatsappbot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

/**
 * Two hands hook pinkies, which already makes a P; the white finger runs on down and grows into a K, and the hands
 * fade back. The app icon (res/drawable/ic_launcher_foreground.xml) is the last frame, so change both together.
 *
 * Drawn on a 240-unit square. [progress] goes from 0 to 1 over [OPENING_MILLIS].
 */
@Composable
fun PinkyPromise(progress: () -> Float, modifier: Modifier = Modifier) {
    val shapes = remember { PinkyShapes() }
    Canvas(modifier) { drawPinkyPromise(shapes, progress()) }
}

/** The whole opening: plays once, calls [done] at the end. A tap skips it. */
@Composable
fun OpeningAnimation(done: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val leaving = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(OPENING_MILLIS, easing = LinearEasing))
        leaving.animateTo(0f, tween(220))
        done()
    }
    Column(
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = leaving.value }.background(Pinky.Pink)
            .pointerInput(Unit) { detectTapGestures { done() } }
            .clearAndSetSemantics { contentDescription = "Promise Keeper" },
        verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PinkyPromise({ progress.value }, Modifier.size(290.dp))
        Text(
            "Promise Keeper", style = MaterialTheme.typography.displaySmall, color = Color.White, maxLines = 1,
            modifier = Modifier.graphicsLayer {
                val shown = keyframes(progress.value * TIMELINE, 48f to 0f, 56f to 1f)
                alpha = shown
                translationY = (1 - shown) * 14.dp.toPx()
            }
        )
    }
}

/** [PinkyPromise] progress with the pinkies hooked, just before and just after their shake. */
const val HOOKED = 11f / 64f
const val SHAKEN = 20f / 64f

private const val OPENING_MILLIS = 3200

/** Keyframes below are percentages of five seconds; the opening ends at this one. */
private const val TIMELINE = 64f

private val ease = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** Eased between the two frames around [at]; holds the first and last values outside them. */
private fun keyframes(at: Float, vararg frames: Pair<Float, Float>): Float {
    if (at <= frames.first().first) return frames.first().second
    for (i in 1 until frames.size) {
        val (start, from) = frames[i - 1]
        val (end, to) = frames[i]
        if (at <= end) return from + (to - from) * ease.transform((at - start) / (end - start))
    }
    return frames.last().second
}

private class PinkyShapes {
    private fun path(data: String) = PathParser().parsePathString(data).toPath()
    val arm = path("M-240 112H30")
    val fingers = path("M22 59H46M22 89H52M22 119H50")
    val gaps = path("M32 74H70M32 104H70M32 135H70")
    val stub = path("M24 156H112")
    val yellow = path("M150 72V128a28 28 0 0 1-28 28H109")
    val yellowTip = path("M150 126V72")
    val yellowTipEdge = path("M150 103V50")
    val white = path("M90 268V112a28 28 0 0 1 28-28H131")
    val whiteEdge = path("M90 272V112a28 28 0 0 1 28-28H131")
    val kUp = path("M90 238L152 196")
    val kDown = path("M118 227L152 268")
    private val measure = PathMeasure()

    /** The stretch of [path] from [start], [length] long. */
    fun part(path: Path, start: Float, length: Float) = Path().also {
        measure.setPath(path, false)
        measure.getSegment(start, start + length, it, true)
    }
}

private fun DrawScope.drawPinkyPromise(s: PinkyShapes, progress: Float) {
    val at = progress * TIMELINE
    val tilt = keyframes(at, 11f to -14f, 14f to -21f, 17f to -8f, 20f to -14f)
    val slide = keyframes(at, 0f to 260f, 9f to -7f, 11f to 0f)
    val down = keyframes(at, 23f to 0f, 31f to 100f)
    val up = keyframes(at, 31f to 0f, 36f to 75f)
    val out = keyframes(at, 35f to 0f, 40f to 54f)
    val hands = keyframes(at, 43f to 1f, 50f to 0.35f)
    fun line(path: Path, color: Color, width: Float, cap: StrokeCap = StrokeCap.Round) = drawPath(path, color, style = Stroke(width, cap = cap))
    fun hand(color: Color) = drawIntoCanvas { canvas ->
        // One layer, so the overlapping pieces fade as a single hand.
        canvas.saveLayer(Rect(-700f, -100f, 900f, 400f), Paint().apply { alpha = hands })
        line(s.arm, color, 66f, StrokeCap.Butt)
        drawRoundRect(color, Offset(-8f, 44f), Size(62f, 125f), CornerRadius(28f))
        line(s.fingers, color, 31f)
        line(s.gaps, Pinky.Pink, 5f)
        line(s.stub, color, 26f)
        canvas.restore()
    }
    withTransform({
        scale(size.width / 240f, size.height / 240f, Offset.Zero)
        translate(-10f, -50f)
        rotate(tilt, Offset(120f, 120f))
    }) {
        withTransform({ translate(-slide, 0f) }) {
            hand(Pinky.Sunny)
            line(s.yellow, Pinky.Sunny, 26f)
        }
        withTransform({ translate(slide, 0f) }) {
            withTransform({ rotate(180f, Offset(120f, 120f)) }) { hand(Color.White) }
            line(s.part(s.whiteEdge, 100f - down, 113f + down), Pinky.Pink, 38f, StrokeCap.Butt)
            line(s.part(s.white, 100f - down, 113f + down), Color.White, 26f)
            if (up > 0f) line(s.part(s.kUp, 0f, up), Color.White, 26f)
            if (out > 0f) line(s.part(s.kDown, 0f, out), Color.White, 26f)
        }
        withTransform({ translate(-slide, 0f) }) {
            line(s.yellowTipEdge, Pinky.Pink, 38f, StrokeCap.Butt)
            line(s.yellowTip, Pinky.Sunny, 26f)
        }
    }
}
