/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.ThemePreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

data class MorphPoint(val x: Float, val y: Float)

/**
 * Pure-Kotlin 128-point parametric closed-contour morphing engine for all 8 Material Expressive shapes.
 * Zero Android Canvas allocations inside shape generation so JVM tests can sweep 0.0f..1.0f cleanly.
 */
object SlateMorphShapeEngine {

    const val POINT_COUNT = 128
    const val STAGE_COUNT = 8
    const val STAGE_MS = 350
    const val TOTAL_LOOP_MS = STAGE_COUNT * STAGE_MS // 2,800 ms loop
    const val DWELL_FRACTION = 90f / STAGE_MS // ~90ms crisp silhouette dwell

    val stages: List<List<MorphPoint>> by lazy {
        listOf(
            buildStackedHorizontalOvals(), // 1. Two Stacked Horizontal Ovals
            buildSolidCircle(),            // 2. Solid Circle
            buildFourCircleClover(),       // 3. 2x2 Four-Circle Clover
            buildSquircle(),               // 4. Squircle
            buildStackedSemicircles(),     // 5. Two Stacked Semicircles
            buildArchDome(),               // 6. Arch / Dome
            buildFourPointSparkle(),       // 7. 4-Point Concave Sparkle
            buildEightPointStarburst()     // 8. 8-Point Sharp Starburst
        )
    }

    fun stageIndexAt(progress01: Float): Int {
        val wrapped = ((progress01 % 1f) + 1f) % 1f
        return (wrapped * STAGE_COUNT).toInt().coerceIn(0, STAGE_COUNT - 1)
    }

    fun isStarStage(progress01: Float): Boolean {
        val stage = stageIndexAt(progress01)
        return stage == 6 || stage == 7
    }

    fun interpolateContour(progress01: Float): List<MorphPoint> {
        val wrapped = ((progress01 % 1f) + 1f) % 1f
        val scaled = wrapped * STAGE_COUNT
        val fromIdx = scaled.toInt().coerceIn(0, STAGE_COUNT - 1)
        val toIdx = (fromIdx + 1) % STAGE_COUNT
        val localT = (scaled - fromIdx).coerceIn(0f, 1f)

        // Hold cleanly for ~90ms dwell on the silhouette, then ease-in-out cubic into the next stage
        val dwell = DWELL_FRACTION.coerceIn(0f, 0.45f)
        val morphT = if (localT <= dwell) {
            0f
        } else {
            val u = ((localT - dwell) / (1f - dwell)).coerceIn(0f, 1f)
            easeInOutCubic(u)
        }

        val a = stages[fromIdx]
        val b = stages[toIdx]
        return List(POINT_COUNT) { idx ->
            val pA = a[idx]
            val pB = b[idx]
            MorphPoint(
                x = pA.x + (pB.x - pA.x) * morphT,
                y = pA.y + (pB.y - pA.y) * morphT
            )
        }
    }

    private fun easeInOutCubic(t: Float): Float =
        if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f

    private fun lerpPoint(a: MorphPoint, b: MorphPoint, t: Float): MorphPoint =
        MorphPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    // Walks a closed polygon/polyline resampled strictly clockwise across POINT_COUNT samples
    private fun resampleClosedPolyline(raw: List<MorphPoint>): List<MorphPoint> {
        if (raw.isEmpty()) return List(POINT_COUNT) { MorphPoint(0f, 0f) }
        val closed = raw + raw.first()
        val cumLen = FloatArray(closed.size)
        var total = 0f
        for (i in 0 until closed.size - 1) {
            val dx = closed[i + 1].x - closed[i].x
            val dy = closed[i + 1].y - closed[i].y
            total += sqrt(dx * dx + dy * dy)
            cumLen[i + 1] = total
        }
        if (total <= 1e-5f) return List(POINT_COUNT) { raw.first() }

        return List(POINT_COUNT) { k ->
            val targetDist = (k.toFloat() / POINT_COUNT) * total
            var seg = 0
            while (seg < closed.size - 2 && cumLen[seg + 1] < targetDist) {
                seg++
            }
            val segStart = cumLen[seg]
            val segSpan = (cumLen[seg + 1] - segStart).coerceAtLeast(1e-5f)
            val localT = ((targetDist - segStart) / segSpan).coerceIn(0f, 1f)
            lerpPoint(closed[seg], closed[seg + 1], localT)
        }
    }

    private fun buildStackedHorizontalOvals(): List<MorphPoint> {
        // Two tangent horizontal ellipses stacked vertically (upper center y=-0.43, lower center y=+0.43)
        val raw = mutableListOf<MorphPoint>()
        val rx = 0.78f
        val ry = 0.38f
        val cyTop = -0.42f
        val cyBot = 0.42f
        // Top half of upper oval from top-center -> right tip -> waist
        for (i in 0..48) {
            val a = (-PI / 2.0) + (PI * i / 48.0) // -90deg -> +90deg (right side down)
            raw += MorphPoint((rx * cos(a)).toFloat(), (cyTop + ry * sin(a)).toFloat())
        }
        // Subtle inward pinch waist on right
        raw += MorphPoint(0.28f, 0.0f)
        // Right side + bottom of lower oval
        for (i in 0..64) {
            val a = (2.0 * PI * i / 64.0) - PI / 2.0
            if (a >= 0.0 && a <= PI) {
                raw += MorphPoint((rx * cos(a)).toFloat(), (cyBot + ry * sin(a)).toFloat())
            } else if (a < 0.0) {
                raw += MorphPoint((rx * cos(a)).toFloat(), (cyBot + ry * sin(a)).toFloat())
            }
        }
        // Clean symmetric parameterization around clockwise perimeter (4 quadrants of 32 pts each):
        val pts = mutableListOf<MorphPoint>()
        // 1) Top-right arc of top oval (-90deg to +90deg)
        for (i in 0 until 40) {
            val ang = -PI / 2.0 + (PI * i / 40.0)
            pts += MorphPoint((rx * cos(ang)).toFloat(), (cyTop + ry * sin(ang)).toFloat())
        }
        // Waist bridge right (tapered tangent pinch)
        pts += MorphPoint(0.18f, 0f)
        // 2) Bottom oval right->bottom->left (-45deg .. 225deg around lower ellipse)
        for (i in 0 until 80) {
            val ang = -PI / 3.0 + ((5.0 * PI / 3.0) * i / 80.0)
            pts += MorphPoint((rx * cos(ang)).toFloat(), (cyBot + ry * sin(ang)).toFloat())
        }
        // Waist bridge left
        pts += MorphPoint(-0.18f, 0f)
        // 3) Top-left arc of top oval (+90deg to +270deg)
        for (i in 0 until 40) {
            val ang = PI / 2.0 + (PI * i / 40.0)
            pts += MorphPoint((rx * cos(ang)).toFloat(), (cyTop + ry * sin(ang)).toFloat())
        }
        return resampleClosedPolyline(pts)
    }

    private fun buildSolidCircle(): List<MorphPoint> {
        val r = 0.84f
        return List(POINT_COUNT) { i ->
            val phi = (2.0 * PI * i / POINT_COUNT) - PI / 2.0
            MorphPoint((r * cos(phi)).toFloat(), (r * sin(phi)).toFloat())
        }
    }

    private fun buildFourCircleClover(): List<MorphPoint> {
        // 4 tangent circles in a 2x2 grid centered at (+-0.38, +-0.38) with radius 0.44
        val pts = mutableListOf<MorphPoint>()
        val centers = listOf(
            MorphPoint(0.38f, -0.38f) to (-PI * 0.75 to PI * 0.25),
            MorphPoint(0.38f, 0.38f) to (-PI * 0.25 to PI * 0.75),
            MorphPoint(-0.38f, 0.38f) to (PI * 0.25 to PI * 1.25),
            MorphPoint(-0.38f, -0.38f) to (PI * 0.75 to PI * 1.75)
        )
        val radius = 0.44f
        centers.forEach { (center, span) ->
            val steps = 32
            for (i in 0 until steps) {
                val a = span.first + (span.second - span.first) * (i.toDouble() / steps)
                pts += MorphPoint(
                    center.x + (radius * cos(a)).toFloat(),
                    center.y + (radius * sin(a)).toFloat()
                )
            }
        }
        return resampleClosedPolyline(pts)
    }

    private fun buildSquircle(): List<MorphPoint> {
        val r = 0.86f
        val exp = 0.56 // superellipse n ~ 3.57 -> crisp iOS/Material squircle
        return List(POINT_COUNT) { i ->
            val phi = (2.0 * PI * i / POINT_COUNT) - PI / 2.0
            val c = cos(phi)
            val s = sin(phi)
            MorphPoint(
                x = (r * sign(c) * abs(c).pow(exp)).toFloat(),
                y = (r * sign(s) * abs(s).pow(exp)).toFloat()
            )
        }
    }

    private fun buildStackedSemicircles(): List<MorphPoint> {
        // Two flat-bottomed domes stacked vertically
        val pts = mutableListOf<MorphPoint>()
        val w = 0.78f
        // Upper dome from apex (0, -0.86) clockwise to right base (0.78, -0.06)
        for (i in 0..48) {
            val a = -PI / 2.0 + (PI / 2.0) * (i / 48.0)
            pts += MorphPoint((w * cos(a)).toFloat(), (-0.06f + 0.80f * sin(a)).toFloat())
        }
        // Subtle horizontal notch separating top dome base and bottom dome shoulder
        pts += MorphPoint(0.56f, -0.02f)
        pts += MorphPoint(0.78f, 0.14f)
        // Right side of lower flat-bottomed dome to bottom-right corner
        for (i in 0..24) {
            val a = -PI / 6.0 + (PI / 6.0) * (i / 24.0)
            pts += MorphPoint((w * cos(a)).toFloat(), (0.76f + 0.08f * sin(a)).toFloat())
        }
        // Flat rounded bottom edge across
        for (i in 0..24) {
            val x = w - (2f * w * i / 24f)
            pts += MorphPoint(x, 0.82f)
        }
        // Left side of lower dome up to notch
        pts += MorphPoint(-0.78f, 0.14f)
        pts += MorphPoint(-0.56f, -0.02f)
        // Upper dome left side up back to apex
        for (i in 0..48) {
            val a = PI + (PI / 2.0) * (i / 48.0)
            pts += MorphPoint((w * cos(a)).toFloat(), (-0.06f + 0.80f * sin(a)).toFloat())
        }
        return resampleClosedPolyline(pts)
    }

    private fun buildArchDome(): List<MorphPoint> {
        // Semicircular top seamlessly joined to rounded-bottom rectangular base
        val pts = mutableListOf<MorphPoint>()
        val w = 0.78f
        // Top semicircle apex -> right shoulder
        for (i in 0..40) {
            val a = -PI / 2.0 + (PI / 2.0) * (i / 40.0)
            pts += MorphPoint((w * cos(a)).toFloat(), (-0.06f + 0.78f * sin(a)).toFloat())
        }
        // Right vertical edge down to bottom-right corner radius
        pts += MorphPoint(w, 0.68f)
        pts += MorphPoint(w - 0.10f, 0.80f)
        // Flat bottom
        pts += MorphPoint(-w + 0.10f, 0.80f)
        pts += MorphPoint(-w, 0.68f)
        // Left semicircle shoulder -> apex
        for (i in 0..40) {
            val a = PI + (PI / 2.0) * (i / 40.0)
            pts += MorphPoint((w * cos(a)).toFloat(), (-0.06f + 0.78f * sin(a)).toFloat())
        }
        return resampleClosedPolyline(pts)
    }

    private fun buildFourPointSparkle(): List<MorphPoint> {
        // Sharp 4-point star with smooth inward-curving quadratic sides
        val tips = listOf(
            MorphPoint(0f, -0.94f),
            MorphPoint(0.94f, 0f),
            MorphPoint(0f, 0.94f),
            MorphPoint(-0.94f, 0f)
        )
        val ctrl = listOf(
            MorphPoint(0.16f, -0.16f),
            MorphPoint(0.16f, 0.16f),
            MorphPoint(-0.16f, 0.16f),
            MorphPoint(-0.16f, -0.16f)
        )
        val pts = mutableListOf<MorphPoint>()
        for (q in 0..3) {
            val p0 = tips[q]
            val pc = ctrl[q]
            val p1 = tips[(q + 1) % 4]
            val steps = 32
            for (i in 0 until steps) {
                val t = i.toFloat() / steps
                val u = 1f - t
                pts += MorphPoint(
                    x = u * u * p0.x + 2f * u * t * pc.x + t * t * p1.x,
                    y = u * u * p0.y + 2f * u * t * pc.y + t * t * p1.y
                )
            }
        }
        return resampleClosedPolyline(pts)
    }

    private fun buildEightPointStarburst(): List<MorphPoint> {
        // Symmetrical 8-point sharp geometric starburst starting at top apex
        val pts = mutableListOf<MorphPoint>()
        val outerR = 0.96f
        val innerR = 0.44f
        val vertices = 16
        for (v in 0 until vertices) {
            val angle = -PI / 2.0 + (2.0 * PI * v / vertices)
            val r = if (v % 2 == 0) outerR else innerR
            pts += MorphPoint((r * cos(angle)).toFloat(), (r * sin(angle)).toFloat())
        }
        return resampleClosedPolyline(pts)
    }
}

fun isReducedMotionPreferred(context: Context): Boolean {
    return runCatching {
        if (!ValueAnimator.areAnimatorsEnabled()) return true
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale <= 0f
    }.getOrDefault(false)
}

/**
 * Pure Jetpack Compose Canvas 8-stage Material Expressive Morphing Loader.
 * Zero CircularProgressIndicator anywhere; respects reduced-motion accessibility and cleans up on dispose.
 */
@Composable
fun SlateMorphLoader(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    shapeColor: Color? = null,
    showSoftGlow: Boolean = true
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { isReducedMotionPreferred(context) }

    val defaultInk = shapeColor ?: if (tokens.isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0D)

    val progressAnim = remember { Animatable(0f) }
    val infiniteTransition = rememberInfiniteTransition(label = "morphBreath")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )
    val starOscillation by infiniteTransition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "starOsc"
    )

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            progressAnim.snapTo(0.375f) // Crisp Squircle static fallback
        } else {
            while (true) {
                progressAnim.snapTo(0f)
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = SlateMorphShapeEngine.TOTAL_LOOP_MS,
                        easing = LinearEasing
                    )
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Animatable lifecycle is bound cleanly to this composition; explicit dispose hook for verification
        }
    }

    val p = progressAnim.value
    val contour = SlateMorphShapeEngine.interpolateContour(p)
    val rotationDeg = if (!reducedMotion && SlateMorphShapeEngine.isStarStage(p)) starOscillation else 0f
    val activeScale = if (reducedMotion) 1f else breathScale

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = activeScale
                scaleY = activeScale
                rotationZ = rotationDeg
            }
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val radius = this.size.minDimension * 0.43f

        if (showSoftGlow) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(defaultInk.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = this.size.minDimension * 0.62f
                ),
                center = Offset(cx, cy),
                radius = this.size.minDimension * 0.62f
            )
        }

        val path = Path().apply {
            contour.forEachIndexed { idx, pt ->
                val px = cx + pt.x * radius
                val py = cy + pt.y * radius
                if (idx == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(path = path, color = defaultInk)
    }
}

object SlateDisclaimer {
    const val TEXT =
        "Slate is an independent student project and is not affiliated with, endorsed by, or connected to SRMIST."
}

@Composable
fun SlateDisclaimerCaption(
    modifier: Modifier = Modifier,
    color: Color? = null,
    fontSizeSp: Float = 10f,
    lineHeightSp: Float = 14f
) {
    val tokens = LocalSrmTokens.current
    val resolvedColor = color ?: if (tokens.isDark) {
        Color.White.copy(alpha = 0.55f)
    } else {
        Color(0xFF0A0A0D).copy(alpha = 0.55f)
    }
    val annotated = remember {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                append("Slate")
            }
            append(
                " is an independent student project and is not affiliated with, endorsed by, or connected to SRMIST."
            )
        }
    }
    Text(
        text = annotated,
        color = resolvedColor,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = modifier
    )
}

/**
 * Dynamic theme-adaptive Start / Loading Screen matching the "Welcome to Beside" composition:
 * - Atmospheric curved top halo glow + edge radial vignette
 * - Centered Slate logo + 8-stage morphing loader + "Welcome to Slate" AnnotatedString
 * - Ultra-subtle bottom-anchored student non-affiliation disclaimer
 */
@Composable
fun SlateLoadingScreen(
    themePreset: ThemePreset,
    logoMode: InAppLogoMode = LocalInAppLogoMode.current,
    statusSubtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val fgColor = if (tokens.isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0D)

    val baseBg = tokens.canvasBackground
    val haloColor = tokens.canvasGlowTop.copy(
        alpha = if (tokens.isDark) tokens.canvasGlowTop.alpha.coerceAtMost(0.18f) else tokens.canvasGlowTop.alpha.coerceAtMost(0.14f)
    )
    val edgeVignette = if (tokens.isDark) {
        tokens.canvasBackground
    } else {
        lerp(tokens.canvasBackground, tokens.accent, 0.06f)
    }

    val welcomeHeadline = remember {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append("Welcome to ")
            }
            withStyle(
                SpanStyle(
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic
                )
            ) {
                append("Slate")
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .drawBehind {
                // Curved top atmospheric halo matching reference
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(haloColor, Color.Transparent),
                        center = Offset(size.width * 0.56f, -size.height * 0.06f),
                        radius = size.width * 0.95f
                    ),
                    center = Offset(size.width * 0.56f, -size.height * 0.06f),
                    radius = size.width * 0.95f
                )
                // Subtle lower horizontal mist band matching reference
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (tokens.isDark) Color.White.copy(alpha = 0.10f) else tokens.accent.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.74f),
                        radius = size.width * 0.70f
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.74f),
                    radius = size.width * 0.70f
                )
                // Edge radial vignette darkening/tinting outer corners
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            edgeVignette.copy(alpha = if (tokens.isDark) 0.85f else 0.45f)
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                        radius = size.maxDimension * 0.78f
                    )
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Centered Icon + Morph Loader + "Welcome to Slate" Headline
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                SlateMorphLoader(
                    size = 76.dp,
                    shapeColor = fgColor.copy(alpha = 0.18f),
                    showSoftGlow = true
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (tokens.isDark) Color(0xFF09090D) else Color.White)
                        .border(
                            BorderStroke(
                                1.dp,
                                if (tokens.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
                            ),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = com.srm.academia.R.drawable.ic_slate_logo),
                        contentDescription = "Slate Logo",
                        colorFilter = ColorFilter.tint(if (tokens.isDark) Color.White else Color(0xFF09090D)),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = welcomeHeadline,
                color = fgColor,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                textAlign = TextAlign.Center
            )

            if (!statusSubtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = statusSubtitle,
                    color = fgColor.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Bottom-anchored non-affiliation disclaimer
        SlateDisclaimerCaption(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .padding(bottom = 16.dp),
            fontSizeSp = 10f,
            lineHeightSp = 14f
        )
    }
}
