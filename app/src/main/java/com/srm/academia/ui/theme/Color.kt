/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppearanceMode(val displayName: String) {
    SYSTEM("System"),
    DARK("Dark Mode"),
    LIGHT("Light Mode")
}

enum class ThemePreset(
    val displayName: String,
    val subtitle: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color
) {
    MONOCHROME(
        displayName = "Monochrome (Liquid Silver)",
        subtitle = "Smooth silver-graphite glass in Dark; frosted pearl in Light",
        primary = Color(0xFF26262C),
        secondary = Color(0xFF121216),
        tertiary = Color(0xFFE6E8EF)
    ),
    AUTO(
        displayName = "Auto (Samsung One UI)",
        subtitle = "Dynamically extracts Material You wallpaper colors",
        primary = Color(0xFF6D44E5),
        secondary = Color(0xFF4823B3),
        tertiary = Color(0xFFDDD6FE)
    ),
    ROYAL_VIOLET(
        displayName = "Royal Violet",
        subtitle = "Smooth electric-to-deep violet liquid gradient & glow",
        primary = Color(0xFF6D44E5),
        secondary = Color(0xFF4823B3),
        tertiary = Color(0xFFDDD6FE)
    ),
    AMBER_BROWN(
        displayName = "Warm Amber",
        subtitle = "Smooth warm amber-gold liquid gradient",
        primary = Color(0xFFE87638),
        secondary = Color(0xFFB45309),
        tertiary = Color(0xFFFDE68A)
    ),
    EMERALD_MINT(
        displayName = "Emerald Mint",
        subtitle = "Smooth emerald-jade liquid gradient",
        primary = Color(0xFF10B981),
        secondary = Color(0xFF047857),
        tertiary = Color(0xFFA7F3D0)
    ),
    COBALT_BLUE(
        displayName = "Cobalt Blue",
        subtitle = "Smooth sapphire-cobalt liquid gradient",
        primary = Color(0xFF3B82F6),
        secondary = Color(0xFF1D4ED8),
        tertiary = Color(0xFFBFDBFE)
    ),
    CRIMSON_CORAL(
        displayName = "Crimson Coral",
        subtitle = "Smooth ruby-coral liquid gradient",
        primary = Color(0xFFF43F5E),
        secondary = Color(0xFFBE123C),
        tertiary = Color(0xFFFECDD3)
    )
}

object SemanticColors {
    val SafeGreen = Color(0xFF22C55E)
    val SafeGreenText = Color(0xFF4ADE80)
    val SafeGreenTextLight = Color(0xFF15803D)
    val SafeGreenBg = Color(0x2E22C55E)

    val LowRed = Color(0xFFEF4444)
    val LowRedText = Color(0xFFF87171)
    val LowRedTextLight = Color(0xFFB91C1C)
    val LowRedBg = Color(0x2EEF4444)

    val BorderlineAmber = Color(0xFFF59E0B)
    val BorderlineAmberText = Color(0xFFFBBF24)
    val BorderlineAmberTextLight = Color(0xFFB45309)
    val BorderlineAmberBg = Color(0x2EF59E0B)

    val OledBaseDark = Color(0xFF000000)
    val PearlBaseLight = Color(0xFFF3F4F8)
    val TextInkLight = Color(0xFF0F1117)
    val TextSecondaryLight = Color(0xFF475569)
    val TextMutedLight = Color(0xFF64748B)
    val TextLavenderMuted = Color(0xFF8E8A9E)
}
