package com.nuvio.tv.ui.screens.account

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val CineAuthTextPrimary = Color(0xFFF3F6FC)
internal val CineAuthTextSecondary = Color(0xFF93A1B8)
internal val CineAuthTextMuted = Color(0xFF69768E)
internal val CineAuthAccentBlue = Color(0xFF2563EB)
internal val CineAuthAccentBlueBright = Color(0xFF3B82F6)
internal val CineAuthAccentBlueSoft = Color(0xFF60A5FA)
internal val CineAuthCardGlass = Color(0xFF0A0F19).copy(alpha = 0.92f)
internal val CineAuthFieldBg = Color(0xFF0D1119)
internal val CineAuthFieldBorder = Color(0xFF1F2B42)
internal val CineAuthSecondaryBg = Color(0xFF101520)
internal val CineAuthSecondaryBorder = Color(0xFF253552)

private val SmokePaperColor = Color(0xFF0B0E14)
private val SmokeUnderSheetBackColor = Color(0xFF121723)
private val SmokeUnderSheetMidColor = Color(0xFF0E121C)
private val SmokeBlueDeep = Color(0xFF1D4ED8)
private val SmokeBluePrimary = Color(0xFF2563EB)
private val SmokeBlueBright = Color(0xFF3B82F6)
private val SmokeBlueGlow = Color(0xFF60A5FA)
private val LoginBackdropDeep = Color(0xFF05070C)
private val LoginBackdropWash = Color(0xFF0B1633)
private val LoginNavyGlowDeep = Color(0xFF1E3A8A)

private const val SMOKE_AGSL_SHADER = """
uniform float2 uRes;
uniform float uTime;
uniform float2 uMouse;

float hash(float2 p) {
    p = fract(p * float2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
        mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    float2x2 r = float2x2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = r * p * 2.02 + float2(1.7, 9.2);
        a *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0, 1.0));
    float2 uv = float2(fragCoord.x / res.x, 1.0 - (fragCoord.y / res.y));
    float ar = res.x / res.y;
    float2 p = float2(uv.x * ar, uv.y) * 1.25;
    float t = uTime * 0.07;

    float2 mousePos = float2(uMouse.x * ar, 1.0 - uMouse.y) * 1.25;
    float2 d = p - mousePos;
    float k = exp(-dot(d, d) * 1.6);
    p += float2(-d.y, d.x) * k * 0.55;

    float2 q = float2(fbm(p + float2(0.0, t)), fbm(p + float2(5.2, 1.3) - t * 0.8));
    float2 r = float2(
        fbm(p + 3.0 * q + float2(1.7, 9.2) + t * 1.2),
        fbm(p + 3.0 * q + float2(8.3, 2.8) - t)
    );
    float f = fbm(p + 2.6 * r + float2(t * 0.4, -t * 0.3));

    float smoke = smoothstep(0.30, 0.85, f);
    smoke *= smoke;
    float wisp = smoothstep(0.55, 0.75, f) * (1.0 - smoothstep(0.75, 0.95, f));
    float vein = (1.0 - smoothstep(0.0, 0.048, abs(f - 0.58))) * smoothstep(0.38, 0.64, r.y);
    float deepVein = (1.0 - smoothstep(0.0, 0.14, abs(f - 0.58))) * smoothstep(0.34, 0.66, r.y);

    float3 night = mix(float3(0.022, 0.026, 0.038), float3(0.032, 0.040, 0.062), uv.y);
    float3 smokeBody = float3(0.18, 0.23, 0.33);
    float3 cobaltGlow = float3(0.07, 0.22, 0.58);
    float3 strongBlue = float3(0.16, 0.44, 0.96);
    float3 iceBlueCore = float3(0.38, 0.68, 1.00);

    float3 col = night
        + smokeBody * smoke * 0.72
        + float3(0.24, 0.42, 0.76) * wisp * 0.16
        + cobaltGlow * deepVein * 0.36
        + strongBlue * vein * 0.88
        + iceBlueCore * vein * vein * 0.26;

    col += (hash(fragCoord + fract(t)) - 0.5) / 255.0;
    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

@Composable
internal fun CineSmokePaperCard(
    modifier: Modifier = Modifier,
    cornerRadius: Int = 26,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cineTvSmokeDrift")
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 40f,
        targetValue = 180f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 280_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "smokeTime"
    )

    val ambientX = sin((driftPhase * 0.22f).toDouble()).toFloat() * 0.06f
    val ambientY = cos((driftPhase * 0.17f).toDouble()).toFloat() * 0.05f
    val effectivePointer = Offset(
        x = (0.64f + ambientX).coerceIn(0.05f, 0.95f),
        y = (0.42f + ambientY).coerceIn(0.05f, 0.95f)
    )

    val cardShape = RoundedCornerShape(cornerRadius.dp)

    Box(modifier = modifier.padding(6.dp)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = -1.2f }
                .background(SmokeUnderSheetBackColor, cardShape)
                .border(1.dp, SmokeBluePrimary.copy(alpha = 0.18f), cardShape)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = 0.8f }
                .shadow(14.dp, cardShape, ambientColor = Color.Black, spotColor = Color(0xFF0B1F4A))
                .background(SmokeUnderSheetMidColor, cardShape)
                .border(1.dp, SmokeBlueBright.copy(alpha = 0.20f), cardShape)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .shadow(22.dp, cardShape, ambientColor = Color.Black, spotColor = SmokeBlueDeep.copy(alpha = 0.45f))
                .clip(cardShape)
                .background(SmokePaperColor)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            SmokeBlueGlow.copy(alpha = 0.26f),
                            Color(0xFF1E293B).copy(alpha = 0.55f),
                            SmokeBlueDeep.copy(alpha = 0.22f)
                        )
                    ),
                    shape = cardShape
                )
        ) {
            CineSmokeShaderSurface(
                time = driftPhase,
                pointerNormalized = effectivePointer,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xFF05070B).copy(alpha = 0.52f),
                            0.30f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1f to Color(0xFF05070B).copy(alpha = 0.86f)
                        )
                    )
            )
            CinePaperGrainOverlay(alpha = 0.04f, modifier = Modifier.matchParentSize())
            content()
        }
    }
}

@Composable
private fun CineSmokeShaderSurface(
    time: Float,
    pointerNormalized: Offset,
    modifier: Modifier = Modifier
) {
    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                RuntimeShader(SMOKE_AGSL_SHADER).also { shader ->
                    shader.setFloatUniform("uRes", 128f, 128f)
                    shader.setFloatUniform("uTime", 40f)
                    shader.setFloatUniform("uMouse", 0.64f, 0.42f)
                }
            }.getOrNull()
        } else {
            null
        }
    }

    if (runtimeShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val width = size.width.coerceAtLeast(1f)
            val height = size.height.coerceAtLeast(1f)
            runtimeShader.setFloatUniform("uRes", width, height)
            runtimeShader.setFloatUniform("uTime", time)
            runtimeShader.setFloatUniform("uMouse", pointerNormalized.x, pointerNormalized.y)
            drawRect(brush = ShaderBrush(runtimeShader))
        }
    } else {
        CineSmokeFallbackCanvas(
            time = time,
            pointerNormalized = pointerNormalized,
            modifier = modifier
        )
    }
}

private data class GrainDot(
    val nx: Float,
    val ny: Float,
    val radius: Float,
    val isLight: Boolean,
    val alphaFactor: Float
)

private val PaperGrainDots: List<GrainDot> by lazy {
    List(300) { idx ->
        val f = idx.toFloat()
        val nx = (((sin((f * 12.9898 + 78.233)) * 43758.5453) % 1.0) + 1.0).toFloat() % 1f
        val ny = (((sin((f * 93.9898 + 19.133)) * 28411.1237) % 1.0) + 1.0).toFloat() % 1f
        val seed = (((sin((f * 41.321 + 7.71)) * 15731.743) % 1.0) + 1.0).toFloat() % 1f
        GrainDot(
            nx = nx,
            ny = ny,
            radius = 0.7f + seed * 1.1f,
            isLight = seed > 0.42f,
            alphaFactor = 0.45f + seed * 0.55f
        )
    }
}

@Composable
internal fun CinePaperGrainOverlay(
    alpha: Float = 0.035f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        PaperGrainDots.forEach { dot ->
            drawCircle(
                color = if (dot.isLight) Color(0xFFCFD9EC) else Color.Black,
                radius = dot.radius,
                center = Offset(dot.nx * w, dot.ny * h),
                alpha = alpha * dot.alphaFactor
            )
        }
    }
}

private data class PlumeSpec(
    val nx: Float,
    val ny: Float,
    val radiusFraction: Float,
    val rotationDeg: Float,
    val color: Color,
    val alpha: Float,
    val phase: Float
)

@Composable
private fun CineSmokeFallbackCanvas(
    time: Float,
    pointerNormalized: Offset,
    modifier: Modifier = Modifier
) {
    val pathPrimary = remember { Path() }
    val pathSecondary = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val t = time * 0.45f
        val px = (pointerNormalized.x - 0.5f) * w * 0.14f
        val py = (pointerNormalized.y - 0.5f) * h * 0.14f

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF07090E), Color(0xFF0B1019), Color(0xFF05070B))
            )
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    SmokeBlueDeep.copy(alpha = 0.24f),
                    Color(0xFF0B1D44).copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = Offset(w * 0.22f + px * 0.5f, h * 0.78f + py * 0.5f),
                radius = maxOf(w, h) * 0.78f
            ),
            center = Offset(w * 0.22f + px * 0.5f, h * 0.78f + py * 0.5f),
            radius = maxOf(w, h) * 0.78f
        )

        val plumes = listOf(
            PlumeSpec(0.24f, 0.74f, 0.54f, -22f, Color(0xFF1B2436), 0.52f, 0.0f),
            PlumeSpec(0.46f, 0.54f, 0.62f, 18f, Color(0xFF232E44), 0.46f, 1.3f),
            PlumeSpec(0.68f, 0.34f, 0.56f, -15f, Color(0xFF182030), 0.48f, 2.7f),
            PlumeSpec(0.35f, 0.38f, 0.46f, 31f, Color(0xFF26334D), 0.32f, 4.1f)
        )
        plumes.forEach { plume ->
            val driftX = sin((t * 0.55f + plume.phase).toDouble()).toFloat() * w * 0.055f
            val driftY = cos((t * 0.42f + plume.phase * 1.2f).toDouble()).toFloat() * h * 0.055f
            val center = Offset(
                x = w * plume.nx + driftX + px * 0.45f,
                y = h * plume.ny + driftY + py * 0.45f
            )
            val radius = maxOf(w, h) * plume.radiusFraction
            withTransform({
                rotate(plume.rotationDeg + sin((t * 0.2f + plume.phase).toDouble()).toFloat() * 8f, center)
                scale(1.35f, 0.78f, center)
            }) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            plume.color.copy(alpha = plume.alpha),
                            plume.color.copy(alpha = plume.alpha * 0.45f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    center = center,
                    radius = radius
                )
            }
        }

        drawSmokeVeinPath(pathPrimary, w, h, t, 0f, Offset(px, py), 0.94f, 0.08f)
        drawVeinStrokes(
            path = pathPrimary,
            haloWidth = 34.dp.toPx(),
            midWidth = 13.dp.toPx(),
            coreWidth = 3.2.dp.toPx(),
            coreColor = SmokeBlueGlow,
            midColor = SmokeBluePrimary,
            haloColor = SmokeBlueDeep,
            size = Size(w, h)
        )

        drawSmokeVeinPath(pathSecondary, w, h, t * 0.85f, (PI * 0.65).toFloat(), Offset(-px * 0.7f, py * 0.8f), 0.82f, 0.16f)
        drawVeinStrokes(
            path = pathSecondary,
            haloWidth = 26.dp.toPx(),
            midWidth = 9.dp.toPx(),
            coreWidth = 2.4.dp.toPx(),
            coreColor = SmokeBlueBright,
            midColor = SmokeBlueDeep,
            haloColor = Color(0xFF102A6B),
            size = Size(w, h)
        )
    }
}

private fun drawSmokeVeinPath(
    path: Path,
    w: Float,
    h: Float,
    t: Float,
    phase: Float,
    eddy: Offset,
    yStart: Float,
    yEnd: Float
) {
    path.reset()
    val sway1 = sin((t * 0.65f + phase).toDouble()).toFloat()
    val sway2 = cos((t * 0.52f + phase * 1.3f).toDouble()).toFloat()
    val sway3 = sin((t * 0.81f + phase * 0.7f).toDouble()).toFloat()
    path.moveTo(w * (0.06f + sway1 * 0.05f), h * yStart)
    path.cubicTo(
        w * (0.36f + sway2 * 0.14f) + eddy.x * 0.8f, h * (0.78f + sway1 * 0.08f) + eddy.y * 0.6f,
        w * (0.14f - sway3 * 0.12f) + eddy.x * 0.9f, h * (0.52f + sway2 * 0.09f) + eddy.y * 0.8f,
        w * (0.48f + sway1 * 0.11f) + eddy.x * 0.6f, h * (0.46f - sway3 * 0.08f) + eddy.y * 0.7f
    )
    path.cubicTo(
        w * (0.78f + sway3 * 0.13f) + eddy.x * 0.5f, h * (0.41f + sway1 * 0.09f) + eddy.y * 0.4f,
        w * (0.56f - sway2 * 0.12f), h * (0.22f - sway3 * 0.07f),
        w * (0.90f + sway2 * 0.06f), h * yEnd
    )
}

private fun DrawScope.drawVeinStrokes(
    path: Path,
    haloWidth: Float,
    midWidth: Float,
    coreWidth: Float,
    coreColor: Color,
    midColor: Color,
    haloColor: Color,
    size: Size
) {
    val start = Offset(0f, size.height)
    val end = Offset(size.width, 0f)
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.20f to haloColor.copy(alpha = 0.24f),
            0.58f to haloColor.copy(alpha = 0.30f),
            1f to Color.Transparent,
            start = start,
            end = end
        ),
        style = Stroke(width = haloWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.18f to midColor.copy(alpha = 0.48f),
            0.62f to midColor.copy(alpha = 0.58f),
            1f to Color.Transparent,
            start = start,
            end = end
        ),
        style = Stroke(width = midWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.22f to coreColor.copy(alpha = 0.78f),
            0.60f to coreColor.copy(alpha = 0.86f),
            1f to Color.Transparent,
            start = start,
            end = end
        ),
        style = Stroke(width = coreWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

@Composable
internal fun CineAnimatedAtmosphere(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val transition = rememberInfiniteTransition(label = "cineTvAtmosphere")
    val topGlowPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "topGlowPulse"
    )
    val bottomGlowPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bottomGlowPulse"
    )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            drawRect(
                brush = Brush.verticalGradient(
                    0f to LoginBackdropWash.copy(alpha = 0.44f),
                    0.42f to LoginNavyGlowDeep.copy(alpha = 0.14f),
                    1f to LoginBackdropDeep.copy(alpha = 0.90f)
                )
            )
            val topRadius = maxOf(w, h) * (0.62f + topGlowPulse * 0.05f)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to CineAuthAccentBlue.copy(alpha = 0.14f + topGlowPulse * 0.10f),
                    0.5f to LoginNavyGlowDeep.copy(alpha = 0.09f),
                    1f to Color.Transparent,
                    center = Offset(w * 0.5f, h * 0.06f),
                    radius = topRadius
                ),
                radius = topRadius,
                center = Offset(w * 0.5f, h * 0.06f)
            )
            val bottomRadius = maxOf(w, h) * (0.68f + bottomGlowPulse * 0.07f)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to CineAuthAccentBlueBright.copy(alpha = 0.10f + bottomGlowPulse * 0.09f),
                    0.55f to LoginNavyGlowDeep.copy(alpha = 0.07f),
                    1f to Color.Transparent,
                    center = Offset(w * 0.5f, h * 0.96f),
                    radius = bottomRadius
                ),
                radius = bottomRadius,
                center = Offset(w * 0.5f, h * 0.96f)
            )
        }
        content()
    }
}

internal fun DrawScope.drawCineCardLightBeamsAndCorners(
    cycle: Float,
    haloBreath: Float,
    cornerRadiusPx: Float
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val beamThickness = 2.4.dp.toPx()
    val haloThickness = 6.dp.toPx()
    val coreColor = Color.White.copy(alpha = 0.85f)
    val midBlue = CineAuthAccentBlueSoft.copy(alpha = 0.72f)
    val edgeBlue = CineAuthAccentBlue.copy(alpha = 0.28f)
    val pad = beamThickness * 0.5f

    val pTop = (cycle % 1f)
    val topLen = w * 0.52f
    val topStartX = -topLen + pTop * (w + topLen * 1.4f)
    val topBrush = Brush.horizontalGradient(
        colors = listOf(Color.Transparent, edgeBlue, midBlue, coreColor, midBlue, Color.Transparent),
        startX = topStartX,
        endX = topStartX + topLen
    )
    drawLine(brush = topBrush, start = Offset(0f, pad), end = Offset(w, pad), strokeWidth = beamThickness)
    drawLine(brush = topBrush, start = Offset(0f, pad), end = Offset(w, pad), strokeWidth = haloThickness, alpha = 0.25f)

    val pRight = ((cycle + 0.25f) % 1f)
    val rightLen = h * 0.52f
    val rightStartY = -rightLen + pRight * (h + rightLen * 1.4f)
    val rightBrush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, edgeBlue, midBlue, coreColor, midBlue, Color.Transparent),
        startY = rightStartY,
        endY = rightStartY + rightLen
    )
    drawLine(brush = rightBrush, start = Offset(w - pad, 0f), end = Offset(w - pad, h), strokeWidth = beamThickness)
    drawLine(brush = rightBrush, start = Offset(w - pad, 0f), end = Offset(w - pad, h), strokeWidth = haloThickness, alpha = 0.25f)

    val pBottom = ((cycle + 0.50f) % 1f)
    val bottomLen = w * 0.52f
    val bottomRightX = w + bottomLen - pBottom * (w + bottomLen * 1.4f)
    val bottomBrush = Brush.horizontalGradient(
        colors = listOf(Color.Transparent, midBlue, coreColor, midBlue, edgeBlue, Color.Transparent),
        startX = (bottomRightX - bottomLen).coerceAtLeast(-w),
        endX = bottomRightX.coerceAtMost(w * 2f)
    )
    drawLine(brush = bottomBrush, start = Offset(0f, h - pad), end = Offset(w, h - pad), strokeWidth = beamThickness)
    drawLine(brush = bottomBrush, start = Offset(0f, h - pad), end = Offset(w, h - pad), strokeWidth = haloThickness, alpha = 0.25f)

    val pLeft = ((cycle + 0.75f) % 1f)
    val leftLen = h * 0.52f
    val leftBottomY = h + leftLen - pLeft * (h + leftLen * 1.4f)
    val leftBrush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, midBlue, coreColor, midBlue, edgeBlue, Color.Transparent),
        startY = (leftBottomY - leftLen).coerceAtLeast(-h),
        endY = leftBottomY.coerceAtMost(h * 2f)
    )
    drawLine(brush = leftBrush, start = Offset(pad, 0f), end = Offset(pad, h), strokeWidth = beamThickness)
    drawLine(brush = leftBrush, start = Offset(pad, 0f), end = Offset(pad, h), strokeWidth = haloThickness, alpha = 0.25f)

    val cornerInset = (cornerRadiusPx * 0.28f).coerceAtLeast(5.dp.toPx())
    val spotRadius = 11.dp.toPx()
    val corners = listOf(
        Offset(cornerInset, cornerInset),
        Offset(w - cornerInset, cornerInset),
        Offset(w - cornerInset, h - cornerInset),
        Offset(cornerInset, h - cornerInset)
    )
    corners.forEachIndexed { idx, pt ->
        val phase = sin(((cycle + idx * 0.25f) * 2.0 * PI)).toFloat() * 0.5f + 0.5f
        val alpha = 0.16f + phase * 0.28f + haloBreath * 0.12f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = alpha * 0.85f),
                    CineAuthAccentBlueSoft.copy(alpha = alpha * 0.55f),
                    Color.Transparent
                ),
                center = pt,
                radius = spotRadius
            ),
            radius = spotRadius,
            center = pt
        )
    }
}
