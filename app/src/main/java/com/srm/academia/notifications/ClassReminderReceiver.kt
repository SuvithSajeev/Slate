/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.srm.academia.data.local.AcademiaDatabase
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.domain.SrmDayOrderEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Delivers 1-hr Pre-Class alerts, activates/auto-cancels the silent Live Class Timer Bar,
 * handles user Dismiss actions, and re-schedules alarms across midnight, reboot, time change,
 * or exact-alarm permission changes.
 */
class ClassReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
                    ClassNotificationScheduler.ACTION_REFRESH_SCHEDULE -> {
                        ClassNotificationScheduler.rescheduleFromDatabase(appContext)
                    }

                    ClassNotificationScheduler.ACTION_PRE_CLASS_1HR -> {
                        handlePreClass(appContext, intent)
                    }

                    ClassNotificationScheduler.ACTION_ONGOING_START -> {
                        handleOngoingStart(appContext, intent)
                    }

                    ClassNotificationScheduler.ACTION_ONGOING_END -> {
                        val notifId = intent.getIntExtra(ClassNotificationScheduler.EXTRA_NOTIFICATION_ID, -1)
                        if (notifId != -1) {
                            NotificationManagerCompat.from(appContext).cancel(notifId)
                        }
                        val validDay = isTodayValidInstructionalDay(appContext, PreferencesManager(appContext))
                        ClassNotificationScheduler.onOngoingClassEnded(appContext, validDay)
                    }

                    ClassNotificationScheduler.ACTION_ONGOING_DISMISS -> {
                        val blockId = intent.getStringExtra(ClassNotificationScheduler.EXTRA_BLOCK_ID).orEmpty()
                        val notifId = intent.getIntExtra(
                            ClassNotificationScheduler.EXTRA_NOTIFICATION_ID,
                            ClassNotificationScheduler.ongoingNotificationId(blockId)
                        )
                        ClassNotificationScheduler.markOngoingBlockDismissed(appContext, blockId)
                        NotificationManagerCompat.from(appContext).cancel(notifId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handlePreClass(context: Context, intent: Intent) {
        val prefs = PreferencesManager(context)
        val enabled = prefs.preClassRemindersEnabledFlow.firstOrNull() ?: true
        if (!enabled || !isTodayValidInstructionalDay(context, prefs)) return

        val courseTitle = intent.getStringExtra(ClassNotificationScheduler.EXTRA_COURSE_TITLE).orEmpty()
        if (courseTitle.isBlank()) return
        val startLabel = intent.getStringExtra(ClassNotificationScheduler.EXTRA_START_LABEL).orEmpty()
        val endLabel = intent.getStringExtra(ClassNotificationScheduler.EXTRA_END_LABEL).orEmpty()
        val room = intent.getStringExtra(ClassNotificationScheduler.EXTRA_ROOM).orEmpty().ifBlank { "SRM Campus" }
        val slotBadge = intent.getStringExtra(ClassNotificationScheduler.EXTRA_SLOT_BADGE).orEmpty()
        val facultyName = intent.getStringExtra(ClassNotificationScheduler.EXTRA_FACULTY_NAME).orEmpty()
        val dayOrder = intent.getIntExtra(ClassNotificationScheduler.EXTRA_DAY_ORDER, 1)
        val notifId = intent.getIntExtra(ClassNotificationScheduler.EXTRA_NOTIFICATION_ID, 900_001)

        val title = "Class in 1 hr • $courseTitle"
        val body = buildString {
            append("$startLabel – $endLabel • Room $room")
            if (facultyName.isNotBlank()) {
                append("\n$facultyName")
            }
            append("\nDay Order $dayOrder")
            if (slotBadge.isNotBlank()) append(" • Slot $slotBadge")
        }

        ClassNotificationScheduler.postPreClassNotification(context, title, body, notifId)
    }

    private suspend fun handleOngoingStart(context: Context, intent: Intent) {
        val blockId = intent.getStringExtra(ClassNotificationScheduler.EXTRA_BLOCK_ID).orEmpty()
        val notifId = intent.getIntExtra(
            ClassNotificationScheduler.EXTRA_NOTIFICATION_ID,
            ClassNotificationScheduler.ongoingNotificationId(blockId)
        )
        val prefs = PreferencesManager(context)

        val enabled = prefs.ongoingClassNotificationEnabledFlow.firstOrNull() ?: true
        if (!enabled || !isTodayValidInstructionalDay(context, prefs)) {
            NotificationManagerCompat.from(context).cancel(notifId)
            return
        }

        val startMs = intent.getLongExtra(ClassNotificationScheduler.EXTRA_START_MS, 0L)
        val endMs = intent.getLongExtra(ClassNotificationScheduler.EXTRA_END_MS, 0L)
        val nowMs = System.currentTimeMillis()
        if (endMs <= 0L || nowMs >= endMs || ClassNotificationScheduler.isOngoingBlockDismissed(context, blockId)) {
            NotificationManagerCompat.from(context).cancel(notifId)
            return
        }

        val zone = ZoneId.systemDefault()
        val block = MergedClassBlock(
            blockId = blockId,
            date = LocalDate.now(),
            dayOrder = intent.getIntExtra(ClassNotificationScheduler.EXTRA_DAY_ORDER, 1),
            courseCode = intent.getStringExtra(ClassNotificationScheduler.EXTRA_COURSE_CODE).orEmpty(),
            courseTitle = intent.getStringExtra(ClassNotificationScheduler.EXTRA_COURSE_TITLE).orEmpty(),
            room = intent.getStringExtra(ClassNotificationScheduler.EXTRA_ROOM).orEmpty().ifBlank { "SRM Campus" },
            slotBadge = intent.getStringExtra(ClassNotificationScheduler.EXTRA_SLOT_BADGE).orEmpty(),
            facultyName = intent.getStringExtra(ClassNotificationScheduler.EXTRA_FACULTY_NAME).orEmpty(),
            startTime = Instant.ofEpochMilli(startMs).atZone(zone).toLocalTime(),
            endTime = Instant.ofEpochMilli(endMs).atZone(zone).toLocalTime(),
            formattedStart = intent.getStringExtra(ClassNotificationScheduler.EXTRA_START_LABEL).orEmpty(),
            formattedEnd = intent.getStringExtra(ClassNotificationScheduler.EXTRA_END_LABEL).orEmpty(),
            startEpochMs = startMs,
            endEpochMs = endMs
        )

        ClassNotificationScheduler.postOrUpdateOngoingNotification(
            context = context,
            block = block,
            nowMs = nowMs
        )
    }

    private suspend fun isTodayValidInstructionalDay(context: Context, prefs: PreferencesManager): Boolean {
        val semStart = SrmDayOrderEngine.parseIsoDateOrNull(prefs.semesterStartDateFlow.firstOrNull())
        val snapshot = AcademiaDatabase.getInstance(context).academiaDao().observeSnapshot().firstOrNull()
        val holidayDates = snapshot?.calendarDays
            ?.filter { it.isHoliday }
            ?.mapNotNull { runCatching { LocalDate.of(it.year, it.month, it.dayOfMonth) }.getOrNull() }
            ?.toSet()
            ?: emptySet()
        val livePortalDo = if (snapshot != null && !snapshot.isSampleData && snapshot.timeline.currentDayOrder in 1..5) {
            snapshot.timeline.currentDayOrder
        } else {
            null
        }
        val status = SrmDayOrderEngine.resolveTodayStatus(
            today = LocalDate.now(),
            semesterStartDate = semStart,
            holidayDates = holidayDates,
            livePortalDayOrder = livePortalDo
        )
        return status.dayOrder != null
    }
}
