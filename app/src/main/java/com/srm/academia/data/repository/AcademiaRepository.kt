/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.repository

import android.content.Context
import com.srm.academia.data.local.AcademiaDao
import com.srm.academia.data.local.ImportedSlateBackup
import com.srm.academia.data.local.JsonBackupManager
import com.srm.academia.data.local.PortalBackendMode
import com.srm.academia.data.local.PortalNetworkClassifier
import com.srm.academia.data.local.PortalSessionDiagnostics
import com.srm.academia.data.local.PortalSessionStore
import com.srm.academia.data.local.PortalSyncCoordinator
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.local.SampleDataProvider
import com.srm.academia.data.local.SlateUnifiedVaultPayload
import com.srm.academia.data.local.SlateVaultStorage
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MessMealType
import com.srm.academia.data.model.SyncState
import com.srm.academia.domain.AttendanceDiffEngine
import com.srm.academia.domain.LoginVerificationPolicy
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.notifications.SlateDeadlineScheduler
import com.srm.academia.data.remote.CaptchaLoadResult
import com.srm.academia.data.remote.ScrapeOutcome
import com.srm.academia.data.remote.SilentSessionStatus
import com.srm.academia.data.remote.SilentSyncResult
import com.srm.academia.data.remote.SrmAcademiaScraper
import com.srm.academia.ui.components.DayOrderScheduleMode
import com.srm.academia.ui.components.InAppLogoMode
import com.srm.academia.ui.components.LauncherIconMode
import com.srm.academia.ui.theme.AppearanceMode
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.widgets.SlateWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AcademiaRepository(
    private val dao: AcademiaDao,
    private val preferences: PreferencesManager,
    private val sessionStore: PortalSessionStore? = null,
    private val scraper: SrmAcademiaScraper = SrmAcademiaScraper(),
    private val appContext: Context? = null
) {
    private val syncMutex: Mutex
        get() = PortalSyncCoordinator.mutex
    val isSyncLocked: Boolean get() = syncMutex.isLocked

    val snapshotFlow: Flow<AcademiaSnapshot?> = dao.observeSnapshot()
    val appearanceModeFlow: Flow<AppearanceMode> = preferences.appearanceModeFlow
    val themePresetFlow: Flow<ThemePreset> = preferences.themePresetFlow
    val lastEmailFlow: Flow<String> = preferences.lastEmailFlow
    val customApiBaseUrlFlow: Flow<String> = preferences.customApiBaseUrlFlow
    val semesterStartDateFlow: Flow<String> = preferences.semesterStartDateFlow
    val messMenuFlow: Flow<List<DayMessMenu>> = preferences.messMenuFlow
    val preClassRemindersEnabledFlow: Flow<Boolean> = preferences.preClassRemindersEnabledFlow
    val ongoingClassNotificationEnabledFlow: Flow<Boolean> = preferences.ongoingClassNotificationEnabledFlow
    val inAppLogoModeFlow: Flow<InAppLogoMode> = preferences.inAppLogoModeFlow
    val launcherIconModeFlow: Flow<LauncherIconMode> = preferences.launcherIconModeFlow
    val hapticFeedbackEnabledFlow: Flow<Boolean> = preferences.hapticFeedbackEnabledFlow
    val dayOrderScheduleModeFlow: Flow<DayOrderScheduleMode> = preferences.dayOrderScheduleModeFlow
    val lastPortalSyncMsFlow: Flow<Long> = preferences.lastPortalSyncMsFlow
    val globalReminderCadenceFlow: Flow<ReminderCadenceConfig> = preferences.globalReminderCadenceFlow
    val onboardingCompletedFlow: Flow<Boolean> = preferences.onboardingCompletedFlow
    val attendanceUpdatesEnabledFlow: Flow<Boolean> = preferences.attendanceUpdatesEnabledFlow
    val taskMoneyDeadlinesEnabledFlow: Flow<Boolean> = preferences.taskMoneyDeadlinesEnabledFlow
    val pendingLoginVerificationFlow: Flow<Boolean> = preferences.pendingLoginVerificationFlow
    val portalBackendModeFlow: Flow<PortalBackendMode> = preferences.portalBackendModeFlow
    val portalSessionExpiredFlow: Flow<Boolean> = preferences.portalSessionExpiredFlow
    val lastPortalEmailHintFlow: Flow<String> = preferences.lastPortalEmailHintFlow
    val backgroundKeepAliveEnabledFlow: Flow<Boolean> = preferences.backgroundKeepAliveEnabledFlow
    val portalSessionDiagnosticsFlow: Flow<PortalSessionDiagnostics> = preferences.portalSessionDiagnosticsFlow

    suspend fun syncThemeMirror() {
        preferences.syncThemeMirror()
        appContext?.let(SlateWidgetUpdater::updateAll)
    }

    suspend fun seedIfEmpty() {
        if (dao.profileCount() == 0) {
            dao.wipeAndReplaceSnapshot(SampleDataProvider.createGuestSnapshot())
            appContext?.let(SlateWidgetUpdater::updateAll)
        }
    }

    suspend fun resetToSampleData() {
        dao.wipeAndReplaceSnapshot(SampleDataProvider.createGuestSnapshot())
        appContext?.let(SlateWidgetUpdater::updateAll)
    }

    suspend fun signOutAndWipePortalData() {
        syncMutex.withLock {
            sessionStore?.cookieJar?.clear()
            sessionStore?.clearCredentials()
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                runCatching {
                    val cm = android.webkit.CookieManager.getInstance()
                    cm.removeAllCookies(null)
                    cm.flush()
                }
            }
            appContext?.let(com.srm.academia.data.remote.PortalSyncWorker::cancelScheduledSync)
            preferences.clearPortalSpecificState()
            dao.wipeAndReplaceSnapshot(SampleDataProvider.createGuestSnapshot())
            appContext?.let(SlateWidgetUpdater::updateAll)
        }
    }

    suspend fun setAppearanceMode(mode: AppearanceMode) {
        preferences.setAppearanceMode(mode)
    }

    suspend fun setThemePreset(preset: ThemePreset) {
        preferences.setThemePreset(preset)
    }

    suspend fun setCustomApiBaseUrl(url: String) {
        preferences.setCustomApiBaseUrl(url)
    }

    suspend fun setSemesterStartDate(isoDate: String) {
        preferences.setSemesterStartDate(isoDate)
        appContext?.let(SlateWidgetUpdater::updateAll)
    }

    suspend fun setPreClassRemindersEnabled(enabled: Boolean) {
        preferences.setPreClassRemindersEnabled(enabled)
    }

    suspend fun setOngoingClassNotificationEnabled(enabled: Boolean) {
        preferences.setOngoingClassNotificationEnabled(enabled)
    }

    suspend fun setInAppLogoMode(mode: InAppLogoMode) {
        preferences.setInAppLogoMode(mode)
    }

    suspend fun setLauncherIconMode(mode: LauncherIconMode) {
        preferences.setLauncherIconMode(mode)
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        preferences.setHapticFeedbackEnabled(enabled)
    }

    suspend fun setDayOrderScheduleMode(mode: DayOrderScheduleMode) {
        preferences.setDayOrderScheduleMode(mode)
    }

    suspend fun setGlobalReminderCadence(config: ReminderCadenceConfig) {
        preferences.setGlobalReminderCadence(config)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        preferences.setOnboardingCompleted(completed)
    }

    suspend fun setAttendanceUpdatesEnabled(enabled: Boolean) {
        preferences.setAttendanceUpdatesEnabled(enabled)
    }

    suspend fun setTaskMoneyDeadlinesEnabled(enabled: Boolean) {
        preferences.setTaskMoneyDeadlinesEnabled(enabled)
    }

    suspend fun setBackgroundKeepAliveEnabled(enabled: Boolean) {
        preferences.setBackgroundKeepAliveEnabled(enabled)
        val ctx = appContext ?: return
        if (enabled) {
            val snap = snapshotFlow.firstOrNull()
            val expired = portalSessionExpiredFlow.firstOrNull() ?: false
            if (snap != null && !snap.isSampleData && !expired && sessionStore?.cookieJar?.hasSavedSession() == true) {
                com.srm.academia.data.remote.PortalSyncWorker.schedulePeriodicSync(ctx)
            }
        } else {
            com.srm.academia.data.remote.PortalSyncWorker.cancelScheduledSync(ctx)
        }
    }

    suspend fun triggerPendingLoginVerificationIfAny() {
        val ctx = appContext ?: return
        val pending = preferences.pendingLoginVerificationFlow.firstOrNull() ?: false
        if (pending && ClassNotificationScheduler.hasNotificationPermission(ctx)) {
            preferences.setPendingLoginVerification(false)
            SlateDeadlineScheduler.scheduleVerificationAlertInOneMinute(ctx)
        }
    }

    private suspend fun notifyAttendanceDiffIfChanged(
        previousSnapshot: AcademiaSnapshot?,
        newSnapshot: AcademiaSnapshot
    ) {
        val ctx = appContext ?: return
        val updatesEnabled = preferences.attendanceUpdatesEnabledFlow.firstOrNull() ?: true
        if (!updatesEnabled) return
        val diff = AttendanceDiffEngine.diffSnapshots(previousSnapshot, newSnapshot) ?: return
        ClassNotificationScheduler.postAttendanceUpdateNotification(ctx, diff)
    }

    private suspend fun maybeScheduleNewLoginVerification(newSnapshot: AcademiaSnapshot) {
        val ctx = appContext ?: return
        val welcomedId = preferences.welcomedRegisterIdFlow.firstOrNull().orEmpty()
        val regId = newSnapshot.profile.registerNumber.trim()
        if (!LoginVerificationPolicy.shouldScheduleLoginVerification(newSnapshot.isSampleData, regId, welcomedId)) {
            return
        }
        preferences.setWelcomedRegisterId(regId)
        if (ClassNotificationScheduler.hasNotificationPermission(ctx)) {
            preferences.setPendingLoginVerification(false)
            SlateDeadlineScheduler.scheduleVerificationAlertInOneMinute(ctx)
        } else {
            preferences.setPendingLoginVerification(true)
        }
    }

    suspend fun saveMessMenuMeal(dayOfWeek: Int, mealType: MessMealType, items: List<String>) {
        val current = messMenuFlow.firstOrNull() ?: SrmMessMenuProvider.defaultWeeklyMenu()
        val updated = (1..7).map { dow ->
            val existing = current.firstOrNull { it.dayOfWeek == dow }
                ?: SrmMessMenuProvider.defaultWeeklyMenu().first { it.dayOfWeek == dow }
            if (dow != dayOfWeek) {
                existing
            } else {
                when (mealType) {
                    MessMealType.BREAKFAST -> existing.copy(breakfast = items)
                    MessMealType.LUNCH -> existing.copy(lunch = items)
                    MessMealType.SNACKS -> existing.copy(snacks = items)
                    MessMealType.DINNER -> existing.copy(dinner = items)
                }
            }
        }
        preferences.setMessMenu(updated)
        appContext?.let(SlateWidgetUpdater::updateAll)
    }

    suspend fun resetMessMenu() {
        preferences.clearMessMenuOverride()
        appContext?.let(SlateWidgetUpdater::updateAll)
    }

    suspend fun fetchCustomMessMenu(customApiBaseUrl: String): Result<List<DayMessMenu>> {
        val fetched = scraper.fetchCustomMessMenu(customApiBaseUrl)
            ?: return Result.failure(IllegalStateException("No valid mess JSON returned by $customApiBaseUrl"))
        preferences.setMessMenu(fetched)
        appContext?.let(SlateWidgetUpdater::updateAll)
        return Result.success(fetched)
    }

    suspend fun pingPortalKeepAlive(): SilentSessionStatus {
        val jar = sessionStore?.cookieJar ?: return SilentSessionStatus.NO_SAVED_SESSION
        if (syncMutex.isLocked) return SilentSessionStatus.NETWORK_UNAVAILABLE
        return syncMutex.withLock {
            val nowMs = System.currentTimeMillis()
            val netType = PortalNetworkClassifier.detectNetworkType(appContext)
            val ping = scraper.pingKeepAliveDetailed(jar)
            if (ping.status != SilentSessionStatus.NO_SAVED_SESSION) {
                preferences.recordKeepAlivePing(nowMs, ping.sanitizedOutcome, netType)
            }
            when (ping.status) {
                SilentSessionStatus.SYNCED -> {
                    jar.recordPortalTouchMs()
                    preferences.setPortalSessionExpired(false)
                }
                SilentSessionStatus.EXPIRED,
                SilentSessionStatus.INVALID_CREDENTIALS -> {
                    preferences.setPortalSessionExpired(true)
                    appContext?.let(com.srm.academia.data.remote.PortalSyncWorker::cancelScheduledSync)
                }
                else -> Unit
            }
            ping.status
        }
    }

    suspend fun trySilentBackgroundSync(fallbackUserId: String): SilentSyncResult {
        val jar = sessionStore?.cookieJar
            ?: return SilentSyncResult(SilentSessionStatus.NO_SAVED_SESSION)
        return syncMutex.withLock {
            val previousSnapshot = dao.observeSnapshot().firstOrNull()
            val savedCreds = sessionStore.getSavedCredentials()
            val customApiUrl = preferences.customApiBaseUrlFlow.firstOrNull().orEmpty()
            val backendMode = preferences.portalBackendModeFlow.firstOrNull() ?: PortalBackendMode.AUTO
            val nowMs = System.currentTimeMillis()
            val netType = PortalNetworkClassifier.detectNetworkType(appContext)
            val result = scraper.trySilentSessionSync(
                cookieJar = jar,
                fallbackUserId = fallbackUserId,
                savedCredentials = savedCreds,
                customApiBaseUrl = customApiUrl,
                backendMode = backendMode
            )
            if (result.status == SilentSessionStatus.SYNCED && result.snapshot != null &&
                (result.snapshot.attendance.isNotEmpty() || result.snapshot.marks.isNotEmpty())
            ) {
                jar.recordPortalTouchMs()
                preferences.setPortalSessionExpired(false)
                preferences.recordKeepAlivePing(nowMs, "200 OK", netType)
                preferences.setLastPortalEmailHint(result.snapshot.profile.email)
                dao.replaceSnapshot(result.snapshot)
                preferences.setLastPortalSyncMs(System.currentTimeMillis())
                notifyAttendanceDiffIfChanged(previousSnapshot, result.snapshot)
                appContext?.let(SlateWidgetUpdater::updateAll)
            } else if (result.status == SilentSessionStatus.SYNCED) {
                jar.recordPortalTouchMs()
                preferences.setPortalSessionExpired(false)
                preferences.recordKeepAlivePing(nowMs, "200 OK", netType)
            } else if (result.status == SilentSessionStatus.EXPIRED || result.status == SilentSessionStatus.INVALID_CREDENTIALS) {
                preferences.recordKeepAlivePing(nowMs, "youLogin.jsp", netType)
                preferences.setPortalSessionExpired(true)
                appContext?.let(com.srm.academia.data.remote.PortalSyncWorker::cancelScheduledSync)
            } else if (result.status == SilentSessionStatus.NETWORK_UNAVAILABLE) {
                preferences.recordKeepAlivePing(nowMs, "network", netType)
            } else if (result.status == SilentSessionStatus.PARSE_ERROR) {
                preferences.recordKeepAlivePing(nowMs, "parse_error", netType)
            }
            result
        }
    }

    suspend fun loadPortalCaptcha(refresh: Boolean): CaptchaLoadResult {
        return scraper.preparePortalLoginSession(reuseExistingCookies = refresh)
    }

    suspend fun saveDirectScrapedSnapshot(
        loginId: String,
        snapshot: AcademiaSnapshot,
        onState: (SyncState) -> Unit
    ) {
        syncMutex.withLock {
            val previousSnapshot = dao.observeSnapshot().firstOrNull()
            if (loginId.isNotBlank()) {
                preferences.setLastEmail(loginId.trim())
            }
            preferences.setLastPortalEmailHint(snapshot.profile.email)
            preferences.setPortalSessionExpired(false)
            val nowMs = System.currentTimeMillis()
            preferences.recordSessionIssued(nowMs, PortalNetworkClassifier.detectNetworkType(appContext))
            sessionStore?.cookieJar?.recordPortalTouchMs()
            dao.replaceSnapshot(snapshot)
            preferences.setLastPortalSyncMs(nowMs)
            notifyAttendanceDiffIfChanged(previousSnapshot, snapshot)
            maybeScheduleNewLoginVerification(snapshot)
            val keepAliveEnabled = preferences.backgroundKeepAliveEnabledFlow.firstOrNull() ?: true
            appContext?.let {
                if (keepAliveEnabled) {
                    com.srm.academia.data.remote.PortalSyncWorker.schedulePeriodicSync(it)
                } else {
                    com.srm.academia.data.remote.PortalSyncWorker.cancelScheduledSync(it)
                }
                SlateWidgetUpdater.updateAll(it)
            }
            onState(
                SyncState.Success(
                    "Synced ${snapshot.profile.name} (${snapshot.attendance.size} courses)"
                )
            )
        }
    }

    suspend fun syncWithAuthenticatedPortalSession(
        registerOrNetId: String,
        cookieHeader: String,
        portalHomeHtml: String,
        profileHtml: String,
        attendanceHtml: String,
        marksHtml: String,
        timetableHtml: String,
        onState: (SyncState) -> Unit
    ) {
        onState(SyncState.Syncing("Parsing SRM Student Portal data..."))
        syncMutex.withLock {
            val previousSnapshot = dao.observeSnapshot().firstOrNull()
            when (
                val outcome = scraper.fetchWithAuthenticatedSession(
                    userId = registerOrNetId,
                    cookieHeader = cookieHeader,
                    portalHomeHtml = portalHomeHtml,
                    prefetchedProfileHtml = profileHtml,
                    prefetchedAttendanceHtml = attendanceHtml,
                    prefetchedMarksHtml = marksHtml,
                    prefetchedTimetableHtml = timetableHtml,
                    onProgress = { step -> onState(SyncState.Syncing(step)) }
                )
            ) {
                is ScrapeOutcome.Success -> {
                    if (registerOrNetId.isNotBlank()) {
                        preferences.setLastEmail(registerOrNetId)
                    }
                    preferences.setLastPortalEmailHint(outcome.snapshot.profile.email)
                    if (cookieHeader.isNotBlank()) {
                        sessionStore?.cookieJar?.importFromCookieManagerHeader(cookieHeader)
                    }
                    preferences.setPortalBackendMode(PortalBackendMode.STUDENT_PORTAL)
                    preferences.setPortalSessionExpired(false)
                    val nowMs = System.currentTimeMillis()
                    preferences.recordSessionIssued(nowMs, PortalNetworkClassifier.detectNetworkType(appContext))
                    dao.replaceSnapshot(outcome.snapshot)
                    preferences.setLastPortalSyncMs(nowMs)
                    notifyAttendanceDiffIfChanged(previousSnapshot, outcome.snapshot)
                    maybeScheduleNewLoginVerification(outcome.snapshot)
                    val keepAliveEnabled = preferences.backgroundKeepAliveEnabledFlow.firstOrNull() ?: true
                    appContext?.let {
                        if (keepAliveEnabled) {
                            com.srm.academia.data.remote.PortalSyncWorker.schedulePeriodicSync(it)
                        } else {
                            com.srm.academia.data.remote.PortalSyncWorker.cancelScheduledSync(it)
                        }
                        SlateWidgetUpdater.updateAll(it)
                    }
                    onState(
                        SyncState.Success(
                            "Synced ${outcome.snapshot.profile.name} (${outcome.snapshot.attendance.size} courses)"
                        )
                    )
                }
                is ScrapeOutcome.Failure -> {
                    onState(SyncState.Error(outcome.message, isCaptchaBlocked = false))
                }
            }
        }
    }

    suspend fun syncViaApi(
        registerOrNetId: String,
        password: String,
        captchaText: String,
        customApiBaseUrl: String,
        onCaptchaUpdated: (ByteArray?) -> Unit,
        onState: (SyncState) -> Unit
    ) {
        val useCustom = customApiBaseUrl.isNotBlank()
        onState(
            SyncState.Syncing(
                if (useCustom) "Connecting to Custom JSON API..."
                else "Connecting to sp.srmist.edu.in..."
            )
        )
        syncMutex.withLock {
            val previousSnapshot = dao.observeSnapshot().firstOrNull()
            val outcome = if (useCustom) {
                scraper.fetchCustomMessMenu(customApiBaseUrl)?.let { preferences.setMessMenu(it) }
                scraper.fetchFromCustomJsonApi(customApiBaseUrl, registerOrNetId, password) { step ->
                    onState(SyncState.Syncing(step))
                }
            } else {
                scraper.syncWithStudentPortal(
                    registerOrNetId = registerOrNetId,
                    password = password,
                    captchaText = captchaText,
                    persistToCookieJar = sessionStore?.cookieJar,
                    onProgress = { step -> onState(SyncState.Syncing(step)) }
                )
            }

            when (outcome) {
                is ScrapeOutcome.Success -> {
                    if (registerOrNetId.isNotBlank()) {
                        preferences.setLastEmail(registerOrNetId)
                    }
                    preferences.setLastPortalEmailHint(outcome.snapshot.profile.email)
                    if (!useCustom) {
                        sessionStore?.saveCredentials(registerOrNetId.trim(), password)
                        preferences.setPortalBackendMode(PortalBackendMode.STUDENT_PORTAL)
                    }
                    preferences.setPortalSessionExpired(false)
                    val nowMs = System.currentTimeMillis()
                    preferences.recordSessionIssued(nowMs, PortalNetworkClassifier.detectNetworkType(appContext))
                    dao.replaceSnapshot(outcome.snapshot)
                    preferences.setLastPortalSyncMs(nowMs)
                    notifyAttendanceDiffIfChanged(previousSnapshot, outcome.snapshot)
                    maybeScheduleNewLoginVerification(outcome.snapshot)
                    val keepAliveEnabled = preferences.backgroundKeepAliveEnabledFlow.firstOrNull() ?: true
                    appContext?.let {
                        if (keepAliveEnabled) {
                            com.srm.academia.data.remote.PortalSyncWorker.schedulePeriodicSync(it)
                        } else {
                            com.srm.academia.data.remote.PortalSyncWorker.cancelScheduledSync(it)
                        }
                        SlateWidgetUpdater.updateAll(it)
                    }
                    onState(
                        SyncState.Success(
                            "Synced ${outcome.snapshot.profile.name} (${outcome.snapshot.attendance.size} courses)"
                        )
                    )
                }
                is ScrapeOutcome.Failure -> {
                    outcome.refreshedCaptchaBytes?.let(onCaptchaUpdated)
                    onState(SyncState.Error(outcome.message, isCaptchaBlocked = false))
                }
            }
        }
    }

    suspend fun exportCurrentJson(): String = withContext(Dispatchers.IO) {
        val current = snapshotFlow.firstOrNull() ?: SampleDataProvider.createGuestSnapshot()
        val vaultPayload = appContext?.let { SlateVaultStorage.buildCurrentVaultPayload(it) }
            ?: SlateUnifiedVaultPayload()
        val prefsBackup = appContext?.let { SlateVaultStorage.buildCurrentPreferencesBackup(it) }
        JsonBackupManager.exportFullBackupToJson(current, vaultPayload, prefsBackup)
    }

    suspend fun importFromJson(rawJson: String): Result<ImportedSlateBackup> = withContext(Dispatchers.IO) {
        val result = JsonBackupManager.importFullBackupFromJson(rawJson)
        result.onSuccess { imported ->
            val hasPortalCourses = imported.academia.attendance.isNotEmpty() ||
                imported.academia.marks.isNotEmpty() ||
                imported.academia.timetable.isNotEmpty() ||
                imported.academia.calendarDays.isNotEmpty()
            if (hasPortalCourses || !imported.isUnifiedBundle || !imported.academia.isSampleData) {
                dao.replaceSnapshot(imported.academia)
            }
            if ((imported.vault != null || imported.preferences != null) && appContext != null) {
                SlateVaultStorage.restoreUnifiedPayload(
                    context = appContext,
                    payload = imported.vault ?: SlateUnifiedVaultPayload(),
                    preferencesBackup = imported.preferences
                )
            }
            appContext?.let { ctx ->
                preferences.syncThemeMirror()
                SlateWidgetUpdater.updateAll(ctx)
            }
        }
        result
    }
}
