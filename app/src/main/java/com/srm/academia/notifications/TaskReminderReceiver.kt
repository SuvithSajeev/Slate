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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.srm.academia.BuildConfig
import com.srm.academia.MainActivity
import com.srm.academia.R
import com.srm.academia.data.repository.TasksRepository
import com.srm.academia.widgets.WidgetThemeResolver
import kotlin.math.abs

object TaskAlarmScheduler {

    const val CHANNEL_TASKS = "slate_task_reminders"
    const val ACTION_TASK_REMINDER = "${BuildConfig.APPLICATION_ID}.action.TASK_REMINDER"
    const val ACTION_TASK_MARK_DONE = "${BuildConfig.APPLICATION_ID}.action.TASK_MARK_DONE"
    const val ACTION_TASK_SNOOZE_1HR = "${BuildConfig.APPLICATION_ID}.action.TASK_SNOOZE_1HR"

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_TITLE = "extra_task_title"
    const val EXTRA_TASK_SUBTITLE = "extra_task_subtitle"
    const val EXTRA_NOTIF_ID = "extra_task_notif_id"

    private const val PREFS_REGISTRY = "slate_task_alarm_registry"
    private const val KEY_CODES = "codes"

    fun ensureChannel(context: Context) {
        SlateDeadlineScheduler.ensureChannels(context)
    }

    fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        cancelAllAlarms(appContext)
        SlateDeadlineScheduler.rescheduleTasks(appContext)
    }

    fun scheduleSnooze1Hr(context: Context, taskId: String, title: String, subtitle: String) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        val reqCode = requestCodeFor("snooze_$taskId")
        val pi = buildReminderPendingIntent(appContext, taskId, title, subtitle, reqCode)
        scheduleAt(appContext, System.currentTimeMillis() + 3_600_000L, pi)
    }

    @SuppressLint("MissingPermission")
    fun postTaskNotification(
        context: Context,
        taskId: String,
        title: String,
        subtitle: String,
        notifId: Int
    ) {
        if (!ClassNotificationScheduler.hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("extra_target_module", "TASKS")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            Intent(context, TaskReminderReceiver::class.java).apply {
                action = ACTION_TASK_MARK_DONE
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            Intent(context, TaskReminderReceiver::class.java).apply {
                action = ACTION_TASK_SNOOZE_1HR
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_TASK_TITLE, title)
                putExtra(EXTRA_TASK_SUBTITLE, subtitle)
                putExtra(EXTRA_NOTIF_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColorInt = runCatching { WidgetThemeResolver.resolve(context).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val notification = NotificationCompat.Builder(context, CHANNEL_TASKS)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "Mark Done", doneIntent)
            .addAction(0, "Snooze 1 hr", snoozeIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    private fun buildReminderPendingIntent(
        context: Context,
        taskId: String,
        title: String,
        subtitle: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = ACTION_TASK_REMINDER
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
            putExtra(EXTRA_TASK_SUBTITLE, subtitle)
            putExtra(EXTRA_NOTIF_ID, requestCode)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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

    private fun cancelAllAlarms(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS_REGISTRY, Context.MODE_PRIVATE)
        prefs.getString(KEY_CODES, "").orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .forEach { code ->
                val intent = Intent(context, TaskReminderReceiver::class.java).apply {
                    action = ACTION_TASK_REMINDER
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
    }

    private fun requestCodeFor(id: String): Int = 920_000 + (abs(id.hashCode()) % 70_000)
}

class TaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                TaskAlarmScheduler.rescheduleAll(appContext)
            }
            TaskAlarmScheduler.ACTION_TASK_REMINDER -> {
                val taskId = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_ID).orEmpty()
                val title = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_TITLE).orEmpty()
                if (taskId.isBlank() || title.isBlank()) return
                val subtitle = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_SUBTITLE).orEmpty()
                    .ifBlank { "Task reminder • Slate" }
                val notifId = intent.getIntExtra(TaskAlarmScheduler.EXTRA_NOTIF_ID, 920_001)
                TaskAlarmScheduler.postTaskNotification(appContext, taskId, title, subtitle, notifId)
            }
            TaskAlarmScheduler.ACTION_TASK_MARK_DONE -> {
                val taskId = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_ID).orEmpty()
                val notifId = intent.getIntExtra(TaskAlarmScheduler.EXTRA_NOTIF_ID, -1)
                if (taskId.isNotBlank()) {
                    TasksRepository.getInstance(appContext).toggleComplete(taskId)
                    TaskAlarmScheduler.rescheduleAll(appContext)
                }
                if (notifId != -1) {
                    NotificationManagerCompat.from(appContext).cancel(notifId)
                }
            }
            TaskAlarmScheduler.ACTION_TASK_SNOOZE_1HR -> {
                val taskId = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_ID).orEmpty()
                val title = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_TITLE).orEmpty()
                val subtitle = intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_SUBTITLE).orEmpty()
                val notifId = intent.getIntExtra(TaskAlarmScheduler.EXTRA_NOTIF_ID, -1)
                if (taskId.isNotBlank() && title.isNotBlank()) {
                    TaskAlarmScheduler.scheduleSnooze1Hr(appContext, taskId, title, subtitle)
                }
                if (notifId != -1) {
                    NotificationManagerCompat.from(appContext).cancel(notifId)
                }
            }
        }
    }
}
