/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.domain.SrmGrade
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.SlateTopBarTitle
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.viewmodel.AcademiaUiState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class SlatePlannerMode {
    PACE,
    CUSTOM,
    CEILING
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarksScreen(
    uiState: AcademiaUiState,
    @Suppress("UNUSED_PARAMETER") onToggleSimulator: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onUpdateSimulatedMark: (courseCode: String, remainingInternal: Double, endSem: Double) -> Unit,
    @Suppress("UNUSED_PARAMETER") onResetSimulation: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefsManager = remember(context) { PreferencesManager(context) }

    val deduplicatedMarks = remember(uiState.snapshot.marks) {
        SrmCalculators.deduplicateMarks(uiState.snapshot.marks)
    }
    var isPlannerOpen by remember { mutableStateOf(false) }

    var plannerMode by remember { mutableStateOf(SlatePlannerMode.PACE) }
    var customSubjects by remember { mutableStateOf<List<SubjectMarks>>(emptyList()) }
    var customGrades by remember(deduplicatedMarks) {
        mutableStateOf(
            deduplicatedMarks
                .filter { SrmCalculators.effectiveCredits(it) > 0.0 }
                .associate { it.courseCode to SrmCalculators.paceGrade(it) }
        )
    }
    var targetCgpaStep by remember { mutableDoubleStateOf(9.00) }
    var targetNote by remember { mutableStateOf<String?>(null) }
    var showPriorInline by remember { mutableStateOf(false) }
    var showAddWhatIfDialog by remember { mutableStateOf(false) }

    val savedPrevCgpa by prefsManager.previousCgpaFlow.collectAsState(initial = null)
    val savedPrevCredits by prefsManager.completedCreditsFlow.collectAsState(initial = null)

    if (!isPlannerOpen) {
        val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
        val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current
        val creditCourses = remember(deduplicatedMarks) {
            deduplicatedMarks.filter { SrmCalculators.effectiveCredits(it) > 0.0 }
        }
        val totalCredits = creditCourses.sumOf { SrmCalculators.effectiveCredits(it) }
        val overallInternalsPct = SrmCalculators.overallPublishedMarksPercentage(deduplicatedMarks)
        val currentPaceSgpa = SrmCalculators.currentPaceSgpa(deduplicatedMarks)
        val projectedTrendSgpa = SrmCalculators.projectedTrendSgpa(deduplicatedMarks)
        val maxAchievableSgpa = SrmCalculators.maxAchievableSgpa(deduplicatedMarks)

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
                    title = "Marks & Internals",
                    subtitle = "${creditCourses.size} credit courses · ${formatCr(totalCredits)} credits",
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

            // 1. Compact Color-Blocked Bento Hero Card
            item {
                com.srm.academia.ui.components.BentoTile(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = tokens.bentoPrimaryContainer,
                    contentColor = tokens.onBentoPrimary,
                    borderColor = tokens.bentoPrimaryBorder,
                    cornerRadius = layout.cardRadius,
                    contentPadding = PaddingValues(layout.cardPadding)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "Projected SGPA",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.onBentoPrimary.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2f", projectedTrendSgpa),
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 32.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tokens.onBentoPrimary
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(
                                        text = "Pace ${String.format(Locale.US, "%.2f", currentPaceSgpa)}",
                                        tone = PillTone.ACCENT
                                    )
                                    StatusPill(
                                        text = "Max ${String.format(Locale.US, "%.2f", maxAchievableSgpa)}",
                                        tone = PillTone.SAFE
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(
                                        text = "${String.format(Locale.US, "%.1f%%", overallInternalsPct)} Int",
                                        tone = PillTone.SAFE
                                    )
                                    StatusPill(
                                        text = "${formatCr(totalCredits)} Cr",
                                        tone = PillTone.NEUTRAL
                                    )
                                }
                            }
                        }

                        val progressFrac = (overallInternalsPct / 100.0).toFloat().coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(tokens.onBentoPrimary.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFrac.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(tokens.accent)
                            )
                        }

                        Button(
                            onClick = {
                                SlateHaptics.tick(view)
                                isPlannerOpen = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Text(
                                text = "Open Grade & CGPA Planner →",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            if (deduplicatedMarks.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No internal marks published yet.",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Sync your account or use Grade & CGPA Planner for target estimates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(deduplicatedMarks, key = { it.courseCode }) { subject ->
                    SlateSignatureSubjectCard(subject = subject)
                }
            }

            item {
                SlateDisclaimerCaption(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                )
            }
        }
    } else {
        // Dedicated Slate Grade & CGPA Planner Screen
        val allCourses = remember(deduplicatedMarks, customSubjects) {
            deduplicatedMarks + customSubjects
        }
        val creditCourses = remember(allCourses) {
            allCourses.filter { SrmCalculators.effectiveCredits(it) > 0.0 }
        }
        val zeroCreditCourses = remember(allCourses) {
            allCourses.filter { SrmCalculators.isZeroCreditCourse(it) }
        }
        val totalCalcCredits = creditCourses.sumOf { SrmCalculators.effectiveCredits(it) }
        val activeRegulation = remember(allCourses) { SrmCalculators.detectRegulation(allCourses) }

        val paceMap = remember(creditCourses) {
            creditCourses.associate { it.courseCode to SrmCalculators.paceGrade(it) }
        }
        val ceilingMap = remember(creditCourses, activeRegulation) {
            creditCourses.associate { it.courseCode to SrmCalculators.bestCaseGrade(it, activeRegulation) }
        }
        val activeMap = when (plannerMode) {
            SlatePlannerMode.PACE -> paceMap
            SlatePlannerMode.CEILING -> ceilingMap
            SlatePlannerMode.CUSTOM -> creditCourses.associate {
                it.courseCode to (customGrades[it.courseCode] ?: paceMap[it.courseCode] ?: SrmGrade("B+", 7))
            }
        }

        val paceSgpa = SrmCalculators.estimateSgpaFromGrades(creditCourses, paceMap)
        val activeSgpa = SrmCalculators.estimateSgpaFromGrades(creditCourses, activeMap)

        var prevCgpaDraft by remember(savedPrevCgpa) {
            mutableStateOf(savedPrevCgpa?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
        }
        var prevCreditsDraft by remember(savedPrevCredits) {
            mutableStateOf(savedPrevCredits?.let { formatCr(it) }.orEmpty())
        }
        val priorCgpaVal = prevCgpaDraft.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
        val priorCreditsVal = prevCreditsDraft.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0

        val paceCgpa = SrmCalculators.calculateProjectedCgpa(priorCgpaVal, priorCreditsVal, paceSgpa, totalCalcCredits)
        val projectedCgpa = SrmCalculators.calculateProjectedCgpa(priorCgpaVal, priorCreditsVal, activeSgpa, totalCalcCredits)
        val deltaVsPace = projectedCgpa - paceCgpa
        val plannerLayout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
        val plannerDockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current

        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = plannerLayout.screenHorizontalPadding,
                end = plannerLayout.screenHorizontalPadding,
                top = 8.dp,
                bottom = plannerDockClearance
            ),
            verticalArrangement = Arrangement.spacedBy(plannerLayout.sectionGap)
        ) {
            // Top Bar with Back Button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircleGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Marks",
                        onClick = {
                            SlateHaptics.tick(view)
                            isPlannerOpen = false
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GRADE LAB",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = KospixDisplayFontFamily,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = 0.8.sp
                            ),
                            color = tokens.accent,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        SlateTopBarTitle(
                            title = "Grade & CGPA Planner",
                            color = tokens.textPrimary,
                            maxFontSp = 19f,
                            minFontSp = 13f
                        )
                        Text(
                            text = "${creditCourses.size} credit courses · ${formatCr(totalCalcCredits)} Cr",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tokens.inactivePillBg,
                        border = BorderStroke(1.dp, tokens.subtleBorder)
                    ) {
                        Text(
                            text = activeRegulation.badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Top 2-Up KPI Bento Tiles + Compact Solver Bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(plannerLayout.itemGap)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(plannerLayout.itemGap)
                    ) {
                        com.srm.academia.ui.components.BentoTile(
                            modifier = Modifier.weight(1f),
                            containerColor = tokens.bentoInfoContainer,
                            contentColor = tokens.onBentoInfo,
                            borderColor = tokens.bentoInfoBorder,
                            cornerRadius = plannerLayout.bentoSmallRadius,
                            contentPadding = PaddingValues(plannerLayout.bentoTilePadding)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Projected SGPA",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.onBentoInfo.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2f", activeSgpa),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 28.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tokens.onBentoInfo
                                )
                            }
                        }

                        com.srm.academia.ui.components.BentoTile(
                            modifier = Modifier.weight(1f),
                            containerColor = tokens.bentoPrimaryContainer,
                            contentColor = tokens.onBentoPrimary,
                            borderColor = tokens.bentoPrimaryBorder,
                            cornerRadius = plannerLayout.bentoSmallRadius,
                            contentPadding = PaddingValues(plannerLayout.bentoTilePadding)
                        ) {
                            val deltaLabel = when {
                                abs(deltaVsPace) < 0.005 -> "At pace"
                                deltaVsPace > 0 -> "+${String.format(Locale.US, "%.2f", deltaVsPace)} pace"
                                else -> "${String.format(Locale.US, "%.2f", deltaVsPace)} pace"
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Projected CGPA",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = tokens.onBentoPrimary.copy(alpha = 0.72f),
                                        maxLines = 1
                                    )
                                    StatusPill(
                                        text = deltaLabel,
                                        tone = when {
                                            deltaVsPace > 0.005 -> PillTone.SAFE
                                            deltaVsPace < -0.005 -> PillTone.BORDERLINE
                                            else -> PillTone.NEUTRAL
                                        }
                                    )
                                }
                                Text(
                                    text = String.format(Locale.US, "%.2f", projectedCgpa),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = FontFamily.Default,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 28.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tokens.onBentoPrimary
                                )
                            }
                        }
                    }

                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Integrated Target CGPA Stepper + Solve
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(plannerLayout.chipRadius))
                                    .background(tokens.listPillSurface)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(tokens.inactivePillBg)
                                            .clickable {
                                                SlateHaptics.tick(view)
                                                targetCgpaStep = (targetCgpaStep - 0.25).coerceIn(5.0, 10.0)
                                                targetNote = null
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease Target", tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        text = "Target: ${String.format(Locale.US, "%.2f", targetCgpaStep)}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = tokens.textPrimary
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(tokens.inactivePillBg)
                                            .clickable {
                                                SlateHaptics.tick(view)
                                                targetCgpaStep = (targetCgpaStep + 0.25).coerceIn(5.0, 10.0)
                                                targetNote = null
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase Target", tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }

                                Surface(
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        val reqSgpa = if (priorCreditsVal > 0.0 && totalCalcCredits > 0.0) {
                                            ((targetCgpaStep * (priorCreditsVal + totalCalcCredits)) - (priorCgpaVal * priorCreditsVal)) / totalCalcCredits
                                        } else {
                                            targetCgpaStep
                                        }
                                        val (solved, reachable) = SrmCalculators.solveTargetGrades(
                                            marks = creditCourses,
                                            targetSgpa = reqSgpa,
                                            regulation = activeRegulation
                                        )
                                        customGrades = solved
                                        plannerMode = SlatePlannerMode.CUSTOM
                                        targetNote = if (reachable) {
                                            "Assigned minimum grades to hit ${String.format(Locale.US, "%.2f", targetCgpaStep)} CGPA."
                                        } else {
                                            val ceilCgpa = SrmCalculators.calculateProjectedCgpa(
                                                priorCgpaVal,
                                                priorCreditsVal,
                                                SrmCalculators.estimateSgpaFromGrades(creditCourses, ceilingMap),
                                                totalCalcCredits
                                            )
                                            "Max ceiling is ${String.format(Locale.US, "%.2f", ceilCgpa)} CGPA based on current internals."
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = tokens.accent
                                ) {
                                    Text(
                                        text = "Solve",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.onAccent,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                                    )
                                }
                            }

                            if (!targetNote.isNullOrBlank()) {
                                Text(
                                    text = targetNote!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accent
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SlateFilterChip(
                                    label = "Current Pace",
                                    selected = plannerMode == SlatePlannerMode.PACE,
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        plannerMode = SlatePlannerMode.PACE
                                        targetNote = null
                                    }
                                )
                                SlateFilterChip(
                                    label = "Max Ceiling",
                                    selected = plannerMode == SlatePlannerMode.CEILING,
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        plannerMode = SlatePlannerMode.CEILING
                                        targetNote = null
                                    }
                                )
                                SlateFilterChip(
                                    label = "Prior Semesters",
                                    selected = showPriorInline || priorCreditsVal > 0.0,
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        showPriorInline = !showPriorInline
                                    }
                                )
                            }

                            if (showPriorInline) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = prevCgpaDraft,
                                        onValueChange = {
                                            prevCgpaDraft = it
                                            scope.launch {
                                                prefsManager.setPriorAcademicStats(
                                                    it.toDoubleOrNull(),
                                                    prevCreditsDraft.toDoubleOrNull()
                                                )
                                            }
                                        },
                                        label = { Text("Previous CGPA") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = prevCreditsDraft,
                                        onValueChange = {
                                            prevCreditsDraft = it
                                            scope.launch {
                                                prefsManager.setPriorAcademicStats(
                                                    prevCgpaDraft.toDoubleOrNull(),
                                                    it.toDoubleOrNull()
                                                )
                                            }
                                        },
                                        label = { Text("Completed Credits") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Per-Course Grade Pill Cards (Credit-bearing courses only)
            items(creditCourses, key = { it.courseCode }) { subject ->
                val chosenGrade = activeMap[subject.courseCode] ?: SrmCalculators.paceGrade(subject)
                val status = SrmCalculators.plannerStatusInfo(subject, chosenGrade, activeRegulation)
                val insightLine = SrmCalculators.courseGradeInsight(subject, chosenGrade, activeRegulation)
                val internalPct = if (subject.totalMax > 0.0) {
                    SrmCalculators.marksPercentage(subject.totalScored, subject.totalMax).roundToInt()
                } else {
                    85
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = subject.courseTitle.toSlateTitleCase(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = tokens.inactivePillBg,
                                    border = BorderStroke(1.dp, tokens.subtleBorder)
                                ) {
                                    Text(
                                        text = "${formatCr(SrmCalculators.effectiveCredits(subject))} Cr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textSecondary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(
                                text = status.label,
                                tone = when {
                                    status.isSecured -> PillTone.SAFE
                                    status.isCapped -> PillTone.BORDERLINE
                                    status.needsClimb -> PillTone.LOW
                                    else -> PillTone.ACCENT
                                }
                            )
                        }

                        Text(
                            text = when {
                                SrmCalculators.isFinalizedCourse(subject) ->
                                    "Final: ${formatScore(subject.totalScored)} / ${formatScore(subject.totalMax)} ($internalPct%)"
                                subject.totalMax > 0.0 ->
                                    "Internals: ${formatScore(subject.totalScored)} / ${formatScore(subject.totalMax)} ($internalPct%) · $insightLine"
                                else ->
                                    "What-if course · Choose target grade"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )

                        // 6 Tactile Grade Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SrmCalculators.SELECTABLE_GRADES.forEach { grade ->
                                val selected = chosenGrade.letter == grade.letter
                                Surface(
                                    onClick = {
                                        SlateHaptics.tick(view)
                                        customGrades = activeMap + (subject.courseCode to grade)
                                        plannerMode = SlatePlannerMode.CUSTOM
                                        targetNote = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) tokens.accent else tokens.inactivePillBg,
                                    border = BorderStroke(1.dp, if (selected) tokens.accent else tokens.cardBorder)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = grade.letter,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (selected) tokens.onAccent else tokens.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Non-Credit (0.0 Cr) Courses Footer Card
            if (zeroCreditCourses.isNotEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Non-Credit Courses (Excluded from CGPA)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textMuted
                            )
                            zeroCreditCourses.forEach { course ->
                                val pct = SrmCalculators.marksPercentage(course.totalScored, course.totalMax)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = course.courseTitle.toSlateTitleCase(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "0 Cr · Excluded (${String.format(Locale.US, "%.1f%%", pct)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Subtle + Add What-If Course button
            item {
                TextButton(
                    onClick = {
                        SlateHaptics.tick(view)
                        showAddWhatIfDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add What-If Course", color = tokens.accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (showAddWhatIfDialog) {
            var subName by remember { mutableStateOf("") }
            var subCredits by remember { mutableStateOf("3") }
            var subPct by remember { mutableStateOf("85") }
            Dialog(onDismissRequest = { showAddWhatIfDialog = false }) {
                OpaqueDialogContainer(onDismiss = { showAddWhatIfDialog = false }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Add What-If Course",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        OutlinedTextField(
                            value = subName,
                            onValueChange = { subName = it },
                            label = { Text("Course Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = subCredits,
                                onValueChange = { subCredits = it },
                                label = { Text("Credits") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = subPct,
                                onValueChange = { subPct = it },
                                label = { Text("Internal %") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { showAddWhatIfDialog = false }) {
                                Text("Cancel", color = tokens.textSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val cleanTitle = subName.trim().ifBlank { "Custom Course ${customSubjects.size + 1}" }
                                    val cr = subCredits.toDoubleOrNull()?.coerceIn(1.0, 10.0) ?: 3.0
                                    val pct = subPct.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 85.0
                                    customSubjects = customSubjects + SubjectMarks(
                                        courseCode = "WHATIF_${customSubjects.size + 1}",
                                        courseTitle = cleanTitle,
                                        courseType = "What-If",
                                        credits = cr,
                                        components = listOf(MarkComponent("Internals", pct * 0.6, 60.0))
                                    )
                                    showAddWhatIfDialog = false
                                }
                            ) {
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlateSignatureSubjectCard(subject: SubjectMarks) {
    val tokens = LocalSrmTokens.current
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val isZeroCredit = SrmCalculators.isZeroCreditCourse(subject)
    val isFinalized = SrmCalculators.isFinalizedCourse(subject)
    val effCredits = SrmCalculators.effectiveCredits(subject)
    val pct = SrmCalculators.marksPercentage(subject.totalScored, subject.totalMax)
    val pctRounded = pct.roundToInt()
    val grade = SrmCalculators.percentageToGrade(pct)
    var showTargets by remember(subject.courseCode) { mutableStateOf(false) }
    var projectionMode by remember(subject.courseCode) {
        mutableStateOf(com.srm.academia.domain.InternalProjectionMode.CURRENT_PACE)
    }

    val ringColor = when {
        pct >= 75.0 -> SemanticColors.SafeGreen
        pct >= 56.0 -> SemanticColors.BorderlineAmber
        else -> SemanticColors.LowRed
    }
    val pillTone = when {
        isZeroCredit -> PillTone.NEUTRAL
        grade.points >= 9 -> PillTone.SAFE
        grade.points >= 6 -> PillTone.BORDERLINE
        else -> PillTone.LOW
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top Section: Circular Ring | Title + Code + Credits + Faculty | Grade Pill + Raw Score
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = tokens.inactivePillBg
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 3.5.dp.toPx()
                        val d = size.minDimension - stroke
                        val topLeft = Offset(stroke / 2f, stroke / 2f)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(d, d),
                            style = Stroke(width = stroke)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (pct / 100.0).toFloat().coerceIn(0f, 1f) * 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(d, d),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = "$pctRounded%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = tokens.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subject.courseTitle.toSlateTitleCase(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subMeta = if (isZeroCredit) {
                        "${subject.courseCode} · 0.0 Cr · Non-Credit"
                    } else {
                        "${subject.courseCode} · ${String.format(Locale.US, "%.1f", effCredits)} Cr · ${subject.courseType.ifBlank { "Theory" }}"
                    }
                    Text(
                        text = subMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                    if (subject.facultyName.isNotBlank()) {
                        Text(
                            text = subject.facultyName,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val statusLabel = if (isZeroCredit) {
                        "Audit · ${String.format(Locale.US, "%.1f%%", pct)}"
                    } else {
                        "${grade.letter} (${grade.points})"
                    }
                    StatusPill(text = statusLabel, tone = pillTone)
                    val scoreReadout = when {
                        isFinalized && isZeroCredit ->
                            "Final · ${formatScore(subject.totalScored)} / ${formatScore(subject.totalMax)} · Non-Credit"
                        isFinalized ->
                            "Final · ${formatScore(subject.totalScored)} / ${formatScore(subject.totalMax)}"
                        else ->
                            "${formatScore(subject.totalScored)} / ${formatScore(subject.totalMax)}"
                    }
                    Text(
                        text = scoreReadout,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.textMuted
                    )
                }
            }

            // Bottom Test Breakdown Boxes (3-Column Rounded Sub-Cards)
            val boxes: List<Pair<String, String>> = when {
                isFinalized -> {
                    val label = if (isZeroCredit) "Final · Non-Credit" else "Final"
                    listOf(label to "${formatScore(subject.totalScored)} / ${formatScore(subject.totalMax)}")
                }
                subject.components.isEmpty() -> listOf(
                    "Pending" to "— / —"
                )
                else -> subject.components
                    .distinctBy { comp ->
                        val normName = comp.name.replace('\u00A0', ' ').trim().replace(Regex("\\s+"), " ").uppercase()
                        "$normName|${formatScore(comp.scored)}|${formatScore(comp.maxMarks)}"
                    }
                    .map { c ->
                    c.name to "${formatScore(c.scored)}/${formatScore(c.maxMarks)}"
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                boxes.chunked(3).forEach { rowBoxes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowBoxes.forEach { (label, scoreText) ->
                            val isPending = label.contains("Pending", ignoreCase = true)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.listPillSurface)
                                    .border(1.dp, tokens.subtleBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = scoreText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (isPending) tokens.textMuted else tokens.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            val regulation = remember(subject) { SrmCalculators.detectRegulation(listOf(subject)) }
            val gradingConfig = remember(subject, regulation) {
                SrmCalculators.courseGradingConfig(subject, regulation)
            }
            val isLabOnly = SrmCalculators.isHundredPercentInternal(subject) ||
                gradingConfig.externalWeight <= java.math.BigDecimal.ZERO ||
                isFinalized

            when {
                isZeroCredit -> {
                    Text(
                        text = "Non-credit audit course — excluded from SGPA",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
                isLabOnly -> {
                    Text(
                        text = "100% internal / finalized — no End-Sem exam",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
                else -> {
                    val effectiveInternal = remember(subject, gradingConfig, projectionMode) {
                        SrmCalculators.resolveEffectiveInternal(
                            publishedScored = java.math.BigDecimal.valueOf(subject.totalScored),
                            publishedMax = java.math.BigDecimal.valueOf(subject.totalMax),
                            internalWeight = gradingConfig.internalWeight,
                            projectionMode = projectionMode
                        )
                    }
                    val targetGrades = remember {
                        listOf(
                            SrmGrade("O", 10),
                            SrmGrade("A+", 9),
                            SrmGrade("A", 8),
                            SrmGrade("B+", 7)
                        )
                    }
                    val targetResults = remember(effectiveInternal, gradingConfig) {
                        targetGrades.map { g ->
                            SrmCalculators.computeEndSemTarget(effectiveInternal, g, gradingConfig)
                        }
                    }

                    Surface(
                        onClick = { showTargets = !showTargets },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(layout.chipRadius),
                        color = tokens.inactivePillBg,
                        border = BorderStroke(1.dp, tokens.subtleBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "End-Sem Targets",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (showTargets) "Hide ▴" else "Tap to check ▾",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.accent
                            )
                        }
                    }

                    if (showTargets) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(layout.bentoSmallRadius))
                                .background(tokens.listPillSurface)
                                .border(1.dp, tokens.subtleBorder, RoundedCornerShape(layout.bentoSmallRadius))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isPace = projectionMode == com.srm.academia.domain.InternalProjectionMode.CURRENT_PACE
                                SlateFilterChip(
                                    label = "Current Pace",
                                    selected = isPace,
                                    onClick = {
                                        projectionMode = com.srm.academia.domain.InternalProjectionMode.CURRENT_PACE
                                    }
                                )
                                SlateFilterChip(
                                    label = "Optimistic",
                                    selected = !isPace,
                                    onClick = {
                                        projectionMode = com.srm.academia.domain.InternalProjectionMode.OPTIMISTIC
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                targetResults.forEach { res ->
                                    val valueText = when (res.status) {
                                        com.srm.academia.domain.TargetStatus.GUARANTEED_AT_PASS_FLOOR -> "≥45%"
                                        com.srm.academia.domain.TargetStatus.ACHIEVABLE -> {
                                            val rawMax = gradingConfig.rawEndSemMax.toInt()
                                            if (rawMax == 100) "${res.requiredIntEndSem}%" else "${res.requiredIntEndSem}/$rawMax"
                                        }
                                        com.srm.academia.domain.TargetStatus.IMPOSSIBLE -> "Capped"
                                        com.srm.academia.domain.TargetStatus.NOT_APPLICABLE -> "N/A"
                                    }
                                    val valueColor = when (res.status) {
                                        com.srm.academia.domain.TargetStatus.GUARANTEED_AT_PASS_FLOOR -> SemanticColors.SafeGreenText
                                        com.srm.academia.domain.TargetStatus.ACHIEVABLE -> tokens.textPrimary
                                        com.srm.academia.domain.TargetStatus.IMPOSSIBLE -> tokens.textMuted
                                        com.srm.academia.domain.TargetStatus.NOT_APPLICABLE -> tokens.textMuted
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.cardSurface)
                                            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(10.dp))
                                            .padding(vertical = 7.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = res.targetGrade.letter,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = tokens.accent
                                        )
                                        Text(
                                            text = valueText,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = valueColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            val intMaxInt = gradingConfig.internalWeight.toInt()
                            val intProjStr = formatScore(effectiveInternal.toDouble())
                            val maxPossibleStr = formatScore((effectiveInternal + gradingConfig.externalWeight).toDouble())
                            Text(
                                text = "Est. internal: $intProjStr/$intMaxInt · Max total: $maxPossibleStr/100",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlateFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) tokens.accent else tokens.inactivePillBg,
        border = BorderStroke(1.dp, if (selected) tokens.accent else tokens.cardBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) tokens.onAccent else tokens.textPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun formatScore(value: Double): String {
    val rounded2 = (value * 100.0).roundToInt() / 100.0
    return if (rounded2 % 1.0 == 0.0) {
        rounded2.toInt().toString()
    } else if ((rounded2 * 10.0) % 1.0 == 0.0) {
        String.format(Locale.US, "%.1f", rounded2)
    } else {
        String.format(Locale.US, "%.2f", rounded2)
    }
}

private fun formatCr(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun String.toSlateTitleCase(): String {
    val trimmed = trim()
    if (trimmed.isEmpty()) return trimmed
    if (trimmed.any { it.isLowerCase() }) return trimmed
    val minorWords = setOf("and", "of", "for", "in", "to", "the", "with", "on", "at", "by")
    val upperKeep = setOf("I", "II", "III", "IV", "AI", "ML", "DL", "DS", "IOT", "EEE", "ECE", "CSE", "IT", "UHV", "CAD", "CAM")
    return trimmed.split(Regex("\\s+")).mapIndexed { index, raw ->
        val clean = raw.trim()
        val upper = clean.uppercase(Locale.US)
        when {
            upper in upperKeep -> upper
            index > 0 && clean.lowercase(Locale.US) in minorWords -> clean.lowercase(Locale.US)
            else -> clean.lowercase(Locale.US).replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
            }
        }
    }.joinToString(" ")
}
