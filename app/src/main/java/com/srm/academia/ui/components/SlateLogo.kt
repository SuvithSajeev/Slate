/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.srm.academia.R
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.ThemePreset

val LocalInAppLogoMode = compositionLocalOf { InAppLogoMode.AUTO }

@Composable
fun SlateLogo(
    themePreset: ThemePreset,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    logoModeOverride: InAppLogoMode? = null,
    contentDescription: String? = "Slate"
) {
    val tokens = LocalSrmTokens.current
    val activeLogoMode = logoModeOverride ?: LocalInAppLogoMode.current
    val logoRes = SlateLogoResolver.resolveLogoDrawableRes(activeLogoMode, tokens.isDark)

    Image(
        painter = painterResource(id = logoRes),
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    )
}

@Composable
fun SlateBadgeAvatar(
    themePreset: ThemePreset,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    logoSize: Dp = 32.dp,
    logoModeOverride: InAppLogoMode? = null,
    contentDescription: String = "Slate Profile"
) {
    val tokens = LocalSrmTokens.current
    val rimBrush = specularRimBrush()
    val useLightSurface = !tokens.isDark
    val badgeFill = if (useLightSurface) tokens.cardSurfaceElevated else Color(0xFF09090D)
    val glyphTint = if (useLightSurface) Color(0xFF09090D) else Color.White

    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.bouncyPress(enabled = true) else Modifier)
            .size(size)
            .clip(CircleShape)
            .background(badgeFill)
            .border(BorderStroke(1.dp, rimBrush), CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_slate_logo),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(glyphTint),
            modifier = Modifier.size((logoSize * 1.1f).coerceAtMost(size - 10.dp))
        )
    }
}
