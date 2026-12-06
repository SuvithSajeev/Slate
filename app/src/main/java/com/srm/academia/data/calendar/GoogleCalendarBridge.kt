/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.widgets.SlateWidgetUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SyncedCalendarEvent(
    val id: Long,
    val title: String,
    val description: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val allDay: Boolean,
    val displayColor: Int,
    val calendarName: String
)

/**
 * Pure-Kotlin Calendar date matching helpers (100% JVM unit-testable without Android Context).
 */
object CalendarMarkerEngine {

    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun tasksDueOnDate(
        tasks: List<TaskItem>,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> = tasks
        .filter { task ->
            val due = task.dueDateMillis ?: return@filter false
            TasksEngine.toLocalDate(due, zoneId) == date
        }
        .sortedWith(compareBy<TaskItem> { it.isCompleted }.thenBy { it.reminderTimeMinutes ?: Int.MAX_VALUE }.thenBy { it.sortOrder })

    fun billsDueOnDate(
        reminders: List<BillReminderItem>,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<BillReminderItem> = reminders
        .filter { !it.isPaidOrCompleted && MoneyEngine.toLocalDate(it.dueDateMillis, zoneId) == date }
        .sortedBy { it.reminderTimeMinutes }

    fun eventsOnDate(
        events: List<SyncedCalendarEvent>,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<SyncedCalendarEvent> {
        val dayStartMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEndMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return events.filter { ev ->
            if (ev.allDay) {
                // CalendarContract all-day events use UTC midnight boundaries
                val utcDate = Instant.ofEpochMilli(ev.startEpochMs).atZone(ZoneOffset.UTC).toLocalDate()
                utcDate == date
            } else {
                ev.startEpochMs <= dayEndMs && ev.endEpochMs >= dayStartMs
            }
        }.sortedWith(compareByDescending<SyncedCalendarEvent> { it.allDay }.thenBy { it.startEpochMs })
    }

    fun markedDayNumbersForMonth(
        year: Int,
        month: Int,
        tasks: List<TaskItem>,
        reminders: List<BillReminderItem>,
        events: List<SyncedCalendarEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Set<Int> {
        val ym = runCatching { YearMonth.of(year, month) }.getOrNull() ?: return emptySet()
        val marked = mutableSetOf<Int>()

        tasks.filter { !it.isCompleted && it.dueDateMillis != null }.forEach { t ->
            val d = TasksEngine.toLocalDate(t.dueDateMillis!!, zoneId)
            if (d.year == ym.year && d.monthValue == ym.monthValue) {
                marked += d.dayOfMonth
            }
        }

        reminders.filter { !it.isPaidOrCompleted }.forEach { b ->
            val d = MoneyEngine.toLocalDate(b.dueDateMillis, zoneId)
            if (d.year == ym.year && d.monthValue == ym.monthValue) {
                marked += d.dayOfMonth
            }
        }

        for (day in 1..ym.lengthOfMonth()) {
            val d = ym.atDay(day)
            if (eventsOnDate(events, d, zoneId).isNotEmpty()) {
                marked += day
            }
        }
        return marked
    }

    fun eventDayNumbersForMonth(
        year: Int,
        month: Int,
        events: List<SyncedCalendarEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Set<Int> {
        val ym = runCatching { YearMonth.of(year, month) }.getOrNull() ?: return emptySet()
        val days = mutableSetOf<Int>()
        for (day in 1..ym.lengthOfMonth()) {
            if (eventsOnDate(events, ym.atDay(day), zoneId).isNotEmpty()) {
                days += day
            }
        }
        return days
    }

    fun pickFocusEventForDay(
        events: List<SyncedCalendarEvent>,
        date: LocalDate,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SyncedCalendarEvent? {
        val dayEvents = eventsOnDate(events, date, zoneId)
        if (dayEvents.isEmpty()) return null
        val ongoingTimed = dayEvents.firstOrNull { !it.allDay && nowEpochMs in it.startEpochMs..it.endEpochMs }
        if (ongoingTimed != null) return ongoingTimed
        val nextTimed = dayEvents.firstOrNull { !it.allDay && it.startEpochMs > nowEpochMs }
        if (nextTimed != null) return nextTimed
        return dayEvents.firstOrNull { it.allDay } ?: dayEvents.firstOrNull()
    }

    fun formatShortEventTime(
        event: SyncedCalendarEvent,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (event.allDay) return "All Day"
        return Instant.ofEpochMilli(event.startEpochMs).atZone(zoneId).toLocalTime().format(timeFmt)
    }

    fun formatEventTimeRange(
        event: SyncedCalendarEvent,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (event.allDay) return "All Day"
        val start = Instant.ofEpochMilli(event.startEpochMs).atZone(zoneId).toLocalTime()
        val end = Instant.ofEpochMilli(event.endEpochMs).atZone(zoneId).toLocalTime()
        return "${start.format(timeFmt)} – ${end.format(timeFmt)}"
    }
}

object GoogleCalendarBridge {

    fun hasReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun queryMonthEvents(
        context: Context,
        year: Int,
        month: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<SyncedCalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasReadPermission(context)) return@withContext emptyList()
        val ym = runCatching { YearMonth.of(year, month) }.getOrNull() ?: return@withContext emptyList()
        val startMs = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = ym.atEndOfMonth().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        queryEventsInRange(context, startMs, endMs)
    }

    fun queryUpcomingWidgetEvents(
        context: Context,
        today: LocalDate = LocalDate.now(),
        daysAhead: Int = 4,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<SyncedCalendarEvent> {
        if (!hasReadPermission(context)) return emptyList()
        val startMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = today.plusDays(daysAhead.toLong() + 1L).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return queryEventsInRange(context, startMs, endMs)
    }

    private fun queryEventsInRange(
        context: Context,
        startMs: Long,
        endMs: Long
    ): List<SyncedCalendarEvent> {
        return runCatching {
            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, startMs)
            ContentUris.appendId(uriBuilder, endMs)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.DISPLAY_COLOR,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME
            )
            val selection = "${CalendarContract.Instances.VISIBLE} = 1"
            val results = mutableListOf<SyncedCalendarEvent>()

            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                selection,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val idxDesc = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val idxBegin = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val idxAllDay = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val idxColor = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
                val idxCal = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val title = cursor.getString(idxTitle)?.trim().orEmpty()
                    if (title.isBlank()) continue
                    results += SyncedCalendarEvent(
                        id = cursor.getLong(idxId),
                        title = title,
                        description = cursor.getString(idxDesc)?.trim().orEmpty(),
                        startEpochMs = cursor.getLong(idxBegin),
                        endEpochMs = cursor.getLong(idxEnd),
                        allDay = cursor.getInt(idxAllDay) == 1,
                        displayColor = cursor.getInt(idxColor),
                        calendarName = cursor.getString(idxCal)?.trim().orEmpty().ifBlank { "Google Calendar" }
                    )
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    fun buildSystemInsertEventIntent(
        date: LocalDate,
        title: String = "",
        description: String = "",
        startTimeMinutes: Int? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Intent {
        val isAllDay = startTimeMinutes == null
        val beginMs = if (isAllDay) {
            date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        } else {
            val startTime = LocalTime.of((startTimeMinutes!! / 60).coerceIn(0, 23), (startTimeMinutes % 60).coerceIn(0, 59))
            date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
        }
        val endMs = if (isAllDay) date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() else beginMs + 3_600_000L

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, isAllDay)
            if (title.isNotBlank()) putExtra(CalendarContract.Events.TITLE, title.trim())
            if (description.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, description.trim())
        }
    }

    fun insertTaskToPrimaryCalendar(
        context: Context,
        title: String,
        details: String,
        dueDateMillis: Long,
        reminderTimeMinutes: Int?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val localDate = TasksEngine.toLocalDate(dueDateMillis, zoneId)
        return insertEventToPrimaryCalendar(
            context = context,
            title = title,
            description = details,
            date = localDate,
            startTimeMinutes = reminderTimeMinutes,
            zoneId = zoneId
        )
    }

    fun insertEventToPrimaryCalendar(
        context: Context,
        title: String,
        description: String,
        date: LocalDate,
        startTimeMinutes: Int? = null,
        durationMinutes: Int = 60,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!hasWritePermission(context) || title.isBlank()) return false
        val inserted = runCatching {
            val calendarId = findWritablePrimaryCalendarId(context) ?: return@runCatching false
            val isAllDay = startTimeMinutes == null

            val (dtStart, dtEnd, tzId) = if (isAllDay) {
                val startUtc = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val endUtc = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                Triple(startUtc, endUtc, "UTC")
            } else {
                val mins = startTimeMinutes!!
                val startTime = LocalTime.of((mins / 60).coerceIn(0, 23), (mins % 60).coerceIn(0, 59))
                val startMs = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
                val endMs = startMs + durationMinutes.coerceAtLeast(15) * 60_000L
                Triple(startMs, endMs, TimeZone.getDefault().id)
            }

            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title.trim())
                if (description.isNotBlank()) put(CalendarContract.Events.DESCRIPTION, description.trim())
                put(CalendarContract.Events.DTSTART, dtStart)
                put(CalendarContract.Events.DTEND, dtEnd)
                put(CalendarContract.Events.ALL_DAY, if (isAllDay) 1 else 0)
                put(CalendarContract.Events.EVENT_TIMEZONE, tzId)
            }
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) != null
        }.getOrDefault(false)

        if (inserted) {
            SlateWidgetUpdater.updateAll(context)
        }
        return inserted
    }

    private fun findWritablePrimaryCalendarId(context: Context): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${CalendarContract.Calendars.VISIBLE} = 1 AND ${CalendarContract.Calendars.DELETED} = 0"
        return context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            null,
            "${CalendarContract.Calendars.IS_PRIMARY} DESC"
        )?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }
    }
}
