/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.widgets

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.core.content.ContextCompat
import com.srm.academia.R
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.ui.theme.AppearanceMode
import com.srm.academia.ui.theme.ThemePreset

data class WidgetThemePalette(
    val isDark: Boolean,
    val preset: ThemePreset,
    val outerBgRes: Int,
    val innerBgRes: Int,
    val activeRowBgRes: Int,
    val textPrimaryInt: Int,
    val textSecondaryInt: Int,
    val textMutedInt: Int,
    val watermarkInt: Int,
    val accentColorInt: Int,
    val accentReadableTextInt: Int,
    val onAccentColorInt: Int,
    val positiveInt: Int,
    val negativeInt: Int,
    val outerGradientMaskRes: Int = if (isDark) R.drawable.widget_outer_gradient_mask else R.drawable.widget_outer_gradient_mask_light,
    val outerStrokeMaskRes: Int = R.drawable.widget_outer_stroke_mask,
    val gradientTintColorInt: Int = accentColorInt,
    val outerStrokeColorInt: Int = accentColorInt
)

object WidgetThemeResolver {

    fun resolve(context: Context): WidgetThemePalette {
        val prefs = context.applicationContext.getSharedPreferences(
            PreferencesManager.THEME_MIRROR_PREFS,
            Context.MODE_PRIVATE
        )
        val appearanceRaw = prefs.getString(PreferencesManager.KEY_MIRROR_APPEARANCE, AppearanceMode.SYSTEM.name)
        val presetRaw = prefs.getString(PreferencesManager.KEY_MIRROR_THEME_PRESET, ThemePreset.ROYAL_VIOLET.name)

        val appearanceMode = runCatching {
            AppearanceMode.valueOf(appearanceRaw ?: AppearanceMode.SYSTEM.name)
        }.getOrDefault(AppearanceMode.SYSTEM)

        val preset = when (presetRaw) {
            "AMOLED_WHITE_GRADIENT", "WHITE_BLACK_GRADIENT" -> ThemePreset.MONOCHROME
            else -> runCatching {
                ThemePreset.valueOf(presetRaw ?: ThemePreset.ROYAL_VIOLET.name)
            }.getOrDefault(ThemePreset.ROYAL_VIOLET)
        }

        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val systemDark = nightMask == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (appearanceMode) {
            AppearanceMode.SYSTEM -> systemDark
            AppearanceMode.DARK -> true
            AppearanceMode.LIGHT -> false
        }

        val currentSysAccent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                ContextCompat.getColor(context, android.R.color.system_accent1_200)
            }.getOrDefault(0)
        } else {
            0
        }

        val hasMirroredTokens = prefs.getBoolean(PreferencesManager.KEY_MIRROR_RESOLVED_SET, false) &&
            prefs.getString(PreferencesManager.KEY_MIRROR_RESOLVED_PRESET, null) == preset.name &&
            prefs.getBoolean(PreferencesManager.KEY_MIRROR_RESOLVED_DARK, !isDark) == isDark &&
            (preset != ThemePreset.AUTO || prefs.getInt(PreferencesManager.KEY_MIRROR_RESOLVED_SYS_ACCENT, -1) == currentSysAccent)

        val mirroredAccent = if (hasMirroredTokens && prefs.contains(PreferencesManager.KEY_MIRROR_RESOLVED_ACCENT)) {
            prefs.getInt(PreferencesManager.KEY_MIRROR_RESOLVED_ACCENT, 0)
        } else {
            null
        }
        val mirroredOnAccent = if (hasMirroredTokens && prefs.contains(PreferencesManager.KEY_MIRROR_RESOLVED_ON_ACCENT)) {
            prefs.getInt(PreferencesManager.KEY_MIRROR_RESOLVED_ON_ACCENT, 0)
        } else {
            null
        }
        val mirroredGlow = if (hasMirroredTokens && prefs.contains(PreferencesManager.KEY_MIRROR_RESOLVED_GLOW)) {
            prefs.getInt(PreferencesManager.KEY_MIRROR_RESOLVED_GLOW, 0)
        } else {
            null
        }

        val dynamicAccent = if (preset == ThemePreset.AUTO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                ContextCompat.getColor(
                    context,
                    if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
                )
            }.getOrNull()
        } else {
            null
        }

        return resolveFromPreset(
            preset = preset,
            isDark = isDark,
            dynamicAccentInt = dynamicAccent,
            mirroredAccentInt = mirroredAccent,
            mirroredOnAccentInt = mirroredOnAccent,
            mirroredGlowInt = mirroredGlow
        )
    }

    /**
     * Pure-Kotlin theme token calculation for widgets (100% JVM unit-testable without android.graphics.Color).
     */
    fun resolveFromPreset(
        preset: ThemePreset,
        isDark: Boolean,
        dynamicAccentInt: Int? = null,
        mirroredAccentInt: Int? = null,
        mirroredOnAccentInt: Int? = null,
        mirroredGlowInt: Int? = null
    ): WidgetThemePalette {
        val accentInt = when {
            mirroredAccentInt != null -> mirroredAccentInt
            preset == ThemePreset.MONOCHROME && isDark -> 0xFFFFFFFF.toInt()
            preset == ThemePreset.MONOCHROME && !isDark -> 0xFF18181B.toInt()
            preset == ThemePreset.AUTO && dynamicAccentInt != null -> dynamicAccentInt
            preset == ThemePreset.ROYAL_VIOLET -> if (isDark) 0xFFA78BFA.toInt() else 0xFF6D44E5.toInt()
            preset == ThemePreset.AMBER_BROWN -> if (isDark) 0xFFE87638.toInt() else 0xFFB45309.toInt()
            preset == ThemePreset.EMERALD_MINT -> if (isDark) 0xFF10B981.toInt() else 0xFF047857.toInt()
            preset == ThemePreset.COBALT_BLUE -> if (isDark) 0xFF3B82F6.toInt() else 0xFF1D4ED8.toInt()
            preset == ThemePreset.CRIMSON_CORAL -> if (isDark) 0xFFF43F5E.toInt() else 0xFFBE123C.toInt()
            else -> if (isDark) 0xFFA78BFA.toInt() else 0xFF6D44E5.toInt()
        }

        val lum = relativeLuminance(accentInt)
        val onAccentInt = mirroredOnAccentInt ?: if (lum > 0.50) 0xFF09090B.toInt() else 0xFFFFFFFF.toInt()

        // Readable accent text inside tiles (ensure light pastel on dark bg, crisp deep ink on light bg)
        val accentTextInt = if (isDark) {
            if (lum < 0.35) blendToward(accentInt, 0xFFFFFFFF.toInt(), 0.42f) else accentInt
        } else {
            if (lum > 0.45) blendToward(accentInt, 0xFF09090B.toInt(), 0.28f) else accentInt
        }

        val gradientTintInt = when {
            mirroredGlowInt != null -> (mirroredGlowInt or (0xFF shl 24))
            preset == ThemePreset.MONOCHROME && isDark -> 0xFFD4D4D8.toInt()
            preset == ThemePreset.MONOCHROME && !isDark -> 0xFF94A3B8.toInt()
            else -> (accentInt or (0xFF shl 24))
        }
        val strokeTintInt = when {
            preset == ThemePreset.MONOCHROME && isDark -> 0xFFA1A1AA.toInt()
            preset == ThemePreset.MONOCHROME && !isDark -> 0xFF94A3B8.toInt()
            isDark -> blendToward(gradientTintInt, 0xFFFFFFFF.toInt(), 0.50f)
            else -> blendToward(gradientTintInt, 0xFF0F172A.toInt(), 0.12f)
        }

        return WidgetThemePalette(
            isDark = isDark,
            preset = preset,
            outerBgRes = if (isDark) R.drawable.widget_outer_bg else R.drawable.widget_outer_bg_light,
            innerBgRes = if (isDark) R.drawable.widget_inner_bg else R.drawable.widget_inner_bg_light,
            activeRowBgRes = if (isDark) R.drawable.widget_active_row_bg else R.drawable.widget_active_row_bg_light,
            textPrimaryInt = if (isDark) 0xFFFFFFFF.toInt() else 0xFF09090B.toInt(),
            textSecondaryInt = if (isDark) 0xFFD4D4D8.toInt() else 0xFF475569.toInt(),
            textMutedInt = if (isDark) 0xFFA1A1AA.toInt() else 0xFF64748B.toInt(),
            watermarkInt = if (isDark) 0x24FFFFFF else 0x1E09090B,
            accentColorInt = accentInt,
            accentReadableTextInt = accentTextInt,
            onAccentColorInt = onAccentInt,
            positiveInt = if (isDark) 0xFF4ADE80.toInt() else 0xFF15803D.toInt(),
            negativeInt = if (isDark) 0xFFFB7185.toInt() else 0xFFB91C1C.toInt(),
            outerGradientMaskRes = if (isDark) R.drawable.widget_outer_gradient_mask else R.drawable.widget_outer_gradient_mask_light,
            outerStrokeMaskRes = R.drawable.widget_outer_stroke_mask,
            gradientTintColorInt = gradientTintInt,
            outerStrokeColorInt = strokeTintInt
        )
    }

    internal fun relativeLuminance(argb: Int): Double {
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun blendToward(colorArgb: Int, targetArgb: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r1 = (colorArgb shr 16) and 0xFF
        val g1 = (colorArgb shr 8) and 0xFF
        val b1 = colorArgb and 0xFF
        val r2 = (targetArgb shr 16) and 0xFF
        val g2 = (targetArgb shr 8) and 0xFF
        val b2 = targetArgb and 0xFF
        val r = (r1 + (r2 - r1) * t).toInt().coerceIn(0, 255)
        val g = (g1 + (g2 - g1) * t).toInt().coerceIn(0, 255)
        val b = (b1 + (b2 - b1) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
