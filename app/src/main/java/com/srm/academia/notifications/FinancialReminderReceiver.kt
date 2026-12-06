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
import com.srm.academia.data.repository.MoneyRepository
import com.srm.academia.widgets.WidgetThemeResolver
import kotlin.math.abs

object FinancialAlarmScheduler {

    const val CHANNEL_FINANCIAL = "slate_money_deadlines"
    const val ACTION_BILL_REMINDER = "${BuildConfig.APPLICATION_ID}.action.BILL_REMINDER"
    const val ACTION_BILL_MARK_PAID = "${BuildConfig.APPLICATION_ID}.action.BILL_MARK_PAID"
    const val ACTION_BILL_SNOOZE_1HR = "${BuildConfig.APPLICATION_ID}.action.BILL_SNOOZE_1HR"

    const val EXTRA_ITEM_ID = "extra_fin_item_id"
    const val EXTRA_IS_SPLIT = "extra_fin_is_split"
    const val EXTRA_TITLE = "extra_fin_title"
    const val EXTRA_BODY = "extra_fin_body"
    const val EXTRA_NOTIF_ID = "extra_fin_notif_id"

    private const val PREFS_REGISTRY = "slate_financial_alarm_registry"
    private const val KEY_CODES = "codes"

    fun ensureChannel(context: Context) {
        SlateDeadlineScheduler.ensureChannels(context)
    }

    fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        cancelAllAlarms(appContext)
        SlateDeadlineScheduler.rescheduleMoney(appContext)
    }

    fun scheduleSnooze1Hr(context: Context, itemId: String, isSplit: Boolean, title: String, body: String) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        val reqCode = requestCodeFor("snooze_${if (isSplit) "s" else "b"}_$itemId")
        val pi = buildReminderPendingIntent(appContext, itemId, isSplit, title, body, reqCode)
        scheduleAt(appContext, System.currentTimeMillis() + 3_600_000L, pi)
    }

    @SuppressLint("MissingPermission")
    fun postReminderNotification(
        context: Context,
        itemId: String,
        isSplit: Boolean,
        title: String,
        body: String,
        notifId: Int
    ) {
        if (!ClassNotificationScheduler.hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TARGET_MODULE, "MONEY")
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColorInt = runCatching { WidgetThemeResolver.resolve(context).accentColorInt }
            .getOrDefault(0xFF6D44E5.toInt())

        val builder = NotificationCompat.Builder(context, CHANNEL_FINANCIAL)
            .setSmallIcon(R.drawable.ic_stat_slate)
            .setColor(accentColorInt)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)

        if (!isSplit) {
            val markPaidIntent = Intent(context, FinancialReminderReceiver::class.java).apply {
                action = ACTION_BILL_MARK_PAID
                putExtra(EXTRA_ITEM_ID, itemId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            val markPaidPending = PendingIntent.getBroadcast(
                context,
                notifId + 20_000,
                markPaidIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Mark Paid & Log Expense", markPaidPending)
        }

        val snoozeIntent = Intent(context, FinancialReminderReceiver::class.java).apply {
            action = ACTION_BILL_SNOOZE_1HR
            putExtra(EXTRA_ITEM_ID, itemId)
            putExtra(EXTRA_IS_SPLIT, isSplit)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId + 40_000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, "Snooze 1 hr", snoozePending)

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun scheduleAt(context: Context, triggerMs: Long, pi: PendingIntent) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (ClassNotificationScheduler.canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    private fun cancelAllAlarms(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS_REGISTRY, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CODES, null).orEmpty()
        raw.split(",").mapNotNull { it.toIntOrNull() }.forEach { code ->
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                Intent(context, FinancialReminderReceiver::class.java).apply { action = ACTION_BILL_REMINDER },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pi)
        }
        prefs.edit().remove(KEY_CODES).apply()
    }

    private fun buildReminderPendingIntent(
        context: Context,
        itemId: String,
        isSplit: Boolean,
        title: String,
        body: String,
        reqCode: Int
    ): PendingIntent {
        val intent = Intent(context, FinancialReminderReceiver::class.java).apply {
            action = ACTION_BILL_REMINDER
            putExtra(EXTRA_ITEM_ID, itemId)
            putExtra(EXTRA_IS_SPLIT, isSplit)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, reqCode)
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(key: String): Int = 55_000 + abs(key.hashCode() % 18_000)
}

class FinancialReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FinancialAlarmScheduler.ACTION_BILL_REMINDER -> {
                val itemId = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_ITEM_ID).orEmpty()
                val isSplit = intent.getBooleanExtra(FinancialAlarmScheduler.EXTRA_IS_SPLIT, false)
                val title = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_TITLE) ?: "Payment Reminder"
                val body = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_BODY) ?: "Due today"
                val notifId = intent.getIntExtra(FinancialAlarmScheduler.EXTRA_NOTIF_ID, 55_001)
                if (itemId.isNotBlank()) {
                    FinancialAlarmScheduler.postReminderNotification(context, itemId, isSplit, title, body, notifId)
                }
            }
            FinancialAlarmScheduler.ACTION_BILL_MARK_PAID -> {
                val itemId = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_ITEM_ID).orEmpty()
                val notifId = intent.getIntExtra(FinancialAlarmScheduler.EXTRA_NOTIF_ID, 55_001)
                if (itemId.isNotBlank()) {
                    MoneyRepository.getInstance(context).markBillReminderPaid(itemId)
                    FinancialAlarmScheduler.rescheduleAll(context)
                }
                NotificationManagerCompat.from(context).cancel(notifId)
            }
            FinancialAlarmScheduler.ACTION_BILL_SNOOZE_1HR -> {
                val itemId = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_ITEM_ID).orEmpty()
                val isSplit = intent.getBooleanExtra(FinancialAlarmScheduler.EXTRA_IS_SPLIT, false)
                val title = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_TITLE) ?: "Payment Reminder"
                val body = intent.getStringExtra(FinancialAlarmScheduler.EXTRA_BODY) ?: "Snoozed reminder"
                val notifId = intent.getIntExtra(FinancialAlarmScheduler.EXTRA_NOTIF_ID, 55_001)
                if (itemId.isNotBlank()) {
                    FinancialAlarmScheduler.scheduleSnooze1Hr(context, itemId, isSplit, title, body)
                }
                NotificationManagerCompat.from(context).cancel(notifId)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                FinancialAlarmScheduler.rescheduleAll(context)
            }
        }
    }
}
