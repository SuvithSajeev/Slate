/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.srm.academia.widgets.SlateWidgetUpdater
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.domain.AttendanceTier
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.domain.TimetableCourseResolver
import com.srm.academia.data.calendar.CalendarMarkerEngine
import com.srm.academia.data.calendar.GoogleCalendarBridge
import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.DayOrderHeatmap
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.GlassHairlineDivider
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.components.bouncyPress
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.viewmodel.AcademiaUiState
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.ui.viewmodel.MoneyUiState
import com.srm.academia.ui.viewmodel.TasksUiState
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PlannerScreen(
    uiState: AcademiaUiState,
    tasksState: TasksUiState = TasksUiState(),
    moneyState: MoneyUiState = MoneyUiState(),
    onSetSkipDays: (Int) -> Unit,
    onApplyTargetSgpa: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onToggleTaskComplete: (String) -> Unit = {},
    onOpenNewTaskForDate: (Long) -> Unit = {},
    onMarkBillPaid: (String) -> Unit = {},
    onImportCalendarEventToTask: (SyncedCalendarEvent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val snapshot = uiState.snapshot
    var hasCalendarPermission by remember {
        mutableStateOf(GoogleCalendarBridge.hasReadPermission(context))
    }
    var monthCalendarEvents by remember { mutableStateOf<List<SyncedCalendarEvent>>(emptyList()) }
    var importedEventIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var calendarRefreshTick by remember { mutableIntStateOf(0) }
    var quickEventDate by remember { mutableStateOf<LocalDate?>(null) }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.READ_CALENDAR] == true ||
            GoogleCalendarBridge.hasReadPermission(context)
        hasCalendarPermission = granted
        calendarRefreshTick++
        if (granted) {
            SlateWidgetUpdater.updateAll(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCalendarPermission = GoogleCalendarBridge.hasReadPermission(context)
                calendarRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeCalYear = snapshot.calendarDays.firstOrNull()?.year ?: LocalDate.now().year
    val activeCalMonth = snapshot.calendarDays.firstOrNull()?.month ?: LocalDate.now().monthValue

    LaunchedEffect(activeCalYear, activeCalMonth, hasCalendarPermission, calendarRefreshTick) {
        if (hasCalendarPermission) {
            monthCalendarEvents = GoogleCalendarBridge.queryMonthEvents(context, activeCalYear, activeCalMonth)
            SlateWidgetUpdater.updateAll(context)
        } else {
            monthCalendarEvents = emptyList()
        }
    }
    val firstName = snapshot.profile.name.substringBefore(" ").ifBlank { "Student" }
    val skipDays = uiState.simulatedSkipDays

    // Assume ~1 class hour per subject every 2 instructional days for holistic what-if projection
    val extraHoursPerSubject = skipDays
    val projectedOverall = SrmCalculators.overallAttendancePercentage(
        subjects = snapshot.attendance,
        extraSkippedPerSubject = extraHoursPerSubject
    )
    val affectedLowSubjects = snapshot.attendance.count {
        SrmCalculators.evaluateSubject(it, extraSkipped = extraHoursPerSubject).tier == AttendanceTier.LOW
    }

    val nextHoliday = snapshot.calendarDays.firstOrNull { it.isHoliday }
    val maxSafeSkipAll = snapshot.attendance.minOfOrNull {
        SrmCalculators.safeBunkMargin(it.presentHours, it.conductedHours)
    } ?: 0

    var selectedDay by remember(snapshot.calendarDays) {
        mutableStateOf(snapshot.calendarDays.firstOrNull { it.isToday } ?: snapshot.calendarDays.firstOrNull())
    }
    var activeChipLabel by remember { mutableStateOf("Skip Tomorrow") }
    val resolvedTimetable = remember(snapshot.timetable, snapshot.attendance, snapshot.marks) {
        TimetableCourseResolver.resolveSlotsForDisplay(
            timetable = snapshot.timetable,
            attendance = snapshot.attendance,
            marks = snapshot.marks
        )
    }

    val daysLeft = (snapshot.timeline.totalInstructionalDays - snapshot.timeline.completedInstructionalDays)
        .coerceAtLeast(0)

    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current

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
        // Header row
        item {
            SlateScreenHeader(
                title = "Planner & Simulator",
                subtitle = "${snapshot.calendarDays.count { !it.isWeekend && !it.isHoliday && it.dayOrder != null }} active days",
                themePreset = uiState.themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Sync,
                    primaryContentDescription = "Sync Planner",
                    onPrimaryClick = onOpenSync,
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // Interactive Quick-Action Bento Card
        item {
            com.srm.academia.ui.components.BentoTile(
                modifier = Modifier.fillMaxWidth(),
                containerColor = tokens.bentoInfoContainer,
                contentColor = tokens.onBentoInfo,
                borderColor = tokens.bentoInfoBorder,
                cornerRadius = layout.cardRadius,
                contentPadding = PaddingValues(layout.cardPadding)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hi $firstName,",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.onBentoInfo.copy(alpha = 0.72f)
                        )
                        if (skipDays > 0) {
                            Surface(
                                onClick = {
                                    SlateHaptics.tick(view)
                                    onSetSkipDays(0)
                                },
                                shape = RoundedCornerShape(50),
                                color = tokens.inactivePillBg,
                                border = BorderStroke(1.dp, tokens.cardBorder)
                            ) {
                                Text(
                                    text = "Reset (${skipDays}d)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Plan your attendance?",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = KospixDisplayFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.onBentoInfo
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Horizontal scrollable quick-action chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlannerChip(
                            label = "Skip Tomorrow",
                            icon = Icons.Rounded.EventBusy,
                            selected = activeChipLabel == "Skip Tomorrow" && skipDays == 1,
                            onClick = {
                                SlateHaptics.tick(view)
                                activeChipLabel = "Skip Tomorrow"
                                onSetSkipDays(1)
                            }
                        )
                        PlannerChip(
                            label = if (nextHoliday != null) "Next Holiday: ${nextHoliday.monthLabel} ${nextHoliday.dayOfMonth}" else "Next Holiday",
                            icon = Icons.Rounded.Weekend,
                            selected = activeChipLabel == "Next Holiday",
                            onClick = {
                                SlateHaptics.tick(view)
                                activeChipLabel = "Next Holiday"
                                if (nextHoliday != null) selectedDay = nextHoliday
                            }
                        )
                        PlannerChip(
                            label = "Max Safe Bunks ($maxSafeSkipAll)",
                            icon = Icons.Rounded.Bolt,
                            selected = activeChipLabel == "Max Safe Bunks",
                            onClick = {
                                SlateHaptics.tick(view)
                                activeChipLabel = "Max Safe Bunks"
                                onSetSkipDays(maxSafeSkipAll.coerceIn(0, 15))
                            }
                        )
                        PlannerChip(
                            label = "Target 9.0 SGPA",
                            icon = Icons.Rounded.School,
                            selected = activeChipLabel == "Target 9.0 SGPA",
                            onClick = {
                                SlateHaptics.tick(view)
                                activeChipLabel = "Target 9.0 SGPA"
                                onApplyTargetSgpa()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Pill bar with interactive day-skipping slider + circular accent action button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(tokens.onBentoInfo.copy(alpha = 0.06f))
                            .border(1.dp, tokens.bentoInfoBorder, RoundedCornerShape(24.dp))
                            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Simulate skipping $skipDays day(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textSecondary
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", projectedOverall),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (projectedOverall >= 75.0) tokens.textPrimary else Color(0xFFF87171)
                                )
                            }
                            Slider(
                                value = skipDays.toFloat(),
                                onValueChange = { onSetSkipDays(it.roundToInt()) },
                                valueRange = 0f..15f,
                                steps = 14,
                                colors = SliderDefaults.colors(
                                    thumbColor = tokens.accent,
                                    activeTrackColor = tokens.accent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.height(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        CircleGlassIconButton(
                            icon = Icons.Rounded.AutoAwesome,
                            contentDescription = "Max safe bunks",
                            onClick = { onSetSkipDays(maxSafeSkipAll.coerceIn(0, 15)) },
                            size = 42.dp,
                            highlighted = true
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = if (affectedLowSubjects == 0) {
                                "All subjects >= 75%"
                            } else {
                                "$affectedLowSubjects subject(s) < 75%"
                            },
                            tone = if (affectedLowSubjects == 0) PillTone.SAFE else PillTone.LOW,
                            leadingDot = true
                        )
                        Text(
                            text = if (skipDays == 0) "Current baseline" else "+$skipDays skipped hrs/course",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.onBentoInfo.copy(alpha = 0.68f)
                        )
                    }
                }
            }
        }

        // Monthly Day Order Matrix Heatmap Card (matching middle screen bottom card)
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                hasAmbientGlow = true,
                glowOffsetFactor = Offset(0.8f, 0.2f)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            val firstCal = snapshot.calendarDays.firstOrNull()
                            val calSubtitle = if (firstCal != null) {
                                "Academic Calendar • ${firstCal.monthLabel} ${firstCal.year}"
                            } else {
                                "Academic Calendar"
                            }
                            Text(
                                text = calSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = "Day Order Matrix",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.3.sp
                                ),
                                color = tokens.textPrimary
                            )
                        }
                        CircleGlassIconButton(
                            icon = Icons.Rounded.MoreHoriz,
                            contentDescription = "Jump to today",
                            onClick = {
                                selectedDay = snapshot.calendarDays.firstOrNull { it.isToday }
                            },
                            size = 34.dp,
                            iconSize = 16.dp
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Hero counters (Days Left / Holidays)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "+$daysLeft",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 26.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.textPrimary
                            )
                            StatusPill(
                                text = "${snapshot.timeline.remainingHolidays} Holidays",
                                tone = PillTone.SAFE
                            )
                        }
                        Text(
                            text = "Days Left\nin Semester",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val markedDays = remember(
                        activeCalYear,
                        activeCalMonth,
                        tasksState.tasks,
                        moneyState.billReminders,
                        monthCalendarEvents
                    ) {
                        CalendarMarkerEngine.markedDayNumbersForMonth(
                            year = activeCalYear,
                            month = activeCalMonth,
                            tasks = tasksState.tasks,
                            reminders = moneyState.billReminders,
                            events = monthCalendarEvents
                        )
                    }
                    val googleEventDays = remember(activeCalYear, activeCalMonth, monthCalendarEvents) {
                        CalendarMarkerEngine.eventDayNumbersForMonth(
                            year = activeCalYear,
                            month = activeCalMonth,
                            events = monthCalendarEvents
                        )
                    }

                    DayOrderHeatmap(
                        calendarDays = snapshot.calendarDays,
                        selectedDayNumber = selectedDay?.dayOfMonth,
                        markedDayNumbers = markedDays,
                        calendarEventDayNumbers = googleEventDays,
                        onSelectDay = { selectedDay = it }
                    )

                    if (selectedDay != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        val day = selectedDay!!
                        val selectedDateObj = runCatching {
                            LocalDate.of(day.year, day.month, day.dayOfMonth)
                        }.getOrDefault(LocalDate.now())
                        val slotsCount = day.dayOrder?.let { doNum ->
                            resolvedTimetable.count { it.dayOrder == doNum }
                        } ?: 0
                        val dayGCalCount = CalendarMarkerEngine.eventsOnDate(monthCalendarEvents, selectedDateObj).size
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(layout.bentoSmallRadius))
                                .background(tokens.listPillSurface)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${day.monthLabel} ${day.dayOfMonth} • ${day.note}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = buildString {
                                            if (day.dayOrder != null) {
                                                append("$slotsCount scheduled classes on DO ${day.dayOrder}")
                                            } else {
                                                append("No instructional classes")
                                            }
                                            if (dayGCalCount > 0) {
                                                append(" • $dayGCalCount Google events")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(
                                    text = if (day.isHoliday) "Holiday" else day.dayOrder?.let { "DO $it" } ?: "Off",
                                    tone = if (day.isHoliday) PillTone.LOW else if (day.dayOrder != null) PillTone.ACCENT else PillTone.NEUTRAL
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { quickEventDate = selectedDateObj },
                                    shape = RoundedCornerShape(50),
                                    color = tokens.accent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "+ Google Event",
                                            color = tokens.accent,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { onOpenNewTaskForDate(TasksEngine.dateStartMillis(selectedDateObj)) },
                                    shape = RoundedCornerShape(50),
                                    color = tokens.inactivePillBg,
                                    border = BorderStroke(1.dp, tokens.subtleBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.TaskAlt,
                                            contentDescription = null,
                                            tint = tokens.textSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "+ Slate Task",
                                            color = tokens.textPrimary,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Day's Slate Tasks & Bill Reminders Card
        selectedDay?.let { calDay ->
            val selectedLocalDate = runCatching {
                LocalDate.of(calDay.year, calDay.month, calDay.dayOfMonth)
            }.getOrDefault(LocalDate.now())
            val dayTasks = CalendarMarkerEngine.tasksDueOnDate(tasksState.tasks, selectedLocalDate)
            val dayBills = CalendarMarkerEngine.billsDueOnDate(moneyState.billReminders, selectedLocalDate)
            val dayEvents = CalendarMarkerEngine.eventsOnDate(monthCalendarEvents, selectedLocalDate)

            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.TaskAlt,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Tasks & Deadlines",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "${calDay.monthLabel} ${calDay.dayOfMonth} • ${dayTasks.size + dayBills.size} items",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    onOpenNewTaskForDate(TasksEngine.dateStartMillis(selectedLocalDate))
                                },
                                shape = RoundedCornerShape(50),
                                color = tokens.accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.45f)),
                                modifier = Modifier.bouncyPress(enabled = true)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "+ Add Task",
                                        color = tokens.accent,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }
                        }

                        if (dayTasks.isEmpty() && dayBills.isEmpty()) {
                            GlassHairlineDivider()
                            Text(
                                text = "No Slate tasks or bills due on ${calDay.monthLabel} ${calDay.dayOfMonth}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        } else {
                            dayTasks.forEach { task ->
                                val doneSubs = task.subtasks.count { it.isCompleted }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tokens.listPillSurface)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .bouncyPress(enabled = true)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (task.isCompleted) tokens.accent else Color.Transparent)
                                            .border(
                                                1.8.dp,
                                                if (task.isCompleted) tokens.accent else tokens.accent.copy(alpha = 0.78f),
                                                CircleShape
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onToggleTaskComplete(task.id)
                                            }
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (task.isCompleted) tokens.textMuted else tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (task.subtasks.isNotEmpty()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        StatusPill(text = "$doneSubs/${task.subtasks.size}", tone = PillTone.NEUTRAL)
                                    }
                                }
                            }

                            dayBills.forEach { bill ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tokens.listPillSurface)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bill.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = MoneyFormatters.formatInr(bill.amount),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = tokens.textSecondary
                                        )
                                    }
                                    TextButton(onClick = { onMarkBillPaid(bill.id) }) {
                                        Text("Mark Paid", color = tokens.accent, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Google Calendar Events Bento Card
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Event,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Google Calendar",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = if (hasCalendarPermission) {
                                            "${dayEvents.size} synced events on ${calDay.monthLabel} ${calDay.dayOfMonth}"
                                        } else {
                                            "Connect device calendars"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                            }

                            if (!hasCalendarPermission) {
                                Surface(
                                    onClick = {
                                        calendarPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_CALENDAR,
                                                Manifest.permission.WRITE_CALENDAR
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = tokens.activePillBg,
                                    modifier = Modifier.bouncyPress(enabled = true)
                                ) {
                                    Text(
                                        text = "Connect Google Calendar",
                                        color = tokens.activePillFg,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    onClick = { quickEventDate = selectedLocalDate },
                                    shape = RoundedCornerShape(50),
                                    color = tokens.accent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.45f)),
                                    modifier = Modifier.bouncyPress(enabled = true)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "+ Google Event",
                                            color = tokens.accent,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }

                        if (!hasCalendarPermission) {
                            Text(
                                text = "Grant calendar access to see your Google Calendar schedule alongside SRM Day Orders and import events as Slate tasks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        } else if (dayEvents.isEmpty()) {
                            GlassHairlineDivider()
                            Text(
                                text = "No Google Calendar events on ${calDay.monthLabel} ${calDay.dayOfMonth}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        } else {
                            dayEvents.forEach { ev ->
                                val imported = ev.id in importedEventIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tokens.listPillSurface)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(ev.displayColor))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ev.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${CalendarMarkerEngine.formatEventTimeRange(ev)} • ${ev.calendarName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        onClick = {
                                            SlateHaptics.tick(view)
                                            if (!imported) {
                                                importedEventIds = importedEventIds + ev.id
                                                onImportCalendarEventToTask(ev)
                                            }
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = if (imported) tokens.inactivePillBg else tokens.accent.copy(alpha = 0.16f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (imported) tokens.subtleBorder else tokens.accent.copy(alpha = 0.45f)
                                        )
                                    ) {
                                        Text(
                                            text = if (imported) "Added" else "+ To Slate Tasks",
                                            color = if (imported) tokens.textMuted else tokens.accent,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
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

    quickEventDate?.let { targetDate ->
        QuickGoogleEventDialog(
            targetDate = targetDate,
            canWriteDirect = GoogleCalendarBridge.hasWritePermission(context),
            onDismiss = { quickEventDate = null },
            onSaveDirect = { title, desc, startMins ->
                val ok = GoogleCalendarBridge.insertEventToPrimaryCalendar(
                    context = context,
                    title = title,
                    description = desc,
                    date = targetDate,
                    startTimeMinutes = startMins
                )
                if (ok) {
                    calendarRefreshTick++
                    quickEventDate = null
                } else {
                    runCatching {
                        context.startActivity(
                            GoogleCalendarBridge.buildSystemInsertEventIntent(
                                date = targetDate,
                                title = title,
                                description = desc,
                                startTimeMinutes = startMins
                            )
                        )
                    }
                    quickEventDate = null
                }
            },
            onOpenSystemCalendar = { title, desc, startMins ->
                runCatching {
                    context.startActivity(
                        GoogleCalendarBridge.buildSystemInsertEventIntent(
                            date = targetDate,
                            title = title,
                            description = desc,
                            startTimeMinutes = startMins
                        )
                    )
                }
                quickEventDate = null
            }
        )
    }
}

@Composable
private fun QuickGoogleEventDialog(
    targetDate: LocalDate,
    canWriteDirect: Boolean,
    onDismiss: () -> Unit,
    onSaveDirect: (title: String, description: String, startTimeMinutes: Int?) -> Unit,
    onOpenSystemCalendar: (title: String, description: String, startTimeMinutes: Int?) -> Unit
) {
    val tokens = LocalSrmTokens.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isAllDay by remember { mutableStateOf(false) }
    var selectedTimeMins by remember { mutableIntStateOf(10 * 60) }

    val dateLabel = remember(targetDate) {
        targetDate.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.US))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvasBackground,
        titleContentColor = tokens.textPrimary,
        textContentColor = tokens.textSecondary,
        title = {
            Column {
                Text(
                    text = "Add Google Calendar Event",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = tokens.textPrimary
                )
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.accent
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes / location (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("All-day event", color = tokens.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = isAllDay,
                        onCheckedChange = { isAllDay = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.activePillFg,
                            checkedTrackColor = tokens.accent
                        )
                    )
                }
                if (!isAllDay) {
                    val quickSlots = listOf(
                        9 * 60 to "9:00 AM",
                        11 * 60 to "11:00 AM",
                        14 * 60 to "2:00 PM",
                        17 * 60 to "5:00 PM"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickSlots.forEach { (mins, lbl) ->
                            val selected = selectedTimeMins == mins
                            Surface(
                                onClick = { selectedTimeMins = mins },
                                shape = RoundedCornerShape(50),
                                color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                                border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = if (isAllDay) null else selectedTimeMins
                    if (canWriteDirect && title.isNotBlank()) {
                        onSaveDirect(title, description, mins)
                    } else {
                        onOpenSystemCalendar(title, description, mins)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = if (tokens.isDark) Color.Black else Color.White
                )
            ) {
                Text(if (canWriteDirect && title.isNotBlank()) "Save Event" else "Open Calendar")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canWriteDirect) {
                    OutlinedButton(
                        onClick = {
                            onOpenSystemCalendar(title, description, if (isAllDay) null else selectedTimeMins)
                        },
                        border = BorderStroke(1.dp, tokens.subtleBorder)
                    ) {
                        Text("Calendar App", color = tokens.textSecondary)
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, tokens.subtleBorder)
                ) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        }
    )
}

@Composable
private fun PlannerChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
        border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) tokens.activePillFg else tokens.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (selected) tokens.activePillFg else tokens.textPrimary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}
