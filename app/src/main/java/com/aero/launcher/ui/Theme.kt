package com.aero.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val AeroSky = Color(0xFF00A8E8)
val AeroAqua = Color(0xFF70E000)
val AeroDeep = Color(0xFF005F99)
val AeroFoam = Color(0xFFE8FBFF)

private val AeroColors = lightColorScheme(
    primary = AeroSky,
    onPrimary = Color.White,
    secondary = AeroAqua,
    onSecondary = Color(0xFF0B3D00),
    background = AeroSky,
    onBackground = Color.White,
    surface = AeroFoam,
    onSurface = AeroDeep
)

private val AeroTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 64.sp,
        letterSpacing = (-1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun AeroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AeroColors,
        typography = AeroTypography,
        content = content
    )
}

fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(28.dp),
    alpha: Float = 0.22f,
    elevation: Dp = 8.dp
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = AeroDeep.copy(alpha = 0.35f),
        spotColor = AeroDeep.copy(alpha = 0.35f)
    )
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = alpha + 0.20f),
                Color.White.copy(alpha = alpha),
                AeroSky.copy(alpha = alpha * 0.6f)
            )
        )
    )
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.30f),
                0.48f to Color.White.copy(alpha = 0.06f),
                0.5f to Color.Transparent,
                1f to Color.Transparent
            )
        )
        drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color.White.copy(alpha = 0.25f),
                    Color.White.copy(alpha = 0.60f)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            style = Stroke(width = 2.dp.toPx())
        )
        inset(4.dp.toPx()) {
            drawOutline(
                outline = shape.createOutline(this.size, layoutDirection, this),
                color = Color.White.copy(alpha = 0.18f),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
