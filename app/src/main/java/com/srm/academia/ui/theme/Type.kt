/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.theme

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/**
 * Clean native Sans-Serif display font family for Slate (watermarked trial fonts removed).
 * Preserves native `₹` Rupee support, crisp tabular numerals, and balanced optical kerning.
 */
val KospixDisplayFontFamily: FontFamily = FontFamily.Default

/**
 * Auto-scaling INR currency readout using Slate's native FontFamily.Default and tabular figures (`tnum`)
 * so `₹` and large amounts never overflow or hit fallback glyphs.
 */
@Composable
fun KospixCurrencyText(
    amountText: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxFontSp: Float = style.fontSize.value.takeIf { it > 0f } ?: 28f,
    minFontSp: Float = 14f,
    maxLines: Int = 1
) {
    var fontSp by remember(amountText, maxFontSp) { mutableFloatStateOf(maxFontSp) }
    var readyToDraw by remember(amountText, maxFontSp) { mutableStateOf(false) }

    Text(
        text = amountText,
        style = style.copy(
            fontFamily = FontFamily.Default,
            fontSize = fontSp.sp,
            fontFeatureSettings = "tnum"
        ),
        color = color,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSp > minFontSp) {
                fontSp = (fontSp - 1f).coerceAtLeast(minFontSp)
            } else {
                readyToDraw = true
            }
        },
        modifier = modifier.drawWithContent {
            if (readyToDraw) drawContent()
        }
    )
}
