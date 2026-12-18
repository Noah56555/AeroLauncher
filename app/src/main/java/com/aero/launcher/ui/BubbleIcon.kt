package com.aero.launcher.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aero.launcher.AppInfo
import kotlin.math.roundToInt

private val BubbleSpring: SpringSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow
)

private val RimColors = listOf(
    Color(0xCC4FC3F7),
    Color(0xCCB388FF),
    Color(0xCCFF80AB),
    Color(0xCCFFE082),
    Color(0xCC69F0AE),
    Color(0xCC4FC3F7)
)

@Composable
fun BubbleIcon(
    app: AppInfo,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    showLabel: Boolean = true,
    onClick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val squishX by animateFloatAsState(if (pressed) 1.10f else 1f, BubbleSpring, label = "bubbleSquishX")
    val squishY by animateFloatAsState(if (pressed) 0.82f else 1f, BubbleSpring, label = "bubbleSquishY")
    val currentOnClick by rememberUpdatedState(onClick)
    val rimRotation = remember(app.packageName) { app.packageName.hashCode().mod(360).toFloat() }

    Column(
        modifier = modifier.pointerInput(app.key) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                    }
                },
                onTap = { currentOnClick() }
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = squishX
                    scaleY = squishY
                }
        ) {
            Canvas(Modifier.size(size)) {
                val r = this.size.minDimension / 2f
                val c = center

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AeroSky.copy(alpha = 0.30f), Color.Transparent),
                        center = c,
                        radius = r
                    ),
                    radius = r,
                    center = c
                )

                val iconSize = (r * 2f * 0.62f).roundToInt()
                val iconOffset = IntOffset(
                    (c.x - iconSize / 2f).roundToInt(),
                    (c.y - iconSize / 2f).roundToInt()
                )
                val clip = Path().apply { addOval(Rect(center = c, radius = iconSize / 2f)) }
                clipPath(clip) {
                    drawImage(
                        image = app.icon,
                        dstOffset = iconOffset,
                        dstSize = IntSize(iconSize, iconSize),
                        filterQuality = FilterQuality.High
                    )
                }

                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = 0.04f),
                            0.65f to AeroSky.copy(alpha = 0.10f),
                            0.90f to AeroAqua.copy(alpha = 0.20f),
                            1f to Color.White.copy(alpha = 0.45f)
                        ),
                        center = c,
                        radius = r
                    ),
                    radius = r,
                    center = c
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AeroAqua.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(c.x + r * 0.35f, c.y + r * 0.55f),
                        radius = r * 0.75f
                    ),
                    radius = r,
                    center = c
                )

                val rimWidth = r * 0.085f
                rotate(degrees = rimRotation, pivot = c) {
                    drawCircle(
                        brush = Brush.sweepGradient(colors = RimColors, center = c),
                        radius = r - rimWidth / 2f,
                        center = c,
                        style = Stroke(width = rimWidth)
                    )
                }

                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = r - 0.6f,
                    center = c,
                    style = Stroke(width = 1.2f)
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.70f to Color.Transparent,
                            1f to Color.White.copy(alpha = 0.38f)
                        ),
                        center = c,
                        radius = r - rimWidth
                    ),
                    radius = r - rimWidth,
                    center = c
                )

                val inset = r * 0.20f
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.10f)),
                        start = Offset(c.x - r * 0.8f, c.y - r * 0.2f),
                        end = Offset(c.x - r * 0.1f, c.y - r * 0.8f)
                    ),
                    startAngle = 200f,
                    sweepAngle = 62f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(2f * (r - inset), 2f * (r - inset)),
                    style = Stroke(width = r * 0.11f, cap = StrokeCap.Round)
                )

                val glossCenter = Offset(c.x - r * 0.42f, c.y - r * 0.50f)
                val glossW = r * 0.36f
                val glossH = r * 0.17f
                rotate(degrees = -38f, pivot = glossCenter) {
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.80f), Color.Transparent),
                            center = glossCenter,
                            radius = glossW / 2f
                        ),
                        topLeft = Offset(glossCenter.x - glossW / 2f, glossCenter.y - glossH / 2f),
                        size = Size(glossW, glossH)
                    )
                }

                drawArc(
                    color = Color.White.copy(alpha = 0.35f),
                    startAngle = 20f,
                    sweepAngle = 40f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(2f * (r - inset), 2f * (r - inset)),
                    style = Stroke(width = r * 0.06f, cap = StrokeCap.Round)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.65f),
                    radius = r * 0.05f,
                    center = Offset(c.x + r * 0.52f, c.y + r * 0.50f)
                )
            }
        }

        if (showLabel) {
            Text(
                text = app.label,
                modifier = Modifier.width(size + 14.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    shadow = Shadow(
                        color = AeroDeep.copy(alpha = 0.6f),
                        offset = Offset(0f, 2f),
                        blurRadius = 6f
                    )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}