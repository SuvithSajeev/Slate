/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.domain.CourseMarkSimulation
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.SmoothAreaSparkline
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.components.staggeredEntrance
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.viewmodel.AcademiaUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MarksScreen(
    uiState: AcademiaUiState,
    onToggleSimulator: () -> Unit,
    onUpdateSimulatedMark: (courseCode: String, remainingInternal: Double, endSem: Double) -> Unit,
    onResetSimulation: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val marks = uiState.snapshot.marks
    val (totalPublishedScored, totalPublishedMax) = SrmCalculators.totalPublishedScoredAndMax(marks)
    val overallPublishedPct = SrmCalculators.overallPublishedMarksPercentage(marks)
    val baseSgpa = SrmCalculators.estimateSgpa(marks)
    val simulatedSgpa = SrmCalculators.estimateSgpa(marks, uiState.simulatedCourseMarks)
    val isSimulatorOpen = uiState.isMarksSimulatorOpen
    val hasCustomSimulation = uiState.simulatedCourseMarks.isNotEmpty()
    val totalCredits = marks.sumOf { it.credits }
    val sparkPoints = remember(marks) {
        marks.map { (SrmCalculators.marksPercentage(it.totalScored, it.totalMax) / 100.0).toFloat() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SlateScreenHeader(
                title = "Marks & Internals",
                subtitle = if (isSimulatorOpen) "Target SGPA Simulator" else "Published internals summary",
                themePreset = uiState.themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Sync,
                    primaryContentDescription = "Sync Marks",
                    onPrimaryClick = onOpenSync,
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // Published Internals Summary + Target SGPA Simulator Toggle Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                hasAmbientGlow = true,
                glowOffsetFactor = Offset(0.8f, 0.15f)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val creditsLabel = if (totalCredits % 1.0 == 0.0) {
                        "${totalCredits.toInt()} Credits"
                    } else {
                        String.format(Locale.US, "%.1f Credits", totalCredits)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSimulatorOpen) "Projected SGPA" else "Published Internals",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = if (isSimulatorOpen) {
                                    String.format(Locale.US, "%.2f", simulatedSgpa)
                                } else {
                                    String.format(Locale.US, "%.1f / %.0f", totalPublishedScored, totalPublishedMax)
                                },
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isSimulatorOpen) 36.sp else 30.sp
                                ),
                                color = tokens.textPrimary
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            if (isSimulatorOpen) {
                                val delta = simulatedSgpa - baseSgpa
                                StatusPill(
                                    text = if (hasCustomSimulation) {
                                        String.format(Locale.US, "%+.2f vs Pace", delta)
                                    } else {
                                        creditsLabel
                                    },
                                    tone = when {
                                        !hasCustomSimulation -> PillTone.ACCENT
                                        delta >= 0 -> PillTone.SAFE
                                        else -> PillTone.LOW
                                    },
                                    leadingDot = true
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Current Pace: ${String.format(Locale.US, "%.2f", baseSgpa)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textMuted
                                )
                            } else {
                                StatusPill(
                                    text = String.format(Locale.US, "%.1f%% Overall", overallPublishedPct),
                                    tone = if (overallPublishedPct >= 75.0) PillTone.SAFE else PillTone.BORDERLINE,
                                    leadingDot = true
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${marks.size} Courses • $creditsLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textMuted
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SmoothAreaSparkline(
                        points = sparkPoints,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSimulatorOpen) {
                                String.format(Locale.US, "Published: %.1f / %.0f (%.1f%%)", totalPublishedScored, totalPublishedMax, overallPublishedPct)
                            } else {
                                "SRM Scale: O >=91 • A+ >=81 • A >=71 • B+ >=61"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (hasCustomSimulation) {
                            OutlinedButton(
                                onClick = {
                                    SlateHaptics.tick(view)
                                    onResetSimulation()
                                },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, tokens.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = tokens.inactivePillBg,
                                    contentColor = tokens.textPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Reset",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        OutlinedButton(
                            onClick = onToggleSimulator,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (isSimulatorOpen) tokens.activePillBg else tokens.cardBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSimulatorOpen) tokens.activePillBg else tokens.inactivePillBg,
                                contentColor = if (isSimulatorOpen) tokens.activePillFg else tokens.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isSimulatorOpen) "Hide Simulator" else "Target SGPA Simulator",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }
            }
        }

        if (marks.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredEntrance(1),
                    hasAmbientGlow = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SRM Student • Not Signed In",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Connect your SRM Academia portal account to load CLA assessments, faculty details, and SGPA simulations.",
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

        items(marks, key = { it.courseCode }) { subject ->
            val currentSim = uiState.simulatedCourseMarks[subject.courseCode]
                ?: SrmCalculators.defaultCourseSimulation(subject)
            SubjectMarksCard(
                subject = subject,
                isSimulatorOpen = isSimulatorOpen,
                simulation = currentSim,
                isCustomSimulated = !SrmCalculators.isHundredPercentInternal(subject) &&
                    uiState.simulatedCourseMarks.containsKey(subject.courseCode),
                onSimulationChange = { remInternal, endSem ->
                    onUpdateSimulatedMark(subject.courseCode, remInternal, endSem)
                }
            )
        }

        if (marks.isNotEmpty()) {
            item(key = "bottom_target_sgpa_simulator") {
                TargetGradeSgpaSimulatorCard(
                    marks = marks,
                    baseSgpa = baseSgpa,
                    onApplyToAllCourses = { expectedPct ->
                        val ratio = (expectedPct / 100.0).coerceIn(0.0, 1.0)
                        marks.filterNot { SrmCalculators.isHundredPercentInternal(it) }
                            .forEach { subject ->
                                val remMax = SrmCalculators.remainingInternalMax(subject)
                                onUpdateSimulatedMark(subject.courseCode, remMax * ratio, 40.0 * ratio)
                            }
                    }
                )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectMarksCard(
    subject: SubjectMarks,
    isSimulatorOpen: Boolean,
    simulation: CourseMarkSimulation,
    isCustomSimulated: Boolean,
    onSimulationChange: (remainingInternal: Double, endSem: Double) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val isFullInternal = SrmCalculators.isHundredPercentInternal(subject)
    val isInProgress = SrmCalculators.isInProgressInternal(subject)
    val publishedPct = SrmCalculators.marksPercentage(subject.totalScored, subject.totalMax)
    val remMax = SrmCalculators.remainingInternalMax(subject)
    val projectedPct = SrmCalculators.simulatedCoursePercentage(subject, simulation)
    val projectedGrade = SrmCalculators.percentageToGrade(projectedPct)
    val fullInternalGrade = SrmCalculators.percentageToGrade(publishedPct)

    val creditLabel = if (subject.credits % 1.0 == 0.0) {
        "${subject.credits.toInt()}.0"
    } else {
        String.format(Locale.US, "%.1f", subject.credits)
    }

    val badgeTone = when {
        isFullInternal -> when {
            publishedPct >= 81.0 -> PillTone.SAFE
            publishedPct >= 61.0 -> PillTone.BORDERLINE
            else -> PillTone.LOW
        }
        isSimulatorOpen -> when {
            projectedPct >= 81.0 -> PillTone.SAFE
            projectedPct >= 61.0 -> PillTone.BORDERLINE
            else -> PillTone.LOW
        }
        isInProgress -> if (publishedPct >= 75.0) PillTone.ACCENT else PillTone.BORDERLINE
        else -> PillTone.SAFE
    }

    val badgeText = when {
        isFullInternal -> "${fullInternalGrade.letter} (${fullInternalGrade.points}) • ${String.format(Locale.US, "%.1f%%", publishedPct)}"
        isSimulatorOpen -> "${projectedGrade.letter} (${projectedGrade.points}) • ${String.format(Locale.US, "%.1f%%", projectedPct)}"
        isInProgress -> if (subject.components.size <= 1) "In Progress (CT-1)" else "In Progress"
        else -> "Internal Complete"
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(15.dp),
        hasAmbientGlow = isSimulatorOpen && isCustomSimulated,
        glowOffsetFactor = Offset(0.9f, 0.2f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(tokens.inactivePillBg)
                        .border(1.dp, tokens.accent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${publishedPct.roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = tokens.accent
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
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
                        text = "${subject.courseCode} • $creditLabel Cr • ${subject.courseType}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val cleanFac = com.srm.academia.data.remote.SrmAcademiaScraper.cleanFacultyName(subject.facultyName)
                    if (cleanFac.isNotBlank()) {
                        Text(
                            text = cleanFac,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    StatusPill(
                        text = badgeText,
                        tone = badgeTone
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1f / %.0f • %.1f%%",
                            subject.totalScored,
                            subject.totalMax,
                            publishedPct
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isFullInternal) {
                // Responsive summary for 100-mark continuous evaluation courses (never truncates numbers)
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.listPillSurface)
                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Final Internal • %.1f/%.0f",
                            subject.totalScored,
                            subject.totalMax
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tokens.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tokens.accent.copy(alpha = if (tokens.isDark) 0.16f else 0.12f))
                            .border(
                                1.dp,
                                tokens.accent.copy(alpha = 0.35f),
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = tokens.accent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "${fullInternalGrade.points}.0 Grade Points • Locked",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp
                            ),
                            color = tokens.accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                // Balanced 3-column Liquid Glass assessment row (fills pending CLA-2 & CLA-3 slots cleanly)
                val slotCount = maxOf(3, ((subject.components.size + 2) / 3) * 3)
                val paddedSlots = (0 until slotCount).map { idx ->
                    subject.components.getOrNull(idx)
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    paddedSlots.chunked(3).forEachIndexed { rowIdx, rowSlots ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowSlots.forEachIndexed { colIdx, comp ->
                                val globalIdx = rowIdx * 3 + colIdx
                                val defaultName = when (globalIdx) {
                                    0 -> "CLA-1"
                                    1 -> "CLA-2"
                                    2 -> "CLA-3"
                                    else -> "Quiz ${globalIdx - 2}"
                                }
                                if (comp != null) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tokens.listPillSurface)
                                            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 9.dp, vertical = 8.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = comp.name.ifBlank { defaultName },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = String.format(Locale.US, "%.1f/%.0f", comp.scored, comp.maxMarks),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = tokens.textPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (tokens.isDark) Color.White.copy(alpha = 0.03f)
                                                else Color.Black.copy(alpha = 0.03f)
                                            )
                                            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 9.dp, vertical = 8.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = defaultName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = tokens.textMuted,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "Pending",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp),
                                                    color = tokens.textMuted.copy(alpha = 0.8f),
                                                    maxLines = 1
                                                )
                                            }
                                            Text(
                                                text = "— / 20",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = tokens.textMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compact 1-line Target Hint across remaining internals + end-sem
                    val remainingTotal = (100.0 - subject.totalMax).coerceAtLeast(1.0)
                    val neededForO = ((91.0 - subject.totalScored) / remainingTotal) * 100.0
                    val neededForAPlus = ((81.0 - subject.totalScored) / remainingTotal) * 100.0
                    val neededForA = ((71.0 - subject.totalScored) / remainingTotal) * 100.0
                    val targetHint = when {
                        neededForO <= 0.0 -> "O (91%) target already secured"
                        publishedPct >= 86.0 && neededForO <= 100.0 ->
                            "Need ~${neededForO.roundToInt()}% avg in remaining exams for O"
                        neededForAPlus <= 100.0 ->
                            "Need ~${neededForAPlus.coerceAtLeast(0.0).roundToInt()}% avg in remaining exams for A+"
                        else ->
                            "Need ~${neededForA.coerceIn(0.0, 100.0).roundToInt()}% avg in remaining exams for A"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(tokens.accent)
                        )
                        Text(
                            text = targetHint,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isSimulatorOpen) {
                Spacer(modifier = Modifier.height(12.dp))
                if (isFullInternal) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "100% Internal Course (No End-Sem)",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                        Text(
                            text = String.format(Locale.US, "Final %.1f / 100", projectedPct),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent
                        )
                    }
                } else {
                    val clampedRem = simulation.remainingInternal.coerceIn(0.0, remMax)
                    val clampedEndSem = simulation.endSem.coerceIn(0.0, 40.0)

                    if (remMax >= 0.5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Remaining Internal (0–${remMax.roundToInt()})",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCustomSimulated) tokens.accent else tokens.textMuted
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f / %.0f", clampedRem, remMax),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textSecondary
                            )
                        }
                        Slider(
                            value = clampedRem.toFloat(),
                            onValueChange = { onSimulationChange(it.roundToInt().toDouble(), clampedEndSem) },
                            valueRange = 0f..remMax.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent,
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier.height(28.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Simulated End-Sem (0–40)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isCustomSimulated) tokens.accent else tokens.textMuted
                        )
                        Text(
                            text = "${clampedEndSem.roundToInt()} / 40",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.textSecondary
                        )
                    }
                    Slider(
                        value = clampedEndSem.toFloat(),
                        onValueChange = { onSimulationChange(clampedRem, it.roundToInt().toDouble()) },
                        valueRange = 0f..40f,
                        steps = 39,
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.accent,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.height(28.dp)
                    )

                    Text(
                        text = if (remMax >= 0.5) {
                            String.format(
                                Locale.US,
                                "Pub %.1f + Rem %.1f + End-Sem %d = %.1f / 100",
                                subject.totalScored,
                                clampedRem,
                                clampedEndSem.roundToInt(),
                                projectedPct
                            )
                        } else {
                            String.format(
                                Locale.US,
                                "Internal %.1f + End-Sem %d = %.1f / 100",
                                subject.totalScored,
                                clampedEndSem.roundToInt(),
                                projectedPct
                            )
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.accent
                    )
                }
            }
        }
    }
}

private data class TargetGradeBenchmark(
    val letter: String,
    val minPct: Int
)

private val TARGET_GRADE_OPTIONS = listOf(
    TargetGradeBenchmark("O", 91),
    TargetGradeBenchmark("A+", 81),
    TargetGradeBenchmark("A", 71),
    TargetGradeBenchmark("B+", 61)
)

@Composable
private fun TargetGradeSgpaSimulatorCard(
    marks: List<SubjectMarks>,
    baseSgpa: Double,
    onApplyToAllCourses: (expectedRemainingPct: Float) -> Unit
) {
    val tokens = LocalSrmTokens.current
    var selectedTarget by remember { mutableStateOf("A+") }
    var expectedRemainingPct by remember { mutableFloatStateOf(81f) }

    val ratio = (expectedRemainingPct / 100.0).coerceIn(0.5, 1.0)
    val projectedMap = remember(marks, expectedRemainingPct) {
        marks.filterNot { SrmCalculators.isHundredPercentInternal(it) }
            .associate { subject ->
                val remMax = SrmCalculators.remainingInternalMax(subject)
                subject.courseCode to CourseMarkSimulation(
                    remainingInternal = remMax * ratio,
                    endSem = 40.0 * ratio
                )
            }
    }
    val projectedSgpa = remember(marks, projectedMap) {
        SrmCalculators.estimateSgpa(marks, projectedMap)
    }
    val selectedMinPct = TARGET_GRADE_OPTIONS.firstOrNull { it.letter == selectedTarget }?.minPct ?: 81
    val onTrackCount = remember(marks, projectedMap, selectedMinPct) {
        marks.count { subject ->
            SrmCalculators.simulatedCoursePercentage(subject, projectedMap[subject.courseCode]) >= selectedMinPct
        }
    }
    val sgpaDelta = projectedSgpa - baseSgpa

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(18.dp),
        hasAmbientGlow = true,
        glowOffsetFactor = Offset(0.85f, 0.15f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Target Grade & SGPA Simulator",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "$onTrackCount / ${marks.size} courses meet $selectedTarget (${selectedMinPct}%+)",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format(Locale.US, "%.2f", projectedSgpa),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.accent
                    )
                    Text(
                        text = String.format(Locale.US, "%+.2f vs Pace", sgpaDelta),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textMuted
                    )
                }
            }

            // O / A+ / A / B+ target pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TARGET_GRADE_OPTIONS.forEach { option ->
                    val isSelected = option.letter == selectedTarget
                    Surface(
                        onClick = {
                            selectedTarget = option.letter
                            expectedRemainingPct = option.minPct.toFloat().coerceIn(50f, 100f)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        color = if (isSelected) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) tokens.activePillBg else tokens.subtleBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.letter,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                ),
                                color = if (isSelected) tokens.activePillFg else tokens.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Expected remaining internals slider (50% - 100%)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Expected Remaining Internals & End-Sem",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                    Text(
                        text = "${expectedRemainingPct.roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.accent
                    )
                }
                Slider(
                    value = expectedRemainingPct,
                    onValueChange = { expectedRemainingPct = it.roundToInt().toFloat().coerceIn(50f, 100f) },
                    valueRange = 50f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = tokens.accent,
                        activeTrackColor = tokens.accent,
                        inactiveTrackColor = tokens.inactivePillBg
                    ),
                    modifier = Modifier.height(30.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("50%", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
                    Text("75%", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
                    Text("100%", style = MaterialTheme.typography.labelMedium, color = tokens.textMuted)
                }
            }

            OutlinedButton(
                onClick = { onApplyToAllCourses(expectedRemainingPct) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, tokens.cardBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = tokens.inactivePillBg,
                    contentColor = tokens.textPrimary
                )
            ) {
                Text(
                    text = "Apply ${expectedRemainingPct.roundToInt()}% Projection to All Courses",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}
