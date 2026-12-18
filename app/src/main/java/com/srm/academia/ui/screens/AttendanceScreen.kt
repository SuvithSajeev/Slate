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
import com.srm.academia.ui.theme.KospixDisplayFontFamily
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
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current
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
        contentPadding = PaddingValues(
            start = layout.screenHorizontalPadding,
            end = layout.screenHorizontalPadding,
            top = 8.dp,
            bottom = dockClearance
        ),
        verticalArrangement = Arrangement.spacedBy(layout.sectionGap)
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

        // 3-Up Color-Blocked Bento KPI Strip: Overall % | Safe Margin | Subject Health
        item {
            val overallTile: @Composable (Modifier) -> Unit = { tileMod ->
                com.srm.academia.ui.components.BentoTile(
                    modifier = tileMod,
                    containerColor = tokens.bentoPrimaryContainer,
                    contentColor = tokens.onBentoPrimary,
                    borderColor = tokens.bentoPrimaryBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Overall",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.onBentoPrimary.copy(alpha = 0.74f)
                        )
                        Column {
                            RollingTabularText(
                                text = overallDisplay,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.onBentoPrimary
                            )
                            Text(
                                text = "$totalPresent/$totalConducted hrs",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = tokens.onBentoPrimary.copy(alpha = 0.74f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            val marginTile: @Composable (Modifier) -> Unit = { tileMod ->
                val hasMargin = totalSafeMargin > 0
                val marginBg = if (hasMargin) tokens.bentoMintContainer else tokens.bentoWarmContainer
                val marginFg = if (hasMargin) tokens.onBentoMint else tokens.onBentoWarm
                val marginBorder = if (hasMargin) tokens.bentoMintBorder else tokens.bentoWarmBorder
                com.srm.academia.ui.components.BentoTile(
                    modifier = tileMod,
                    containerColor = marginBg,
                    contentColor = marginFg,
                    borderColor = marginBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding),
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
                                text = "Margin",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = marginFg.copy(alpha = 0.74f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.NorthEast,
                                contentDescription = "Open Planner",
                                tint = marginFg.copy(alpha = 0.74f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "+$totalSafeMargin h",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = marginFg,
                                maxLines = 1
                            )
                            Text(
                                text = "Planner ›",
                                style = MaterialTheme.typography.labelSmall,
                                color = marginFg.copy(alpha = 0.74f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            val healthTile: @Composable (Modifier) -> Unit = { tileMod ->
                com.srm.academia.ui.components.BentoTile(
                    modifier = tileMod,
                    containerColor = tokens.bentoInfoContainer,
                    contentColor = tokens.onBentoInfo,
                    borderColor = tokens.bentoInfoBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Status",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.onBentoInfo.copy(alpha = 0.74f)
                        )
                        Column {
                            Text(
                                text = "$safeCount Safe",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.onBentoInfo,
                                maxLines = 1
                            )
                            Text(
                                text = "$lowCount Low · $borderlineCount Warn",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = tokens.onBentoInfo.copy(alpha = 0.74f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (layout.allowMultiColumnBento) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                        .defaultMinSize(minHeight = 92.dp),
                    horizontalArrangement = Arrangement.spacedBy(layout.itemGap)
                ) {
                    overallTile(Modifier.weight(1f).fillMaxHeight())
                    marginTile(Modifier.weight(1f).fillMaxHeight())
                    healthTile(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(layout.itemGap)
                ) {
                    overallTile(Modifier.fillMaxWidth())
                    marginTile(Modifier.fillMaxWidth())
                    healthTile(Modifier.fillMaxWidth())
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
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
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

                    Spacer(modifier = Modifier.height(12.dp))
                    GradientBarChart(
                        subjects = subjects,
                        selectedIndex = selectedChartIdx,
                        onSelectIndex = { selectedChartIdx = it }
                    )
                    if (subjects.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SegmentedBreakdownBar(
                            safeCount = safeCount,
                            borderlineCount = borderlineCount,
                            lowCount = lowCount
                        )
                    }
                }
            }
        }

        if (subjects.isEmpty()) {
            item {
                com.srm.academia.ui.components.SlateEmptyStateCard(
                    icon = Icons.Rounded.Sync,
                    title = "SRM Student • Not Signed In",
                    subtitle = "Connect your SRM Academia account to sync live subject attendance and safe margins.",
                    actionLabel = "Connect SRM Academia",
                    onAction = {
                        SlateHaptics.click(view)
                        onOpenSync()
                    }
                )
            }
        }

        // Flat Grouped Subject Rows with inline margin, P/A/T stats, and expand details
        if (subjects.isNotEmpty()) {
            item {
                com.srm.academia.ui.components.GroupedListContainer {
                    subjects.forEachIndexed { index, subject ->
                        SubjectAttendanceRow(
                            subject = subject,
                            isHighlighted = index == selectedChartIdx,
                            showDivider = index < subjects.lastIndex,
                            onClick = { selectedChartIdx = index }
                        )
                    }
                }
            }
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
private fun SubjectAttendanceRow(
    subject: SubjectAttendance,
    isHighlighted: Boolean,
    showDivider: Boolean,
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
        "Need ${metrics.requiredClasses}"
    } else {
        "Margin +${metrics.marginClasses}h"
    }
    val fac = com.srm.academia.data.remote.SrmAcademiaScraper.cleanFacultyName(subject.resolvedFaculty)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isHighlighted) Modifier.background(tokens.accent.copy(alpha = if (tokens.isDark) 0.08f else 0.06f))
                else Modifier
            )
            .clickable {
                SlateHaptics.click(view)
                expanded = !expanded
                onClick()
            }
            .animateContentSize(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tokens.inactivePillBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${metrics.percentage.toInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.accent
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subject.courseTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = buildString {
                            append(subject.courseCode)
                            if (fac.isNotBlank()) append(" · $fac")
                            if (subject.slot.isNotBlank()) append(" · ${subject.slot}")
                            else if (fac.isBlank()) append(" · ${subject.category}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format(Locale.US, "%.1f%%", metrics.percentage),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.textPrimary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = tokens.textMuted,
                        modifier = Modifier
                            .size(15.dp)
                            .rotate(chevronRot)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    StatMiniPill("P", subject.presentHours.toString(), PillTone.SAFE)
                    StatMiniPill("A", subject.absentHours.toString(), PillTone.LOW)
                    StatMiniPill("T", subject.conductedHours.toString(), PillTone.NEUTRAL)
                }
                StatusPill(text = actionLabel, tone = statusTone)
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.HorizontalDivider(color = tokens.groupedDivider)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append(subject.category)
                            if (subject.room.isNotBlank()) append(" · ${subject.room}")
                            append(" · ${subject.credits} Cr")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                    if (fac.isNotBlank()) {
                        Text(
                            text = fac,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = tokens.groupedDivider,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        }
    }
}

@Composable
private fun StatMiniPill(prefix: String, value: String, tone: PillTone) {
    StatusPill(text = "$prefix $value", tone = tone)
}
