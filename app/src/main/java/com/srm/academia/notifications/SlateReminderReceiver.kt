/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.srm.academia.BuildConfig
import com.srm.academia.MainActivity
import com.srm.academia.R
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskRepeatMode
import com.srm.academia.data.repository.MoneyRepository
import com.srm.academia.data.repository.TasksRepository
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.ReminderCadenceEngine
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.widgets.WidgetThemeResolver
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class DeadlineItemType {
    TASK,
    SPLIT,
    BILL_REMINDER
}

data class PlannedDeadlineAlarm(
    val itemType: DeadlineItemType,
    val itemId: String,
    val slotKey: String,
    val triggerEpochMs: Long,
    val deadlineEpochMs: Long,
    val countdownLabel: String,
    val requestCode: Int,
    val title: String,
    val detailLine: String,
    val targetModule: String
)

object SlateDeadlineScheduler {

    const val CHANNEL_TASKS = "slate_task_reminders"
    const val CHANNEL_MONEY = "slate_money_deadlines"

    const val ACTION_DEADLINE_TRIGGER = "${BuildConfig.APPLICATION_ID}.action.SLATE_DEADLINE_TRIGGER"
    const val ACTION_TASK_MARK_DONE = "${BuildConfig.APPLICATION_ID}.action.SLATE_TASK_MARK_DONE"
    const val ACTION_MONEY_MARK_SETTLED = "${BuildConfig.APPLICATION_ID}.action.SLATE_MONEY_MARK_SETTLED"
    const val ACTION_SNOOZE_15MIN = "${BuildConfig.APPLICATION_ID}.action.SLATE_SNOOZE_15MIN"
    const val ACTION_VERIFICATION_ALERT = "${BuildConfig.APPLICATION_ID}.action.SLATE_VERIFICATION_ALERT"

    private const val VERIFICATION_ALARM_REQUEST_CODE = 1_700_001
    private const val VERIFICATION_NOTIF_ID = 1_700_001

    const val EXTRA_ITEM_TYPE = "extra_deadline_item_type"
    const val EXTRA_ITEM_ID = "extra_deadline_item_id"
    const val EXTRA_DEADLINE_MS = "extra_deadline_epoch_ms"
    const val EXTRA_TITLE = "extra_deadline_title"
    const val EXTRA_DETAIL = "extra_deadline_detail"
    const val EXTRA_TARGET_MODULE = "extra_deadline_target_module"
    const val EXTRA_COUNTDOWN = "extra_deadline_countdown"
    const val EXTRA_NOTIF_ID = "extra_deadline_notif_id"

    private const val PREFS_TASKS_REGISTRY = "slate_deadline_tasks_registry"
    private const val PREFS_MONEY_REGISTRY = "slate_deadline_money_registry"
    private const val KEY_REQUEST_CODES = "request_codes"

    private val TIME_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val taskChannel = NotificationChannel(
            CHANNEL_TASKS,
            "Task Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Customizable milestone & deadline reminders for Tasks"
            enableVibration(true)
        }
        val moneyChannel = NotificationChannel(
            CHANNEL_MONEY,
            "Money & Split Deadlines",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Customizable milestone & deadline reminders for Bills & Friend Splits"
            enableVibration(true)
        }
        manager.createNotificationChannel(taskChannel)
        manager.createNotificationChannel(moneyChannel)
    }

    fun requestCodeFor(itemType: DeadlineItemType, itemId: String, slotKey: String): Int {
        val offset = abs("$itemType|$itemId|$slotKey".hashCode()) % 200_000
        return when (itemType) {
            DeadlineItemType.TASK -> 1_100_000 + offset
            DeadlineItemType.SPLIT,
            DeadlineItemType.BILL_REMINDER -> 1_300_000 + offset
        }
    }

    fun notificationIdFor(itemType: DeadlineItemType, itemId: String): Int {
        val offset = abs("$itemType|$itemId".hashCode()) % 90_000
        return when (itemType) {
            DeadlineItemType.TASK -> 1_500_000 + offset
            DeadlineItemType.SPLIT,
            DeadlineItemType.BILL_REMINDER -> 1_600_000 + offset
        }
    }

    fun planTaskAlarms(
        tasks: List<TaskItem>,
        listNamesById: Map<String, String>,
        globalCadence: ReminderCadenceConfig,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<PlannedDeadlineAlarm> {
        val planned = mutableListOf<PlannedDeadlineAlarm>()
        tasks.asSequence()
            .filter { !it.isCompleted && it.dueDateMillis != null }
            .forEach { task ->
                val dueMs = task.dueDateMillis ?: return@forEach
                val deadlineMs = ReminderCadenceEngine.resolveDeadlineEpochMillis(
                    dueDateMillis = dueMs,
                    reminderTimeMinutes = task.reminderTimeMinutes,
                    zoneId = zoneId
                )
                val config = task.reminderCadenceOverride ?: globalCadence
                val cadenceSlots = ReminderCadenceEngine.computeTriggers(deadlineMs, config, nowEpochMs)
                val recurrenceSlots = if (task.repeatMode == TaskRepeatMode.REMIND_UNTIL_DUE) {
                    ReminderCadenceEngine.computeRecurrenceTriggers(
                        deadlineEpochMs = deadlineMs,
                        recurrence = task.recurrence,
                        nowEpochMs = nowEpochMs,
                        zoneId = zoneId
                    )
                } else {
                    emptyList()
                }
                val slots = (recurrenceSlots + cadenceSlots)
                    .distinctBy { it.triggerEpochMs }
                    .sortedBy { it.triggerEpochMs }
                    .take(24)
                if (slots.isEmpty()) return@forEach

                val listName = listNamesById[task.listId] ?: "My Tasks"
                val dueLabel = formatDueTime(deadlineMs, zoneId)
                val detail = buildString {
                    append(listName)
                    append(" • Due ")
                    append(dueLabel)
                    if (task.recurrence.badgeLabel.isNotBlank()) {
                        append(" • ")
                        append(task.recurrence.badgeLabel)
                    }
                    if (task.details.isNotBlank()) {
                        append("\n")
                        append(task.details.trim().take(120))
                    }
                }
                slots.forEach { slot ->
                    planned += PlannedDeadlineAlarm(
                        itemType = DeadlineItemType.TASK,
                        itemId = task.id,
                        slotKey = slot.slotKey,
                        triggerEpochMs = slot.triggerEpochMs,
                        deadlineEpochMs = deadlineMs,
                        countdownLabel = slot.countdownLabel,
                        requestCode = requestCodeFor(DeadlineItemType.TASK, task.id, slot.slotKey),
                        title = task.title,
                        detailLine = detail,
                        targetModule = "TASKS"
                    )
                }
            }
        return planned
    }

    fun planMoneyAlarms(
        splits: List<SplitItem>,
        billReminders: List<BillReminderItem>,
        globalCadence: ReminderCadenceConfig,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<PlannedDeadlineAlarm> {
        val planned = mutableListOf<PlannedDeadlineAlarm>()

        billReminders.asSequence()
            .filter { !it.isPaidOrCompleted && it.dueDateMillis > 0L }
            .forEach { bill ->
                val deadlineMs = ReminderCadenceEngine.resolveDeadlineEpochMillis(
                    dueDateMillis = bill.dueDateMillis,
                    reminderTimeMinutes = bill.reminderTimeMinutes,
                    zoneId = zoneId
                )
                val config = bill.reminderCadenceOverride ?: globalCadence
                val slots = ReminderCadenceEngine.computeTriggers(deadlineMs, config, nowEpochMs)
                if (slots.isEmpty()) return@forEach

                val amountLabel = MoneyFormatters.formatInr(bill.amount)
                val dueLabel = formatDueTime(deadlineMs, zoneId)
                val title = "${bill.title} • $amountLabel"
                val detail = buildString {
                    append(
                        when (bill.type) {
                            FinancialReminderType.PAY_BILL -> "Bill due ($amountLabel)"
                            FinancialReminderType.COLLECT_SPLIT -> "Collect split ($amountLabel)"
                        }
                    )
                    bill.linkedFriendName?.takeIf { it.isNotBlank() }?.let {
                        append(" • ")
                        append(it)
                    }
                    append(" • Due ")
                    append(dueLabel)
                    if (bill.recurrence.badgeLabel.isNotBlank()) {
                        append(" • ")
                        append(bill.recurrence.badgeLabel)
                    }
                }
                slots.forEach { slot ->
                    planned += PlannedDeadlineAlarm(
                        itemType = DeadlineItemType.BILL_REMINDER,
                        itemId = bill.id,
                        slotKey = slot.slotKey,
                        triggerEpochMs = slot.triggerEpochMs,
                        deadlineEpochMs = deadlineMs,
                        countdownLabel = slot.countdownLabel,
                        requestCode = requestCodeFor(DeadlineItemType.BILL_REMINDER, bill.id, slot.slotKey),
                        title = title,
                        detailLine = detail,
                        targetModule = "MONEY"
                    )
                }
            }

        splits.asSequence()
            .filter { !it.isSettled && it.reminderEnabled && it.dueDateMillis != null }
            .forEach { split ->
                val dueMs = split.dueDateMillis ?: return@forEach
                val deadlineMs = ReminderCadenceEngine.resolveDeadlineEpochMillis(
                    dueDateMillis = dueMs,
                    reminderTimeMinutes = split.reminderTimeMinutes,
                    zoneId = zoneId
                )
                val config = split.reminderCadenceOverride ?: globalCadence
                val slots = ReminderCadenceEngine.computeTriggers(deadlineMs, config, nowEpochMs)
                if (slots.isEmpty()) return@forEach

                val amountLabel = MoneyFormatters.formatInr(split.amount)
                val dueLabel = formatDueTime(deadlineMs, zoneId)
                val title = if (split.direction == SplitDirection.OWED_TO_ME) {
                    "$amountLabel owed by ${split.friendName}"
                } else {
                    "You owe $amountLabel to ${split.friendName}"
                }
                val detail = buildString {
                    append(if (split.direction == SplitDirection.OWED_TO_ME) "Owed to you" else "You owe")
                    append(" • ")
                    append(split.friendName)
                    append(" • Due ")
                    append(dueLabel)
                    if (split.description.isNotBlank()) {
                        append("\n")
                        append(split.description.trim().take(120))
                    }
                }
                slots.forEach { slot ->
                    planned += PlannedDeadlineAlarm(
                        itemType = DeadlineItemType.SPLIT,
                        itemId = split.id,
                        slotKey = slot.slotKey,
                        triggerEpochMs = slot.triggerEpochMs,
                        deadlineEpochMs = deadlineMs,
                        countdownLabel = slot.countdownLabel,
                        requestCode = requestCodeFor(DeadlineItemType.SPLIT, split.id, slot.slotKey),
                        title = title,
                        detailLine = detail,
                        targetModule = "MONEY"
                    )
                }
            }

        return planned
    }

    fun rescheduleAll(context: Context) {
        rescheduleTasks(context)
        rescheduleMoney(context)
    }

    fun rescheduleTasks(context: Context) {
        val appContext = context.applicationContext
        ensureChannels(appContext)
        cancelRegisteredAlarms(appContext, PREFS_TASKS_REGISTRY)
        if (!PreferencesManager.areTaskMoneyDeadlinesEnabledSync(appContext)) return

        val repo = TasksRepository.getInstance(appContext)
        val globalCadence = PreferencesManager.getGlobalReminderCadenceSync(appContext)
        val listNames = repo.listsFlow.value.associate { it.id to it.name }
        val planned = planTaskAlarms(
            tasks = repo.tasksFlow.value,
            listNamesById = listNames,
            globalCadence = globalCadence,
            nowEpochMs = System.currentTimeMillis()
        )
        schedulePlannedList(appContext, planned, PREFS_TASKS_REGISTRY)
    }

    fun rescheduleMoney(context: Context) {
        val appContext = context.applicationContext
        ensureChannels(appContext)
        cancelRegisteredAlarms(appContext, PREFS_MONEY_REGISTRY)
        if (!PreferencesManager.areTaskMoneyDeadlinesEnabledSync(appContext)) return

        val repo = MoneyRepository.getInstance(appContext)
        val globalCadence = PreferencesManager.getGlobalReminderCadenceSync(appContext)
        val planned = planMoneyAlarms(
            splits = repo.splitsFlow.value,
            billReminders = repo.billRemindersFlow.value,
            globalCadence = globalCadence,
            nowEpochMs = System.currentTimeMillis()
        )
        schedulePlannedList(appContext, planned, PREFS_MONEY_REGISTRY)
    }

    private fun schedulePlannedList(
        context: Context,
        alarms: List<PlannedDeadlineAlarm>,
        registryPrefsName: String
    ) {
        val codes = mutableListOf<Int>()
        alarms.forEach { alarm ->
            val pi = buildTriggerPendingIntent(context, alarm)
            scheduleAt(context, alarm.triggerEpochMs, pi)
            codes += alarm.requestCode
        }
        context.getSharedPreferences(registryPrefsName, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REQUEST_CODES, codes.distinct().joinToString(","))
            .commit()
    }

    fun scheduleVerificationAlertInOneMinute(context: Context, delayMs: Long = 60_000L): Boolean {
        val appContext = context.applicationContext
        if (!ClassNotificationScheduler.hasNotificationPermission(appContext)) return false
        ensureChannels(appContext)
        ClassNotificationScheduler.ensureNotificationChannels(appContext)

        val triggerMs = System.currentTimeMillis() + delayMs.coerceAtLeast(1_000L)
        val intent = Intent(appContext, SlateReminderReceiver::class.java).apply {
            action = ACTION_VERIFICATION_ALERT
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            VERIFICATION_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAt(appContext, triggerMs, pi)
        return true
    }

    @SuppressLint("MissingPermission")
    fun postVerificationNotification(context: Context) {
        val appContext = context.applicationContext
        if (!ClassNotificationScheduler.hasNotificationPermission(appContext)) return
        ensureChannels(appContext)

        val title = "Slate Reminders Active"
        val body = "Welcome to Slate! Your themed class, attendance, Task & Money alerts are working on time."
        val openIntent = PendingIntent.getActivity(
            appContext,
            VERIFICATION_NOTIF_ID,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val accentColorInt = runCatching { WidgetThemeResolver.resolve(appContext).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val notification = NotificationCompat.Builder(appContext, CHANNEL_TASKS)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText("Slate Alerts")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        NotificationManagerCompat.from(appContext).notify(VERIFICATION_NOTIF_ID, notification)
    }

    fun scheduleSnooze15Min(
        context: Context,
        itemType: DeadlineItemType,
        itemId: String,
        deadlineMs: Long,
        title: String,
        detail: String,
        targetModule: String
    ) {
        val appContext = context.applicationContext
        ensureChannels(appContext)
        val triggerMs = System.currentTimeMillis() + 15 * 60_000L
        val snoozeAlarm = PlannedDeadlineAlarm(
            itemType = itemType,
            itemId = itemId,
            slotKey = "snooze_15m",
            triggerEpochMs = triggerMs,
            deadlineEpochMs = deadlineMs,
            countdownLabel = formatDynamicCountdown(deadlineMs, triggerMs),
            requestCode = requestCodeFor(itemType, itemId, "snooze_15m"),
            title = title,
            detailLine = detail,
            targetModule = targetModule
        )
        scheduleAt(appContext, triggerMs, buildTriggerPendingIntent(appContext, snoozeAlarm))
    }

    @SuppressLint("MissingPermission")
    fun postDeadlineNotification(
        context: Context,
        itemType: DeadlineItemType,
        itemId: String,
        deadlineMs: Long,
        title: String,
        detail: String,
        countdownHint: String,
        targetModule: String
    ) {
        if (!ClassNotificationScheduler.hasNotificationPermission(context)) return
        ensureChannels(context)

        val channelId = if (itemType == DeadlineItemType.TASK) CHANNEL_TASKS else CHANNEL_MONEY
        val notifId = notificationIdFor(itemType, itemId)
        val nowMs = System.currentTimeMillis()
        val liveCountdown = if (deadlineMs > 0L) {
            formatDynamicCountdown(deadlineMs, nowMs)
        } else {
            countdownHint.ifBlank { "Due soon" }
        }

        val fullTitle = "$title ($liveCountdown)"
        val bigText = if (detail.isNotBlank()) "$liveCountdown • $detail" else liveCountdown

        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_TARGET_MODULE, targetModule)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneActionTitle = if (itemType == DeadlineItemType.TASK) "Mark Done" else "Mark Settled"
        val doneActionName = if (itemType == DeadlineItemType.TASK) ACTION_TASK_MARK_DONE else ACTION_MONEY_MARK_SETTLED
        val donePendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 1_000_000,
            Intent(context, SlateReminderReceiver::class.java).apply {
                action = doneActionName
                putExtra(EXTRA_ITEM_TYPE, itemType.name)
                putExtra(EXTRA_ITEM_ID, itemId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 2_000_000,
            Intent(context, SlateReminderReceiver::class.java).apply {
                action = ACTION_SNOOZE_15MIN
                putExtra(EXTRA_ITEM_TYPE, itemType.name)
                putExtra(EXTRA_ITEM_ID, itemId)
                putExtra(EXTRA_DEADLINE_MS, deadlineMs)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_TARGET_MODULE, targetModule)
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColorInt = runCatching { WidgetThemeResolver.resolve(context).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(fullTitle)
            .setContentText(bigText)
            .setSubText(if (itemType == DeadlineItemType.TASK) "Slate Tasks" else "Slate Money")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, doneActionTitle, donePendingIntent)
            .addAction(0, "Snooze 15m", snoozePendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    private fun formatDynamicCountdown(deadlineMs: Long, nowMs: Long): String {
        val diffMins = ((deadlineMs - nowMs) / 60_000L)
        return when {
            diffMins <= 0L -> "Due now"
            diffMins < 60L -> "${diffMins}m left"
            diffMins % 60L == 0L -> "${diffMins / 60L}h left"
            else -> "${diffMins / 60L}h ${diffMins % 60L}m left"
        }
    }

    private fun formatDueTime(epochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalTime().format(TIME_FORMAT)

    private fun buildTriggerPendingIntent(context: Context, alarm: PlannedDeadlineAlarm): PendingIntent {
        val intent = Intent(context, SlateReminderReceiver::class.java).apply {
            action = ACTION_DEADLINE_TRIGGER
            putExtra(EXTRA_ITEM_TYPE, alarm.itemType.name)
            putExtra(EXTRA_ITEM_ID, alarm.itemId)
            putExtra(EXTRA_DEADLINE_MS, alarm.deadlineEpochMs)
            putExtra(EXTRA_TITLE, alarm.title)
            putExtra(EXTRA_DETAIL, alarm.detailLine)
            putExtra(EXTRA_TARGET_MODULE, alarm.targetModule)
            putExtra(EXTRA_COUNTDOWN, alarm.countdownLabel)
            putExtra(EXTRA_NOTIF_ID, notificationIdFor(alarm.itemType, alarm.itemId))
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelRegisteredAlarms(context: Context, registryPrefsName: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(registryPrefsName, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_REQUEST_CODES, null).orEmpty()
        raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .forEach { code ->
                val intent = Intent(context, SlateReminderReceiver::class.java).apply {
                    action = ACTION_DEADLINE_TRIGGER
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    code,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            }
        prefs.edit().remove(KEY_REQUEST_CODES).commit()
    }

    private fun scheduleAt(context: Context, triggerMs: Long, pi: PendingIntent) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (ClassNotificationScheduler.canScheduleExactAlarms(context)) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }
}

class SlateReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> {
                SlateDeadlineScheduler.rescheduleAll(appContext)
            }

            SlateDeadlineScheduler.ACTION_DEADLINE_TRIGGER -> {
                val typeRaw = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_TYPE).orEmpty()
                val itemType = runCatching { DeadlineItemType.valueOf(typeRaw) }.getOrNull() ?: return
                val itemId = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_ID).orEmpty()
                val title = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_TITLE).orEmpty()
                if (itemId.isBlank() || title.isBlank()) return
                val deadlineMs = intent.getLongExtra(SlateDeadlineScheduler.EXTRA_DEADLINE_MS, 0L)
                val detail = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_DETAIL).orEmpty()
                val countdown = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_COUNTDOWN).orEmpty()
                val targetModule = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_TARGET_MODULE)
                    ?: if (itemType == DeadlineItemType.TASK) "TASKS" else "MONEY"

                if (itemType == DeadlineItemType.TASK) {
                    val existing = TasksRepository.getInstance(appContext).tasksFlow.value.firstOrNull { it.id == itemId }
                    if (existing == null || existing.isCompleted) return
                }

                SlateDeadlineScheduler.postDeadlineNotification(
                    context = appContext,
                    itemType = itemType,
                    itemId = itemId,
                    deadlineMs = deadlineMs,
                    title = title,
                    detail = detail,
                    countdownHint = countdown,
                    targetModule = targetModule
                )

                if (itemType == DeadlineItemType.TASK) {
                    SlateDeadlineScheduler.rescheduleTasks(appContext)
                }
            }

            SlateDeadlineScheduler.ACTION_TASK_MARK_DONE -> {
                val taskId = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_ID).orEmpty()
                val notifId = intent.getIntExtra(SlateDeadlineScheduler.EXTRA_NOTIF_ID, -1)
                if (taskId.isNotBlank()) {
                    val repo = TasksRepository.getInstance(appContext)
                    val existing = repo.tasksFlow.value.firstOrNull { it.id == taskId }
                    if (existing != null && !existing.isCompleted) {
                        repo.toggleComplete(taskId)
                    }
                    SlateDeadlineScheduler.rescheduleTasks(appContext)
                }
                if (notifId != -1) {
                    NotificationManagerCompat.from(appContext).cancel(notifId)
                }
            }

            SlateDeadlineScheduler.ACTION_MONEY_MARK_SETTLED -> {
                val typeRaw = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_TYPE).orEmpty()
                val itemType = runCatching { DeadlineItemType.valueOf(typeRaw) }.getOrNull()
                val itemId = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_ID).orEmpty()
                val notifId = intent.getIntExtra(SlateDeadlineScheduler.EXTRA_NOTIF_ID, -1)
                if (itemId.isNotBlank()) {
                    val moneyRepo = MoneyRepository.getInstance(appContext)
                    when (itemType) {
                        DeadlineItemType.SPLIT -> {
                            val split = moneyRepo.splitsFlow.value.firstOrNull { it.id == itemId }
                            if (split != null && !split.isSettled) {
                                moneyRepo.upsertSplit(
                                    split.copy(
                                        isSettled = true,
                                        settledAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                        else -> {
                            moneyRepo.markBillReminderPaid(itemId)
                        }
                    }
                    SlateDeadlineScheduler.rescheduleMoney(appContext)
                }
                if (notifId != -1) {
                    NotificationManagerCompat.from(appContext).cancel(notifId)
                }
            }

            SlateDeadlineScheduler.ACTION_SNOOZE_15MIN -> {
                val typeRaw = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_TYPE).orEmpty()
                val itemType = runCatching { DeadlineItemType.valueOf(typeRaw) }.getOrNull() ?: return
                val itemId = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_ITEM_ID).orEmpty()
                val title = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_TITLE).orEmpty()
                val detail = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_DETAIL).orEmpty()
                val deadlineMs = intent.getLongExtra(SlateDeadlineScheduler.EXTRA_DEADLINE_MS, 0L)
                val targetModule = intent.getStringExtra(SlateDeadlineScheduler.EXTRA_TARGET_MODULE)
                    ?: if (itemType == DeadlineItemType.TASK) "TASKS" else "MONEY"
                val notifId = intent.getIntExtra(SlateDeadlineScheduler.EXTRA_NOTIF_ID, -1)

                if (itemId.isNotBlank() && title.isNotBlank()) {
                    SlateDeadlineScheduler.scheduleSnooze15Min(
                        context = appContext,
                        itemType = itemType,
                        itemId = itemId,
                        deadlineMs = deadlineMs,
                        title = title,
                        detail = detail,
                        targetModule = targetModule
                    )
                }
                if (notifId != -1) {
                    NotificationManagerCompat.from(appContext).cancel(notifId)
                }
            }

            SlateDeadlineScheduler.ACTION_VERIFICATION_ALERT -> {
                SlateDeadlineScheduler.postVerificationNotification(appContext)
            }
        }
    }
}
