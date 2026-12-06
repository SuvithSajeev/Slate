/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.domain.AttendanceTier
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.GlassHairlineDivider
import com.srm.academia.ui.components.GradientBarChart
import com.srm.academia.ui.components.HeroGradientCard
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.RollingTabularText
import com.srm.academia.ui.components.SegmentedBreakdownBar
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.SmoothAreaSparkline
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.viewmodel.AcademiaUiState
import java.util.Locale

@Composable
fun AttendanceScreen(
    uiState: AcademiaUiState,
    onJumpToPlanner: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val subjects = uiState.snapshot.attendance
    var selectedChartIdx by remember(subjects.size) { mutableIntStateOf(0) }
    val selectedSubject = subjects.getOrNull(selectedChartIdx)

    val overallPct = SrmCalculators.overallAttendancePercentage(subjects)
    val overallDisplay = if (subjects.isEmpty()) "--%" else String.format(Locale.US, "%.1f%%", overallPct)
    val totalPresent = subjects.sumOf { it.presentHours }
    val totalConducted = subjects.sumOf { it.conductedHours }
    val totalSafeMargin = subjects.sumOf {
        SrmCalculators.safeBunkMargin(it.presentHours, it.conductedHours)
    }
    val evaluated = subjects.map { it to SrmCalculators.evaluateSubject(it) }
    val safeCount = evaluated.count { it.second.tier == AttendanceTier.SAFE }
    val borderlineCount = evaluated.count { it.second.tier == AttendanceTier.BORDERLINE }
    val lowCount = evaluated.count { it.second.tier == AttendanceTier.LOW }
    val sparkPoints = remember(subjects) {
        subjects.map { (SrmCalculators.attendancePercentage(it.presentHours, it.conductedHours) / 100.0).toFloat() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SlateScreenHeader(
                title = "Attendance",
                subtitle = "75% SRM threshold tracking",
                themePreset = uiState.themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Sync,
                    primaryContentDescription = "Sync Attendance",
                    onPrimaryClick = onOpenSync,
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // Bento Summary Row: Electric Violet Overall Hero + Safe Margin Sparkline
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max)
                    .defaultMinSize(minHeight = 128.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroGradientCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    val heroInkBrush = remember(tokens.heroInkGradientStart, tokens.heroInkGradientEnd) {
                        Brush.linearGradient(
                            colors = listOf(tokens.heroInkGradientStart, tokens.heroInkGradientEnd)
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Overall",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                        )
                        Column(modifier = Modifier.fillMaxWidth()) {
                            RollingTabularText(
                                text = overallDisplay,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    brush = heroInkBrush
                                ),
                                color = tokens.heroChipText
                            )
                            Text(
                                text = "$totalPresent / $totalConducted hrs",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                            )
                        }
                    }
                }

                GlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                    hasAmbientGlow = true,
                    glowOffsetFactor = Offset(0.85f, 0.25f),
                    onClick = onJumpToPlanner
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Safe Margin",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                            Icon(
                                imageVector = Icons.Rounded.NorthEast,
                                contentDescription = "Open Planner",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "+$totalSafeMargin hrs",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.textPrimary
                        )
                        SmoothAreaSparkline(
                            points = sparkPoints,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                        )
                    }
                }
            }
        }

        // Vertical Gradient Bar Chart Card matching left reference screen
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                hasAmbientGlow = true,
                glowOffsetFactor = Offset(0.55f, 0.15f)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Subject-wise Analytics",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = selectedSubject?.courseTitle ?: "Attendance Chart",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircleGlassIconButton(
                                icon = Icons.Rounded.Percent,
                                contentDescription = "75% threshold",
                                onClick = { },
                                size = 34.dp,
                                iconSize = 16.dp
                            )
                            CircleGlassIconButton(
                                icon = Icons.Rounded.NorthEast,
                                contentDescription = "Open Planner",
                                onClick = onJumpToPlanner,
                                size = 34.dp,
                                iconSize = 16.dp
                            )
                        }
                    }

                    if (selectedSubject != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val metrics = SrmCalculators.evaluateSubject(selectedSubject)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.cardSurfaceElevated)
                                .border(1.dp, tokens.cardBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f%%", metrics.percentage),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = tokens.textPrimary
                            )
                            StatusPill(
                                text = if (metrics.tier == AttendanceTier.LOW) {
                                    "Need ${metrics.requiredClasses}"
                                } else {
                                    "Margin +${metrics.marginClasses}"
                                },
                                tone = when (metrics.tier) {
                                    AttendanceTier.SAFE -> PillTone.SAFE
                                    AttendanceTier.BORDERLINE -> PillTone.BORDERLINE
                                    AttendanceTier.LOW -> PillTone.LOW
                                }
                            )
                            Text(
                                text = "${selectedSubject.presentHours}/${selectedSubject.conductedHours} hrs",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    GradientBarChart(
                        subjects = subjects,
                        selectedIndex = selectedChartIdx,
                        onSelectIndex = { selectedChartIdx = it }
                    )
                }
            }
        }

        // Segmented Breakdown Bar Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Course Health",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = "Tier Distribution",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.textPrimary
                            )
                        }
                        Text(
                            text = "${subjects.size} Subjects",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.accent
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    SegmentedBreakdownBar(
                        safeCount = safeCount,
                        borderlineCount = borderlineCount,
                        lowCount = lowCount
                    )
                }
            }
        }

        if (subjects.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hasAmbientGlow = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SRM Student • Not Signed In",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Connect your SRM Academia portal account to sync live subject attendance, faculty names, and margin hours.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary
                        )
                        Button(
                            onClick = {
                                SlateHaptics.click(view)
                                onOpenSync()
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Text(
                                text = "Connect SRM Academia",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Per-Subject Cards with P / A / T pills and Margin / Required counts
        itemsIndexed(subjects, key = { _, s -> s.courseCode }) { index, subject ->
            SubjectAttendanceCard(
                subject = subject,
                isHighlighted = index == selectedChartIdx,
                onClick = { selectedChartIdx = index }
            )
        }

        item(key = "disclaimer_caption") {
            SlateDisclaimerCaption(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun SubjectAttendanceCard(
    subject: SubjectAttendance,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "attExpandChevron"
    )
    val metrics = SrmCalculators.evaluateSubject(subject)
    val statusTone = when (metrics.tier) {
        AttendanceTier.SAFE -> PillTone.SAFE
        AttendanceTier.BORDERLINE -> PillTone.BORDERLINE
        AttendanceTier.LOW -> PillTone.LOW
    }
    val actionLabel = if (metrics.tier == AttendanceTier.LOW) {
        "Need ${metrics.requiredClasses} classes"
    } else {
        "Can skip ${metrics.marginClasses} hrs"
    }
    val fac = com.srm.academia.data.remote.SrmAcademiaScraper.cleanFacultyName(subject.resolvedFaculty)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        hasAmbientGlow = isHighlighted,
        glowOffsetFactor = Offset(0.9f, 0.2f),
        onClick = {
            SlateHaptics.click(view)
            expanded = !expanded
            onClick()
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(tokens.inactivePillBg)
                        .border(1.dp, tokens.accent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${metrics.percentage.toInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = tokens.accent
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subject.courseTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(subject.courseCode)
                            if (fac.isNotBlank()) append(" • $fac")
                            if (subject.slot.isNotBlank()) append(" • Slot ${subject.slot}")
                            else if (fac.isBlank()) append(" • ${subject.category}")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format(Locale.US, "%.1f%%", metrics.percentage),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = tokens.textMuted,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(chevronRot)
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                GlassHairlineDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append(subject.category)
                            if (subject.room.isNotBlank()) append(" • ${subject.room}")
                            append(" • ${subject.credits} Cr")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                    if (fac.isNotBlank()) {
                        Text(
                            text = fac,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatMiniPill("P", subject.presentHours.toString(), PillTone.SAFE)
                    StatMiniPill("A", subject.absentHours.toString(), PillTone.LOW)
                    StatMiniPill("T", subject.conductedHours.toString(), PillTone.NEUTRAL)
                }
                StatusPill(text = actionLabel, tone = statusTone)
            }
        }
    }
}

@Composable
private fun StatMiniPill(prefix: String, value: String, tone: PillTone) {
    StatusPill(text = "$prefix $value", tone = tone)
}
