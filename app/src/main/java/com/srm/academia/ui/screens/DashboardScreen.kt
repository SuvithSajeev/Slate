/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.srm.academia.data.model.SyncState
import com.srm.academia.ui.components.SlateBadgeAvatar
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.rememberAnimatedProgress
import com.srm.academia.ui.components.staggeredEntrance
import com.srm.academia.ui.haptics.SlateHaptics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.srm.academia.data.calendar.CalendarMarkerEngine
import com.srm.academia.data.calendar.GoogleCalendarBridge
import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.model.AppTab
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MessMealType
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.domain.ActiveMessWindow
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.domain.TimetableCourseResolver
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.widgets.SlateWidgetUpdater
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.GlassHairlineDivider
import com.srm.academia.ui.components.HeroGradientCard
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.RollingTabularText
import com.srm.academia.ui.components.SmoothAreaSparkline
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.components.bouncyPress
import com.srm.academia.ui.theme.KospixCurrencyText
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.viewmodel.AcademiaUiState
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.ui.viewmodel.MoneyUiState
import com.srm.academia.ui.viewmodel.TasksUiState
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: AcademiaUiState,
    moneyState: MoneyUiState = MoneyUiState(),
    tasksState: TasksUiState = TasksUiState(),
    onOpenProfile: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateHome: () -> Unit = {},
    onNavigateTab: (AppTab) -> Unit,
    onSelectDayOrder: (Int?) -> Unit,
    onOpenMessEditor: (dayOfWeek: Int, mealType: MessMealType) -> Unit,
    onPullRefresh: () -> Unit = onOpenSync,
    onOpenMoney: () -> Unit = {},
    onOpenFriendSplits: () -> Unit = {},
    onOpenTasks: () -> Unit = {},
    onToggleTaskComplete: (String) -> Unit = {},
    onOpenFacultyFinder: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    hasShownEntrance: Boolean = false,
    onEntranceShown: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        if (!hasShownEntrance) {
            onEntranceShown()
        }
    }
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snapshot = uiState.snapshot

    var hasCalendarPermission by remember {
        mutableStateOf(GoogleCalendarBridge.hasReadPermission(context))
    }
    var calendarRefreshTick by remember { mutableIntStateOf(0) }
    var todayCalendarEvents by remember { mutableStateOf<List<SyncedCalendarEvent>>(emptyList()) }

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

    LaunchedEffect(hasCalendarPermission, calendarRefreshTick) {
        val today = LocalDate.now()
        todayCalendarEvents = if (hasCalendarPermission) {
            val monthEvents = GoogleCalendarBridge.queryMonthEvents(context, today.year, today.monthValue)
            CalendarMarkerEngine.eventsOnDate(monthEvents, today)
        } else {
            emptyList()
        }
    }

    val overallAtt = SrmCalculators.overallAttendancePercentage(snapshot.attendance)
    val (pubScored, pubMax) = SrmCalculators.totalPublishedScoredAndMax(snapshot.marks)
    val publishedMarksPct = SrmCalculators.overallPublishedMarksPercentage(snapshot.marks)
    val totalSafeBunks = snapshot.attendance.sumOf {
        SrmCalculators.safeBunkMargin(it.presentHours, it.conductedHours)
    }
    val lowSubjectsCount = snapshot.attendance.count {
        SrmCalculators.attendancePercentage(it.presentHours, it.conductedHours) < 75.0
    }
    val sparklinePoints = remember(snapshot.marks) {
        snapshot.marks.map { m ->
            (SrmCalculators.marksPercentage(m.totalScored, m.totalMax) / 100.0).toFloat()
        }
    }
    val resolvedTimetable = remember(snapshot.timetable, snapshot.attendance, snapshot.marks) {
        TimetableCourseResolver.resolveSlotsForDisplay(
            timetable = snapshot.timetable,
            attendance = snapshot.attendance,
            marks = snapshot.marks
        )
    }

    val todayStatus = uiState.todayDayOrderStatus
    val activePreviewDo = uiState.previewDayOrder
    val todaysClasses = if (activePreviewDo != null) {
        resolvedTimetable.filter { it.dayOrder == activePreviewDo }
    } else {
        emptyList()
    }

    val firstName = if (snapshot.isSampleData) {
        "SRM Student"
    } else {
        val rawFirst = snapshot.profile.name.trim().split(Regex("""\s+""")).firstOrNull().orEmpty()
        rawFirst
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
            .ifBlank { "SRM Student" }
    }
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val activeMessWindow = remember {
        SrmMessMenuProvider.resolveActiveMealWindow(LocalTime.now(), LocalDate.now().dayOfWeek.value)
    }
    var selectedMessDay by remember(activeMessWindow.menuDayOfWeek) {
        mutableIntStateOf(activeMessWindow.menuDayOfWeek)
    }
    var selectedMealType by remember(activeMessWindow.mealType) {
        mutableStateOf(activeMessWindow.mealType)
    }

    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshingPortal || uiState.syncState is SyncState.Syncing,
        onRefresh = {
            SlateHaptics.tick(view)
            onPullRefresh()
        },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = layout.screenHorizontalPadding,
                end = layout.screenHorizontalPadding,
                top = 8.dp,
                bottom = dockClearance
            ),
            verticalArrangement = Arrangement.spacedBy(layout.sectionGap)
        ) {
        // Single slim top bar (Identity + [Sync, Settings], no redundant Home or duplicate Sync pills)
        item(key = "top_bar") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                SlateHaptics.tick(view)
                                onOpenProfile()
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SlateBadgeAvatar(
                            themePreset = uiState.themePreset,
                            size = 34.dp,
                            logoSize = 18.dp,
                            contentDescription = "Slate Profile"
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (snapshot.isSampleData) "SRM Student" else "$greeting, $firstName",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val effectiveSyncMs = maxOf(uiState.lastPortalSyncMs, snapshot.lastSyncedEpochMs)
                            val syncAgeLabel = if (effectiveSyncMs <= 0L) {
                                "Cached"
                            } else {
                                val mins = ((System.currentTimeMillis() - effectiveSyncMs).coerceAtLeast(0L)) / 60_000L
                                val hours = mins / 60L
                                val days = hours / 24L
                                when {
                                    mins < 1L -> "Synced just now"
                                    mins < 60L -> "Synced ${mins}m ago"
                                    hours < 24L -> "Synced ${hours}h ago"
                                    else -> "Synced ${days}d ago"
                                }
                            }
                            Text(
                                text = if (snapshot.isSampleData) "Not Signed In" else "${snapshot.profile.registerNumber} • $syncAgeLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        SlateTopBarActions(
                            primaryIcon = Icons.Rounded.Sync,
                            primaryContentDescription = "Sync SRM",
                            onPrimaryClick = onOpenSync,
                            onOpenSettings = onOpenSettings,
                            onNavigateHome = onNavigateHome,
                            showHome = false
                        )
                    }
                }

                // Contextual banner only for unauthenticated guest mode; signed-in cache stays distraction-free
                if (snapshot.isSampleData && snapshot.attendance.isEmpty()) {
                    com.srm.academia.ui.components.BentoTile(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = tokens.bentoWarmContainer,
                        contentColor = tokens.onBentoWarm,
                        borderColor = tokens.bentoWarmBorder,
                        cornerRadius = layout.bentoSmallRadius,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                        onClick = {
                            SlateHaptics.click(view)
                            onOpenSync()
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Connect SRM Academia",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tokens.onBentoWarm
                                )
                                Text(
                                    text = "Sign in to load live Attendance, Marks & Timetable.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.onBentoWarm.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(text = "Sign In", tone = PillTone.ACCENT)
                        }
                    }
                }
            }
        }

        // Slim DO 1-5 Capsule Switcher right at top + single concise term label
        item(key = "hero_day_order") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Day Order",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textSecondary
                    )
                    if (activePreviewDo != null && todayStatus.dayOrder == null) {
                        Text(
                            text = "Previewing DO $activePreviewDo · Reset",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent,
                            modifier = Modifier.clickable { onSelectDayOrder(null) }
                        )
                    } else {
                        StatusPill(
                            text = todayStatus.headlineLabel,
                            tone = when {
                                todayStatus.isLastWorkingDay -> PillTone.ACCENT
                                todayStatus.isPostTermEnded -> PillTone.NEUTRAL
                                else -> PillTone.SAFE
                            },
                            leadingDot = true
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(layout.itemGap)
                ) {
                    (1..5).forEach { dayOrder ->
                        val selected = dayOrder == activePreviewDo
                        Surface(
                            onClick = { onSelectDayOrder(dayOrder) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                            color = if (selected) tokens.activePillBg else tokens.inactivePillBg
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "DO $dayOrder",
                                    color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Asymmetric 2-Column Bento Grid: Overall Attendance (Left) | Stacked Internals & Schedule/Calendar (Right)
        item(key = "bento_summary") {
            val totalPresent = snapshot.attendance.sumOf { it.presentHours }
            val totalConducted = snapshot.attendance.sumOf { it.conductedHours }
            val fillFraction by rememberAnimatedProgress(
                targetFraction = if (snapshot.attendance.isEmpty()) 0f else (overallAtt / 100.0).toFloat().coerceIn(0.04f, 1f),
                label = "overallAttBar"
            )

            val todayDate = LocalDate.now()
            val nowEpochMs = System.currentTimeMillis()
            val focusEvent = remember(todayCalendarEvents, nowEpochMs) {
                CalendarMarkerEngine.pickFocusEventForDay(todayCalendarEvents, todayDate, nowEpochMs)
            }
            val liveOrNextClassLabel = remember(activePreviewDo, todaysClasses, todayStatus) {
                if (activePreviewDo != null) {
                    val blocks = ClassNotificationScheduler.mergeDaySlotsToBlocks(todayDate, activePreviewDo, resolvedTimetable)
                    val liveBlock = blocks.firstOrNull { nowEpochMs in it.startEpochMs until it.endEpochMs }
                    val nextBlock = blocks.firstOrNull { it.startEpochMs > nowEpochMs }
                    when {
                        liveBlock != null -> "LIVE · ${liveBlock.room}"
                        nextBlock != null -> "Next ${nextBlock.formattedStart} · ${nextBlock.room}"
                        blocks.isEmpty() -> "No scheduled slots"
                        else -> "All ${blocks.size} done"
                    }
                } else {
                    todayStatus.subtitleLabel
                }
            }
            val schedulePillLabel = when {
                activePreviewDo != null && todayStatus.dayOrder == null -> "Preview DO $activePreviewDo"
                todayStatus.isLastWorkingDay -> "DO ${todayStatus.dayOrder ?: 3} · Last Day"
                activePreviewDo != null -> "Day Order $activePreviewDo"
                todayStatus.isPostTermEnded -> "Classes Ended"
                else -> "No Day Order"
            }

            val attendanceTile: @Composable (Modifier) -> Unit = { tileMod ->
                DashboardAttendanceBentoTile(
                    modifier = tileMod,
                    overallAtt = overallAtt,
                    courseCount = snapshot.attendance.size,
                    totalPresent = totalPresent,
                    totalConducted = totalConducted,
                    totalSafeBunks = totalSafeBunks,
                    lowSubjectsCount = lowSubjectsCount,
                    fillFraction = fillFraction,
                    onClick = { onNavigateTab(AppTab.ATTENDANCE) }
                )
            }
            val internalsTile: @Composable (Modifier) -> Unit = { tileMod ->
                DashboardInternalsBentoTile(
                    modifier = tileMod,
                    publishedMarksPct = publishedMarksPct,
                    pubScored = pubScored,
                    pubMax = pubMax,
                    onClick = { onNavigateTab(AppTab.MARKS) }
                )
            }
            val scheduleCalTile: @Composable (Modifier) -> Unit = { tileMod ->
                DashboardScheduleCalendarBentoTile(
                    modifier = tileMod,
                    schedulePillLabel = schedulePillLabel,
                    liveOrNextClassLabel = liveOrNextClassLabel,
                    hasCalendarPermission = hasCalendarPermission,
                    focusEvent = focusEvent,
                    todayCalendarEventsCount = todayCalendarEvents.size,
                    onOpenPlanner = { onNavigateTab(AppTab.PLANNER) },
                    onCalendarClick = {
                        if (!hasCalendarPermission) {
                            calendarPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.READ_CALENDAR,
                                    Manifest.permission.WRITE_CALENDAR
                                )
                            )
                        } else {
                            onNavigateTab(AppTab.PLANNER)
                        }
                    }
                )
            }

            if (layout.allowMultiColumnBento) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                        .staggeredEntrance(1, enabled = !hasShownEntrance),
                    horizontalArrangement = Arrangement.spacedBy(layout.itemGap)
                ) {
                    attendanceTile(
                        Modifier
                            .weight(1.04f)
                            .fillMaxHeight()
                    )
                    Column(
                        modifier = Modifier
                            .weight(0.96f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(layout.itemGap)
                    ) {
                        internalsTile(Modifier.fillMaxWidth())
                        scheduleCalTile(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredEntrance(1, enabled = !hasShownEntrance),
                    verticalArrangement = Arrangement.spacedBy(layout.itemGap)
                ) {
                    attendanceTile(Modifier.fillMaxWidth())
                    internalsTile(Modifier.fillMaxWidth())
                    scheduleCalTile(Modifier.fillMaxWidth())
                }
            }
        }

        // Today's Classes / Schedule directly below the bento grid above the fold
        item(key = "todays_classes_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (activePreviewDo != null && todayStatus.dayOrder == null) {
                        "DO $activePreviewDo Schedule"
                    } else {
                        "Today's Classes"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = KospixDisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = tokens.textPrimary
                )
                if (activePreviewDo != null) {
                    Text(
                        text = "${todaysClasses.size} classes",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        if (activePreviewDo == null) {
            item(key = "todays_classes_empty_do") {
                com.srm.academia.ui.components.SlateEmptyStateCard(
                    icon = Icons.Rounded.Event,
                    title = "No classes scheduled today",
                    subtitle = "${todayStatus.subtitleLabel} · Tap DO 1–5 above to preview any day's timetable."
                )
            }
        } else if (todaysClasses.isEmpty()) {
            item(key = "todays_classes_empty") {
                com.srm.academia.ui.components.SlateEmptyStateCard(
                    icon = Icons.Rounded.Event,
                    title = "No classes on DO $activePreviewDo",
                    subtitle = "Switch day orders above to view other slots."
                )
            }
        } else {
            item(key = "todays_classes_list") {
                com.srm.academia.ui.components.GroupedListContainer {
                    todaysClasses.forEachIndexed { idx, slot ->
                        TodayClassTimelineRow(
                            slot = slot,
                            showDivider = idx < todaysClasses.lastIndex
                        )
                    }
                }
            }
        }

        // Compact Faculty Finder Quick-Action Tile (demoted from huge hero banner)
        item(key = "faculty_finder_entry") {
            val facultyCount = remember(uiState.snapshot.attendance, uiState.snapshot.marks, uiState.snapshot.timetable) {
                com.srm.academia.domain.FacultySearchEngine.seedFromSnapshot(uiState.snapshot).size
            }
            com.srm.academia.ui.components.BentoTile(
                modifier = Modifier.fillMaxWidth(),
                containerColor = tokens.bentoInfoContainer,
                contentColor = tokens.onBentoInfo,
                borderColor = tokens.bentoInfoBorder,
                cornerRadius = layout.bentoSmallRadius,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onClick = {
                    SlateHaptics.tick(view)
                    onOpenFacultyFinder()
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(layout.chipRadius))
                                .background(tokens.onBentoInfo.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonSearch,
                                contentDescription = "Open Faculty Finder",
                                tint = tokens.onBentoInfo,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Faculty Finder",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = tokens.onBentoInfo,
                                maxLines = 1
                            )
                            Text(
                                text = if (facultyCount > 0) {
                                    "$facultyCount course faculty · Directory"
                                } else {
                                    "Search faculty emails & phone"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.onBentoInfo.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tokens.onBentoInfo.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "Find",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = tokens.onBentoInfo,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Live Hostel Mess Menu Bento Card (tapping opens full Mess Menu tab)
        item(key = "mess_card") {
            val dayMenu = uiState.weeklyMessMenu.firstOrNull { it.dayOfWeek == selectedMessDay }
                ?: SrmMessMenuProvider.defaultWeeklyMenu().first { it.dayOfWeek == selectedMessDay }
            HostelMessMenuCard(
                dayMenu = dayMenu,
                selectedDayOfWeek = selectedMessDay,
                selectedMealType = selectedMealType,
                activeWindow = activeMessWindow,
                onSelectDay = { selectedMessDay = it },
                onSelectMeal = { selectedMealType = it },
                onOpenFullMenu = { onNavigateTab(AppTab.MESS_MENU) },
                onEditMeal = { onOpenMessEditor(selectedMessDay, selectedMealType) }
            )
        }

        // Compact Money & Splits Command Card (Wallets + Top Collect/Pay IOUs)
        item(key = "money_card") {
            MoneyCommandSnapshotCard(
                moneyState = moneyState,
                onOpenMoney = onOpenMoney,
                onOpenSplits = onOpenFriendSplits
            )
        }

        // Compact Important / Starred Tasks Card (1-Tap Checkboxes + Subtask Progress + Deadlines)
        item(key = "tasks_card") {
            StarredTasksSnapshotCard(
                tasks = tasksState.tasks,
                onOpenTasks = onOpenTasks,
                onToggleTaskComplete = onToggleTaskComplete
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
}

@Composable
private fun MoneyCommandSnapshotCard(
    moneyState: MoneyUiState,
    onOpenMoney: () -> Unit,
    onOpenSplits: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val homeSnapshot = remember(moneyState.walletBalances, moneyState.splits) {
        MoneyEngine.buildHomeMoneySnapshot(moneyState.walletBalances, moneyState.splits)
    }
    val collectColor = if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
    val payColor = if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        hasAmbientGlow = true,
        glowOffsetFactor = Offset(0.15f, 0.2f),
        onClick = onOpenMoney
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Row: Total Balance left + UPI & Cash pills right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Money & Wallets",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = KospixDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            ),
                            color = tokens.textSecondary,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    KospixCurrencyText(
                        amountText = MoneyFormatters.formatInr(homeSnapshot.totalBalance),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = tokens.textPrimary
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tokens.listPillSurface)
                            .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "UPI ${MoneyFormatters.formatInr(homeSnapshot.upiBalance)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tokens.listPillSurface)
                            .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Cash ${MoneyFormatters.formatInr(homeSnapshot.cashBalance)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            GlassHairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))

            // Bottom 2-column split preview: To Collect vs To Pay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenSplits),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.listPillSurface)
                        .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "TO COLLECT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = tokens.textMuted
                    )
                    if (homeSnapshot.topCollectFriends.isEmpty()) {
                        Text(
                            text = "All settled",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                            maxLines = 1
                        )
                    } else {
                        homeSnapshot.topCollectFriends.forEach { friend ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = friend.name,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "+${MoneyFormatters.formatInr(friend.netAmount)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = collectColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.listPillSurface)
                        .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "TO PAY",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = tokens.textMuted
                    )
                    if (homeSnapshot.topPayFriends.isEmpty()) {
                        Text(
                            text = "All settled",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary,
                            maxLines = 1
                        )
                    } else {
                        homeSnapshot.topPayFriends.forEach { friend ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = friend.name,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "-${MoneyFormatters.formatInr(friend.netAmount)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = payColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StarredTasksSnapshotCard(
    tasks: List<TaskItem>,
    onOpenTasks: () -> Unit,
    onToggleTaskComplete: (String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val haptic = LocalHapticFeedback.current
    val today = remember { LocalDate.now() }
    val importantTasks = remember(tasks, today) {
        TasksEngine.selectHomeImportantTasks(tasks = tasks, today = today, limit = 3)
    }
    val hasStarred = remember(importantTasks) { importantTasks.any { it.isStarred } }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        hasAmbientGlow = importantTasks.isNotEmpty(),
        glowOffsetFactor = Offset(0.85f, 0.2f),
        onClick = onOpenTasks
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (hasStarred) Icons.Rounded.Star else Icons.Rounded.TaskAlt,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasStarred) "Starred Tasks" else "Due Today & Priority",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = KospixDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        ),
                        color = tokens.textPrimary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenTasks)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.accent
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (importantTasks.isEmpty()) {
                GlassHairlineDivider()
                Text(
                    text = "No starred or due-today tasks • Tap to plan in Tasks",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                importantTasks.forEach { task ->
                    val isOverdue = TasksEngine.isTaskOverdue(task)
                    val deadlineText = TasksEngine.formatDeadlineLabel(task.dueDateMillis, null, today)
                    val doneSubs = task.subtasks.count { it.isCompleted }
                    val totalSubs = task.subtasks.size

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.listPillSurface)
                            .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenTasks)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .bouncyPress(enabled = true)
                                .size(24.dp)
                                .clip(CircleShape)
                                .border(1.8.dp, tokens.accent.copy(alpha = 0.80f), CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleTaskComplete(task.id)
                                },
                            contentAlignment = Alignment.Center
                        ) {}

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (totalSubs > 0) {
                                Text(
                                    text = "$doneSubs/$totalSubs subtasks",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = tokens.textMuted,
                                    maxLines = 1
                                )
                            }
                        }

                        if (deadlineText != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(
                                text = deadlineText,
                                tone = if (isOverdue) PillTone.LOW else PillTone.ACCENT
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HostelMessMenuCard(
    dayMenu: DayMessMenu,
    selectedDayOfWeek: Int,
    selectedMealType: MessMealType,
    activeWindow: ActiveMessWindow,
    onSelectDay: (Int) -> Unit,
    onSelectMeal: (MessMealType) -> Unit,
    onOpenFullMenu: () -> Unit,
    onEditMeal: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val itemsForMeal = when (selectedMealType) {
        MessMealType.BREAKFAST -> dayMenu.breakfast
        MessMealType.LUNCH -> dayMenu.lunch
        MessMealType.SNACKS -> dayMenu.snacks
        MessMealType.DINNER -> dayMenu.dinner
    }
    val dayShortLabels = listOf("M", "T", "W", "T", "F", "S", "S")
    val dayTitle = SrmMessMenuProvider.dayName(selectedDayOfWeek) +
        if (activeWindow.isTomorrow && selectedDayOfWeek == activeWindow.menuDayOfWeek) " (Tomorrow)" else ""

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        hasAmbientGlow = true,
        glowOffsetFactor = Offset(0.85f, 0.15f),
        onClick = onOpenFullMenu
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tokens.inactivePillBg)
                            .border(1.dp, tokens.accent.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restaurant,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Hostel Mess Menu",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = KospixDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            ),
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "$dayTitle • ${selectedMealType.timeWindowLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircleGlassIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = "Edit Mess Menu",
                        onClick = onEditMeal,
                        size = 34.dp,
                        iconSize = 16.dp
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open Full Mess Menu",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            StatusPill(
                text = activeWindow.badgeText,
                tone = if (activeWindow.isLiveNow) PillTone.SAFE else PillTone.ACCENT,
                leadingDot = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive Breakfast / Lunch / Snacks / Dinner pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MessMealType.entries.forEach { meal ->
                    val isSelected = meal == selectedMealType
                    Surface(
                        onClick = { onSelectMeal(meal) },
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
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = meal.label,
                                color = if (isSelected) tokens.activePillFg else tokens.textSecondary,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Mon-Sun mini selector strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..7).forEach { dow ->
                    val isSelectedDay = dow == selectedDayOfWeek
                    Surface(
                        onClick = { onSelectDay(dow) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelectedDay) tokens.accent.copy(alpha = if (tokens.isDark) 0.24f else 0.16f) else tokens.inactivePillBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSelectedDay) tokens.accent else tokens.subtleBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayShortLabels[dow - 1],
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelectedDay) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.sp
                                ),
                                color = if (isSelectedDay) tokens.accent else tokens.textSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Dish pills
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsForMeal.forEach { dish ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.listPillSurface)
                            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = dish,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayClassTimelineRow(
    slot: TimetableSlot,
    showDivider: Boolean
) {
    val tokens = LocalSrmTokens.current
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val (statusLabel, tone) = when (slot.status) {
        ClassStatus.PRESENT -> "Present" to PillTone.SAFE
        ClassStatus.UPCOMING -> "Upcoming" to PillTone.ACCENT
        ClassStatus.HOLIDAY -> "Holiday" to PillTone.NEUTRAL
        ClassStatus.ABSENT -> "Absent" to PillTone.LOW
    }
    val hourBadge = if (slot.slotCode.startsWith("H", ignoreCase = true)) {
        slot.slotCode.uppercase()
    } else {
        "H${slot.hourOrder}"
    }
    val showCourseCode = slot.courseCode.isNotBlank() &&
        !slot.courseTitle.equals("Free Period", ignoreCase = true) &&
        !slot.courseCode.equals(slot.courseTitle, ignoreCase = true)
    val subLine = buildString {
        if (showCourseCode) append("${slot.courseCode} · ")
        append("${slot.timeSlot} · ${slot.room}")
        if (slot.facultyName.isNotBlank()) {
            append(" · ${slot.facultyName}")
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 42.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(layout.chipRadius))
                    .background(tokens.inactivePillBg)
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = hourBadge,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    ),
                    color = tokens.accent,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slot.courseTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(text = statusLabel, tone = tone)
        }
        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = tokens.groupedDivider,
                modifier = Modifier.padding(start = 66.dp)
            )
        }
    }
}

@Composable
private fun DashboardAttendanceBentoTile(
    modifier: Modifier,
    overallAtt: Double,
    courseCount: Int,
    totalPresent: Int,
    totalConducted: Int,
    totalSafeBunks: Int,
    lowSubjectsCount: Int,
    fillFraction: Float,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    com.srm.academia.ui.components.BentoTile(
        modifier = modifier,
        containerColor = tokens.bentoPrimaryContainer,
        contentColor = tokens.onBentoPrimary,
        borderColor = tokens.bentoPrimaryBorder,
        cornerRadius = layout.bentoSmallRadius,
        contentPadding = PaddingValues(layout.bentoTilePadding),
        onClick = onClick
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
                    text = "Attendance",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.onBentoPrimary.copy(alpha = 0.78f)
                )
                Icon(
                    imageVector = Icons.Rounded.NorthEast,
                    contentDescription = "Open Attendance",
                    tint = tokens.onBentoPrimary.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RollingTabularText(
                    text = String.format(Locale.US, "%.1f%%", overallAtt),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = KospixDisplayFontFamily,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.onBentoPrimary
                )
                Text(
                    text = "$courseCount courses · $totalPresent/$totalConducted hrs",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.onBentoPrimary.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(tokens.onBentoPrimary.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(tokens.onBentoPrimary)
                    )
                }
                Text(
                    text = if (lowSubjectsCount == 0) {
                        "+$totalSafeBunks safe margin hrs"
                    } else {
                        "+$totalSafeBunks safe · $lowSubjectsCount low"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = tokens.onBentoPrimary.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DashboardInternalsBentoTile(
    modifier: Modifier,
    publishedMarksPct: Double,
    pubScored: Double,
    pubMax: Double,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    com.srm.academia.ui.components.BentoTile(
        modifier = modifier,
        containerColor = tokens.bentoMintContainer,
        contentColor = tokens.onBentoMint,
        borderColor = tokens.bentoMintBorder,
        cornerRadius = layout.bentoSmallRadius,
        contentPadding = PaddingValues(layout.bentoTilePadding),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Internals",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.onBentoMint.copy(alpha = 0.78f)
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open Marks",
                    tint = tokens.onBentoMint.copy(alpha = 0.75f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f%%", publishedMarksPct),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = KospixDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.onBentoMint
                )
                Text(
                    text = String.format(Locale.US, "%.0f/%.0f", pubScored, pubMax),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.onBentoMint.copy(alpha = 0.75f),
                    modifier = Modifier.padding(bottom = 2.dp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DashboardScheduleCalendarBentoTile(
    modifier: Modifier,
    schedulePillLabel: String,
    liveOrNextClassLabel: String,
    hasCalendarPermission: Boolean,
    focusEvent: SyncedCalendarEvent?,
    todayCalendarEventsCount: Int,
    onOpenPlanner: () -> Unit,
    onCalendarClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    com.srm.academia.ui.components.BentoTile(
        modifier = modifier,
        containerColor = tokens.bentoWarmContainer,
        contentColor = tokens.onBentoWarm,
        borderColor = tokens.bentoWarmBorder,
        cornerRadius = layout.bentoSmallRadius,
        contentPadding = PaddingValues(layout.bentoTilePadding),
        onClick = onOpenPlanner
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
                    text = schedulePillLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = tokens.onBentoWarm,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open Planner",
                    tint = tokens.onBentoWarm.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = liveOrNextClassLabel,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.onBentoWarm.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(layout.chipRadius))
                    .background(tokens.onBentoWarm.copy(alpha = 0.08f))
                    .clickable(onClick = onCalendarClick)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Event,
                    contentDescription = null,
                    tint = tokens.onBentoWarm,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = when {
                        !hasCalendarPermission -> "Connect Calendar"
                        focusEvent != null -> buildString {
                            append(focusEvent.title)
                            if (todayCalendarEventsCount > 1) append(" +${todayCalendarEventsCount - 1}")
                        }
                        else -> "No events today"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = tokens.onBentoWarm,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
