/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.ThemePreset
import kotlinx.coroutines.delay

/**
 * Elastic One UI / iOS-like tactile press physics (0.96f on touch down -> 1.0f spring rebound)
 * firing SlateHaptics.click() on press.
 */
fun Modifier.bouncyPress(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    enableHaptic: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    val view = LocalView.current
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bouncyPressScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled, enableHaptic) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    if (enableHaptic) {
                        SlateHaptics.click(view)
                    }
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
        }
}

/**
 * Staggered Bento entrance modifier (alpha 0f->1f, translationY 32f->0f, spring(0.8f, StiffnessLow))
 * with 45ms stagger per index.
 */
fun Modifier.staggeredEntrance(
    index: Int = 0,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    var entered by remember(index) { mutableStateOf(false) }
    LaunchedEffect(index) {
        if (index > 0) delay((index.coerceAtMost(8) * 45L))
        entered = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessLow
        ),
        label = "staggerAlpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (entered) 0f else 32f,
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessLow
        ),
        label = "staggerTranslation"
    )
    this.graphicsLayer {
        this.alpha = alpha
        this.translationY = offsetY
    }
}

@Composable
fun rememberAnimatedProgress(targetFraction: Float, label: String = "progressAnim"): State<Float> =
    animateFloatAsState(
        targetValue = targetFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = label
    )

/**
 * Smooth vertical rolling digit/value transition for tabular metrics (balances, percentages, counters).
 */
@Composable
fun RollingTabularText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it / 2 }
            ) + fadeIn(tween(180)))
                .togetherWith(
                    slideOutVertically(
                        animationSpec = tween(140),
                        targetOffsetY = { -it / 2 }
                    ) + fadeOut(tween(120))
                )
        },
        label = "rollingTabularText",
        modifier = modifier
    ) { target ->
        Text(
            text = target,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StaggeredEntrance(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(index) {
        if (index > 0) delay((index.coerceAtMost(6) * 28L))
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + slideInVertically(
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = Spring.StiffnessMediumLow
            ),
            initialOffsetY = { it / 5 }
        ),
        modifier = modifier
    ) {
        content()
    }
}

/**
 * Auto-scaling display title that shrinks fontSize cleanly from [maxFontSp] down to [minFontSp]
 * so wide Kospix headings never truncate with `...` inside constrained top bars.
 */
@Composable
fun SlateTopBarTitle(
    title: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = LocalSrmTokens.current.textPrimary,
    maxFontSp: Float = 18f,
    minFontSp: Float = 13f
) {
    var fontSizeSp by remember(title, maxFontSp) { mutableFloatStateOf(maxFontSp) }
    var readyToDraw by remember(title, maxFontSp) { mutableStateOf(false) }

    Text(
        text = title,
        style = style.copy(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Bold,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 4f).sp,
            letterSpacing = (-0.2).sp
        ),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSizeSp > minFontSp) {
                fontSizeSp = (fontSizeSp - 0.5f).coerceAtLeast(minFontSp)
            } else {
                readyToDraw = true
            }
        },
        modifier = modifier.drawWithContent {
            if (readyToDraw) drawContent()
        }
    )
}

/**
 * Razor-sharp header row enforcing single-line titles/subtitles (no orphan wrap) and strict
 * vertical centering between the 36.dp SlateBadgeAvatar, weight(1f) title block, and 36.dp right action(s).
 */
@Composable
fun SlateScreenHeader(
    title: String,
    subtitle: String,
    themePreset: ThemePreset,
    onAvatarClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailingContent: @Composable (RowScope.() -> Unit)? = null
) {
    val tokens = LocalSrmTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(
                    if (onAvatarClick != null) {
                        Modifier.clickable(onClick = onAvatarClick)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            SlateBadgeAvatar(
                themePreset = themePreset,
                onClick = onAvatarClick,
                size = 34.dp,
                logoSize = 18.dp
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            SlateTopBarTitle(
                title = title,
                color = tokens.textPrimary,
                maxFontSp = 17f,
                minFontSp = 13f
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                content = trailingContent
            )
        }
    }
}

/**
 * Standardized top-right action cluster: [Home] -> [primaryIcon (Sync or Plus)] -> [Settings] (rightmost),
 * sharing consistent 36.dp CircleGlassIconButton touch targets, 6.dp spacing, and haptics.
 */
@Composable
fun SlateTopBarActions(
    primaryIcon: ImageVector,
    primaryContentDescription: String,
    onPrimaryClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateHome: () -> Unit = {},
    showHome: Boolean = true
) {
    val view = LocalView.current
    if (showHome) {
        CircleGlassIconButton(
            icon = Icons.Rounded.Home,
            contentDescription = "Home",
            onClick = {
                SlateHaptics.tick(view)
                onNavigateHome()
            },
            size = 34.dp,
            iconSize = 16.dp
        )
    }
    CircleGlassIconButton(
        icon = primaryIcon,
        contentDescription = primaryContentDescription,
        onClick = {
            SlateHaptics.tick(view)
            onPrimaryClick()
        },
        size = 34.dp,
        iconSize = 16.dp
    )
    CircleGlassIconButton(
        icon = Icons.Rounded.Settings,
        contentDescription = "Settings",
        onClick = {
            SlateHaptics.tick(view)
            onOpenSettings()
        },
        size = 34.dp,
        iconSize = 16.dp
    )
}

@Composable
fun GlassHairlineDivider(modifier: Modifier = Modifier) {
    val tokens = LocalSrmTokens.current
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = if (tokens.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    )
}

@Composable
fun specularRimBrush(): Brush {
    val tokens = LocalSrmTokens.current
    val topColor = if (tokens.isDark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }
    val bottomColor = if (tokens.isDark) {
        tokens.subtleBorder
    } else {
        tokens.subtleBorder
    }
    return Brush.verticalGradient(colors = listOf(topColor, bottomColor))
}
