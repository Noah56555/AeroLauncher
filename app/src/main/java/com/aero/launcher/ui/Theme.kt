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

data class AeroColorTokens(
    val sky: Color,
    val deep: Color,
    val grass: Color,
    val turquoise: Color,
    val foam: Color,
    val night: Color
)

data class AeroShapeTokens(
    val control: Dp,
    val window: Dp,
    val panel: Dp,
    val startMenu: Dp,
    val taskbar: Dp
)

data class AeroMotionTokens(
    val fastMillis: Int,
    val standardMillis: Int,
    val slowMillis: Int,
    val drawerDampingRatio: Float,
    val drawerStiffness: Float
)

data class AeroMaterialTokens(
    val micaAlpha: Float,
    val acrylicAlpha: Float,
    val liquidGlassAlpha: Float,
    val gelHighlightAlpha: Float
)

object AeroTheme {
    val colors = AeroColorTokens(
        sky = Color(0xFF00A8E8),
        deep = Color(0xFF005F99),
        grass = Color(0xFF70E000),
        turquoise = Color(0xFF3FD7C4),
        foam = Color(0xFFE8FBFF),
        night = Color(0xFF06283D)
    )

    val shapes = AeroShapeTokens(
        control = 6.dp,
        window = 10.dp,
        panel = 24.dp,
        startMenu = 28.dp,
        taskbar = 32.dp
    )

    val motion = AeroMotionTokens(
        fastMillis = 150,
        standardMillis = 250,
        slowMillis = 350,
        drawerDampingRatio = 0.72f,
        drawerStiffness = 180f
    )

    val materials = AeroMaterialTokens(
        micaAlpha = 0.88f,
        acrylicAlpha = 0.36f,
        liquidGlassAlpha = 0.24f,
        gelHighlightAlpha = 0.3f
    )

    private val colorScheme = lightColorScheme(
        primary = colors.sky,
        onPrimary = Color.White,
        secondary = colors.grass,
        onSecondary = Color(0xFF0B3D00),
        tertiary = colors.turquoise,
        background = colors.sky,
        onBackground = Color.White,
        surface = colors.foam,
        onSurface = colors.deep
    )

    private val typography = Typography(
        displayLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = 64.sp,
            letterSpacing = (-1).sp,
            fontFeatureSettings = "tnum"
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
    operator fun invoke(content: @Composable () -> Unit) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}

val AeroSky: Color get() = AeroTheme.colors.sky
val AeroAqua: Color get() = AeroTheme.colors.grass
val AeroDeep: Color get() = AeroTheme.colors.deep
val AeroFoam: Color get() = AeroTheme.colors.foam

fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(AeroTheme.shapes.panel),
    alpha: Float = AeroTheme.materials.liquidGlassAlpha,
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
