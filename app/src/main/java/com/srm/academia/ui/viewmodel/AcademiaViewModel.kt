/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.srm.academia.data.local.AcademiaDatabase
import com.srm.academia.data.local.PortalBackendMode
import com.srm.academia.data.local.PortalSessionDiagnostics
import com.srm.academia.data.local.PortalSessionStore
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.local.SampleDataProvider
import com.srm.academia.data.local.SlateVaultStorage
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.AppModule
import com.srm.academia.data.model.AppTab
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MessMealType
import com.srm.academia.data.model.SyncState
import com.srm.academia.data.remote.FacultyDirectoryRepository
import com.srm.academia.data.remote.PortalSyncWorker
import com.srm.academia.data.remote.SilentSessionStatus
import com.srm.academia.data.repository.AcademiaRepository
import com.srm.academia.domain.CourseMarkSimulation
import com.srm.academia.domain.FacultyFinderPipeline
import com.srm.academia.domain.FacultyProfile
import com.srm.academia.domain.FacultySearchEngine
import com.srm.academia.domain.FacultyUiState
import com.srm.academia.domain.PortalSyncPolicy
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.domain.TodayDayOrderStatus
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.notifications.SlateDeadlineScheduler
import com.srm.academia.ui.components.DayOrderScheduleMode
import com.srm.academia.ui.components.InAppLogoMode
import com.srm.academia.ui.components.LauncherIconMode
import com.srm.academia.ui.components.LauncherIconSwitcher
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.AppearanceMode
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.widgets.SlateWidgetUpdater
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MessMenuEditTarget(
    val dayOfWeek: Int,
    val mealType: MessMealType
)

data class AcademiaUiState(
    val snapshot: AcademiaSnapshot = SampleDataProvider.createGuestSnapshot(),
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val themePreset: ThemePreset = ThemePreset.ROYAL_VIOLET,
    val inAppLogoMode: InAppLogoMode = InAppLogoMode.AUTO,
    val launcherIconMode: LauncherIconMode = LauncherIconMode.DARK,
    val hapticFeedbackEnabled: Boolean = true,
    val dayOrderScheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4,
    val lastPortalSyncMs: Long = 0L,
    val isBootHydrating: Boolean = true,
    val isRefreshingPortal: Boolean = false,
    val lastEmail: String = "",
    val customApiBaseUrl: String = "",
    val semesterStartDateIso: String = "",
    val weeklyMessMenu: List<DayMessMenu> = SrmMessMenuProvider.defaultWeeklyMenu(),
    val preClassRemindersEnabled: Boolean = true,
    val ongoingClassNotificationEnabled: Boolean = true,
    val attendanceUpdatesEnabled: Boolean = true,
    val taskMoneyDeadlinesEnabled: Boolean = true,
    val activeModule: AppModule = AppModule.PORTAL,
    val activeTab: AppTab = AppTab.DASHBOARD,
    val todayDayOrderStatus: TodayDayOrderStatus = SrmDayOrderEngine.resolveTodayStatus(),
    val previewDayOrder: Int? = SrmDayOrderEngine.resolveTodayStatus().dayOrder,
    val selectedDayOrder: Int = SrmDayOrderEngine.resolveTodayStatus().dayOrder ?: 1,
    val simulatedSkipDays: Int = 0,
    val simulatedCourseMarks: Map<String, CourseMarkSimulation> = emptyMap(),
    val isMarksSimulatorOpen: Boolean = false,
    val syncState: SyncState = SyncState.Idle,
    val showSettingsSheet: Boolean = false,
    val showLoginDialog: Boolean = false,
    val showProfileScreen: Boolean = false,
    val showFacultyFinder: Boolean = false,
    val showPermissionsOnboarding: Boolean = false,
    val onboardingCompleted: Boolean = true,
    val globalReminderCadence: ReminderCadenceConfig = ReminderCadenceConfig(),
    val isModuleMenuOpen: Boolean = false,
    val messEditTarget: MessMenuEditTarget? = null,
    val captchaImageBytes: ByteArray? = null,
    val isLoadingCaptcha: Boolean = false,
    val captchaError: String? = null,
    val isSessionExpired: Boolean = false,
    val portalBackendMode: PortalBackendMode = PortalBackendMode.AUTO,
    val lastPortalEmailHint: String = "",
    val backgroundKeepAliveEnabled: Boolean = true,
    val sessionDiagnostics: PortalSessionDiagnostics = PortalSessionDiagnostics(),
    val statusBanner: String? = null,
    val lastVaultBackupMs: Long = 0L
) {
    val canNavigateBack: Boolean
        get() = isModuleMenuOpen ||
            messEditTarget != null ||
            showPermissionsOnboarding ||
            showFacultyFinder ||
            showLoginDialog ||
            showSettingsSheet ||
            showProfileScreen ||
            activeTab != AppTab.DASHBOARD ||
            activeModule != AppModule.PORTAL
}

class AcademiaViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionStore = PortalSessionStore(application)
    private val repository = AcademiaRepository(
        dao = AcademiaDatabase.getInstance(application).academiaDao(),
        preferences = PreferencesManager(application),
        sessionStore = sessionStore,
        appContext = application
    )
    private val facultyDirectoryRepository = FacultyDirectoryRepository(application)

    @Volatile
    private var lastPortalTouchMs: Long = sessionStore.cookieJar.getLastPortalTouchMs()

    private val localUiState = MutableStateFlow(LocalInteractionState())

    private data class LocalInteractionState(
        val activeModule: AppModule = AppModule.PORTAL,
        val activeTab: AppTab = AppTab.DASHBOARD,
        val selectedDayOrderOverride: Int? = null,
        val simulatedSkipDays: Int = 0,
        val simulatedCourseMarks: Map<String, CourseMarkSimulation> = emptyMap(),
        val isMarksSimulatorOpen: Boolean = false,
        val syncState: SyncState = SyncState.Idle,
        val showSettingsSheet: Boolean = false,
        val showLoginDialog: Boolean = false,
        val showProfileScreen: Boolean = false,
        val profileReturnModule: AppModule? = null,
        val showFacultyFinder: Boolean = false,
        val showPermissionsOnboarding: Boolean = false,
        val isModuleMenuOpen: Boolean = false,
        val isBootHydrating: Boolean = true,
        val isRefreshingPortal: Boolean = false,
        val messEditTarget: MessMenuEditTarget? = null,
        val captchaImageBytes: ByteArray? = null,
        val isLoadingCaptcha: Boolean = false,
        val captchaError: String? = null,
        val isSessionExpired: Boolean = false,
        val statusBanner: String? = null
    )

    private data class SettingsDataBundle(
        val appearanceMode: AppearanceMode,
        val themePreset: ThemePreset,
        val inAppLogoMode: InAppLogoMode,
        val launcherIconMode: LauncherIconMode,
        val hapticFeedbackEnabled: Boolean,
        val dayOrderScheduleMode: DayOrderScheduleMode,
        val lastPortalSyncMs: Long,
        val lastEmail: String,
        val customApiUrl: String,
        val semesterStartDateIso: String,
        val weeklyMessMenu: List<DayMessMenu>,
        val preClassRemindersEnabled: Boolean,
        val ongoingClassNotificationEnabled: Boolean,
        val attendanceUpdatesEnabled: Boolean,
        val taskMoneyDeadlinesEnabled: Boolean,
        val globalReminderCadence: ReminderCadenceConfig,
        val onboardingCompleted: Boolean,
        val portalBackendMode: PortalBackendMode,
        val persistedSessionExpired: Boolean,
        val lastPortalEmailHint: String,
        val backgroundKeepAliveEnabled: Boolean,
        val sessionDiagnostics: PortalSessionDiagnostics
    )

    private data class SettingsCoreBundle(
        val themePreset: ThemePreset,
        val lastEmail: String,
        val customApiUrl: String,
        val semesterStartDateIso: String,
        val weeklyMessMenu: List<DayMessMenu>
    )

    private data class SettingsSlatePrefsBundle(
        val inAppLogoMode: InAppLogoMode,
        val launcherIconMode: LauncherIconMode,
        val hapticFeedbackEnabled: Boolean,
        val dayOrderScheduleMode: DayOrderScheduleMode,
        val lastPortalSyncMs: Long,
        val globalReminderCadence: ReminderCadenceConfig,
        val onboardingCompleted: Boolean,
        val portalBackendMode: PortalBackendMode,
        val persistedSessionExpired: Boolean,
        val lastPortalEmailHint: String,
        val backgroundKeepAliveEnabled: Boolean,
        val sessionDiagnostics: PortalSessionDiagnostics
    )

    private data class PortalSessionPrefsMeta(
        val mode: PortalBackendMode,
        val expired: Boolean,
        val emailHint: String,
        val keepAliveEnabled: Boolean,
        val diagnostics: PortalSessionDiagnostics
    )

    private val slatePrefsBundleFlow = combine(
        combine(
            repository.inAppLogoModeFlow,
            repository.launcherIconModeFlow,
            repository.hapticFeedbackEnabledFlow,
            repository.dayOrderScheduleModeFlow,
            repository.lastPortalSyncMsFlow
        ) { logoMode, iconMode, hapticEnabled, scheduleMode, lastSyncMs ->
            SlateHaptics.setEnabled(hapticEnabled)
            SettingsSlatePrefsBundle(
                inAppLogoMode = logoMode,
                launcherIconMode = iconMode,
                hapticFeedbackEnabled = hapticEnabled,
                dayOrderScheduleMode = scheduleMode,
                lastPortalSyncMs = lastSyncMs,
                globalReminderCadence = ReminderCadenceConfig(),
                onboardingCompleted = true,
                portalBackendMode = PortalBackendMode.AUTO,
                persistedSessionExpired = false,
                lastPortalEmailHint = "",
                backgroundKeepAliveEnabled = true,
                sessionDiagnostics = PortalSessionDiagnostics()
            )
        },
        repository.globalReminderCadenceFlow,
        repository.onboardingCompletedFlow,
        combine(
            repository.portalBackendModeFlow,
            repository.portalSessionExpiredFlow,
            repository.lastPortalEmailHintFlow,
            repository.backgroundKeepAliveEnabledFlow,
            repository.portalSessionDiagnosticsFlow
        ) { mode, expired, emailHint, keepAliveEnabled, diagnostics ->
            PortalSessionPrefsMeta(mode, expired, emailHint, keepAliveEnabled, diagnostics)
        }
    ) { base, cadence, onboardingDone, portalMeta ->
        base.copy(
            globalReminderCadence = cadence,
            onboardingCompleted = onboardingDone,
            portalBackendMode = portalMeta.mode,
            persistedSessionExpired = portalMeta.expired,
            lastPortalEmailHint = portalMeta.emailHint,
            backgroundKeepAliveEnabled = portalMeta.keepAliveEnabled,
            sessionDiagnostics = portalMeta.diagnostics
        )
    }

    private data class SettingsNotifTogglesBundle(
        val preClassEnabled: Boolean,
        val ongoingEnabled: Boolean,
        val attendanceUpdatesEnabled: Boolean,
        val taskMoneyDeadlinesEnabled: Boolean
    )

    private val notifTogglesBundleFlow = combine(
        repository.preClassRemindersEnabledFlow,
        repository.ongoingClassNotificationEnabledFlow,
        repository.attendanceUpdatesEnabledFlow,
        repository.taskMoneyDeadlinesEnabledFlow
    ) { preClass, ongoing, attendanceUpdates, taskMoneyDeadlines ->
        SettingsNotifTogglesBundle(
            preClassEnabled = preClass,
            ongoingEnabled = ongoing,
            attendanceUpdatesEnabled = attendanceUpdates,
            taskMoneyDeadlinesEnabled = taskMoneyDeadlines
        )
    }

    private val settingsFlow = combine(
        combine(
            repository.themePresetFlow,
            repository.lastEmailFlow,
            repository.customApiBaseUrlFlow,
            repository.semesterStartDateFlow,
            repository.messMenuFlow
        ) { themePreset, lastEmail, customApiUrl, semesterStartDateIso, messMenu ->
            SettingsCoreBundle(themePreset, lastEmail, customApiUrl, semesterStartDateIso, messMenu)
        },
        repository.appearanceModeFlow,
        notifTogglesBundleFlow,
        slatePrefsBundleFlow
    ) { core, appearanceMode, notifToggles, slatePrefs ->
        SettingsDataBundle(
            appearanceMode = appearanceMode,
            themePreset = core.themePreset,
            inAppLogoMode = slatePrefs.inAppLogoMode,
            launcherIconMode = slatePrefs.launcherIconMode,
            hapticFeedbackEnabled = slatePrefs.hapticFeedbackEnabled,
            dayOrderScheduleMode = slatePrefs.dayOrderScheduleMode,
            lastPortalSyncMs = slatePrefs.lastPortalSyncMs,
            lastEmail = core.lastEmail,
            customApiUrl = core.customApiUrl,
            semesterStartDateIso = core.semesterStartDateIso,
            weeklyMessMenu = core.weeklyMessMenu,
            preClassRemindersEnabled = notifToggles.preClassEnabled,
            ongoingClassNotificationEnabled = notifToggles.ongoingEnabled,
            attendanceUpdatesEnabled = notifToggles.attendanceUpdatesEnabled,
            taskMoneyDeadlinesEnabled = notifToggles.taskMoneyDeadlinesEnabled,
            globalReminderCadence = slatePrefs.globalReminderCadence,
            onboardingCompleted = slatePrefs.onboardingCompleted,
            portalBackendMode = slatePrefs.portalBackendMode,
            persistedSessionExpired = slatePrefs.persistedSessionExpired,
            lastPortalEmailHint = slatePrefs.lastPortalEmailHint,
            backgroundKeepAliveEnabled = slatePrefs.backgroundKeepAliveEnabled,
            sessionDiagnostics = slatePrefs.sessionDiagnostics
        )
    }

    val uiState: StateFlow<AcademiaUiState> = combine(
        repository.snapshotFlow,
        settingsFlow,
        localUiState,
        SlateVaultStorage.lastBackupEpochMsFlow
    ) { snapshotOrNull, settings, local, lastVaultBackupMs ->
        val rawSnapshot = snapshotOrNull ?: SampleDataProvider.createGuestSnapshot()
        val today = LocalDate.now()
        val parsedSemStart = SrmDayOrderEngine.parseIsoDateOrNull(settings.semesterStartDateIso)
        val livePortalDo = if (!rawSnapshot.isSampleData && rawSnapshot.timeline.currentDayOrder in 1..5) {
            rawSnapshot.timeline.currentDayOrder
        } else {
            null
        }
        val todayStatus = SrmDayOrderEngine.resolveTodayStatus(
            today = today,
            semesterStartDate = parsedSemStart,
            livePortalDayOrder = livePortalDo,
            scheduleMode = settings.dayOrderScheduleMode
        )
        val normalizedCalendar = SrmDayOrderEngine.buildMonthCalendar(
            today = today,
            semesterStartDate = parsedSemStart,
            existingDays = rawSnapshot.calendarDays,
            livePortalTodayDo = todayStatus.dayOrder,
            scheduleMode = settings.dayOrderScheduleMode
        )
        val snapshot = rawSnapshot.copy(
            calendarDays = normalizedCalendar,
            timeline = rawSnapshot.timeline.copy(
                currentDayOrder = todayStatus.dayOrder ?: 0,
                lastWorkingDayLabel = if (parsedSemStart != null && !today.isBefore(parsedSemStart)) {
                    parsedSemStart.toString()
                } else {
                    "Dec 7"
                },
                remainingHolidays = normalizedCalendar.count { it.isHoliday }
            )
        )
        val effectivePreviewDo: Int? = local.selectedDayOrderOverride ?: todayStatus.dayOrder

        AcademiaUiState(
            snapshot = snapshot,
            appearanceMode = settings.appearanceMode,
            themePreset = settings.themePreset,
            inAppLogoMode = settings.inAppLogoMode,
            launcherIconMode = settings.launcherIconMode,
            hapticFeedbackEnabled = settings.hapticFeedbackEnabled,
            dayOrderScheduleMode = settings.dayOrderScheduleMode,
            lastPortalSyncMs = settings.lastPortalSyncMs,
            isBootHydrating = local.isBootHydrating,
            isRefreshingPortal = local.isRefreshingPortal,
            lastEmail = settings.lastEmail,
            customApiBaseUrl = settings.customApiUrl,
            semesterStartDateIso = settings.semesterStartDateIso,
            weeklyMessMenu = settings.weeklyMessMenu,
            preClassRemindersEnabled = settings.preClassRemindersEnabled,
            ongoingClassNotificationEnabled = settings.ongoingClassNotificationEnabled,
            attendanceUpdatesEnabled = settings.attendanceUpdatesEnabled,
            taskMoneyDeadlinesEnabled = settings.taskMoneyDeadlinesEnabled,
            activeModule = local.activeModule,
            activeTab = local.activeTab,
            todayDayOrderStatus = todayStatus,
            previewDayOrder = effectivePreviewDo,
            selectedDayOrder = effectivePreviewDo ?: 1,
            simulatedSkipDays = local.simulatedSkipDays,
            simulatedCourseMarks = local.simulatedCourseMarks,
            isMarksSimulatorOpen = local.isMarksSimulatorOpen,
            syncState = local.syncState,
            showSettingsSheet = local.showSettingsSheet,
            showLoginDialog = local.showLoginDialog,
            showProfileScreen = local.showProfileScreen,
            showFacultyFinder = local.showFacultyFinder,
            showPermissionsOnboarding = local.showPermissionsOnboarding,
            onboardingCompleted = settings.onboardingCompleted,
            globalReminderCadence = settings.globalReminderCadence,
            isModuleMenuOpen = local.isModuleMenuOpen,
            messEditTarget = local.messEditTarget,
            captchaImageBytes = local.captchaImageBytes,
            isLoadingCaptcha = local.isLoadingCaptcha,
            captchaError = local.captchaError,
            isSessionExpired = local.isSessionExpired || settings.persistedSessionExpired,
            portalBackendMode = settings.portalBackendMode,
            lastPortalEmailHint = settings.lastPortalEmailHint,
            backgroundKeepAliveEnabled = settings.backgroundKeepAliveEnabled,
            sessionDiagnostics = settings.sessionDiagnostics,
            statusBanner = local.statusBanner,
            lastVaultBackupMs = lastVaultBackupMs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AcademiaUiState(
            appearanceMode = PreferencesManager.getAppearanceModeSync(application),
            themePreset = PreferencesManager.getThemePresetSync(application)
        )
    )

    init {
        SlateVaultStorage.initTimestamp(application)
        viewModelScope.launch {
            var hydratedSnap: com.srm.academia.data.model.AcademiaSnapshot? = null
            var customUrl = ""
            var lastSyncMs = 0L
            var alreadyExpired = false
            var keepAliveEnabled = true
            try {
                val restoredFromVault = SlateVaultStorage.autoRestoreIfInternalEmpty(getApplication())
                repository.syncThemeMirror()
                repository.seedIfEmpty()
                if (restoredFromVault) {
                    localUiState.update {
                        it.copy(statusBanner = "Restored Tasks & Money from Slate Vault")
                    }
                }
                hydratedSnap = repository.snapshotFlow.firstOrNull()
                customUrl = repository.customApiBaseUrlFlow.firstOrNull().orEmpty()
                lastSyncMs = repository.lastPortalSyncMsFlow.firstOrNull() ?: 0L
                alreadyExpired = repository.portalSessionExpiredFlow.firstOrNull() ?: false
                keepAliveEnabled = repository.backgroundKeepAliveEnabledFlow.firstOrNull() ?: true
                val hasActiveSignedIn = hydratedSnap != null &&
                    !hydratedSnap.isSampleData &&
                    hasResumablePortalAuth(customUrl)
                if (PortalSyncPolicy.shouldScheduleBackgroundKeepAlive(
                        hasSignedInSession = hasActiveSignedIn,
                        keepAliveEnabled = keepAliveEnabled,
                        isSessionExpired = alreadyExpired
                    )
                ) {
                    PortalSyncWorker.schedulePeriodicSync(application)
                } else {
                    PortalSyncWorker.cancelScheduledSync(application)
                }
                ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                SlateDeadlineScheduler.rescheduleAll(getApplication())
            } finally {
                val onboardingDone = repository.onboardingCompletedFlow.firstOrNull() ?: false
                localUiState.update {
                    it.copy(
                        isBootHydrating = false,
                        showPermissionsOnboarding = !onboardingDone
                    )
                }
            }
            // Cache-first UI is now interactive; refresh portal data asynchronously only when cooldown elapsed and not already known expired.
            val currentSnap = hydratedSnap
            val (savedId, savedPwd) = sessionStore.getSavedCredentials()
            val hasCreds = savedId.isNotBlank() && savedPwd.isNotEmpty()
            val skipKnownExpired = alreadyExpired && customUrl.isBlank() && !hasCreds
            val shouldSyncOnBoot = !skipKnownExpired && currentSnap != null && PortalSyncPolicy.shouldTriggerOnStartSync(
                lastSyncEpochMs = lastSyncMs,
                nowEpochMs = System.currentTimeMillis(),
                hasSignedInSession = !currentSnap.isSampleData && hasResumablePortalAuth(customUrl),
                isSyncInProgress = repository.isSyncLocked || localUiState.value.isRefreshingPortal
            )
            if (shouldSyncOnBoot) {
                launch {
                    performSilentRefresh(fallbackUserId = currentSnap!!.profile.registerNumber, showFeedback = false)
                }
            }
        }
    }

    private suspend fun performSilentRefresh(fallbackUserId: String, showFeedback: Boolean) {
        localUiState.update { it.copy(isRefreshingPortal = true) }
        try {
            val silent = repository.trySilentBackgroundSync(fallbackUserId)
            when (silent.status) {
                SilentSessionStatus.SYNCED -> {
                    val now = System.currentTimeMillis()
                    lastPortalTouchMs = now
                    sessionStore.cookieJar.recordPortalTouchMs(now)
                    ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                    SlateWidgetUpdater.updateAll(getApplication())
                    localUiState.update {
                        it.copy(
                            isSessionExpired = false,
                            statusBanner = if (showFeedback) "Portal synced silently" else it.statusBanner
                        )
                    }
                }
                SilentSessionStatus.EXPIRED,
                SilentSessionStatus.INVALID_CREDENTIALS -> {
                    localUiState.update { it.copy(isSessionExpired = true) }
                }
                SilentSessionStatus.PARSE_ERROR -> {
                    if (showFeedback) {
                        localUiState.update { it.copy(statusBanner = "Portal response unreadable • Showing cached data") }
                    }
                }
                SilentSessionStatus.NO_SAVED_SESSION -> Unit
                SilentSessionStatus.NETWORK_UNAVAILABLE -> {
                    if (showFeedback) {
                        localUiState.update { it.copy(statusBanner = "Offline: showing cached Portal data") }
                    }
                }
            }
        } finally {
            localUiState.update { it.copy(isRefreshingPortal = false) }
        }
    }

    fun requestManualPortalSync() {
        val state = uiState.value
        if (repository.isSyncLocked || state.isRefreshingPortal) return
        val (savedId, savedPwd) = sessionStore.getSavedCredentials()
        val hasCreds = savedId.isNotBlank() && savedPwd.isNotEmpty()
        if (PortalSyncPolicy.shouldOpenLoginDirectlyOnManualSync(
                isSampleData = state.snapshot.isSampleData,
                hasResumableAuth = hasResumablePortalAuth(state.customApiBaseUrl),
                isKnownExpired = state.isSessionExpired,
                hasCustomApiUrl = state.customApiBaseUrl.isNotBlank(),
                hasSavedCredentials = hasCreds
            )
        ) {
            localUiState.update {
                it.copy(
                    showSettingsSheet = false,
                    showLoginDialog = true,
                    isModuleMenuOpen = false
                )
            }
            return
        }
        viewModelScope.launch {
            localUiState.update { it.copy(isRefreshingPortal = true) }
            try {
                val silent = repository.trySilentBackgroundSync(state.snapshot.profile.registerNumber)
                when (silent.status) {
                    SilentSessionStatus.SYNCED -> {
                        val now = System.currentTimeMillis()
                        lastPortalTouchMs = now
                        sessionStore.cookieJar.recordPortalTouchMs(now)
                        ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                        SlateWidgetUpdater.updateAll(getApplication())
                        val syncedSnap = silent.snapshot
                        val msg = if (syncedSnap != null) {
                            "Synced ${syncedSnap.profile.name} (${syncedSnap.attendance.size} courses)"
                        } else {
                            "Portal synced"
                        }
                        localUiState.update {
                            it.copy(
                                isSessionExpired = false,
                                statusBanner = msg
                            )
                        }
                    }
                    SilentSessionStatus.EXPIRED,
                    SilentSessionStatus.INVALID_CREDENTIALS,
                    SilentSessionStatus.NO_SAVED_SESSION -> {
                        localUiState.update {
                            it.copy(
                                isSessionExpired = silent.status != SilentSessionStatus.NO_SAVED_SESSION,
                                showSettingsSheet = false,
                                showLoginDialog = true,
                                isModuleMenuOpen = false
                            )
                        }
                    }
                    SilentSessionStatus.NETWORK_UNAVAILABLE -> {
                        localUiState.update {
                            it.copy(statusBanner = "Network unavailable • Showing cached data")
                        }
                    }
                    SilentSessionStatus.PARSE_ERROR -> {
                        localUiState.update {
                            it.copy(statusBanner = "Portal response unreadable • Showing cached data")
                        }
                    }
                }
            } finally {
                localUiState.update { it.copy(isRefreshingPortal = false) }
            }
        }
    }

    private fun hasResumablePortalAuth(customApiBaseUrl: String): Boolean {
        if (sessionStore.cookieJar.hasSavedSession()) return true
        if (customApiBaseUrl.isNotBlank()) {
            val (id, pwd) = sessionStore.getSavedCredentials()
            return id.isNotBlank() && pwd.isNotEmpty()
        }
        return false
    }

    suspend fun runForegroundKeepAliveIfDue() {
        val state = uiState.value
        if (!state.backgroundKeepAliveEnabled) return
        val hasActiveSession = !state.snapshot.isSampleData &&
            sessionStore.cookieJar.hasSavedSession() &&
            state.customApiBaseUrl.isBlank()
        val lastTouch = maxOf(
            lastPortalTouchMs,
            sessionStore.cookieJar.getLastPortalTouchMs(),
            state.lastPortalSyncMs
        )
        val shouldPing = PortalSyncPolicy.shouldRunForegroundKeepAlive(
            lastPortalTouchEpochMs = lastTouch,
            nowEpochMs = System.currentTimeMillis(),
            hasSignedInSession = hasActiveSession,
            isSessionExpired = state.isSessionExpired,
            isSyncInProgress = repository.isSyncLocked ||
                state.isRefreshingPortal ||
                state.syncState is SyncState.Syncing
        )
        if (!shouldPing) return

        when (repository.pingPortalKeepAlive()) {
            SilentSessionStatus.SYNCED -> {
                lastPortalTouchMs = System.currentTimeMillis()
            }
            SilentSessionStatus.EXPIRED,
            SilentSessionStatus.INVALID_CREDENTIALS -> {
                localUiState.update { it.copy(isSessionExpired = true) }
            }
            SilentSessionStatus.NETWORK_UNAVAILABLE,
            SilentSessionStatus.PARSE_ERROR,
            SilentSessionStatus.NO_SAVED_SESSION -> Unit
        }
    }

    fun onAppResume() {
        viewModelScope.launch {
            runForegroundKeepAliveIfDue()
        }
        triggerOnStartAutoSyncIfNeeded()
    }

    fun triggerOnStartAutoSyncIfNeeded() {
        val state = uiState.value
        val (savedId, savedPwd) = sessionStore.getSavedCredentials()
        val hasCreds = savedId.isNotBlank() && savedPwd.isNotEmpty()
        if (state.isSessionExpired && state.customApiBaseUrl.isBlank() && !hasCreds) return
        val hasSignedSession = !state.snapshot.isSampleData && hasResumablePortalAuth(state.customApiBaseUrl)
        val shouldSync = PortalSyncPolicy.shouldTriggerOnStartSync(
            lastSyncEpochMs = state.lastPortalSyncMs,
            nowEpochMs = System.currentTimeMillis(),
            hasSignedInSession = hasSignedSession,
            isSyncInProgress = repository.isSyncLocked || state.isRefreshingPortal
        )
        if (!shouldSync) return
        viewModelScope.launch {
            performSilentRefresh(fallbackUserId = state.snapshot.profile.registerNumber, showFeedback = false)
        }
    }

    fun pullRefreshPortal() {
        val state = uiState.value
        val (savedId, savedPwd) = sessionStore.getSavedCredentials()
        val hasCreds = savedId.isNotBlank() && savedPwd.isNotEmpty()
        if (PortalSyncPolicy.shouldOpenLoginDirectlyOnManualSync(
                isSampleData = state.snapshot.isSampleData,
                hasResumableAuth = hasResumablePortalAuth(state.customApiBaseUrl),
                isKnownExpired = state.isSessionExpired,
                hasCustomApiUrl = state.customApiBaseUrl.isNotBlank(),
                hasSavedCredentials = hasCreds
            )
        ) {
            setLoginDialogVisible(true)
            return
        }
        viewModelScope.launch {
            performSilentRefresh(fallbackUserId = state.snapshot.profile.registerNumber, showFeedback = true)
        }
    }

    fun setBackgroundKeepAliveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBackgroundKeepAliveEnabled(enabled)
        }
    }

    fun getSavedPortalCredentials(): Pair<String, String> = sessionStore.getSavedCredentials()

    fun savePortalCredentials(netId: String, password: String) {
        sessionStore.saveCredentials(netId, password)
    }

    fun selectTab(tab: AppTab) {
        localUiState.update {
            it.copy(
                activeModule = AppModule.PORTAL,
                activeTab = tab,
                showProfileScreen = false,
                profileReturnModule = null,
                isModuleMenuOpen = false
            )
        }
    }

    fun selectModule(module: AppModule) {
        localUiState.update {
            it.copy(
                activeModule = module,
                showProfileScreen = false,
                profileReturnModule = null,
                isModuleMenuOpen = false
            )
        }
    }

    fun navigateHome() {
        localUiState.update { state ->
            if (state.activeModule == AppModule.PORTAL &&
                state.activeTab == AppTab.DASHBOARD &&
                !state.showProfileScreen &&
                state.profileReturnModule == null &&
                !state.isModuleMenuOpen
            ) {
                state
            } else {
                state.copy(
                    activeModule = AppModule.PORTAL,
                    activeTab = AppTab.DASHBOARD,
                    showProfileScreen = false,
                    profileReturnModule = null,
                    isModuleMenuOpen = false
                )
            }
        }
    }

    fun toggleModuleMenu() {
        localUiState.update { it.copy(isModuleMenuOpen = !it.isModuleMenuOpen) }
    }

    fun setModuleMenuOpen(open: Boolean) {
        localUiState.update { it.copy(isModuleMenuOpen = open) }
    }

    fun dismissActiveOverlayOnly(): Boolean {
        var handled = false
        localUiState.update { state ->
            when {
                state.messEditTarget != null -> {
                    handled = true
                    state.copy(messEditTarget = null)
                }
                state.showPermissionsOnboarding -> {
                    handled = true
                    state.copy(showPermissionsOnboarding = false)
                }
                state.showFacultyFinder -> {
                    handled = true
                    facultyFinderPipeline.clearSelection()
                    state.copy(showFacultyFinder = false)
                }
                state.showLoginDialog -> {
                    handled = true
                    if (state.syncState is SyncState.Syncing) {
                        state
                    } else {
                        state.copy(showLoginDialog = false, syncState = SyncState.Idle)
                    }
                }
                state.showSettingsSheet -> {
                    handled = true
                    state.copy(showSettingsSheet = false)
                }
                else -> state
            }
        }
        return handled
    }

    fun stepBackInsidePortal(): Boolean {
        var handled = false
        localUiState.update { state ->
            when {
                state.showProfileScreen -> {
                    handled = true
                    state.copy(
                        activeModule = state.profileReturnModule ?: AppModule.PORTAL,
                        showProfileScreen = false,
                        profileReturnModule = null
                    )
                }
                state.activeTab != AppTab.DASHBOARD -> {
                    handled = true
                    state.copy(activeTab = AppTab.DASHBOARD)
                }
                else -> state
            }
        }
        return handled
    }

    fun setProfileScreenVisible(visible: Boolean) {
        localUiState.update { state ->
            if (visible) {
                if (state.activeModule == AppModule.PORTAL && state.showProfileScreen) {
                    if (state.isModuleMenuOpen) state.copy(isModuleMenuOpen = false) else state
                } else {
                    state.copy(
                        activeModule = AppModule.PORTAL,
                        profileReturnModule = state.activeModule,
                        showProfileScreen = true,
                        isModuleMenuOpen = false
                    )
                }
            } else {
                state.copy(
                    activeModule = state.profileReturnModule ?: state.activeModule,
                    showProfileScreen = false,
                    profileReturnModule = null,
                    isModuleMenuOpen = false
                )
            }
        }
    }

    fun openMessMenuEditor(dayOfWeek: Int, mealType: MessMealType) {
        localUiState.update {
            it.copy(
                isModuleMenuOpen = false,
                messEditTarget = MessMenuEditTarget(dayOfWeek.coerceIn(1, 7), mealType)
            )
        }
    }

    fun dismissMessMenuEditor() {
        localUiState.update { it.copy(messEditTarget = null) }
    }

    /**
     * Hierarchical system Back navigation:
     * Priority 1: Roll-up module menu, then open dialogs, modals, or bottom sheets
     * Priority 2: Secondary sub-screens (e.g. Profile)
     * Priority 3: Non-Overview bottom navigation tabs -> return to Overview (DASHBOARD)
     * Priority 4: Return false when already at root Overview so system exits cleanly
     */
    fun handleSystemBack(): Boolean {
        var handled = false
        localUiState.update { state ->
            when {
                state.isModuleMenuOpen -> {
                    handled = true
                    state.copy(isModuleMenuOpen = false)
                }
                state.messEditTarget != null -> {
                    handled = true
                    state.copy(messEditTarget = null)
                }
                state.showPermissionsOnboarding -> {
                    handled = true
                    state.copy(showPermissionsOnboarding = false)
                }
                state.showFacultyFinder -> {
                    handled = true
                    facultyFinderPipeline.clearSelection()
                    state.copy(showFacultyFinder = false)
                }
                state.showLoginDialog -> {
                    handled = true
                    if (state.syncState is SyncState.Syncing) {
                        state
                    } else {
                        state.copy(showLoginDialog = false, syncState = SyncState.Idle)
                    }
                }
                state.showSettingsSheet -> {
                    handled = true
                    state.copy(showSettingsSheet = false)
                }
                state.showProfileScreen -> {
                    handled = true
                    state.copy(showProfileScreen = false)
                }
                state.activeTab != AppTab.DASHBOARD -> {
                    handled = true
                    state.copy(activeTab = AppTab.DASHBOARD)
                }
                else -> state
            }
        }
        return handled
    }

    fun selectDayOrder(dayOrder: Int?) {
        localUiState.update { state ->
            val target = dayOrder?.coerceIn(1, 5)
            // If tapping the currently previewed Day Order when today has no DO, toggle back to Today (null)
            val next = if (target != null && state.selectedDayOrderOverride == target && uiState.value.todayDayOrderStatus.dayOrder == null) {
                null
            } else {
                target
            }
            state.copy(selectedDayOrderOverride = next)
        }
    }

    fun setSemesterStartDate(isoDate: String) {
        val trimmed = isoDate.trim()
        if (trimmed.isNotBlank() && SrmDayOrderEngine.parseIsoDateOrNull(trimmed) == null) {
            localUiState.update {
                it.copy(statusBanner = "Use YYYY-MM-DD format (e.g. 2027-01-05)")
            }
            return
        }
        viewModelScope.launch {
            repository.setSemesterStartDate(trimmed)
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
            SlateWidgetUpdater.updateAllWidgets(getApplication())
            localUiState.update {
                it.copy(
                    selectedDayOrderOverride = null,
                    statusBanner = if (trimmed.isBlank()) {
                        "Using 1st-Year Dec 4 anchor & Dec 7 cutoff"
                    } else {
                        "Semester start date set to $trimmed"
                    }
                )
            }
        }
    }

    fun saveMessMenuMeal(dayOfWeek: Int, mealType: MessMealType, rawItemsCommaSeparated: String) {
        val items = rawItemsCommaSeparated
            .split(',', '\n')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (items.isEmpty()) return
        viewModelScope.launch {
            repository.saveMessMenuMeal(dayOfWeek, mealType, items)
            SlateWidgetUpdater.updateAllWidgets(getApplication())
            localUiState.update {
                it.copy(
                    messEditTarget = null,
                    statusBanner = "Updated ${SrmMessMenuProvider.dayName(dayOfWeek)} ${mealType.label}"
                )
            }
        }
    }

    fun resetMessMenu() {
        viewModelScope.launch {
            repository.resetMessMenu()
            SlateWidgetUpdater.updateAllWidgets(getApplication())
            localUiState.update {
                it.copy(
                    messEditTarget = null,
                    statusBanner = "Restored SRM KTR hostel mess menu"
                )
            }
        }
    }

    fun fetchCustomMessMenuNow(urlOverride: String? = null) {
        val url = (urlOverride ?: uiState.value.customApiBaseUrl).trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            repository.fetchCustomMessMenu(url)
                .onSuccess {
                    SlateWidgetUpdater.updateAllWidgets(getApplication())
                    localUiState.update {
                        it.copy(
                            messEditTarget = null,
                            statusBanner = "Fetched Hostel Mess Menu from Custom API"
                        )
                    }
                }
                .onFailure { err ->
                    localUiState.update {
                        it.copy(statusBanner = err.localizedMessage ?: "Mess JSON endpoint unavailable")
                    }
                }
        }
    }

    fun setSimulatedSkipDays(days: Int) {
        localUiState.update { it.copy(simulatedSkipDays = days.coerceIn(0, 15)) }
    }

    fun toggleMarksSimulator() {
        localUiState.update { it.copy(isMarksSimulatorOpen = !it.isMarksSimulatorOpen) }
    }

    fun updateSimulatedCourseMarks(courseCode: String, remainingInternal: Double, endSem: Double) {
        val subject = uiState.value.snapshot.marks.firstOrNull { it.courseCode == courseCode }
        val remMax = subject?.let { SrmCalculators.remainingInternalMax(it) } ?: 60.0
        localUiState.update { state ->
            val updated = state.simulatedCourseMarks.toMutableMap()
            updated[courseCode] = CourseMarkSimulation(
                remainingInternal = remainingInternal.coerceIn(0.0, remMax),
                endSem = endSem.coerceIn(0.0, 40.0)
            )
            state.copy(
                simulatedCourseMarks = updated,
                isMarksSimulatorOpen = true
            )
        }
    }

    fun resetSimulatedMarks() {
        localUiState.update { it.copy(simulatedCourseMarks = emptyMap()) }
    }

    fun applyTargetSgpaPreset(targetSgpa: Double = 9.0) {
        val currentMarks = uiState.value.snapshot.marks
        val neededPct = when {
            targetSgpa >= 9.5 -> 91.0
            targetSgpa >= 9.0 -> 82.0
            else -> 75.0
        }
        val simulated = currentMarks
            .filterNot { SrmCalculators.isHundredPercentInternal(it) }
            .associate { subject ->
                val remMax = SrmCalculators.remainingInternalMax(subject)
                val neededExtra = (neededPct - subject.totalScored).coerceIn(0.0, remMax + 40.0)
                val totalAvail = (remMax + 40.0).coerceAtLeast(1.0)
                val simRem = (neededExtra * (remMax / totalAvail)).coerceIn(0.0, remMax)
                val simEndSem = (neededExtra - simRem).coerceIn(0.0, 40.0)
                subject.courseCode to CourseMarkSimulation(remainingInternal = simRem, endSem = simEndSem)
            }
        localUiState.update {
            it.copy(
                simulatedCourseMarks = simulated,
                isMarksSimulatorOpen = true,
                activeTab = AppTab.MARKS,
                showProfileScreen = false,
                statusBanner = "Target $targetSgpa SGPA simulation applied"
            )
        }
    }

    fun setAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch {
            repository.setAppearanceMode(mode)
        }
    }

    fun setThemePreset(preset: ThemePreset) {
        viewModelScope.launch {
            repository.setThemePreset(preset)
        }
    }

    fun setPreClassRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPreClassRemindersEnabled(enabled)
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
        }
    }

    fun setOngoingClassNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOngoingClassNotificationEnabled(enabled)
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
        }
    }

    fun setAttendanceUpdatesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAttendanceUpdatesEnabled(enabled)
        }
    }

    fun setTaskMoneyDeadlinesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setTaskMoneyDeadlinesEnabled(enabled)
            SlateDeadlineScheduler.rescheduleAll(getApplication())
        }
    }

    fun setInAppLogoMode(mode: InAppLogoMode) {
        viewModelScope.launch {
            repository.setInAppLogoMode(mode)
        }
    }

    fun setLauncherIconMode(mode: LauncherIconMode) {
        viewModelScope.launch {
            repository.setLauncherIconMode(mode)
            val switched = LauncherIconSwitcher.switchLauncherIcon(getApplication(), mode)
            localUiState.update {
                it.copy(
                    statusBanner = if (switched) {
                        "Home screen icon set to ${mode.displayName}"
                    } else {
                        "Saved launcher icon preference"
                    }
                )
            }
        }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        SlateHaptics.setEnabled(enabled)
        viewModelScope.launch {
            repository.setHapticFeedbackEnabled(enabled)
        }
    }

    fun setGlobalReminderCadence(config: ReminderCadenceConfig) {
        viewModelScope.launch {
            repository.setGlobalReminderCadence(config)
            SlateDeadlineScheduler.rescheduleAll(getApplication())
            localUiState.update {
                it.copy(statusBanner = "Updated reminder cadence schedule")
            }
        }
    }

    private val facultyFinderPipeline = FacultyFinderPipeline(
        scope = viewModelScope,
        tier1ProfilesFlow = uiState
            .map { it.snapshot }
            .distinctUntilChanged()
            .map { FacultySearchEngine.seedFromSnapshot(it) },
        fetchFullDirectory = facultyDirectoryRepository::fetchFullDirectory,
        fetchProfileDetails = facultyDirectoryRepository::fetchProfileDetailsIfNeeded,
        clearRepositoryEphemeral = facultyDirectoryRepository::clearEphemeralDirectory
    )

    val facultyQuery: StateFlow<String> = facultyFinderPipeline.queryFlow
    val facultyUiState: StateFlow<FacultyUiState> = facultyFinderPipeline.uiState

    fun updateFacultyQuery(query: String) {
        facultyFinderPipeline.updateQuery(query)
    }

    fun retryFacultyDirectoryLoad() {
        facultyFinderPipeline.retryDirectoryLoad()
    }

    fun selectFacultyProfile(profile: FacultyProfile) {
        facultyFinderPipeline.selectFaculty(profile)
    }

    fun clearSelectedFacultyProfile() {
        facultyFinderPipeline.clearSelection()
    }

    fun clearEphemeralFacultyDirectory() {
        facultyFinderPipeline.clearEphemeralDirectory()
    }

    fun refreshFacultyDirectoryIfOpen() {
        if (localUiState.value.showFacultyFinder) {
            facultyFinderPipeline.ensureDirectoryLoaded()
        }
    }

    fun setFacultyFinderVisible(visible: Boolean) {
        if (visible) {
            facultyFinderPipeline.ensureDirectoryLoaded()
        } else {
            facultyFinderPipeline.clearSelection()
        }
        localUiState.update { it.copy(showFacultyFinder = visible, isModuleMenuOpen = false) }
    }

    fun openPermissionsOnboarding() {
        localUiState.update { it.copy(showPermissionsOnboarding = true, isModuleMenuOpen = false) }
    }

    fun dismissPermissionsOnboarding(markCompleted: Boolean = true) {
        localUiState.update { it.copy(showPermissionsOnboarding = false) }
        if (markCompleted) {
            viewModelScope.launch {
                repository.setOnboardingCompleted(true)
            }
        }
        SlateDeadlineScheduler.rescheduleAll(getApplication())
    }

    fun setDayOrderScheduleMode(mode: DayOrderScheduleMode) {
        viewModelScope.launch {
            repository.setDayOrderScheduleMode(mode)
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
            SlateWidgetUpdater.updateAll(getApplication())
            localUiState.update {
                it.copy(selectedDayOrderOverride = null, statusBanner = "Day Order mode: ${mode.displayName}")
            }
        }
    }

    fun signOutAndWipePortalData(openLogin: Boolean = false) {
        viewModelScope.launch {
            lastPortalTouchMs = 0L
            repository.signOutAndWipePortalData()
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
            SlateWidgetUpdater.updateAll(getApplication())
            localUiState.update {
                it.copy(
                    showSettingsSheet = false,
                    showLoginDialog = openLogin,
                    showProfileScreen = false,
                    simulatedCourseMarks = emptyMap(),
                    simulatedSkipDays = 0,
                    selectedDayOrderOverride = null,
                    isSessionExpired = false,
                    syncState = SyncState.Idle,
                    statusBanner = "Signed out and wiped portal data"
                )
            }
        }
    }

    fun onNotificationPermissionGranted() {
        viewModelScope.launch {
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
            SlateDeadlineScheduler.rescheduleAll(getApplication())
            repository.triggerPendingLoginVerificationIfAny()
        }
    }

    fun refreshClassNotifications() {
        viewModelScope.launch {
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
            SlateDeadlineScheduler.rescheduleAll(getApplication())
        }
    }

    fun sendTestClassNotification() {
        val ctx = getApplication<Application>()
        if (!ClassNotificationScheduler.hasNotificationPermission(ctx)) {
            localUiState.update {
                it.copy(statusBanner = "Enable notification permission to receive alerts")
            }
            return
        }
        val scheduled = SlateDeadlineScheduler.scheduleVerificationAlertInOneMinute(ctx)
        localUiState.update {
            it.copy(
                statusBanner = if (scheduled) {
                    "Test notification scheduled for 1 minute from now"
                } else {
                    "Enable notification permission to schedule test alert"
                }
            )
        }
    }

    fun setCustomApiBaseUrl(url: String) {
        viewModelScope.launch {
            repository.setCustomApiBaseUrl(url)
            localUiState.update {
                it.copy(
                    statusBanner = if (url.isBlank()) {
                        "Cleared Custom JSON API URL (using sp.srmist.edu.in)"
                    } else {
                        "Saved Custom JSON API URL"
                    }
                )
            }
        }
    }

    fun setSettingsVisible(visible: Boolean) {
        localUiState.update { it.copy(showSettingsSheet = visible, isModuleMenuOpen = false) }
    }

    fun setLoginDialogVisible(visible: Boolean) {
        localUiState.update {
            it.copy(
                showLoginDialog = visible,
                isModuleMenuOpen = false,
                captchaError = if (!visible) null else it.captchaError,
                syncState = if (!visible && it.syncState !is SyncState.Syncing) SyncState.Idle else it.syncState
            )
        }
    }

    fun clearSyncStateError() {
        localUiState.update {
            it.copy(
                captchaError = null,
                syncState = if (it.syncState is SyncState.Error) SyncState.Idle else it.syncState
            )
        }
    }

    fun loadPortalCaptcha(refresh: Boolean = true) {
        viewModelScope.launch {
            localUiState.update {
                it.copy(isLoadingCaptcha = true, captchaError = null)
            }
            val result = repository.loadPortalCaptcha(refresh = refresh)
            localUiState.update {
                it.copy(
                    isLoadingCaptcha = false,
                    captchaImageBytes = result.captchaBytes ?: it.captchaImageBytes,
                    captchaError = result.errorMessage
                )
            }
        }
    }

    fun clearBanner() {
        localUiState.update { it.copy(statusBanner = null) }
    }

    fun applyAuthenticatedSnapshot(
        loginId: String,
        snapshot: com.srm.academia.data.model.AcademiaSnapshot
    ) {
        viewModelScope.launch {
            repository.saveDirectScrapedSnapshot(loginId, snapshot) { syncState ->
                localUiState.update { state ->
                    val shouldClose = syncState is SyncState.Success
                    state.copy(
                        syncState = syncState,
                        showLoginDialog = if (shouldClose) false else state.showLoginDialog,
                        isSessionExpired = if (shouldClose) false else state.isSessionExpired,
                        statusBanner = if (syncState is SyncState.Success) syncState.message else state.statusBanner
                    )
                }
                if (syncState is SyncState.Success) {
                    lastPortalTouchMs = System.currentTimeMillis()
                    viewModelScope.launch {
                        ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                        SlateWidgetUpdater.updateAllWidgets(getApplication())
                    }
                }
            }
        }
    }

    fun syncWithAuthenticatedPortal(
        registerOrNetId: String,
        cookieHeader: String,
        portalHomeHtml: String,
        profileHtml: String = "",
        attendanceHtml: String = "",
        marksHtml: String = "",
        timetableHtml: String = ""
    ) {
        viewModelScope.launch {
            repository.syncWithAuthenticatedPortalSession(
                registerOrNetId = registerOrNetId,
                cookieHeader = cookieHeader,
                portalHomeHtml = portalHomeHtml,
                profileHtml = profileHtml,
                attendanceHtml = attendanceHtml,
                marksHtml = marksHtml,
                timetableHtml = timetableHtml
            ) { syncState ->
                localUiState.update { state ->
                    val shouldClose = syncState is SyncState.Success
                    state.copy(
                        syncState = syncState,
                        showLoginDialog = if (shouldClose) false else state.showLoginDialog,
                        isSessionExpired = if (shouldClose) false else state.isSessionExpired,
                        statusBanner = if (syncState is SyncState.Success) syncState.message else state.statusBanner
                    )
                }
                if (syncState is SyncState.Success) {
                    lastPortalTouchMs = System.currentTimeMillis()
                    viewModelScope.launch {
                        ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                        SlateWidgetUpdater.updateAllWidgets(getApplication())
                    }
                }
            }
        }
    }

    fun setPortalSyncError(message: String) {
        localUiState.update {
            it.copy(syncState = SyncState.Error(message, isCaptchaBlocked = false))
        }
    }

    fun setPortalSyncing(message: String) {
        localUiState.update {
            it.copy(syncState = SyncState.Syncing(message))
        }
    }

    fun syncWithApi(
        registerOrNetId: String,
        password: String,
        captchaText: String = "",
        customApiUrlOverride: String? = null
    ) {
        val targetCustomUrl = customApiUrlOverride ?: uiState.value.customApiBaseUrl
        viewModelScope.launch {
            repository.syncViaApi(
                registerOrNetId = registerOrNetId,
                password = password,
                captchaText = captchaText,
                customApiBaseUrl = targetCustomUrl,
                onCaptchaUpdated = { bytes ->
                    localUiState.update { it.copy(captchaImageBytes = bytes) }
                },
                onState = { syncState ->
                    localUiState.update { state ->
                        val shouldClose = syncState is SyncState.Success
                        state.copy(
                            syncState = syncState,
                            showLoginDialog = if (shouldClose) false else state.showLoginDialog,
                            isSessionExpired = if (shouldClose) false else state.isSessionExpired,
                            statusBanner = if (syncState is SyncState.Success) syncState.message else state.statusBanner
                        )
                    }
                    if (syncState is SyncState.Success) {
                        lastPortalTouchMs = System.currentTimeMillis()
                        viewModelScope.launch {
                            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                            SlateWidgetUpdater.updateAllWidgets(getApplication())
                        }
                    }
                }
            )
        }
    }

    suspend fun exportJson(): String = repository.exportCurrentJson()

    fun importJson(rawJson: String) {
        viewModelScope.launch {
            repository.importFromJson(rawJson)
                .onSuccess { imported ->
                    imported.preferences?.hapticFeedbackEnabled?.let { SlateHaptics.setEnabled(it) }
                    imported.preferences?.launcherIconMode?.let { modeName ->
                        runCatching { LauncherIconMode.valueOf(modeName) }.getOrNull()?.let { mode ->
                            LauncherIconSwitcher.switchLauncherIcon(getApplication(), mode)
                        }
                    }
                    ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
                    SlateDeadlineScheduler.rescheduleAll(getApplication())
                    SlateWidgetUpdater.updateAllWidgets(getApplication())
                    val bannerMsg = if (imported.isUnifiedBundle && imported.vault != null) {
                        val subCount = imported.academia.attendance.size
                        val taskCount = imported.vault.tasks.size
                        val moneyCount = imported.vault.expenses.size + imported.vault.splits.size + imported.vault.billReminders.size
                        "Imported $subCount subjects, $taskCount tasks & $moneyCount money entries"
                    } else {
                        "Imported ${imported.academia.attendance.size} subjects from JSON backup"
                    }
                    localUiState.update {
                        it.copy(
                            simulatedCourseMarks = emptyMap(),
                            simulatedSkipDays = 0,
                            selectedDayOrderOverride = null,
                            statusBanner = bannerMsg
                        )
                    }
                }
                .onFailure { err ->
                    localUiState.update {
                        it.copy(statusBanner = "Import failed: ${err.localizedMessage ?: "Invalid JSON"}")
                    }
                }
        }
    }

    fun backupNowToVault() {
        viewModelScope.launch {
            val ok = SlateVaultStorage.mirrorFullVaultNow(getApplication())
            localUiState.update {
                it.copy(
                    statusBanner = if (ok) {
                        "Vault backed up to Documents/Slate"
                    } else {
                        "Saved local vault backup"
                    }
                )
            }
        }
    }

    fun restoreFromVault() {
        viewModelScope.launch {
            val ok = SlateVaultStorage.restoreFromExternalVault(getApplication())
            if (ok) {
                SlateDeadlineScheduler.rescheduleAll(getApplication())
                SlateWidgetUpdater.updateAll(getApplication())
            }
            localUiState.update {
                it.copy(
                    statusBanner = if (ok) {
                        "Restored Tasks, Splits & Mess from Vault"
                    } else {
                        "No vault backup found in Documents/Slate"
                    }
                )
            }
        }
    }

    fun resetToSampleData() {
        viewModelScope.launch {
            repository.resetToSampleData()
            ClassNotificationScheduler.rescheduleFromDatabase(getApplication())
            SlateWidgetUpdater.updateAll(getApplication())
            localUiState.update {
                it.copy(
                    simulatedCourseMarks = emptyMap(),
                    simulatedSkipDays = 0,
                    selectedDayOrderOverride = null,
                    statusBanner = "Restored SRM sample dataset"
                )
            }
        }
    }
}
