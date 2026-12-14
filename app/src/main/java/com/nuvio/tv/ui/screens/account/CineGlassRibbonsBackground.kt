package com.nuvio.tv.ui.screens.account

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Palette for the Glass Ribbons animated background.
 * Defaults to Cine Ultimate's signature deep dark-blue tones.
 */
data class CineGlassRibbonsPalette(
    val glow: Color = Color(0xFF4F8BFF),
    val deep: Color = Color(0xFF15367A),
    val ground: Color = Color(0xFF040814)
)

private const val GLASS_RIBBONS_AGSL_SHADER = """
uniform float2 uRes;
uniform float uTime;
uniform float uCols;
uniform float3 uGlow;
uniform float3 uDeep;
uniform float3 uGround;

float lightField(float2 p, float aspect, float t) {
    float v = 0.0;
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float y = 0.5
            + 0.32 * sin(p.x * (0.9 + fi * 0.35) + t * (0.21 + fi * 0.07) + fi * 2.1)
            + 0.12 * sin(p.x * 2.7 - t * 0.30 + fi);
        float d = (p.y - y) / 0.026;
        v += exp(-(d * d)) * (1.0 - fi * 0.18);
    }
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float2 c = float2(
            0.5 * aspect + 0.6 * sin(t * 0.13 + fi * 2.4),
            0.5 + 0.35 * cos(t * 0.11 + fi * 1.7)
        );
        float2 diff = p - c;
        v += exp(-dot(diff, diff) / 0.055) * 0.35;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0, 1.0));
    float2 p = float2(fragCoord.x / res.y, 1.0 - (fragCoord.y / res.y));
    float aspect = res.x / res.y;
    float w = aspect / max(uCols, 1.0);
    float t = uTime;

    // Cylindrical glass ribbons swaying gently across height and time
    float bendAt = 0.18 * sin(p.y * 2.1 + t * 0.35) + 0.06 * sin(p.y * 5.3 - t * 0.50);
    float u = (p.x + bendAt) / w;
    float id = floor(u);
    float s = fract(u) - 0.5;
    float gap = smoothstep(0.47, 0.5, abs(s));
    float2 centre = float2((id + 0.5) * w - bendAt, p.y);

    // Cylindrical lens refraction: squeeze and mirror the light field behind each ribbon
    float bend = pow(abs(s) * 2.0, 1.6);
    float2 look = float2(centre.x - s * w * 1.9, p.y + 0.04 * s * s);
    float L = lightField(look, aspect, t);
    float face = lightField(float2(centre.x + s * w * 0.4, p.y), aspect, t) * 0.25;
    float shoulder = exp(-pow((abs(s) - 0.36) / 0.055, 2.0));

    float3 col = uGround
        + uDeep * (0.08 + face)
        + uGlow * (L * (0.28 + 2.05 * bend) + face * 0.48)
        + float3(0.85, 0.93, 1.0) * shoulder * 0.055;
    float hot = max(L * bend * 2.0 - 1.0, 0.0);
    col += float3(0.82, 0.92, 1.0) * (hot * hot) * 0.34;
    col *= 0.86 + 0.14 * cos(3.14159 * s);
    col = mix(col, uGround * 0.45, gap);

    return half4(clamp(col, 0.0, 1.0), 1.0);
}
"""

/**
 * Animated Glass Ribbons background ported from the WebGL shader to AGSL (Android 13+)
 * with a lightweight high-fidelity Compose Canvas fallback for Android TV API 24-32.
 */
@Composable
fun CineGlassRibbonsBackground(
    modifier: Modifier = Modifier,
    palette: CineGlassRibbonsPalette = CineGlassRibbonsPalette(),
    columns: Int = 7,
    speed: Float = 1f,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val transition = rememberInfiniteTransition(label = "cine_glass_ribbons")
    val timePhase by transition.animateFloat(
        initialValue = 12f,
        targetValue = 12f + (2f * PI.toFloat() * 14f),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (88_000 / speed.coerceIn(0.25f, 3f)).toInt(),
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "glass_ribbons_time"
    )

    val agslShader = remember(palette) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                RuntimeShader(GLASS_RIBBONS_AGSL_SHADER).apply {
                    setFloatUniform("uGlow", palette.glow.red, palette.glow.green, palette.glow.blue)
                    setFloatUniform("uDeep", palette.deep.red, palette.deep.green, palette.deep.blue)
                    setFloatUniform("uGround", palette.ground.red, palette.ground.green, palette.ground.blue)
                }
            }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.ground)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                agslShader.setFloatUniform("uRes", size.width, size.height)
                agslShader.setFloatUniform("uTime", timePhase)
                agslShader.setFloatUniform("uCols", columns.coerceAtLeast(4).toFloat())
                drawRect(brush = ShaderBrush(agslShader), size = size)
            } else {
                drawGlassRibbonsCanvasFallback(
                    palette = palette,
                    columns = columns.coerceAtLeast(4),
                    time = timePhase
                )
            }

            // Soft vignette to keep centered auth/payment cards crisp on TV
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        palette.ground.copy(alpha = 0.25f),
                        palette.ground.copy(alpha = 0.68f)
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = maxOf(size.width, size.height) * 0.78f
                ),
                size = size
            )
        }

        content()
    }
}

private fun DrawScope.drawGlassRibbonsCanvasFallback(
    palette: CineGlassRibbonsPalette,
    columns: Int,
    time: Float
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // Base dark blue ground gradient
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                palette.ground,
                palette.deep.copy(alpha = 0.22f),
                palette.ground
            )
        ),
        size = size
    )

    // Backlight luminous waves & drifting orbs (behind the cylindrical glass ribbons)
    for (i in 0 until 3) {
        val fi = i.toFloat()
        val cx = w * (0.5f + 0.34f * sin(time * 0.13f + fi * 2.4f))
        val cy = h * (0.5f + 0.28f * cos(time * 0.11f + fi * 1.7f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.glow.copy(alpha = 0.38f - fi * 0.06f),
                    palette.deep.copy(alpha = 0.20f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = h * (0.48f + fi * 0.08f)
            ),
            radius = h * (0.48f + fi * 0.08f),
            center = Offset(cx, cy)
        )
    }

    // 3 flowing diagonal/horizontal light beams
    val steps = 28
    for (beam in 0 until 3) {
        val fi = beam.toFloat()
        val beamPath = Path()
        for (step in 0..steps) {
            val frac = step.toFloat() / steps.toFloat()
            val px = frac * w
            val normX = (px / h)
            val normY = 0.5f +
                0.28f * sin(normX * (0.9f + fi * 0.35f) + time * (0.21f + fi * 0.07f) + fi * 2.1f) +
                0.10f * sin(normX * 2.7f - time * 0.30f + fi)
            val py = (1f - normY) * h
            if (step == 0) beamPath.moveTo(px, py) else beamPath.lineTo(px, py)
        }
        drawPath(
            path = beamPath,
            color = palette.glow.copy(alpha = 0.20f * (1f - fi * 0.18f)),
            style = Stroke(width = h * (0.11f - fi * 0.015f))
        )
        drawPath(
            path = beamPath,
            color = Color(0xFFDCEBFF).copy(alpha = 0.18f * (1f - fi * 0.2f)),
            style = Stroke(width = h * 0.024f)
        )
    }

    // Swaying cylindrical glass ribbons with shoulder specular highlights and dark seams
    val colWidth = w / columns.toFloat()
    val segs = 22
    fun bendOffsetPx(yFrac: Float): Float {
        val normY = 1f - yFrac
        val bend = 0.18f * sin(normY * 2.1f + time * 0.35f) + 0.06f * sin(normY * 5.3f - time * 0.50f)
        return bend * h
    }

    for (col in -1..(columns + 1)) {
        val leftX0 = col * colWidth
        val rightX0 = (col + 1) * colWidth

        val ribbonPath = Path().apply {
            for (s in 0..segs) {
                val yf = s.toFloat() / segs.toFloat()
                val x = leftX0 - bendOffsetPx(yf)
                val y = yf * h
                if (s == 0) moveTo(x, y) else lineTo(x, y)
            }
            for (s in segs downTo 0) {
                val yf = s.toFloat() / segs.toFloat()
                val x = rightX0 - bendOffsetPx(yf)
                val y = yf * h
                lineTo(x, y)
            }
            close()
        }

        val midBend = bendOffsetPx(0.5f)
        val xStart = leftX0 - midBend
        val xEnd = rightX0 - midBend
        val colPulse = 0.55f + 0.45f * sin(time * 0.25f + col * 1.15f)

        clipPath(ribbonPath) {
            // Cylindrical lens shading across the ribbon width (dark center, bright shoulders)
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.00f to palette.ground.copy(alpha = 0.88f),
                        0.10f to palette.glow.copy(alpha = 0.34f * colPulse),
                        0.22f to palette.deep.copy(alpha = 0.28f),
                        0.50f to palette.ground.copy(alpha = 0.42f),
                        0.78f to palette.deep.copy(alpha = 0.30f),
                        0.90f to palette.glow.copy(alpha = 0.38f * (1.25f - colPulse * 0.4f)),
                        1.00f to palette.ground.copy(alpha = 0.90f)
                    ),
                    startX = xStart,
                    endX = xEnd
                ),
                topLeft = Offset(minOf(xStart, xEnd) - h * 0.3f, 0f),
                size = Size(colWidth + h * 0.6f, h)
            )

            // Refracted horizontal light caustic inside each cylindrical glass column
            val causticY = h * (0.48f + 0.26f * sin(col * 0.9f + time * 0.24f))
            val causticIntensity = exp(-((col - columns * 0.5f) / (columns * 0.48f)).pow(2f))
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        palette.glow.copy(alpha = 0.28f * causticIntensity),
                        Color(0xFFE0EEFF).copy(alpha = 0.16f * causticIntensity),
                        palette.glow.copy(alpha = 0.20f * causticIntensity),
                        Color.Transparent
                    ),
                    startY = causticY - h * 0.18f,
                    endY = causticY + h * 0.18f
                ),
                topLeft = Offset(minOf(xStart, xEnd) - h * 0.3f, causticY - h * 0.18f),
                size = Size(colWidth + h * 0.6f, h * 0.36f)
            )
        }

        // Crisp dark seam separating adjacent glass ribbons (matching Image 2 & Image 3)
        val seamPath = Path().apply {
            for (s in 0..segs) {
                val yf = s.toFloat() / segs.toFloat()
                val x = leftX0 - bendOffsetPx(yf)
                val y = yf * h
                if (s == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = seamPath,
            color = palette.ground.copy(alpha = 0.92f),
            style = Stroke(width = 3.2f)
        )
        drawPath(
            path = seamPath,
            color = palette.glow.copy(alpha = 0.18f),
            style = Stroke(width = 1.1f)
        )
    }
}
