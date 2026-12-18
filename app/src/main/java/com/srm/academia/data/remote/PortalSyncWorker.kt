/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.remote

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.srm.academia.data.local.AcademiaDatabase
import com.srm.academia.data.local.PortalBackendMode
import com.srm.academia.data.local.PortalNetworkClassifier
import com.srm.academia.data.local.PortalSessionStore
import com.srm.academia.data.local.PortalSyncCoordinator
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.domain.AttendanceDiffEngine
import com.srm.academia.domain.PortalSyncPolicy
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.widgets.SlateWidgetUpdater
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * Silent daytime-only (08:00-20:59) 15-minute WorkManager keep-alive + stale sync using disk-persisted
 * sp.srmist.edu.in JSESSIONID cookies with exponential backoff.
 * Cancels immediately on confirmed youLogin.jsp redirect and never wipes cached portal data.
 */
class PortalSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val prefs = PreferencesManager(applicationContext)
            val keepAliveEnabled = prefs.backgroundKeepAliveEnabledFlow.firstOrNull() ?: true
            if (!keepAliveEnabled) {
                cancelScheduledSync(applicationContext)
                return Result.success()
            }
            if (!PortalSyncPolicy.isDaytimeSyncWindow()) {
                return Result.success()
            }
            if (PortalSyncCoordinator.mutex.isLocked) {
                // Foreground sync already owns the session; avoid racing.
                return Result.success()
            }
            PortalSyncCoordinator.mutex.withLock {
                val alreadyExpired = prefs.portalSessionExpiredFlow.firstOrNull() ?: false
                if (alreadyExpired) {
                    cancelScheduledSync(applicationContext)
                    return@withLock Result.success()
                }
                val triggerSource = inputData.getString(KEY_TRIGGER_SOURCE).orEmpty()
                val isClassEndTrigger = triggerSource == TRIGGER_CLASS_END
                val lastSyncMs = prefs.lastPortalSyncMsFlow.firstOrNull() ?: 0L
                val nowMs = System.currentTimeMillis()
                val minCooldownMs = if (isClassEndTrigger) {
                    CLASS_END_MIN_SYNC_GAP_MS
                } else {
                    PortalSyncPolicy.ON_START_COOLDOWN_MS
                }
                val sessionStore = PortalSessionStore(applicationContext)
                val lastTouchMs = sessionStore.cookieJar.getLastPortalTouchMs()
                val recentTouchCutoff = maxOf(lastSyncMs, lastTouchMs)
                if (isClassEndTrigger && lastSyncMs > 0L && nowMs >= lastSyncMs && (nowMs - lastSyncMs) < minCooldownMs) {
                    return@withLock Result.success()
                }
                val savedCreds = sessionStore.getSavedCredentials()
                val customApiUrl = prefs.customApiBaseUrlFlow.firstOrNull().orEmpty()
                val hasCreds = savedCreds.first.isNotBlank() && savedCreds.second.isNotEmpty()
                if (!sessionStore.cookieJar.hasSavedSession() && !(customApiUrl.isNotBlank() && hasCreds)) {
                    return@withLock Result.success()
                }
                val dao = AcademiaDatabase.getInstance(applicationContext).academiaDao()
                val previousSnapshot = dao.observeSnapshot().firstOrNull()
                val profile = dao.observeProfile().firstOrNull()
                if (profile == null || profile.isSampleData) {
                    return@withLock Result.success()
                }
                val backendMode = prefs.portalBackendModeFlow.firstOrNull() ?: PortalBackendMode.AUTO
                val scraper = SrmAcademiaScraper()
                val netType = PortalNetworkClassifier.detectNetworkType(applicationContext)
                val isStaleData = PortalSyncPolicy.shouldFetchFullSnapshotInBackground(
                    lastSyncEpochMs = lastSyncMs,
                    nowEpochMs = nowMs,
                    forceRefresh = isClassEndTrigger
                )

                // Lightweight authenticated GET keep-alive every ~15m to slide JSESSIONID idle timer
                if (!isStaleData &&
                    customApiUrl.isBlank() &&
                    backendMode != PortalBackendMode.ACADEMIA &&
                    sessionStore.cookieJar.hasSavedSession()
                ) {
                    if (recentTouchCutoff > 0L && nowMs >= recentTouchCutoff && (nowMs - recentTouchCutoff) < minCooldownMs) {
                        return@withLock Result.success()
                    }
                    val ping = scraper.pingKeepAliveDetailed(sessionStore.cookieJar)
                    prefs.recordKeepAlivePing(nowMs, ping.sanitizedOutcome, netType)
                    when (ping.status) {
                        SilentSessionStatus.SYNCED -> {
                            sessionStore.cookieJar.recordPortalTouchMs()
                            prefs.setPortalSessionExpired(false)
                            return@withLock Result.success()
                        }
                        SilentSessionStatus.EXPIRED,
                        SilentSessionStatus.INVALID_CREDENTIALS -> {
                            prefs.setPortalSessionExpired(true)
                            cancelScheduledSync(applicationContext)
                            return@withLock Result.success()
                        }
                        SilentSessionStatus.NETWORK_UNAVAILABLE -> {
                            return@withLock if (runAttemptCount < 2) Result.retry() else Result.success()
                        }
                        SilentSessionStatus.PARSE_ERROR,
                        SilentSessionStatus.NO_SAVED_SESSION -> {
                            return@withLock Result.success()
                        }
                    }
                }

                val result = scraper.trySilentSessionSync(
                    cookieJar = sessionStore.cookieJar,
                    fallbackUserId = profile.registerNumber,
                    savedCredentials = savedCreds,
                    customApiBaseUrl = customApiUrl,
                    backendMode = backendMode
                )
                when (result.status) {
                    SilentSessionStatus.SYNCED -> {
                        sessionStore.cookieJar.recordPortalTouchMs()
                        prefs.setPortalSessionExpired(false)
                        prefs.recordKeepAlivePing(nowMs, "200 OK", netType)
                        val synced = result.snapshot
                        if (synced != null && (synced.attendance.isNotEmpty() || synced.marks.isNotEmpty())) {
                            dao.replaceSnapshot(synced)
                            prefs.setLastPortalSyncMs(System.currentTimeMillis())
                            val updatesEnabled = prefs.attendanceUpdatesEnabledFlow.firstOrNull() ?: true
                            if (updatesEnabled) {
                                AttendanceDiffEngine.diffSnapshots(previousSnapshot, synced)?.let { diff ->
                                    ClassNotificationScheduler.postAttendanceUpdateNotification(applicationContext, diff)
                                }
                            }
                        }
                        ClassNotificationScheduler.rescheduleFromDatabase(applicationContext)
                        SlateWidgetUpdater.updateAll(applicationContext)
                        Result.success()
                    }
                    SilentSessionStatus.NETWORK_UNAVAILABLE -> {
                        prefs.recordKeepAlivePing(nowMs, "network", netType)
                        if (!isClassEndTrigger && runAttemptCount < 2) Result.retry() else Result.success()
                    }
                    SilentSessionStatus.EXPIRED,
                    SilentSessionStatus.INVALID_CREDENTIALS -> {
                        prefs.recordKeepAlivePing(nowMs, "youLogin.jsp", netType)
                        prefs.setPortalSessionExpired(true)
                        cancelScheduledSync(applicationContext)
                        Result.success()
                    }
                    SilentSessionStatus.PARSE_ERROR -> {
                        prefs.recordKeepAlivePing(nowMs, "parse_error", netType)
                        Result.success()
                    }
                    SilentSessionStatus.NO_SAVED_SESSION -> Result.success()
                }
            }
        }.getOrElse {
            Result.success()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "srm_portal_periodic_sync"
        private const val UNIQUE_CLASS_END_WORK_NAME = "srm_portal_class_end_sync"
        private const val KEY_TRIGGER_SOURCE = "trigger_source"
        private const val TRIGGER_CLASS_END = "class_end"
        private const val CLASS_END_MIN_SYNC_GAP_MS = 3L * 60L * 1000L

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val workRequest = PeriodicWorkRequestBuilder<PortalSyncWorker>(
                PortalSyncPolicy.WORKER_KEEP_ALIVE_INTERVAL_MINUTES,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    PortalSyncPolicy.WORKER_BACKOFF_INITIAL_SECONDS,
                    TimeUnit.SECONDS
                )
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        }

        fun scheduleClassEndOpportunisticSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val workRequest = OneTimeWorkRequestBuilder<PortalSyncWorker>()
                .setInitialDelay(PortalSyncPolicy.CLASS_END_SYNC_DELAY_MINUTES, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_TRIGGER_SOURCE to TRIGGER_CLASS_END))
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_CLASS_END_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
        }

        fun cancelScheduledSync(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            wm.cancelUniqueWork(UNIQUE_CLASS_END_WORK_NAME)
        }
    }
}
