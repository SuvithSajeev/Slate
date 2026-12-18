/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.srm.academia.data.local.PreferencesManager

@Immutable
data class SrmSurfaceTokens(
    val isDark: Boolean,
    val canvasBackground: Color,
    val canvasGlowTop: Color,
    val canvasGlowMid: Color,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val listPillSurface: Color,
    val cardBorder: Color,
    val subtleBorder: Color,
    val ambientGlow: Color,
    val navPillBackground: Color,
    val navDockBorder: Color,
    val navInactiveTint: Color,
    val accent: Color,
    val onAccent: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val heroOnGradient: Color,
    val heroSecondaryOnGradient: Color,
    val heroIsDarkFill: Boolean,
    val heroInkGradientStart: Color,
    val heroInkGradientEnd: Color,
    val heroInkSecondary: Color,
    val heroInkSecondaryAlpha: Float,
    val heroChipText: Color,
    val heroChipBg: Color,
    val heroChipBorder: Color,
    val activePillBg: Color,
    val activePillFg: Color,
    val inactivePillBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    // Phase 2 Flat Tonal Bento & Grouped List Semantic Tokens
    val bentoPrimaryContainer: Color = cardSurfaceElevated,
    val bentoPrimaryBorder: Color = cardBorder,
    val onBentoPrimary: Color = textPrimary,
    val bentoInfoContainer: Color = cardSurfaceElevated,
    val bentoInfoBorder: Color = cardBorder,
    val onBentoInfo: Color = textPrimary,
    val bentoWarmContainer: Color = cardSurfaceElevated,
    val bentoWarmBorder: Color = cardBorder,
    val onBentoWarm: Color = textPrimary,
    val bentoMintContainer: Color = cardSurfaceElevated,
    val bentoMintBorder: Color = cardBorder,
    val onBentoMint: Color = textPrimary,
    val groupedContainer: Color = cardSurface,
    val groupedDivider: Color = subtleBorder,
    val bottomScrim: Color = canvasBackground,
    val modalSurface: Color = if (isDark) Color(0xFF141418) else Color(0xFFFFFFFF),
    val modalBorder: Color = if (isDark) Color(0xFF2A2A32) else Color(0xFFE2E4EC),
    val modalFieldFill: Color = if (isDark) Color(0xFF1C1C22) else Color(0xFFF3F4F8)
)

@Immutable
data class SlateLayoutTokens(
    val isCompactWidth: Boolean,
    val isLargeFontScale: Boolean,
    val allowMultiColumnBento: Boolean,
    val screenHorizontalPadding: Dp,
    val sectionGap: Dp,
    val itemGap: Dp,
    val cardPadding: Dp,
    val bentoTilePadding: Dp,
    val groupedRowPadding: PaddingValues,
    val cardRadius: Dp,
    val bentoSmallRadius: Dp,
    val chipRadius: Dp,
    val minTouchTarget: Dp
)

fun buildSlateLayoutTokens(screenWidthDp: Int, fontScale: Float): SlateLayoutTokens {
    val compactWidth = screenWidthDp < 360
    val largeFont = fontScale >= 1.25f
    return SlateLayoutTokens(
        isCompactWidth = compactWidth,
        isLargeFontScale = largeFont,
        allowMultiColumnBento = screenWidthDp >= 340 && !largeFont,
        screenHorizontalPadding = if (compactWidth) 14.dp else 16.dp,
        sectionGap = 10.dp,
        itemGap = 8.dp,
        cardPadding = if (compactWidth) 12.dp else 14.dp,
        bentoTilePadding = if (compactWidth) 11.dp else 13.dp,
        groupedRowPadding = PaddingValues(horizontal = if (compactWidth) 12.dp else 14.dp, vertical = 11.dp),
        cardRadius = 18.dp,
        bentoSmallRadius = 14.dp,
        chipRadius = 10.dp,
        minTouchTarget = 44.dp
    )
}

val LocalSlateLayoutTokens = staticCompositionLocalOf {
    buildSlateLayoutTokens(screenWidthDp = 400, fontScale = 1.0f)
}

val LocalSlateDockClearance = staticCompositionLocalOf { 88.dp }

val LocalSrmTokens = staticCompositionLocalOf {
    buildSurfaceTokens(ThemePreset.ROYAL_VIOLET, isDark = true)
}

fun contrastRatio(fg: Color, bg: Color): Float {
    val l1 = maxOf(fg.luminance(), bg.luminance())
    val l2 = minOf(fg.luminance(), bg.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

fun contrastOnColor(background: Color): Color {
    val darkInk = Color(0xFF09090D)
    val whiteInk = Color.White
    return if (contrastRatio(whiteInk, background) >= contrastRatio(darkInk, background)) {
        whiteInk
    } else {
        darkInk
    }
}

private fun ensureMinContrastWithWhite(color: Color, minContrast: Float = 4.5f): Color {
    var candidate = color
    var step = 0
    while (contrastRatio(Color.White, candidate) < minContrast && step < 14) {
        candidate = lerp(candidate, Color(0xFF09090D), 0.12f)
        step++
    }
    return candidate
}

private fun ensureMinContrastWithLightSurface(color: Color, minContrast: Float = 4.6f): Color {
    val lightBg = Color(0xFFF3F4F8)
    var candidate = color
    var step = 0
    while (contrastRatio(candidate, lightBg) < minContrast && step < 14) {
        candidate = lerp(candidate, Color(0xFF09090D), 0.12f)
        step++
    }
    return candidate
}

private fun ensureMinContrastWithDarkSurface(color: Color, minContrast: Float = 6.2f): Color {
    val darkBg = Color(0xFF14141C)
    var candidate = color
    var step = 0
    while (contrastRatio(candidate, darkBg) < minContrast && step < 14) {
        candidate = lerp(candidate, Color.White, 0.14f)
        step++
    }
    return candidate
}

private data class HeroInkPalette(
    val isDarkFill: Boolean,
    val gradientStart: Color,
    val gradientEnd: Color,
    val secondaryInk: Color,
    val secondaryAlpha: Float,
    val chipText: Color,
    val chipBg: Color,
    val chipBorder: Color
)

private fun resolveHeroInkPalette(
    preset: ThemePreset,
    isDarkHeroFill: Boolean,
    dynamicPrimary: Color?
): HeroInkPalette {
    if (isDarkHeroFill) {
        val isMono = preset == ThemePreset.MONOCHROME
        return HeroInkPalette(
            isDarkFill = true,
            gradientStart = Color(0xFFFFFFFF),
            gradientEnd = Color(0xFFF1F2F6),
            secondaryInk = Color(0xFFF4F4F8),
            secondaryAlpha = 0.90f,
            chipText = Color(0xFFFFFFFF),
            chipBg = if (isMono) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.24f),
            chipBorder = Color.White.copy(alpha = 0.36f)
        )
    }

    val (gradStart, gradEnd, secInk) = when (preset) {
        ThemePreset.AMBER_BROWN -> Triple(
            Color(0xFF261105),
            Color(0xFF4E260E),
            Color(0xFF3A1B09)
        )
        ThemePreset.MONOCHROME -> Triple(
            Color(0xFF09090B),
            Color(0xFF27272A),
            Color(0xFF18181B)
        )
        ThemePreset.ROYAL_VIOLET -> Triple(
            Color(0xFF140829),
            Color(0xFF311561),
            Color(0xFF220E45)
        )
        ThemePreset.EMERALD_MINT -> Triple(
            Color(0xFF041F14),
            Color(0xFF0D422B),
            Color(0xFF08301F)
        )
        ThemePreset.COBALT_BLUE -> Triple(
            Color(0xFF071636),
            Color(0xFF123270),
            Color(0xFF0C2352)
        )
        ThemePreset.CRIMSON_CORAL -> Triple(
            Color(0xFF290710),
            Color(0xFF591224),
            Color(0xFF400C19)
        )
        ThemePreset.AUTO -> {
            val base = dynamicPrimary ?: ThemePreset.ROYAL_VIOLET.primary
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(base.toArgb(), hsl)
            val sat = hsl[1].coerceIn(0.30f, 0.90f)
            Triple(
                Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], sat, 0.12f))),
                Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], sat, 0.22f))),
                Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], sat, 0.16f)))
            )
        }
    }

    return HeroInkPalette(
        isDarkFill = false,
        gradientStart = gradStart,
        gradientEnd = gradEnd,
        secondaryInk = secInk,
        secondaryAlpha = 0.88f,
        chipText = secInk,
        chipBg = secInk.copy(alpha = 0.09f),
        chipBorder = secInk.copy(alpha = 0.26f)
    )
}

fun buildSurfaceTokens(
    preset: ThemePreset,
    isDark: Boolean = true,
    dynamicPrimary: Color? = null,
    dynamicSecondary: Color? = null
): SrmSurfaceTokens {
    val resolvedPrimary = dynamicPrimary ?: preset.primary
    val resolvedSecondary = dynamicSecondary ?: preset.secondary

    if (preset == ThemePreset.MONOCHROME) {
        val heroInk = resolveHeroInkPalette(preset, isDarkHeroFill = isDark, dynamicPrimary = null)
        return if (isDark) {
            SrmSurfaceTokens(
                isDark = true,
                canvasBackground = Color(0xFF0A0A0E),
                canvasGlowTop = Color.Transparent,
                canvasGlowMid = Color.Transparent,
                cardSurface = Color(0xFF14141A),
                cardSurfaceElevated = Color(0xFF1B1B23),
                listPillSurface = Color(0xFF1E1E27),
                cardBorder = Color.White.copy(alpha = 0.16f),
                subtleBorder = Color.White.copy(alpha = 0.08f),
                ambientGlow = Color.Transparent,
                navPillBackground = Color(0xFF16161D),
                navDockBorder = Color.White.copy(alpha = 0.16f),
                navInactiveTint = Color(0xFF9E9BB0),
                accent = Color(0xFFE4E4E7),
                onAccent = Color(0xFF09080D),
                heroGradientStart = Color(0xFF22222A),
                heroGradientEnd = Color(0xFF181820),
                heroOnGradient = heroInk.chipText,
                heroSecondaryOnGradient = heroInk.secondaryInk,
                heroIsDarkFill = heroInk.isDarkFill,
                heroInkGradientStart = heroInk.gradientStart,
                heroInkGradientEnd = heroInk.gradientEnd,
                heroInkSecondary = heroInk.secondaryInk,
                heroInkSecondaryAlpha = heroInk.secondaryAlpha,
                heroChipText = heroInk.chipText,
                heroChipBg = heroInk.chipBg,
                heroChipBorder = heroInk.chipBorder,
                activePillBg = Color(0xFFFFFFFF),
                activePillFg = Color(0xFF09080D),
                inactivePillBg = Color(0xFF1F1F28),
                textPrimary = Color(0xFFFFFFFF),
                textSecondary = Color(0xFFD4D4D8),
                textMuted = Color(0xFF9E9BB0),
                // Stepped luminance + temperature separation for MONOCHROME dark mode (borderless flat blocks)
                bentoPrimaryContainer = Color(0xFF2B2B36),
                bentoPrimaryBorder = Color.Transparent,
                onBentoPrimary = Color(0xFFFFFFFF),
                bentoInfoContainer = Color(0xFF20202A),
                bentoInfoBorder = Color.Transparent,
                onBentoInfo = Color(0xFFE4E4E7),
                bentoWarmContainer = Color(0xFF2E2921),
                bentoWarmBorder = Color.Transparent,
                onBentoWarm = Color(0xFFFDF2D0),
                bentoMintContainer = Color(0xFF1D2923),
                bentoMintBorder = Color.Transparent,
                onBentoMint = Color(0xFFDFFCE9),
                groupedContainer = Color(0xFF14141A),
                groupedDivider = Color.White.copy(alpha = 0.08f),
                bottomScrim = Color(0xFF08080B),
                modalSurface = Color(0xFF15151C),
                modalBorder = Color.White.copy(alpha = 0.10f),
                modalFieldFill = Color(0xFF1E1E26)
            )
        } else {
            SrmSurfaceTokens(
                isDark = false,
                canvasBackground = SemanticColors.PearlBaseLight,
                canvasGlowTop = Color.Transparent,
                canvasGlowMid = Color.Transparent,
                cardSurface = Color(0xFFFFFFFF),
                cardSurfaceElevated = Color(0xFFF1F2F6),
                listPillSurface = Color(0xFFECEEF3),
                cardBorder = Color.Black.copy(alpha = 0.12f),
                subtleBorder = Color.Black.copy(alpha = 0.07f),
                ambientGlow = Color.Transparent,
                navPillBackground = Color(0xFF14141A),
                navDockBorder = Color.White.copy(alpha = 0.12f),
                navInactiveTint = Color(0xFFA1A1AA),
                accent = Color(0xFF18181B),
                onAccent = Color(0xFFFFFFFF),
                heroGradientStart = Color(0xFFFFFFFF),
                heroGradientEnd = Color(0xFFE9EBEF),
                heroOnGradient = heroInk.chipText,
                heroSecondaryOnGradient = heroInk.secondaryInk,
                heroIsDarkFill = heroInk.isDarkFill,
                heroInkGradientStart = heroInk.gradientStart,
                heroInkGradientEnd = heroInk.gradientEnd,
                heroInkSecondary = heroInk.secondaryInk,
                heroInkSecondaryAlpha = heroInk.secondaryAlpha,
                heroChipText = heroInk.chipText,
                heroChipBg = heroInk.chipBg,
                heroChipBorder = heroInk.chipBorder,
                activePillBg = Color(0xFF18181B),
                activePillFg = Color(0xFFFFFFFF),
                inactivePillBg = Color(0xFFEAECEF),
                textPrimary = SemanticColors.TextInkLight,
                textSecondary = SemanticColors.TextSecondaryLight,
                textMuted = SemanticColors.TextMutedLight,
                bentoPrimaryContainer = Color(0xFFDCDFE6),
                bentoPrimaryBorder = Color.Transparent,
                onBentoPrimary = SemanticColors.TextInkLight,
                bentoInfoContainer = Color(0xFFE8EAEF),
                bentoInfoBorder = Color.Transparent,
                onBentoInfo = SemanticColors.TextInkLight,
                bentoWarmContainer = Color(0xFFF3EFE8),
                bentoWarmBorder = Color.Transparent,
                onBentoWarm = Color(0xFF27180B),
                bentoMintContainer = Color(0xFFE2ECE6),
                bentoMintBorder = Color.Transparent,
                onBentoMint = Color(0xFF0A2416),
                groupedContainer = Color(0xFFFFFFFF),
                groupedDivider = Color.Black.copy(alpha = 0.07f),
                bottomScrim = SemanticColors.PearlBaseLight,
                modalSurface = Color(0xFFFFFFFF),
                modalBorder = Color.Black.copy(alpha = 0.08f),
                modalFieldFill = Color(0xFFF3F4F8)
            )
        }
    }

    val heroStartRaw = if (isDark) {
        resolvedPrimary
    } else {
        lerp(resolvedPrimary, resolvedSecondary, 0.12f)
    }
    val heroEndRaw = if (isDark) {
        lerp(resolvedSecondary, Color.Black, 0.18f)
    } else {
        lerp(resolvedPrimary, resolvedSecondary, 0.72f)
    }
    val rawAvgLum = (heroStartRaw.luminance() + heroEndRaw.luminance()) / 2f
    val rawMinLum = minOf(heroStartRaw.luminance(), heroEndRaw.luminance())
    // Treat all named colored gradients and medium/dark dynamic fills as rich dark fills with white ink,
    // keeping dark ink strictly for genuinely bright pastel dynamic hero fills (and Monochrome Light).
    val isDarkHeroFill = preset != ThemePreset.AUTO || rawAvgLum < 0.45f || rawMinLum < 0.28f
    val heroStart = if (isDarkHeroFill) {
        ensureMinContrastWithWhite(heroStartRaw, minContrast = 4.5f)
    } else {
        heroStartRaw
    }
    val heroEnd = if (isDarkHeroFill) {
        ensureMinContrastWithWhite(heroEndRaw, minContrast = 5.2f)
    } else {
        heroEndRaw
    }
    val heroInk = resolveHeroInkPalette(preset, isDarkHeroFill = isDarkHeroFill, dynamicPrimary = dynamicPrimary)

    return if (isDark) {
        val baseAccentTint = if (preset == ThemePreset.ROYAL_VIOLET) Color(0xFFA78BFA) else resolvedPrimary
        val accentTint = ensureMinContrastWithDarkSurface(baseAccentTint, minContrast = 6.2f)
        val onAccent = contrastOnColor(accentTint)
        val activePill = if (preset == ThemePreset.ROYAL_VIOLET) {
            Color(0xFFDDD6FE)
        } else {
            lerp(accentTint, Color.White, 0.35f)
        }
        val activePillFg = contrastOnColor(activePill)
        val bentoPrimaryBg = lerp(Color(0xFF1A1828), resolvedPrimary, 0.36f)
        val bentoInfoBg = Color(0xFF182F4D)
        val bentoWarmBg = Color(0xFF3E2914)
        val bentoMintBg = Color(0xFF143829)
        SrmSurfaceTokens(
            isDark = true,
            canvasBackground = Color(0xFF08080B),
            canvasGlowTop = Color.Transparent,
            canvasGlowMid = Color.Transparent,
            cardSurface = Color(0xFF131319),
            cardSurfaceElevated = Color(0xFF1B1B23),
            listPillSurface = Color(0xFF1B1B24),
            cardBorder = Color.White.copy(alpha = 0.10f),
            subtleBorder = Color.White.copy(alpha = 0.06f),
            ambientGlow = Color.Transparent,
            navPillBackground = Color(0xFF171720),
            navDockBorder = Color.Transparent,
            navInactiveTint = SemanticColors.TextLavenderMuted,
            accent = accentTint,
            onAccent = onAccent,
            heroGradientStart = heroStart,
            heroGradientEnd = heroEnd,
            heroOnGradient = heroInk.chipText,
            heroSecondaryOnGradient = heroInk.secondaryInk,
            heroIsDarkFill = heroInk.isDarkFill,
            heroInkGradientStart = heroInk.gradientStart,
            heroInkGradientEnd = heroInk.gradientEnd,
            heroInkSecondary = heroInk.secondaryInk,
            heroInkSecondaryAlpha = heroInk.secondaryAlpha,
            heroChipText = heroInk.chipText,
            heroChipBg = heroInk.chipBg,
            heroChipBorder = heroInk.chipBorder,
            activePillBg = activePill,
            activePillFg = activePillFg,
            inactivePillBg = Color(0xFF1E1E28),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFD4D4D8),
            textMuted = SemanticColors.TextLavenderMuted,
            bentoPrimaryContainer = bentoPrimaryBg,
            bentoPrimaryBorder = Color.Transparent,
            onBentoPrimary = ensureMinContrastWithDarkSurface(lerp(accentTint, Color.White, 0.80f), minContrast = 7.5f),
            bentoInfoContainer = bentoInfoBg,
            bentoInfoBorder = Color.Transparent,
            onBentoInfo = Color(0xFFE0EEFF),
            bentoWarmContainer = bentoWarmBg,
            bentoWarmBorder = Color.Transparent,
            onBentoWarm = Color(0xFFFFECC8),
            bentoMintContainer = bentoMintBg,
            bentoMintBorder = Color.Transparent,
            onBentoMint = Color(0xFFD9FCE8),
            groupedContainer = Color(0xFF131319),
            groupedDivider = Color.White.copy(alpha = 0.07f),
            bottomScrim = Color(0xFF08080B),
            modalSurface = Color(0xFF14141B),
            modalBorder = Color.White.copy(alpha = 0.10f),
            modalFieldFill = Color(0xFF1D1D26)
        )
    } else {
        val lightAccent = ensureMinContrastWithLightSurface(
            lerp(resolvedPrimary, resolvedSecondary, 0.28f),
            minContrast = 4.6f
        )
        val onAccent = contrastOnColor(lightAccent)
        val bentoPrimaryBg = lerp(Color(0xFFFFFFFF), resolvedPrimary, 0.24f)
        val bentoInfoBg = Color(0xFFD9E7FE)
        val bentoWarmBg = Color(0xFFFCE2BA)
        val bentoMintBg = Color(0xFFD4F3E1)
        SrmSurfaceTokens(
            isDark = false,
            canvasBackground = SemanticColors.PearlBaseLight,
            canvasGlowTop = Color.Transparent,
            canvasGlowMid = Color.Transparent,
            cardSurface = Color(0xFFFFFFFF),
            cardSurfaceElevated = Color(0xFFF2F3F8),
            listPillSurface = Color(0xFFEDF0F7),
            cardBorder = Color.Black.copy(alpha = 0.08f),
            subtleBorder = Color.Black.copy(alpha = 0.05f),
            ambientGlow = Color.Transparent,
            navPillBackground = Color(0xFF121217),
            navDockBorder = Color.Transparent,
            navInactiveTint = Color(0xFFA1A1AA),
            accent = lightAccent,
            onAccent = onAccent,
            heroGradientStart = heroStart,
            heroGradientEnd = heroEnd,
            heroOnGradient = heroInk.chipText,
            heroSecondaryOnGradient = heroInk.secondaryInk,
            heroIsDarkFill = heroInk.isDarkFill,
            heroInkGradientStart = heroInk.gradientStart,
            heroInkGradientEnd = heroInk.gradientEnd,
            heroInkSecondary = heroInk.secondaryInk,
            heroInkSecondaryAlpha = heroInk.secondaryAlpha,
            heroChipText = heroInk.chipText,
            heroChipBg = heroInk.chipBg,
            heroChipBorder = heroInk.chipBorder,
            activePillBg = lightAccent,
            activePillFg = onAccent,
            inactivePillBg = Color(0xFFEAECEF),
            textPrimary = SemanticColors.TextInkLight,
            textSecondary = SemanticColors.TextSecondaryLight,
            textMuted = SemanticColors.TextMutedLight,
            bentoPrimaryContainer = bentoPrimaryBg,
            bentoPrimaryBorder = Color.Transparent,
            onBentoPrimary = ensureMinContrastWithLightSurface(lerp(lightAccent, Color(0xFF09090D), 0.42f), minContrast = 7.0f),
            bentoInfoContainer = bentoInfoBg,
            bentoInfoBorder = Color.Transparent,
            onBentoInfo = Color(0xFF0F2646),
            bentoWarmContainer = bentoWarmBg,
            bentoWarmBorder = Color.Transparent,
            onBentoWarm = Color(0xFF3E1D04),
            bentoMintContainer = bentoMintBg,
            bentoMintBorder = Color.Transparent,
            onBentoMint = Color(0xFF092E19),
            groupedContainer = Color(0xFFFFFFFF),
            groupedDivider = Color.Black.copy(alpha = 0.06f),
            bottomScrim = SemanticColors.PearlBaseLight,
            modalSurface = Color(0xFFFFFFFF),
            modalBorder = Color.Black.copy(alpha = 0.08f),
            modalFieldFill = Color(0xFFF3F4F8)
        )
    }
}

private fun presetColorScheme(preset: ThemePreset, isDark: Boolean): ColorScheme {
    val tokens = buildSurfaceTokens(preset, isDark = isDark)
    return if (isDark) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            primaryContainer = tokens.accent.copy(alpha = 0.22f),
            onPrimaryContainer = tokens.textPrimary,
            secondary = preset.secondary,
            onSecondary = tokens.onAccent,
            tertiary = preset.tertiary,
            background = tokens.canvasBackground,
            onBackground = tokens.textPrimary,
            surface = Color(0xFF121218),
            onSurface = tokens.textPrimary,
            surfaceVariant = Color(0xFF1A1A24),
            onSurfaceVariant = tokens.textSecondary,
            surfaceContainer = Color(0xFF16161E),
            surfaceContainerHigh = Color(0xFF1E1E28),
            outline = tokens.cardBorder,
            outlineVariant = tokens.subtleBorder,
            error = SemanticColors.LowRed,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            primaryContainer = tokens.accent.copy(alpha = 0.14f),
            onPrimaryContainer = tokens.textPrimary,
            secondary = preset.secondary,
            onSecondary = tokens.onAccent,
            tertiary = preset.tertiary,
            background = tokens.canvasBackground,
            onBackground = tokens.textPrimary,
            surface = Color(0xFFFFFFFF),
            onSurface = tokens.textPrimary,
            surfaceVariant = Color(0xFFE8EAF0),
            onSurfaceVariant = tokens.textSecondary,
            surfaceContainer = Color(0xFFF8F9FC),
            surfaceContainerHigh = Color(0xFFEEF0F6),
            outline = tokens.cardBorder,
            outlineVariant = tokens.subtleBorder,
            error = SemanticColors.LowRed,
            onError = Color.White
        )
    }
}

private val SrmTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 33.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 23.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun SrmAcademiaTheme(
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    themePreset: ThemePreset = ThemePreset.ROYAL_VIOLET,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (appearanceMode) {
        AppearanceMode.SYSTEM -> systemDark
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
    }

    val useDynamic = themePreset == ThemePreset.AUTO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val baseScheme = if (useDynamic) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        presetColorScheme(
            preset = if (themePreset == ThemePreset.AUTO) ThemePreset.ROYAL_VIOLET else themePreset,
            isDark = isDark
        )
    }

    val tokens = if (useDynamic) {
        buildSurfaceTokens(
            preset = ThemePreset.AUTO,
            isDark = isDark,
            dynamicPrimary = baseScheme.primary,
            dynamicSecondary = baseScheme.secondary
        )
    } else {
        buildSurfaceTokens(themePreset, isDark = isDark)
    }

    val finalScheme = baseScheme.copy(
        primary = tokens.accent,
        onPrimary = tokens.onAccent,
        primaryContainer = tokens.accent.copy(alpha = if (isDark) 0.22f else 0.14f),
        onPrimaryContainer = tokens.textPrimary,
        background = tokens.canvasBackground,
        surface = if (isDark) Color(0xFF121218) else Color(0xFFFFFFFF),
        surfaceContainer = if (isDark) Color(0xFF16161E) else Color(0xFFF8F9FC),
        onBackground = tokens.textPrimary,
        onSurface = tokens.textPrimary,
        onSurfaceVariant = tokens.textSecondary
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val resolvedGlowArgb = (when {
                themePreset == ThemePreset.MONOCHROME -> {
                    if (isDark) Color(0xFFD4D4D8) else Color(0xFF94A3B8)
                }
                useDynamic -> baseScheme.primary
                themePreset == ThemePreset.AUTO -> ThemePreset.ROYAL_VIOLET.primary
                else -> themePreset.primary
            }).toArgb()
            val systemAccentArgb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    ContextCompat.getColor(context, android.R.color.system_accent1_200)
                }.getOrDefault(0)
            } else {
                0
            }
            PreferencesManager.mirrorResolvedThemeTokens(
                context = context,
                preset = themePreset,
                isDark = isDark,
                accentArgb = tokens.accent.toArgb(),
                onAccentArgb = tokens.onAccent.toArgb(),
                glowArgb = resolvedGlowArgb,
                systemAccentArgb = systemAccentArgb
            )

            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val layoutTokens = buildSlateLayoutTokens(
        screenWidthDp = config.screenWidthDp,
        fontScale = density.fontScale
    )

    CompositionLocalProvider(
        LocalSrmTokens provides tokens,
        LocalSlateLayoutTokens provides layoutTokens
    ) {
        MaterialTheme(
            colorScheme = finalScheme,
            typography = SrmTypography,
            content = content
        )
    }
}
