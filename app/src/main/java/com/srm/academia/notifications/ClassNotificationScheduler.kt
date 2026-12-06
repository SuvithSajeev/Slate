/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.srm.academia.BuildConfig
import com.srm.academia.MainActivity
import com.srm.academia.R
import com.srm.academia.data.local.AcademiaDatabase
import com.srm.academia.data.local.PortalSessionStore
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.data.remote.PortalSyncWorker
import com.srm.academia.domain.PortalSyncPolicy
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.domain.TimetableCourseResolver
import com.srm.academia.widgets.WidgetThemeResolver
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.firstOrNull

data class MergedClassBlock(
    val blockId: String,
    val date: LocalDate,
    val dayOrder: Int,
    val courseCode: String,
    val courseTitle: String,
    val room: String,
    val slotBadge: String,
    val facultyName: String = "",
    val startTime: LocalTime,
    val endTime: LocalTime,
    val formattedStart: String,
    val formattedEnd: String,
    val startEpochMs: Long,
    val endEpochMs: Long
)

object ClassNotificationScheduler {

    const val CHANNEL_PRE_CLASS = "srm_pre_class_reminders"
    const val CHANNEL_LIVE_CLASS = "srm_live_ongoing_class"
    const val CHANNEL_ATTENDANCE = "slate_attendance_updates"

    const val ACTION_PRE_CLASS_1HR = "${BuildConfig.APPLICATION_ID}.action.PRE_CLASS_1HR"
    const val ACTION_ONGOING_START = "${BuildConfig.APPLICATION_ID}.action.ONGOING_CLASS_START"
    const val ACTION_ONGOING_END = "${BuildConfig.APPLICATION_ID}.action.ONGOING_CLASS_END"
    const val ACTION_ONGOING_DISMISS = "${BuildConfig.APPLICATION_ID}.action.ONGOING_CLASS_DISMISS"
    const val ACTION_REFRESH_SCHEDULE = "${BuildConfig.APPLICATION_ID}.action.REFRESH_CLASS_SCHEDULE"

    const val EXTRA_BLOCK_ID = "extra_block_id"
    const val EXTRA_COURSE_TITLE = "extra_course_title"
    const val EXTRA_COURSE_CODE = "extra_course_code"
    const val EXTRA_ROOM = "extra_room"
    const val EXTRA_SLOT_BADGE = "extra_slot_badge"
    const val EXTRA_FACULTY_NAME = "extra_faculty_name"
    const val EXTRA_DAY_ORDER = "extra_day_order"
    const val EXTRA_START_LABEL = "extra_start_label"
    const val EXTRA_END_LABEL = "extra_end_label"
    const val EXTRA_START_MS = "extra_start_ms"
    const val EXTRA_END_MS = "extra_end_ms"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    private const val PREFS_ALARM_REGISTRY = "srm_alarm_registry"
    private const val KEY_REQUEST_CODES = "registered_request_codes"
    private const val KEY_ACTIVE_ONGOING_IDS = "active_ongoing_notif_ids"
    private const val KEY_DISMISSED_ONGOING_BLOCKS = "dismissed_ongoing_blocks"
    private const val ATTENDANCE_UPDATE_NOTIF_ID = 975_001

    private val DISPLAY_TIME_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)
    private val TIME_RANGE_REGEX = Regex(
        """(\d{1,2})[:.](\d{2})\s*(AM|PM)?\s*(?:[\u2013\u2014\-]|to)+\s*(\d{1,2})[:.](\d{2})\s*(AM|PM)?""",
        RegexOption.IGNORE_CASE
    )
    private val HOUR_FALLBACK_TIMES = listOf(
        LocalTime.of(8, 0) to LocalTime.of(8, 50),
        LocalTime.of(8, 50) to LocalTime.of(9, 40),
        LocalTime.of(9, 45) to LocalTime.of(10, 35),
        LocalTime.of(10, 40) to LocalTime.of(11, 30),
        LocalTime.of(11, 35) to LocalTime.of(12, 25),
        LocalTime.of(12, 30) to LocalTime.of(13, 20),
        LocalTime.of(13, 25) to LocalTime.of(14, 15),
        LocalTime.of(14, 20) to LocalTime.of(15, 10),
        LocalTime.of(15, 10) to LocalTime.of(16, 0),
        LocalTime.of(16, 0) to LocalTime.of(16, 50),
        LocalTime.of(16, 50) to LocalTime.of(17, 40),
        LocalTime.of(17, 40) to LocalTime.of(18, 30)
    )

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    fun ensureNotificationChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val preClassChannel = NotificationChannel(
            CHANNEL_PRE_CLASS,
            "Class Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts 1 hour before upcoming merged classes"
            enableVibration(true)
        }

        val liveClassChannel = NotificationChannel(
            CHANNEL_LIVE_CLASS,
            "Live Class Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Silent persistent live countdown timer during active classes"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        val attendanceChannel = NotificationChannel(
            CHANNEL_ATTENDANCE,
            "Attendance Updates",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when portal sync detects course attendance changes"
            enableVibration(true)
        }

        manager.createNotificationChannel(preClassChannel)
        manager.createNotificationChannel(liveClassChannel)
        manager.createNotificationChannel(attendanceChannel)
    }

    fun isBlockActiveNow(block: MergedClassBlock, nowEpochMs: Long): Boolean =
        nowEpochMs in block.startEpochMs until block.endEpochMs

    fun computeLiveTimerProgressPercent(startEpochMs: Long, endEpochMs: Long, nowEpochMs: Long): Int {
        val totalMs = (endEpochMs - startEpochMs).coerceAtLeast(1_000L)
        val elapsedMs = (nowEpochMs - startEpochMs).coerceIn(0L, totalMs)
        return ((elapsedMs * 100L) / totalMs).toInt().coerceIn(0, 100)
    }

    /**
     * Parses time range, resolves full subject titles, and merges back-to-back periods
     * of the same subject (gap <= 15 minutes) into one continuous [MergedClassBlock].
     */
    fun mergeDaySlotsToBlocks(
        date: LocalDate,
        dayOrder: Int,
        slots: List<TimetableSlot>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<MergedClassBlock> {
        data class ParsedSlot(
            val slot: TimetableSlot,
            val start: LocalTime,
            val end: LocalTime,
            val subjectKey: String,
            val badge: String
        )

        val daySlots = slots
            .filter { slot ->
                slot.dayOrder == dayOrder &&
                    slot.courseTitle.isNotBlank() &&
                    !slot.courseTitle.equals("Free Period", ignoreCase = true)
            }
            .mapNotNull { slot ->
                val (start, end) = parseTimeRange(slot.timeSlot, slot.hourOrder) ?: return@mapNotNull null
                val subjectKey = slot.courseCode.trim().uppercase()
                    .ifBlank { slot.courseTitle.trim().lowercase() }
                val badge = slot.slotCode.trim().ifBlank { "H${slot.hourOrder}" }
                ParsedSlot(slot, start, end, subjectKey, badge)
            }
            .sortedWith(compareBy<ParsedSlot> { it.start }.thenBy { it.slot.hourOrder })

        if (daySlots.isEmpty()) return emptyList()

        val merged = mutableListOf<MutableList<ParsedSlot>>()
        for (item in daySlots) {
            val lastGroup = merged.lastOrNull()
            if (lastGroup != null) {
                val tail = lastGroup.last()
                val gapMinutes = Duration.between(tail.end, item.start).toMinutes()
                if (tail.subjectKey == item.subjectKey && gapMinutes in -5..15) {
                    lastGroup += item
                    continue
                }
            }
            merged += mutableListOf(item)
        }

        return merged.map { group ->
            val first = group.first()
            val last = group.last()
            val startTime = first.start
            val endTime = if (last.end.isAfter(first.start)) last.end else first.end
            val startEpochMs = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
            val endEpochMs = date.atTime(endTime).atZone(zoneId).toInstant().toEpochMilli()

            val firstBadge = first.badge
            val lastBadge = last.badge
            val combinedBadge = if (group.size > 1 && firstBadge != lastBadge) {
                "$firstBadge–$lastBadge"
            } else {
                firstBadge
            }

            val rooms = group
                .map { it.slot.room.trim() }
                .filter { it.isNotBlank() && !it.equals("SRM Campus", ignoreCase = true) }
                .distinct()
                .ifEmpty { listOf("SRM Campus") }
                .joinToString(" / ")

            val facultyName = group
                .map { it.slot.facultyName.trim() }
                .firstOrNull { it.isNotBlank() && !it.equals("SRM Faculty", ignoreCase = true) }
                .orEmpty()

            MergedClassBlock(
                blockId = "${date}_do${dayOrder}_${first.slot.id}",
                date = date,
                dayOrder = dayOrder,
                courseCode = first.slot.courseCode.trim(),
                courseTitle = first.slot.courseTitle.trim(),
                room = rooms,
                slotBadge = combinedBadge,
                facultyName = facultyName,
                startTime = startTime,
                endTime = endTime,
                formattedStart = startTime.format(DISPLAY_TIME_FORMAT),
                formattedEnd = endTime.format(DISPLAY_TIME_FORMAT),
                startEpochMs = startEpochMs,
                endEpochMs = endEpochMs
            )
        }
    }

    suspend fun rescheduleFromDatabase(context: Context) {
        val appContext = context.applicationContext
        ensureNotificationChannels(appContext)
        cancelAllScheduledAlarms(appContext)

        val preferences = PreferencesManager(appContext)
        val preClassEnabled = preferences.preClassRemindersEnabledFlow.firstOrNull() ?: true
        val ongoingEnabled = preferences.ongoingClassNotificationEnabledFlow.firstOrNull() ?: true

        if (!preClassEnabled && !ongoingEnabled) {
            cancelActiveOngoingNotifications(appContext)
            return
        }

        val semStartIso = preferences.semesterStartDateFlow.firstOrNull().orEmpty()
        val parsedSemStart = SrmDayOrderEngine.parseIsoDateOrNull(semStartIso)

        val snapshot = AcademiaDatabase.getInstance(appContext)
            .academiaDao()
            .observeSnapshot()
            .firstOrNull()

        if (snapshot == null) {
            cancelActiveOngoingNotifications(appContext)
            return
        }

        val holidayDates = snapshot.calendarDays
            .filter { it.isHoliday }
            .mapNotNull { runCatching { LocalDate.of(it.year, it.month, it.dayOfMonth) }.getOrNull() }
            .toSet()

        val resolvedSlots = TimetableCourseResolver.resolveSlotsForDisplay(
            timetable = snapshot.timetable,
            attendance = snapshot.attendance,
            marks = snapshot.marks
        )

        val today = LocalDate.now()
        val livePortalDo = if (!snapshot.isSampleData && snapshot.timeline.currentDayOrder in 1..5) {
            snapshot.timeline.currentDayOrder
        } else {
            null
        }
        val todayStatus = SrmDayOrderEngine.resolveTodayStatus(
            today = today,
            semesterStartDate = parsedSemStart,
            holidayDates = holidayDates,
            livePortalDayOrder = livePortalDo
        )
        if (todayStatus.dayOrder == null) {
            cancelActiveOngoingNotifications(appContext)
        }

        val nowMs = System.currentTimeMillis()
        val registeredCodes = mutableListOf<Int>()

        // Schedule across today + upcoming active instructional days (skipping weekends, holidays, post-Dec 7)
        for (offsetDays in 0L..6L) {
            val targetDate = today.plusDays(offsetDays)
            val status = SrmDayOrderEngine.resolveTodayStatus(
                today = targetDate,
                semesterStartDate = parsedSemStart,
                holidayDates = holidayDates,
                livePortalDayOrder = if (offsetDays == 0L) livePortalDo else null
            )
            val dayOrder = status.dayOrder ?: continue
            val blocks = mergeDaySlotsToBlocks(targetDate, dayOrder, resolvedSlots)

            for (block in blocks) {
                if (block.endEpochMs <= nowMs) continue

                if (preClassEnabled) {
                    val trigger1Hr = block.startEpochMs - 60 * 60_000L
                    if (trigger1Hr > nowMs) {
                        val reqCode = requestCodeFor(block.blockId, "1HR")
                        val pi = buildBlockPendingIntent(appContext, ACTION_PRE_CLASS_1HR, block, reqCode)
                        scheduleExactOrIdle(appContext, trigger1Hr, pi)
                        registeredCodes += reqCode
                    }
                }

                if (ongoingEnabled) {
                    if (isBlockActiveNow(block, nowMs)) {
                        if (!isOngoingBlockDismissed(appContext, block.blockId)) {
                            postOrUpdateOngoingNotification(appContext, block, nowMs)
                        }
                    } else if (block.startEpochMs > nowMs) {
                        val startCode = requestCodeFor(block.blockId, "START")
                        val startPi = buildBlockPendingIntent(appContext, ACTION_ONGOING_START, block, startCode)
                        scheduleExactOrIdle(appContext, block.startEpochMs, startPi)
                        registeredCodes += startCode
                    }

                    val endCode = requestCodeFor(block.blockId, "END")
                    val endPi = buildBlockPendingIntent(appContext, ACTION_ONGOING_END, block, endCode)
                    scheduleExactOrIdle(appContext, block.endEpochMs, endPi)
                    registeredCodes += endCode
                } else {
                    cancelActiveOngoingNotifications(appContext)
                }
            }
        }

        // Daily midnight+5min refresh alarm so upcoming school days auto-schedule without opening app
        val midnightRefreshMs = today.plusDays(1)
            .atTime(0, 5)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val refreshCode = requestCodeFor("DAILY_REFRESH", "MIDNIGHT")
        val refreshIntent = Intent(appContext, ClassReminderReceiver::class.java).apply {
            action = ACTION_REFRESH_SCHEDULE
        }
        val refreshPi = PendingIntent.getBroadcast(
            appContext,
            refreshCode,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrIdle(appContext, midnightRefreshMs, refreshPi)
        registeredCodes += refreshCode

        saveRegisteredRequestCodes(appContext, registeredCodes)
    }

    @SuppressLint("MissingPermission")
    fun postPreClassNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int
    ) {
        if (!hasNotificationPermission(context)) return
        ensureNotificationChannels(context)

        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColorInt = runCatching { WidgetThemeResolver.resolve(context).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val notification = NotificationCompat.Builder(context, CHANNEL_PRE_CLASS)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    @SuppressLint("MissingPermission")
    fun postOrUpdateOngoingNotification(
        context: Context,
        block: MergedClassBlock,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (!hasNotificationPermission(context)) return
        ensureNotificationChannels(context)

        val notifId = ongoingNotificationId(block.blockId)
        if (nowMs >= block.endEpochMs || isOngoingBlockDismissed(context, block.blockId)) {
            NotificationManagerCompat.from(context).cancel(notifId)
            return
        }

        val progressPct = computeLiveTimerProgressPercent(block.startEpochMs, block.endEpochMs, nowMs)

        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(block.blockId, "DISMISS"),
            Intent(context, ClassReminderReceiver::class.java).apply {
                action = ACTION_ONGOING_DISMISS
                putExtra(EXTRA_BLOCK_ID, block.blockId)
                putExtra(EXTRA_NOTIFICATION_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColorInt = runCatching { WidgetThemeResolver.resolve(context).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val detailLine = buildString {
            append("Room ${block.room}")
            append(" • Ends ${block.formattedEnd}")
            if (block.facultyName.isNotBlank()) {
                append(" • ${block.facultyName}")
            }
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_LIVE_CLASS)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(block.courseTitle)
            .setContentText(detailLine)
            .setSubText("Live Class Timer")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setWhen(block.endEpochMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setProgress(100, progressPct, false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .addAction(0, "Dismiss", dismissIntent)

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
        trackOngoingNotificationId(context, notifId)
    }

    @SuppressLint("MissingPermission")
    fun postAttendanceUpdateNotification(
        context: Context,
        summary: com.srm.academia.domain.AttendanceDiffSummary
    ) {
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return
        ensureNotificationChannels(appContext)

        val contentIntent = PendingIntent.getActivity(
            appContext,
            ATTENDANCE_UPDATE_NOTIF_ID,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_TARGET_MODULE, "PORTAL")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColorInt = runCatching { WidgetThemeResolver.resolve(appContext).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val firstLine = summary.deltas.firstOrNull()?.formatSummaryLine() ?: summary.body
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ATTENDANCE)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(summary.title)
            .setContentText(firstLine)
            .setSubText("Portal Sync")
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(appContext).notify(ATTENDANCE_UPDATE_NOTIF_ID, notification)
    }

    fun markOngoingBlockDismissed(context: Context, blockId: String) {
        if (blockId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_ALARM_REGISTRY, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DISMISSED_ONGOING_BLOCKS, "").orEmpty()
            .split('|')
            .filter { it.isNotBlank() }
            .toMutableSet()
        existing += blockId
        prefs.edit().putString(KEY_DISMISSED_ONGOING_BLOCKS, existing.toList().takeLast(32).joinToString("|")).apply()
    }

    fun isOngoingBlockDismissed(context: Context, blockId: String): Boolean {
        if (blockId.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_ALARM_REGISTRY, Context.MODE_PRIVATE)
        return prefs.getString(KEY_DISMISSED_ONGOING_BLOCKS, "").orEmpty()
            .split('|')
            .contains(blockId)
    }

    fun buildBlockPendingIntent(
        context: Context,
        action: String,
        block: MergedClassBlock,
        requestCode: Int,
        notifIdOverride: Int? = null
    ): PendingIntent {
        val notifId = notifIdOverride ?: when (action) {
            ACTION_PRE_CLASS_1HR -> requestCodeFor(block.blockId, "NOTIF_1HR")
            else -> ongoingNotificationId(block.blockId)
        }
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_BLOCK_ID, block.blockId)
            putExtra(EXTRA_COURSE_TITLE, block.courseTitle)
            putExtra(EXTRA_COURSE_CODE, block.courseCode)
            putExtra(EXTRA_ROOM, block.room)
            putExtra(EXTRA_SLOT_BADGE, block.slotBadge)
            putExtra(EXTRA_FACULTY_NAME, block.facultyName)
            putExtra(EXTRA_DAY_ORDER, block.dayOrder)
            putExtra(EXTRA_START_LABEL, block.formattedStart)
            putExtra(EXTRA_END_LABEL, block.formattedEnd)
            putExtra(EXTRA_START_MS, block.startEpochMs)
            putExtra(EXTRA_END_MS, block.endEpochMs)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancelActiveOngoingNotifications(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_ALARM_REGISTRY, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ACTIVE_ONGOING_IDS, "").orEmpty()
        val manager = NotificationManagerCompat.from(context)
        raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .forEach { manager.cancel(it) }
        prefs.edit().remove(KEY_ACTIVE_ONGOING_IDS).apply()
    }

    private fun trackOngoingNotificationId(context: Context, notifId: Int) {
        val prefs = context.getSharedPreferences(PREFS_ALARM_REGISTRY, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_ACTIVE_ONGOING_IDS, "").orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .toMutableSet()
        existing += notifId
        prefs.edit().putString(KEY_ACTIVE_ONGOING_IDS, existing.joinToString(",")).apply()
    }

    private fun cancelAllScheduledAlarms(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS_ALARM_REGISTRY, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_REQUEST_CODES, "").orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
        val baseActions = listOf(
            ACTION_PRE_CLASS_1HR,
            ACTION_ONGOING_START,
            ACTION_ONGOING_END,
            ACTION_REFRESH_SCHEDULE
        )
        for (reqCode in existing) {
            for (act in baseActions) {
                val intent = Intent(context, ClassReminderReceiver::class.java).apply { action = act }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            }
        }
        prefs.edit().remove(KEY_REQUEST_CODES).apply()
    }

    private fun saveRegisteredRequestCodes(context: Context, codes: List<Int>) {
        val prefs = context.getSharedPreferences(PREFS_ALARM_REGISTRY, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_REQUEST_CODES, codes.distinct().joinToString(",")).apply()
    }

    private fun scheduleExactOrIdle(context: Context, triggerAtMs: Long, pi: PendingIntent) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (canScheduleExactAlarms(context)) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun parseTimeRange(timeSlot: String, hourOrder: Int): Pair<LocalTime, LocalTime>? {
        val match = TIME_RANGE_REGEX.find(timeSlot)
        if (match != null) {
            val sh = match.groupValues[1].toIntOrNull() ?: return null
            val sm = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return null
            val sAmPm = match.groupValues[3]
            val eh = match.groupValues[4].toIntOrNull() ?: return null
            val em = match.groupValues[5].toIntOrNull()?.coerceIn(0, 59) ?: return null
            val eAmPm = match.groupValues[6]

            val startHour = normalizeCollegeHour(sh, sAmPm)
            var endHour = normalizeCollegeHour(eh, eAmPm)
            val start = LocalTime.of(startHour.coerceIn(0, 23), sm)
            var end = LocalTime.of(endHour.coerceIn(0, 23), em)
            if (!end.isAfter(start) && eAmPm.isBlank() && eh in 1..11) {
                endHour = (eh + 12).coerceIn(0, 23)
                end = LocalTime.of(endHour, em)
            }
            if (end.isAfter(start)) return start to end
        }
        return HOUR_FALLBACK_TIMES.getOrNull(hourOrder - 1)
    }

    private fun normalizeCollegeHour(rawHour: Int, amPmMarker: String): Int {
        if (amPmMarker.equals("PM", ignoreCase = true) && rawHour in 1..11) return rawHour + 12
        if (amPmMarker.equals("AM", ignoreCase = true)) return if (rawHour == 12) 0 else rawHour
        // SRM timetable morning begins at 08:00 AM; unlabelled 1..7 represents afternoon (13:00..19:00)
        return if (rawHour in 1..7) rawHour + 12 else rawHour
    }

    fun ongoingNotificationId(blockId: String): Int = 500_000 + (abs(blockId.hashCode()) % 400_000)

    /**
     * Triggered when an ongoing class block finishes (ACTION_ONGOING_END).
     * Schedules a single 8-minute delayed opportunistic sync ONLY when the persisted portal session
     * is still warm (touched within 15 minutes) during daytime instructional hours.
     */
    fun onOngoingClassEnded(context: Context, isValidInstructionalDay: Boolean) {
        val appContext = context.applicationContext
        val jar = PortalSessionStore(appContext).cookieJar
        val shouldSchedule = PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(
            lastPortalTouchEpochMs = jar.getLastPortalTouchMs(),
            nowEpochMs = System.currentTimeMillis(),
            hasSavedSession = jar.hasSavedSession(),
            isValidInstructionalDay = isValidInstructionalDay
        )
        if (shouldSchedule) {
            PortalSyncWorker.scheduleClassEndOpportunisticSync(appContext)
        }
    }

    private fun requestCodeFor(blockId: String, tag: String): Int =
        100_000 + (abs("$blockId|$tag".hashCode()) % 800_000)
}
