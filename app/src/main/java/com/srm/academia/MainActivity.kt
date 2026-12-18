/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.model.AppModule
import com.srm.academia.data.model.AppTab
import com.srm.academia.data.model.MessMealType
import com.srm.academia.domain.PortalSyncPolicy
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.ui.components.FloatingPillNavBar
import com.srm.academia.ui.components.LocalInAppLogoMode
import com.srm.academia.ui.components.SlateLoadingScreen
import com.srm.academia.ui.screens.AddAllowanceDialog
import com.srm.academia.ui.screens.AddSplitBottomSheet
import com.srm.academia.ui.screens.AttendanceScreen
import com.srm.academia.ui.screens.BillReminderBottomSheet
import com.srm.academia.ui.screens.ConfirmMoneyActionDialog
import com.srm.academia.ui.screens.ConfirmSettleFriendDialog
import com.srm.academia.ui.screens.DashboardScreen
import com.srm.academia.ui.screens.EditBalancesBottomSheet
import com.srm.academia.ui.screens.EditMessMenuDialog
import com.srm.academia.ui.screens.FacultyFinderDialog
import com.srm.academia.ui.screens.LogExpenseBottomSheet
import com.srm.academia.ui.screens.LoginSyncDialog
import com.srm.academia.ui.screens.MarksScreen
import com.srm.academia.ui.screens.MessMenuScreen
import com.srm.academia.ui.screens.MonthlyBudgetDialog
import com.srm.academia.ui.screens.MoneyLedgerScreen
import com.srm.academia.ui.screens.MoneyOverviewScreen
import com.srm.academia.ui.screens.MoneySplitsScreen
import com.srm.academia.ui.screens.PermissionsOnboardingDialog
import com.srm.academia.ui.screens.PlannerScreen
import com.srm.academia.ui.screens.ProfileScreen
import com.srm.academia.ui.screens.QuickCreateTaskBottomSheet
import com.srm.academia.ui.screens.SettingsBottomSheet
import com.srm.academia.ui.screens.TaskDetailBottomSheet
import com.srm.academia.ui.screens.TaskListNameDialog
import com.srm.academia.ui.screens.TasksScreen
import com.srm.academia.ui.theme.AppearanceMode
import com.srm.academia.ui.theme.LocalSlateDockClearance
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SrmAcademiaTheme
import com.srm.academia.ui.theme.buildSurfaceTokens
import com.srm.academia.ui.viewmodel.AcademiaUiState
import com.srm.academia.ui.viewmodel.AcademiaViewModel
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.ui.viewmodel.MoneyViewModel
import com.srm.academia.ui.viewmodel.TasksViewModel
import com.srm.academia.widgets.SlateWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val pendingNavigationIntent = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val initialAppearance = PreferencesManager.getAppearanceModeSync(this)
        val initialPreset = PreferencesManager.getThemePresetSync(this)
        val systemNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialDark = when (initialAppearance) {
            AppearanceMode.SYSTEM -> systemNight
            AppearanceMode.DARK -> true
            AppearanceMode.LIGHT -> false
        }
        window.setBackgroundDrawable(
            ColorDrawable(buildSurfaceTokens(initialPreset, isDark = initialDark).canvasBackground.toArgb())
        )
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingNavigationIntent.value = intent
        setContent {
            val portalViewModel: AcademiaViewModel = viewModel()
            val moneyViewModel: MoneyViewModel = viewModel()
            val tasksViewModel: TasksViewModel = viewModel()

            val uiState by portalViewModel.uiState.collectAsStateWithLifecycle()
            val navIntent by pendingNavigationIntent.collectAsStateWithLifecycle()

            LaunchedEffect(navIntent) {
                val targetIntent = navIntent ?: return@LaunchedEffect
                val targetModuleName = targetIntent.getStringExtra(EXTRA_TARGET_MODULE)
                val targetTabName = targetIntent.getStringExtra(EXTRA_TARGET_PORTAL_TAB)

                when (targetModuleName) {
                    "MONEY" -> {
                        portalViewModel.selectModule(AppModule.MONEY)
                        if (targetIntent.getBooleanExtra(EXTRA_OPEN_MONEY_QUICK_LOG, false)) {
                            moneyViewModel.openLogExpense(null)
                        }
                    }
                    "TASKS" -> {
                        portalViewModel.selectModule(AppModule.TASKS)
                        if (targetIntent.getBooleanExtra(EXTRA_OPEN_TASK_QUICK_ADD, false)) {
                            tasksViewModel.openQuickCreateSheet()
                        }
                    }
                    "PORTAL" -> {
                        portalViewModel.selectModule(AppModule.PORTAL)
                        targetTabName?.let { rawTab ->
                            runCatching { AppTab.valueOf(rawTab) }.getOrNull()?.let { tab ->
                                portalViewModel.selectTab(tab)
                            }
                        }
                    }
                }
                pendingNavigationIntent.value = null
            }

            SrmAcademiaTheme(
                appearanceMode = uiState.appearanceMode,
                themePreset = uiState.themePreset
            ) {
                CompositionLocalProvider(LocalInAppLogoMode provides uiState.inAppLogoMode) {
                    SlateAppRoot(
                        portalViewModel = portalViewModel,
                        moneyViewModel = moneyViewModel,
                        tasksViewModel = tasksViewModel,
                        uiState = uiState
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingNavigationIntent.value = intent
    }

    override fun onStop() {
        super.onStop()
        runCatching { android.webkit.CookieManager.getInstance().flush() }
    }

    companion object {
        const val EXTRA_TARGET_MODULE = "extra_target_module"
        const val EXTRA_TARGET_PORTAL_TAB = "extra_target_portal_tab"
        const val EXTRA_OPEN_TASK_QUICK_ADD = "extra_open_task_quick_add"
        const val EXTRA_OPEN_MONEY_QUICK_LOG = "extra_open_money_quick_log"
    }
}

@Composable
private fun SlateAppRoot(
    portalViewModel: AcademiaViewModel,
    moneyViewModel: MoneyViewModel,
    tasksViewModel: TasksViewModel,
    uiState: AcademiaUiState
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val moneyState by moneyViewModel.uiState.collectAsStateWithLifecycle()
    val tasksState by tasksViewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val dashboardListState = rememberLazyListState()
    var hasShownDashboardEntrance by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    portalViewModel.triggerOnStartAutoSyncIfNeeded()
                    portalViewModel.refreshFacultyDirectoryIfOpen()
                }
                Lifecycle.Event.ON_RESUME -> {
                    portalViewModel.onAppResume()
                }
                Lifecycle.Event.ON_STOP -> {
                    portalViewModel.clearEphemeralFacultyDirectory()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(PortalSyncPolicy.FOREGROUND_KEEP_ALIVE_POLL_MS)
                portalViewModel.runForegroundKeepAliveIfDue()
            }
        }
    }

    LaunchedEffect(isSystemDark, uiState.themePreset, uiState.appearanceMode) {
        SlateWidgetUpdater.updateAll(context)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = portalViewModel.exportJson()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                        it.readText()
                    }
                }
                if (raw != null) {
                    portalViewModel.importJson(raw)
                }
            }
        }
    }

    // First-launch permissions are presented via PermissionsOnboardingDialog once hydration finishes.

    LaunchedEffect(uiState.statusBanner) {
        if (uiState.statusBanner != null) {
            delay(3200)
            portalViewModel.clearBanner()
        }
    }

    LaunchedEffect(moneyState.statusBanner, moneyState.undoDeletedExpense) {
        if (moneyState.statusBanner != null) {
            delay(if (moneyState.undoDeletedExpense != null) 4500L else 3000L)
            moneyViewModel.clearBanner()
        }
    }

    LaunchedEffect(tasksState.undoState) {
        if (tasksState.undoState != null) {
            delay(4500L)
            tasksViewModel.dismissUndo()
        }
    }

    // 4-Priority Hierarchical BackHandler
    val hasAnyBackTarget = uiState.canNavigateBack ||
        moneyState.hasOpenOverlay ||
        moneyState.activeTab != com.srm.academia.data.model.MoneyTab.OVERVIEW ||
        tasksState.hasActiveOverlay ||
        tasksState.hasSubNavigation

    BackHandler(enabled = hasAnyBackTarget) {
        // Priority 1: Active dialogs, modals, or bottom sheets across any module
        when {
            portalViewModel.dismissActiveOverlayOnly() -> Unit
            moneyViewModel.dismissActiveOverlayOnly() -> Unit
            tasksViewModel.dismissActiveOverlayOnly() -> Unit
            // Priority 2: Open roll-up module menu
            uiState.isModuleMenuOpen -> portalViewModel.setModuleMenuOpen(false)
            // Priority 3: Secondary sub-screen/tab within current module
            uiState.activeModule == AppModule.PORTAL && portalViewModel.stepBackInsidePortal() -> Unit
            uiState.activeModule == AppModule.MONEY && moneyViewModel.dismissOverlayOrStepBack() -> Unit
            uiState.activeModule == AppModule.TASKS && tasksViewModel.stepBackInsideModule() -> Unit
            // Priority 4: Secondary modules return to Student Portal Overview
            uiState.activeModule != AppModule.PORTAL -> portalViewModel.selectModule(AppModule.PORTAL)
        }
    }

    val density = LocalDensity.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var dockRowHeightPx by remember { mutableIntStateOf(0) }
    val dockClearance = if (dockRowHeightPx > 0) {
        with(density) { dockRowHeightPx.toDp() } + navBarBottomPadding + 16.dp
    } else {
        72.dp + navBarBottomPadding
    }

    CompositionLocalProvider(LocalSlateDockClearance provides dockClearance) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.canvasBackground)
                .statusBarsPadding()
        ) {
        AnimatedContent(
            targetState = uiState.activeModule,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                (slideInHorizontally(tween(240)) { w -> if (forward) w / 6 else -w / 6 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(200)) { w -> if (forward) -w / 8 else w / 8 } + fadeOut(tween(180)))
            },
            label = "moduleTransition",
            modifier = Modifier.fillMaxSize()
        ) { module ->
            when (module) {
                AppModule.PORTAL -> {
                    if (uiState.showProfileScreen) {
                        val profileAttendancePct = com.srm.academia.domain.SrmCalculators.overallAttendancePercentage(uiState.snapshot.attendance)
                        val profileProjectedSgpa = com.srm.academia.domain.SrmCalculators.projectedTrendSgpa(uiState.snapshot.marks)
                        val profileCoursesCount = uiState.snapshot.marks.distinctBy {
                            it.courseCode.trim().uppercase()
                        }.size.coerceAtLeast(uiState.snapshot.attendance.size)
                        ProfileScreen(
                            profile = uiState.snapshot.profile,
                            isSampleData = uiState.snapshot.isSampleData,
                            themePreset = uiState.themePreset,
                            attendancePct = profileAttendancePct,
                            projectedSgpa = profileProjectedSgpa,
                            coursesCount = profileCoursesCount,
                            onBack = { portalViewModel.setProfileScreenVisible(false) },
                            onOpenSync = portalViewModel::requestManualPortalSync,
                            onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                            onNavigateHome = portalViewModel::navigateHome,
                            onLogoClick = { portalViewModel.setProfileScreenVisible(true) },
                            onLogOut = { portalViewModel.signOutAndWipePortalData(openLogin = true) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AnimatedContent(
                            targetState = uiState.activeTab,
                            transitionSpec = {
                                val forward = targetState.ordinal >= initialState.ordinal
                                (slideInHorizontally(tween(220)) { w -> if (forward) w / 8 else -w / 8 } + fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(tween(180)) { w -> if (forward) -w / 10 else w / 10 } + fadeOut(tween(160)))
                            },
                            label = "portalTabTransition",
                            modifier = Modifier.fillMaxSize()
                        ) { tab ->
                            when (tab) {
                                AppTab.DASHBOARD -> DashboardScreen(
                                    uiState = uiState,
                                    moneyState = moneyState,
                                    tasksState = tasksState,
                                    onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                    onOpenSync = portalViewModel::requestManualPortalSync,
                                    onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                    onNavigateHome = portalViewModel::navigateHome,
                                    onNavigateTab = portalViewModel::selectTab,
                                    onSelectDayOrder = portalViewModel::selectDayOrder,
                                    onOpenMessEditor = portalViewModel::openMessMenuEditor,
                                    onPullRefresh = portalViewModel::pullRefreshPortal,
                                    onOpenMoney = { portalViewModel.selectModule(AppModule.MONEY) },
                                    onOpenFriendSplits = {
                                        portalViewModel.selectModule(AppModule.MONEY)
                                        moneyViewModel.selectTab(com.srm.academia.data.model.MoneyTab.SPLITS)
                                    },
                                    onOpenTasks = { portalViewModel.selectModule(AppModule.TASKS) },
                                    onToggleTaskComplete = tasksViewModel::toggleComplete,
                                    onOpenFacultyFinder = { portalViewModel.setFacultyFinderVisible(true) },
                                    listState = dashboardListState,
                                    hasShownEntrance = hasShownDashboardEntrance,
                                    onEntranceShown = { hasShownDashboardEntrance = true }
                                )
                                AppTab.ATTENDANCE -> AttendanceScreen(
                                    uiState = uiState,
                                    onJumpToPlanner = { portalViewModel.selectTab(AppTab.PLANNER) },
                                    onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                    onOpenSync = portalViewModel::requestManualPortalSync,
                                    onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                    onNavigateHome = portalViewModel::navigateHome
                                )
                                AppTab.PLANNER -> PlannerScreen(
                                    uiState = uiState,
                                    tasksState = tasksState,
                                    moneyState = moneyState,
                                    onSetSkipDays = portalViewModel::setSimulatedSkipDays,
                                    onApplyTargetSgpa = { portalViewModel.applyTargetSgpaPreset(9.0) },
                                    onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                    onOpenSync = portalViewModel::requestManualPortalSync,
                                    onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                    onNavigateHome = portalViewModel::navigateHome,
                                    onToggleTaskComplete = tasksViewModel::toggleComplete,
                                    onOpenNewTaskForDate = { dueMillis ->
                                        tasksViewModel.openQuickCreateSheet(preselectedDueDateMillis = dueMillis)
                                    },
                                    onMarkBillPaid = moneyViewModel::markBillReminderPaid,
                                    onImportCalendarEventToTask = tasksViewModel::importCalendarEventAsTask
                                )
                                AppTab.MARKS -> MarksScreen(
                                    uiState = uiState,
                                    onToggleSimulator = portalViewModel::toggleMarksSimulator,
                                    onUpdateSimulatedMark = portalViewModel::updateSimulatedCourseMarks,
                                    onResetSimulation = portalViewModel::resetSimulatedMarks,
                                    onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                    onOpenSync = portalViewModel::requestManualPortalSync,
                                    onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                    onNavigateHome = portalViewModel::navigateHome
                                )
                                AppTab.MESS_MENU -> MessMenuScreen(
                                    uiState = uiState,
                                    onOpenMessEditor = portalViewModel::openMessMenuEditor,
                                    onResetMessMenu = portalViewModel::resetMessMenu,
                                    onFetchCustomMess = { portalViewModel.fetchCustomMessMenuNow() },
                                    onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                    onOpenSync = portalViewModel::requestManualPortalSync,
                                    onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                    onNavigateHome = portalViewModel::navigateHome
                                )
                            }
                        }
                    }
                }

                AppModule.MONEY -> {
                    AnimatedContent(
                        targetState = moneyState.activeTab,
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            (slideInHorizontally(tween(220)) { w -> if (forward) w / 8 else -w / 8 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(180)) { w -> if (forward) -w / 10 else w / 10 } + fadeOut(tween(160)))
                        },
                        label = "moneyTabTransition",
                        modifier = Modifier.fillMaxSize()
                    ) { mTab ->
                        when (mTab) {
                            com.srm.academia.data.model.MoneyTab.OVERVIEW -> MoneyOverviewScreen(
                                uiState = moneyState,
                                themePreset = uiState.themePreset,
                                onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                onNavigateHome = portalViewModel::navigateHome,
                                onOpenLogExpense = moneyViewModel::openLogExpense,
                                onOpenAddSplit = { split -> moneyViewModel.openAddSplit(split) },
                                onOpenBillReminder = moneyViewModel::openBillReminderSheet,
                                onMarkBillPaid = moneyViewModel::markBillReminderPaid,
                                onOpenWalletSheet = moneyViewModel::openWalletSheet,
                                onOpenBudgetDialog = moneyViewModel::openBudgetDialog,
                                onOpenAddAllowance = moneyViewModel::openAllowanceDialog,
                                onDeleteAllowance = moneyViewModel::deleteAllowance,
                                onJumpToSplits = { moneyViewModel.selectTab(com.srm.academia.data.model.MoneyTab.SPLITS) },
                                onJumpToLedger = { moneyViewModel.selectTab(com.srm.academia.data.model.MoneyTab.LEDGER) }
                            )
                            com.srm.academia.data.model.MoneyTab.LEDGER -> MoneyLedgerScreen(
                                uiState = moneyState,
                                themePreset = uiState.themePreset,
                                onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                onNavigateHome = portalViewModel::navigateHome,
                                onShiftMonth = moneyViewModel::shiftMonth,
                                onSelectModeFilter = moneyViewModel::setModeFilter,
                                onSelectCategoryFilter = moneyViewModel::setCategoryFilter,
                                onOpenLogExpense = moneyViewModel::openLogExpense,
                                onDeleteExpenseWithUndo = moneyViewModel::deleteExpenseDirectWithUndo
                            )
                            com.srm.academia.data.model.MoneyTab.SPLITS -> MoneySplitsScreen(
                                uiState = moneyState,
                                themePreset = uiState.themePreset,
                                onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                                onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                                onNavigateHome = portalViewModel::navigateHome,
                                onOpenAddSplit = moneyViewModel::openAddSplit,
                                onRequestSettleFriend = moneyViewModel::requestSettleFriend
                            )
                        }
                    }
                }

                AppModule.TASKS -> {
                    TasksScreen(
                        uiState = tasksState,
                        themePreset = uiState.themePreset,
                        onSelectList = tasksViewModel::selectList,
                        onOpenNewList = tasksViewModel::openNewListDialog,
                        onOpenRenameList = tasksViewModel::openRenameListDialog,
                        onDeleteList = tasksViewModel::deleteList,
                        onDeleteAllCompleted = tasksViewModel::deleteAllCompletedInList,
                        onChangeSort = tasksViewModel::setListSortOption,
                        onOpenQuickCreate = tasksViewModel::openQuickCreateSheet,
                        onOpenTaskDetail = tasksViewModel::openTaskDetail,
                        onToggleComplete = tasksViewModel::toggleComplete,
                        onToggleStar = tasksViewModel::toggleStar,
                        onReorderTask = tasksViewModel::reorderTask,
                        onAddSubtask = tasksViewModel::addSubtask,
                        onToggleSubtask = tasksViewModel::toggleSubtask,
                        onPromoteSubtask = tasksViewModel::promoteSubtask,
                        onMoveSubtask = tasksViewModel::moveSubtask,
                        onToggleCompletedSection = tasksViewModel::toggleCompletedExpanded,
                        onOpenSettings = { portalViewModel.setSettingsVisible(true) },
                        onOpenProfile = { portalViewModel.setProfileScreenVisible(true) },
                        onNavigateHome = portalViewModel::navigateHome
                    )
                }
            }
        }

        // Transient Undo / Status Banner above floating dock
        val activeUndoLabel: String? = when {
            tasksState.undoState != null -> tasksState.undoState?.message
            moneyState.undoDeletedExpense != null -> moneyState.statusBanner
            else -> null
        }
        val activeToastMessage = when {
            activeUndoLabel != null -> activeUndoLabel
            uiState.activeModule == AppModule.MONEY && moneyState.statusBanner != null -> moneyState.statusBanner
            else -> uiState.statusBanner
        }

        val snackbarBottomOffset = if (uiState.activeModule == AppModule.TASKS) 138.dp else 96.dp
        AnimatedVisibility(
            visible = activeToastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = snackbarBottomOffset, start = 24.dp, end = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = tokens.cardSurfaceElevated,
                border = BorderStroke(1.dp, tokens.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = activeToastMessage.orEmpty(),
                        color = tokens.textPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (tasksState.undoState != null) {
                        Text(
                            text = "UNDO",
                            color = tokens.accent,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.clickable { tasksViewModel.undoLastTaskAction() }
                        )
                    } else if (moneyState.undoDeletedExpense != null) {
                        Text(
                            text = "UNDO",
                            color = tokens.accent,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.clickable { moneyViewModel.undoLastDeletedExpense() }
                        )
                    }
                }
            }
        }

        // Smooth floor gradient fade matching active canvas so scrolled content never collides behind the floating pill
        val floorColor = tokens.bottomScrim
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                floorColor.copy(alpha = 0.72f),
                                floorColor.copy(alpha = 0.94f),
                                floorColor
                            )
                        )
                    )
            )
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.navigationBars)
                    .background(floorColor)
            )
        }

        // Tap-to-dismiss dimming scrim behind the roll-up module stack
        AnimatedVisibility(
            visible = uiState.isModuleMenuOpen,
            enter = fadeIn(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(150))
        ) {
            val scrimInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null
                    ) { portalViewModel.setModuleMenuOpen(false) }
            )
        }

        FloatingPillNavBar(
            activeModule = uiState.activeModule,
            activePortalTab = uiState.activeTab,
            activeMoneyTab = moneyState.activeTab,
            activeTasksTab = tasksState.activeTab,
            isModuleMenuOpen = uiState.isModuleMenuOpen,
            onSelectPortalTab = portalViewModel::selectTab,
            onSelectMoneyTab = moneyViewModel::selectTab,
            onSelectTasksTab = tasksViewModel::selectTab,
            onToggleModuleMenu = portalViewModel::toggleModuleMenu,
            onSelectModule = portalViewModel::selectModule,
            onDockRowHeightPxChanged = { dockRowHeightPx = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        AnimatedVisibility(
            visible = uiState.isBootHydrating,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(260))
        ) {
            SlateLoadingScreen(
                themePreset = uiState.themePreset,
                logoMode = uiState.inAppLogoMode,
                statusSubtitle = "Syncing offline vault..."
            )
        }
    }
    }

    // Global Settings Sheet
    if (uiState.showSettingsSheet) {
        SettingsBottomSheet(
            uiState = uiState,
            onDismiss = { portalViewModel.setSettingsVisible(false) },
            onSelectAppearanceMode = portalViewModel::setAppearanceMode,
            onSelectTheme = portalViewModel::setThemePreset,
            onSelectInAppLogoMode = portalViewModel::setInAppLogoMode,
            onSelectLauncherIconMode = portalViewModel::setLauncherIconMode,
            onToggleHapticFeedback = portalViewModel::setHapticFeedbackEnabled,
            onSelectDayOrderScheduleMode = portalViewModel::setDayOrderScheduleMode,
            onTogglePreClassReminders = portalViewModel::setPreClassRemindersEnabled,
            onToggleOngoingClassNotification = portalViewModel::setOngoingClassNotificationEnabled,
            onToggleAttendanceUpdates = portalViewModel::setAttendanceUpdatesEnabled,
            onToggleTaskMoneyDeadlines = portalViewModel::setTaskMoneyDeadlinesEnabled,
            onToggleBackgroundKeepAlive = portalViewModel::setBackgroundKeepAliveEnabled,
            onNotificationPermissionGranted = portalViewModel::onNotificationPermissionGranted,
            onSendTestClassNotification = portalViewModel::sendTestClassNotification,
            onSaveSemesterStartDate = portalViewModel::setSemesterStartDate,
            onSaveCustomApiUrl = portalViewModel::setCustomApiBaseUrl,
            onFetchCustomApiNow = { url ->
                portalViewModel.syncWithApi(uiState.lastEmail, "", customApiUrlOverride = url)
            },
            onFetchCustomMessNow = { url -> portalViewModel.fetchCustomMessMenuNow(url) },
            onOpenSyncDialog = portalViewModel::requestManualPortalSync,
            onExportJson = { exportLauncher.launch("slate_backup.json") },
            onImportJson = { importLauncher.launch(arrayOf("application/json", "*/*")) },
            onBackupVaultNow = portalViewModel::backupNowToVault,
            onRestoreFromVault = portalViewModel::restoreFromVault,
            onSaveGlobalReminderCadence = portalViewModel::setGlobalReminderCadence,
            onOpenPermissions = {
                portalViewModel.setSettingsVisible(false)
                portalViewModel.openPermissionsOnboarding()
            },
            onSignOutAndWipe = portalViewModel::signOutAndWipePortalData,
            onResetMoneyData = moneyViewModel::resetMoneyData,
            onResetTasksData = tasksViewModel::resetTasksData,
            onResetSample = {
                portalViewModel.resetToSampleData()
                portalViewModel.setSettingsVisible(false)
            }
        )
    }

    if (uiState.showLoginDialog) {
        val savedCreds = portalViewModel.getSavedPortalCredentials()
        LoginSyncDialog(
            initialRegisterId = uiState.lastEmail,
            emailHint = uiState.lastPortalEmailHint.ifBlank { uiState.snapshot.profile.email },
            savedPortalCredentials = savedCreds,
            customApiBaseUrl = uiState.customApiBaseUrl,
            portalBackendMode = uiState.portalBackendMode,
            isSessionExpired = uiState.isSessionExpired,
            captchaImageBytes = uiState.captchaImageBytes,
            isLoadingCaptcha = uiState.isLoadingCaptcha,
            captchaError = uiState.captchaError,
            syncState = uiState.syncState,
            onDismiss = { portalViewModel.setLoginDialogVisible(false) },
            onLoadCaptcha = portalViewModel::loadPortalCaptcha,
            onClearSyncError = portalViewModel::clearSyncStateError,
            onCapturePortalCredentials = portalViewModel::savePortalCredentials,
            onSyncCustomApi = { id, pwd -> portalViewModel.syncWithApi(id, pwd) },
            onSubmitStudentPortalCaptcha = { id, pwd, captcha ->
                portalViewModel.syncWithApi(id, pwd, captchaText = captcha, customApiUrlOverride = "")
            },
            onPortalSyncing = portalViewModel::setPortalSyncing,
            onPortalSyncError = portalViewModel::setPortalSyncError,
            onAuthenticatedSnapshot = portalViewModel::applyAuthenticatedSnapshot,
            onAuthenticatedPortalData = { id, cookies, home, prof, att, marks, tt ->
                portalViewModel.syncWithAuthenticatedPortal(
                    registerOrNetId = id,
                    cookieHeader = cookies,
                    portalHomeHtml = home,
                    profileHtml = prof,
                    attendanceHtml = att,
                    marksHtml = marks,
                    timetableHtml = tt
                )
            },
            onOpenSettings = { portalViewModel.setSettingsVisible(true) },
            onOpenJsonImport = { importLauncher.launch(arrayOf("application/json", "*/*")) }
        )
    }

    val messEditTarget = uiState.messEditTarget
    if (messEditTarget != null) {
        val editingMenu = uiState.weeklyMessMenu.firstOrNull { it.dayOfWeek == messEditTarget.dayOfWeek }
            ?: SrmMessMenuProvider.defaultWeeklyMenu().first { it.dayOfWeek == messEditTarget.dayOfWeek }
        val currentItems = when (messEditTarget.mealType) {
            MessMealType.BREAKFAST -> editingMenu.breakfast
            MessMealType.LUNCH -> editingMenu.lunch
            MessMealType.SNACKS -> editingMenu.snacks
            MessMealType.DINNER -> editingMenu.dinner
        }
        EditMessMenuDialog(
            dayOfWeek = messEditTarget.dayOfWeek,
            mealType = messEditTarget.mealType,
            currentItems = currentItems,
            hasCustomApi = uiState.customApiBaseUrl.isNotBlank(),
            onDismiss = portalViewModel::dismissMessMenuEditor,
            onSave = { rawText ->
                portalViewModel.saveMessMenuMeal(messEditTarget.dayOfWeek, messEditTarget.mealType, rawText)
            },
            onResetAll = portalViewModel::resetMessMenu,
            onFetchCustomApi = { portalViewModel.fetchCustomMessMenuNow() }
        )
    }

    // Money & Splits Bottom Sheets / Dialogs
    if (moneyState.showExpenseSheet) {
        LogExpenseBottomSheet(
            editingExpense = moneyState.editingExpense,
            onDismiss = moneyViewModel::dismissExpenseSheet,
            onSave = moneyViewModel::saveExpense,
            onRequestDelete = moneyViewModel::requestDeleteExpense
        )
    }

    if (moneyState.showSplitSheet) {
        val existingFriends = remember(moneyState.splits) {
            moneyState.splits.map { it.friendName.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
        }
        AddSplitBottomSheet(
            editingSplit = moneyState.editingSplit,
            prefilledFriend = moneyState.prefilledSplitFriend,
            existingFriends = existingFriends,
            globalReminderCadence = uiState.globalReminderCadence,
            onDismiss = moneyViewModel::dismissSplitSheet,
            onSave = moneyViewModel::saveSplit,
            onDeleteSplit = moneyViewModel::deleteSplit
        )
    }

    if (moneyState.showBillReminderSheet) {
        BillReminderBottomSheet(
            editingReminder = moneyState.editingBillReminder,
            globalReminderCadence = uiState.globalReminderCadence,
            onDismiss = moneyViewModel::dismissBillReminderSheet,
            onSave = { id, title, amount, type, dueMs, mins, rec, overrideCfg ->
                moneyViewModel.saveBillReminder(
                    id = id,
                    rawTitle = title,
                    amount = amount,
                    type = type,
                    dueDateMillis = dueMs,
                    reminderTimeMinutes = mins,
                    recurrence = rec,
                    reminderCadenceOverride = overrideCfg
                )
            },
            onDelete = moneyViewModel::deleteBillReminder
        )
    }

    if (moneyState.showWalletSheet) {
        EditBalancesBottomSheet(
            currentUpiBalance = moneyState.walletBalances.upiBalance,
            currentCashBalance = moneyState.walletBalances.cashBalance,
            onDismiss = moneyViewModel::dismissWalletSheet,
            onSaveExact = moneyViewModel::saveWalletBalances,
            onTopUp = moneyViewModel::topUpWallet
        )
    }

    if (moneyState.showBudgetDialog) {
        MonthlyBudgetDialog(
            currentBudget = moneyState.monthlyBudget,
            onDismiss = moneyViewModel::dismissBudgetDialog,
            onSave = moneyViewModel::saveMonthlyBudget
        )
    }

    if (moneyState.showAllowanceDialog) {
        AddAllowanceDialog(
            onDismiss = moneyViewModel::dismissAllowanceDialog,
            onSave = moneyViewModel::addAllowance
        )
    }

    moneyState.confirmingDeleteExpense?.let { target ->
        ConfirmMoneyActionDialog(
            title = "Delete Expense?",
            message = "Remove \"${target.title}\" (${MoneyFormatters.formatInr(target.amount)})? You can undo right after.",
            confirmLabel = "Delete",
            isDestructive = true,
            onDismiss = moneyViewModel::cancelDeleteExpense,
            onConfirm = { moneyViewModel.confirmDeleteExpense(target) }
        )
    }

    moneyState.confirmingSettleFriend?.let { summary ->
        ConfirmSettleFriendDialog(
            friendName = summary.displayName,
            openEntriesCount = summary.items.size,
            netBalance = summary.netBalance,
            onDismiss = moneyViewModel::cancelSettleFriend,
            onConfirm = { mode -> moneyViewModel.confirmSettleFriend(summary, mode) }
        )
    }

    // Tasks Bottom Sheets / Dialogs
    if (tasksState.isQuickCreateSheetOpen) {
        QuickCreateTaskBottomSheet(
            lists = tasksState.lists,
            defaultListId = tasksState.selectedListId,
            initialStarred = tasksState.activeTab == com.srm.academia.data.model.TasksTab.STARRED,
            initialDueDateMillis = tasksState.preselectedDueDateMillis,
            globalReminderCadence = uiState.globalReminderCadence,
            onDismiss = tasksViewModel::closeQuickCreateSheet,
            onCreate = tasksViewModel::createTask
        )
    }

    tasksState.editingTask?.let { editing ->
        TaskDetailBottomSheet(
            task = editing,
            lists = tasksState.lists,
            globalReminderCadence = uiState.globalReminderCadence,
            onDismiss = tasksViewModel::closeTaskDetail,
            onSave = tasksViewModel::saveEditedTask,
            onDelete = tasksViewModel::deleteTask,
            onStopRepeating = tasksViewModel::stopRepeating,
            onCompletePermanently = tasksViewModel::completeTaskPermanently,
            onMoveToList = tasksViewModel::moveTaskToList,
            onAddSubtask = tasksViewModel::addSubtask,
            onToggleSubtask = tasksViewModel::toggleSubtask,
            onDeleteSubtask = tasksViewModel::deleteSubtask,
            onPromoteSubtask = tasksViewModel::promoteSubtask
        )
    }

    if (tasksState.isNewListDialogOpen) {
        TaskListNameDialog(
            title = "New Task List",
            initialName = "",
            confirmLabel = "Create",
            onDismiss = tasksViewModel::closeNewListDialog,
            onConfirm = tasksViewModel::createList
        )
    }

    tasksState.renamingList?.let { listToRename ->
        TaskListNameDialog(
            title = "Rename List",
            initialName = listToRename.name,
            confirmLabel = "Save",
            onDismiss = tasksViewModel::closeRenameListDialog,
            onConfirm = { newName -> tasksViewModel.renameList(listToRename.id, newName) }
        )
    }

    if (uiState.showFacultyFinder) {
        val facultyUiState by portalViewModel.facultyUiState.collectAsStateWithLifecycle()
        val facultyQuery by portalViewModel.facultyQuery.collectAsStateWithLifecycle()
        FacultyFinderDialog(
            facultyUiState = facultyUiState,
            searchQuery = facultyQuery,
            onQueryChange = portalViewModel::updateFacultyQuery,
            onRetryDirectoryLoad = portalViewModel::retryFacultyDirectoryLoad,
            onSelectFaculty = portalViewModel::selectFacultyProfile,
            onClearSelectedFaculty = portalViewModel::clearSelectedFacultyProfile,
            onDismiss = { portalViewModel.setFacultyFinderVisible(false) }
        )
    }

    if (uiState.showPermissionsOnboarding && !uiState.isBootHydrating) {
        PermissionsOnboardingDialog(
            onDismiss = { portalViewModel.dismissPermissionsOnboarding(markCompleted = true) },
            onNotificationPermissionGranted = portalViewModel::onNotificationPermissionGranted
        )
    }
}
