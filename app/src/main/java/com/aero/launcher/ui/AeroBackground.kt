package com.aero.launcher.ui

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val TWO_PI = (2.0 * PI).toFloat()

private class Particle(
    val x: Float,
    val size: Float,
    val cycles: Int,
    val phase: Float,
    val wobble: Int,
    val amp: Float,
    val dir: Float,
    val tint: Int
)

private val LeafColors = listOf(
    Color(0xAA70E000),
    Color(0xAA2E9E00),
    Color(0x99B8F27A)
)

@Composable
fun AeroBackground(
    modifier: Modifier = Modifier,
    blurRadius: () -> Float = { 0f }
) {
    val time = rememberInfiniteTransition(label = "aeroTransition").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 60_000, easing = LinearEasing)),
        label = "aeroTime"
    )

    val bubbles = remember {
        val rnd = Random(7)
        List(16) {
            Particle(
                x = rnd.nextFloat(),
                size = 5f + rnd.nextFloat() * 26f,
                cycles = 1 + rnd.nextInt(3),
                phase = rnd.nextFloat(),
                wobble = 1 + rnd.nextInt(3),
                amp = 6f + rnd.nextFloat() * 18f,
                dir = if (rnd.nextBoolean()) 1f else -1f,
                tint = 0
            )
        }
    }
    val leaves = remember {
        val rnd = Random(21)
        List(8) {
            Particle(
                x = rnd.nextFloat(),
                size = 8f + rnd.nextFloat() * 8f,
                cycles = 1 + rnd.nextInt(2),
                phase = rnd.nextFloat(),
                wobble = 2 + rnd.nextInt(3),
                amp = 14f + rnd.nextFloat() * 26f,
                dir = if (rnd.nextBoolean()) 1f else -1f,
                tint = rnd.nextInt(LeafColors.size)
            )
        }
    }
    val leafPath = remember {
        Path().apply {
            moveTo(0f, -1f)
            cubicTo(0.75f, -0.55f, 0.75f, 0.45f, 0f, 1f)
            cubicTo(-0.75f, 0.45f, -0.75f, -0.55f, 0f, -1f)
            close()
        }
    }
    val veinPath = remember {
        Path().apply {
            moveTo(0f, -0.85f)
            lineTo(0f, 0.9f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val radius = blurRadius()
                if (Build.VERSION.SDK_INT >= 31 && radius > 0.5f) {
                    renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                }
            }
    ) {
        val t = time.value
        val w = size.width
        val h = size.height

        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF0A7FD0),
                0.45f to AeroSky,
                0.80f to Color(0xFF3FD7C4),
                1f to AeroAqua
            )
        )

        drawRect(
            Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(w * 0.85f, -h * 0.02f),
                radius = w * 1.1f
            )
        )

        for (i in 0 until 3) {
            val sway = sin(TWO_PI * (t + i / 3f)) * w * 0.04f
            val x0 = w * (0.20f + 0.28f * i) + sway
            val shaft = Path().apply {
                moveTo(x0, 0f)
                lineTo(x0 + w * 0.12f, 0f)
                lineTo(x0 - w * 0.20f, h * 0.85f)
                lineTo(x0 - w * 0.42f, h * 0.85f)
                close()
            }
            drawPath(
                shaft,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    endY = h * 0.85f
                )
            )
        }

        drawWave(h * 0.72f, h * 0.012f, 1.5f, 2, 1f, t, Color.White.copy(alpha = 0.10f))
        drawWave(h * 0.80f, h * 0.016f, 1.0f, 3, -1f, t, AeroSky.copy(alpha = 0.14f))
        drawWave(h * 0.88f, h * 0.020f, 2.0f, 1, 1f, t, Color.White.copy(alpha = 0.10f))

        for (b in bubbles) {
            val rr = b.size.dp.toPx()
            val progress = (t * b.cycles + b.phase) % 1f
            val cy = h + rr - progress * (h + 2f * rr)
            val cx = b.x * w + sin(TWO_PI * (t * b.wobble * b.dir + b.phase)) * b.amp.dp.toPx()
            val c = Offset(cx, cy)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = 0.02f),
                        0.75f to Color.White.copy(alpha = 0.08f),
                        1f to Color.White.copy(alpha = 0.30f)
                    ),
                    center = c,
                    radius = rr
                ),
                radius = rr,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = rr,
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )
            drawArc(
                color = Color.White.copy(alpha = 0.70f),
                startAngle = 205f,
                sweepAngle = 50f,
                useCenter = false,
                topLeft = Offset(cx - rr * 0.7f, cy - rr * 0.7f),
                size = Size(rr * 1.4f, rr * 1.4f),
                style = Stroke(width = rr * 0.12f, cap = StrokeCap.Round)
            )
        }

        for (l in leaves) {
            val ls = l.size.dp.toPx()
            val progress = (t * l.cycles + l.phase) % 1f
            val y = -ls + progress * (h + 2f * ls)
            val x = l.x * w + sin(TWO_PI * (t * l.wobble + l.phase)) * l.amp.dp.toPx()
            val rotation = l.phase * 360f + l.dir * 360f * l.wobble * t
            withTransform({
                translate(x, y)
                rotate(rotation, Offset.Zero)
                scale(ls, ls, Offset.Zero)
            }) {
                drawPath(leafPath, LeafColors[l.tint])
                drawPath(
                    veinPath,
                    Color.White.copy(alpha = 0.35f),
                    style = Stroke(width = 0.06f)
                )
            }
        }
    }
}

private fun DrawScope.drawWave(
    baseY: Float,
    amplitude: Float,
    frequency: Float,
    cycles: Int,
    direction: Float,
    t: Float,
    color: Color
) {
    val steps = 28
    val path = Path().apply {
        moveTo(0f, size.height)
        for (i in 0..steps) {
            val fx = i / steps.toFloat()
            val y = baseY + amplitude * sin(TWO_PI * (frequency * fx + direction * cycles * t))
            lineTo(size.width * fx, y)
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color)
}
