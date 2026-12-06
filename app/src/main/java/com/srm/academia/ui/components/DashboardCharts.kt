/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.theme.contrastOnColor
import java.time.LocalDate

@Composable
fun SemesterTimelineTrack(
    timeline: SemesterTimeline,
    selectedDayOrder: Int,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val progress = (timeline.completedInstructionalDays.toFloat() /
        timeline.totalInstructionalDays.coerceAtLeast(1).toFloat()).coerceIn(0.12f, 0.92f)

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 20.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sem Start",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))

                // Dotted track with glowing thumb matching reference image
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                        val y = size.height / 2f
                        val thumbX = size.width * progress

                        // Dotted line
                        drawLine(
                            color = tokens.textMuted.copy(alpha = 0.65f),
                            start = Offset(6f, y),
                            end = Offset(size.width - 6f, y),
                            strokeWidth = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                        )
                        // Active progress line
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(tokens.accent.copy(alpha = 0.4f), tokens.accent)
                            ),
                            start = Offset(6f, y),
                            end = Offset(thumbX, y),
                            strokeWidth = 4f
                        )
                        // Start dot
                        drawCircle(
                            color = tokens.accent,
                            radius = 7f,
                            center = Offset(8f, y)
                        )
                        // End dot
                        drawCircle(
                            color = tokens.textSecondary.copy(alpha = 0.6f),
                            radius = 6f,
                            center = Offset(size.width - 8f, y)
                        )
                    }

                    // Active Day Order pill thumb positioned along track
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.weight((progress - 0.12f).coerceAtLeast(0.01f)))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(tokens.accent)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "DO $selectedDayOrder",
                                color = tokens.onAccent,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(modifier = Modifier.weight((1f - progress).coerceAtLeast(0.05f)))
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Last Day",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = timeline.semesterStartLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                Text(
                    text = "Day ${timeline.completedInstructionalDays} / ${timeline.totalInstructionalDays}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.accent
                )
                Text(
                    text = timeline.lastWorkingDayLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
            }
        }
    }
}

@Composable
fun GradientBarChart(
    subjects: List<SubjectAttendance>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    if (subjects.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            // Y-axis ticks
            Column(
                modifier = Modifier
                    .height(175.dp)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("100%", "75%", "50%", "25%").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textMuted
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(175.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(subjects.size) {
                            detectTapGestures { offset ->
                                val slotWidth = size.width / subjects.size.toFloat()
                                val tapped = (offset.x / slotWidth).toInt().coerceIn(0, subjects.lastIndex)
                                onSelectIndex(tapped)
                            }
                        }
                ) {
                    val chartHeight = size.height
                    val thresholdY = chartHeight * 0.25f // 75% mark from top (100% top, 0% bottom)

                    // Subtle horizontal grid lines
                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { fraction ->
                        val y = chartHeight * fraction
                        drawLine(
                            color = Color.White.copy(alpha = 0.05f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Dashed 75% threshold line
                    drawLine(
                        color = tokens.accent.copy(alpha = 0.55f),
                        start = Offset(0f, thresholdY),
                        end = Offset(size.width, thresholdY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    val slotWidth = size.width / subjects.size.toFloat()
                    val barWidth = (slotWidth * 0.52f).coerceIn(14.dp.toPx(), 34.dp.toPx())

                    subjects.forEachIndexed { idx, subject ->
                        val pct = SrmCalculators.attendancePercentage(subject.presentHours, subject.conductedHours)
                        val barHeight = (chartHeight * (pct.toFloat() / 100f)).coerceIn(8.dp.toPx(), chartHeight)
                        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val top = chartHeight - barHeight
                        val isSelected = idx == selectedIndex
                        val barColor = if (pct < 75.0) SemanticColors.LowRed else tokens.accent

                        // Vertical gradient bar fading downward into darkness (matches reference)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    barColor.copy(alpha = if (isSelected) 1f else 0.75f),
                                    barColor.copy(alpha = if (isSelected) 0.42f else 0.22f),
                                    Color.Transparent
                                ),
                                startY = top,
                                endY = chartHeight
                            ),
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )

                        // Glowing cap dot on selected bar
                        if (isSelected) {
                            drawCircle(
                                color = Color.White,
                                radius = 4.dp.toPx(),
                                center = Offset(left + barWidth / 2f, top + 6.dp.toPx())
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        // X-axis short course labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 34.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            subjects.forEachIndexed { idx, subject ->
                val shortCode = SrmCalculators.formatShortCourseLabel(subject.courseCode)
                Text(
                    text = shortCode,
                    color = if (idx == selectedIndex) tokens.accent else tokens.textMuted,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 9.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectIndex(idx) },
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun SegmentedBreakdownBar(
    safeCount: Int,
    borderlineCount: Int,
    lowCount: Int,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val total = (safeCount + borderlineCount + lowCount).coerceAtLeast(1)
    val safeWeight = (safeCount.toFloat() / total).coerceAtLeast(if (safeCount > 0) 0.14f else 0.05f)
    val borderWeight = (borderlineCount.toFloat() / total).coerceAtLeast(if (borderlineCount > 0) 0.14f else 0.05f)
    val lowWeight = (lowCount.toFloat() / total).coerceAtLeast(if (lowCount > 0) 0.14f else 0.05f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BreakdownLegendColumn("Safe (>=80%)", "$safeCount", SemanticColors.SafeGreen, Modifier.weight(1f))
            BreakdownLegendColumn("75–79%", "$borderlineCount", tokens.accent, Modifier.weight(1f))
            BreakdownLegendColumn("Low (<75%)", "$lowCount", SemanticColors.LowRed, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(safeWeight)
                    .height(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(SemanticColors.SafeGreen.copy(alpha = 0.65f), SemanticColors.SafeGreen)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .weight(borderWeight)
                    .height(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(tokens.accent.copy(alpha = 0.7f), tokens.accent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .weight(lowWeight)
                    .height(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(SemanticColors.LowRed.copy(alpha = 0.65f), SemanticColors.LowRed)
                        )
                    )
            )
        }
    }
}

@Composable
private fun BreakdownLegendColumn(
    label: String,
    count: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    Column(modifier = modifier.padding(end = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textSecondary,
            maxLines = 1
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = count,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = tokens.textPrimary
            )
        }
    }
}

@Composable
fun DayOrderHeatmap(
    calendarDays: List<CalendarDayOrder>,
    selectedDayNumber: Int?,
    onSelectDay: (CalendarDayOrder) -> Unit,
    markedDayNumbers: Set<Int> = emptySet(),
    calendarEventDayNumbers: Set<Int> = emptySet(),
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val weekdayHeaders = listOf("M", "T", "W", "T", "F", "S", "S")
    val firstEntry = calendarDays.firstOrNull()
    val leadingBlanks = if (firstEntry != null) {
        runCatching {
            LocalDate.of(firstEntry.year, firstEntry.month, 1).dayOfWeek.value - 1
        }.getOrDefault(0).coerceIn(0, 6)
    } else {
        0
    }
    val paddedCells: List<CalendarDayOrder?> = List(leadingBlanks) { null } + calendarDays
    val rows = paddedCells.chunked(7)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            weekdayHeaders.forEach { day ->
                Text(
                    text = day,
                    color = tokens.textMuted,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            rows.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        } else {
                            val isSelected = day.dayOfMonth == selectedDayNumber
                            val baseSurface = if (tokens.isDark) Color(0xFF121218) else Color(0xFFFFFFFF)
                            val neutralTileBg = if (tokens.isDark) {
                                Color.White.copy(alpha = 0.05f)
                            } else {
                                Color.Black.copy(alpha = 0.045f)
                            }
                            val weekendTileBg = if (tokens.isDark) {
                                Color.White.copy(alpha = 0.04f)
                            } else {
                                Color.Black.copy(alpha = 0.03f)
                            }
                            val tileColor = when {
                                day.isToday -> tokens.accent
                                day.isHoliday -> SemanticColors.LowRedBg
                                day.isWeekend -> weekendTileBg
                                day.dayOrder != null -> {
                                    val alpha = when (day.dayOrder) {
                                        1 -> 0.22f
                                        2 -> 0.34f
                                        3 -> 0.50f
                                        4 -> 0.68f
                                        else -> 0.86f
                                    }
                                    tokens.accent.copy(alpha = alpha)
                                }
                                else -> neutralTileBg
                            }
                            val resolvedCompositeTile = tileColor.compositeOver(baseSurface)
                            val textColor = when {
                                day.isToday -> tokens.onAccent
                                day.isHoliday -> if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                                day.dayOrder != null -> contrastOnColor(resolvedCompositeTile)
                                day.isWeekend -> tokens.textMuted
                                else -> tokens.textPrimary
                            }
                            val dotAccentColor = when {
                                day.isToday -> tokens.onAccent
                                day.dayOrder != null -> textColor
                                else -> tokens.accent
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tileColor)
                                    .border(
                                        width = if (isSelected || day.isToday) 1.5.dp else 1.dp,
                                        color = when {
                                            isSelected -> tokens.textPrimary
                                            day.isToday -> tokens.accent
                                            day.isHoliday -> SemanticColors.LowRed.copy(alpha = 0.45f)
                                            else -> tokens.subtleBorder
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectDay(day) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${day.dayOfMonth}",
                                        color = textColor,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    )
                                    val hasGoogleEvent = day.dayOfMonth in calendarEventDayNumbers
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                day.isHoliday -> "HOL"
                                                day.dayOrder != null -> "D${day.dayOrder}"
                                                else -> "-"
                                            },
                                            color = textColor.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp)
                                        )
                                        if (hasGoogleEvent) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 7.dp, height = 4.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(dotAccentColor)
                                            )
                                        }
                                    }
                                }
                                if (day.dayOfMonth in markedDayNumbers) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(dotAccentColor)
                                    )
                                }
                            }
                        }
                    }
                    repeat(7 - week.size) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    }
                }
            }
        }
    }
}
