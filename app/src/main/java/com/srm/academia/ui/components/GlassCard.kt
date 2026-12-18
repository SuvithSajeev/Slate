/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.ui.theme.LocalSlateLayoutTokens
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors

object OpaqueModalTokens {
    val DarkSurface = Color(0xFF141418)
    val LightSurface = Color(0xFFFFFFFF)
    val DarkBorder = Color(0xFF2A2A32)
    val LightBorder = Color(0xFFE2E4EC)
    val DarkFieldFill = Color(0xFF1C1C22)
    val LightFieldFill = Color(0xFFF3F4F8)
    val Scrim = Color.Black.copy(alpha = 0.72f)
    val CornerRadius = 24.dp
    val FieldCornerRadius = 14.dp
    val PrimaryActionPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
}

@Composable
fun OpaqueDialogContainer(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalSrmTokens.current
    val surfaceColor = tokens.modalSurface
    val borderColor = tokens.modalBorder
    val shape = RoundedCornerShape(OpaqueModalTokens.CornerRadius)
    val backdropInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OpaqueModalTokens.Scrim)
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = modifier
                .shadow(
                    elevation = 24.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.50f),
                    spotColor = Color.Black.copy(alpha = 0.50f)
                )
                .clip(shape)
                .background(surfaceColor)
                .border(BorderStroke(1.dp, borderColor), shape)
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = {}
                )
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LocalSlateLayoutTokens.current.cardRadius,
    contentPadding: PaddingValues = PaddingValues(LocalSlateLayoutTokens.current.cardPadding),
    @Suppress("UNUSED_PARAMETER") hasAmbientGlow: Boolean = false,
    @Suppress("UNUSED_PARAMETER") glowOffsetFactor: Offset = Offset(0.5f, 0.05f),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalSrmTokens.current
    val shape = RoundedCornerShape(cornerRadius)
    val fillColor = if (hasAmbientGlow) tokens.cardSurfaceElevated else tokens.cardSurface

    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.bouncyPress(enabled = true) else Modifier)
            .clip(shape)
            .background(fillColor)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun BentoTile(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalSrmTokens.current.bentoPrimaryContainer,
    contentColor: Color = LocalSrmTokens.current.onBentoPrimary,
    borderColor: Color = LocalSrmTokens.current.bentoPrimaryBorder,
    cornerRadius: Dp = LocalSlateLayoutTokens.current.bentoSmallRadius,
    contentPadding: PaddingValues = PaddingValues(LocalSlateLayoutTokens.current.bentoTilePadding),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val layout = LocalSlateLayoutTokens.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .defaultMinSize(minHeight = layout.minTouchTarget)
                        .bouncyPress(enabled = true)
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(containerColor)
            .then(if (borderColor != Color.Transparent) Modifier.border(BorderStroke(1.dp, borderColor), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
fun GroupedListContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LocalSlateLayoutTokens.current.cardRadius,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalSrmTokens.current
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.groupedContainer),
        content = content
    )
}

@Composable
fun GroupedListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = LocalSrmTokens.current.accent,
    showDivider: Boolean = true,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val tokens = LocalSrmTokens.current
    val layout = LocalSlateLayoutTokens.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = layout.minTouchTarget)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(layout.groupedRowPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(layout.chipRadius))
                        .background(leadingTint.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = leadingTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            } else if (showChevron) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = tokens.groupedDivider,
                modifier = Modifier.padding(start = if (leadingIcon != null) 56.dp else 14.dp)
            )
        }
    }
}

@Composable
fun SlateEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val tokens = LocalSrmTokens.current
    val layout = LocalSlateLayoutTokens.current
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = layout.cardRadius,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(layout.chipRadius))
                    .background(tokens.accent.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Surface(
                    onClick = onAction,
                    shape = RoundedCornerShape(50),
                    color = tokens.activePillBg,
                    modifier = Modifier.defaultMinSize(minHeight = layout.minTouchTarget)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.activePillFg
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CircleGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    highlighted: Boolean = false
) {
    val tokens = LocalSrmTokens.current
    val layout = LocalSlateLayoutTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = layout.minTouchTarget, minHeight = layout.minTouchTarget)
            .bouncyPress(enabled = true)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(if (highlighted) tokens.accent else tokens.cardSurfaceElevated)
                .border(1.dp, if (highlighted) tokens.accent else tokens.subtleBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (highlighted) tokens.onAccent else tokens.textPrimary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

enum class PillTone {
    SAFE,
    LOW,
    BORDERLINE,
    ACCENT,
    NEUTRAL
}

@Composable
fun StatusPill(
    text: String,
    tone: PillTone,
    modifier: Modifier = Modifier,
    leadingDot: Boolean = false
) {
    val tokens = LocalSrmTokens.current
    val (bg, fg) = when (tone) {
        PillTone.SAFE -> SemanticColors.SafeGreenBg to (
            if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
        )
        PillTone.LOW -> SemanticColors.LowRedBg to (
            if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
        )
        PillTone.BORDERLINE -> SemanticColors.BorderlineAmberBg to (
            if (tokens.isDark) SemanticColors.BorderlineAmberText else SemanticColors.BorderlineAmberTextLight
        )
        PillTone.ACCENT -> tokens.accent.copy(alpha = if (tokens.isDark) 0.22f else 0.14f) to tokens.accent
        PillTone.NEUTRAL -> (
            if (tokens.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
        ) to tokens.textSecondary
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
            ),
            maxLines = 1
        )
    }
}

/**
 * Shared Bento electric-gradient hero card (#6D44E5 -> #4823B3 in Royal Violet) matching mockup.
 */
@Composable
fun HeroGradientCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LocalSlateLayoutTokens.current.cardRadius,
    contentPadding: PaddingValues = PaddingValues(LocalSlateLayoutTokens.current.cardPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalSrmTokens.current
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.bouncyPress(enabled = true) else Modifier)
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(tokens.heroGradientStart, tokens.heroGradientEnd),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
            }
            .border(BorderStroke(1.dp, tokens.bentoPrimaryBorder), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Smooth cubic-Bezier purple area sparkline curve matching the Bento cards in the mockups.
 */
@Composable
fun SmoothAreaSparkline(
    points: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color? = null
) {
    val tokens = LocalSrmTokens.current
    val strokeColor = lineColor ?: tokens.activePillBg
    val fillTop = tokens.heroGradientStart.copy(alpha = 0.45f)
    val safePoints = if (points.size >= 2) points else listOf(0.55f, 0.72f, 0.68f, 0.88f, 0.92f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val minVal = (safePoints.minOrNull() ?: 0f).coerceAtMost(0.4f)
        val maxVal = (safePoints.maxOrNull() ?: 1f).coerceAtLeast(minVal + 0.1f)
        val span = (maxVal - minVal).coerceAtLeast(0.05f)

        val coords = safePoints.mapIndexed { idx, v ->
            val x = (idx.toFloat() / (safePoints.size - 1).coerceAtLeast(1)) * w
            val norm = ((v - minVal) / span).coerceIn(0f, 1f)
            val y = h * 0.85f - norm * (h * 0.68f)
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 0 until coords.size - 1) {
                val p0 = coords[i]
                val p1 = coords[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, h)
            lineTo(coords.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(fillTop, Color.Transparent),
                startY = 0f,
                endY = h
            )
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
