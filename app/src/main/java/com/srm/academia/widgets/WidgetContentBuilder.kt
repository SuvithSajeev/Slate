/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.widgets

import com.srm.academia.data.calendar.CalendarMarkerEngine
import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MessMealType
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.domain.TimetableCourseResolver
import com.srm.academia.notifications.ClassNotificationScheduler
import com.srm.academia.ui.components.DayOrderScheduleMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class MessMealRowModel(
    val shortTitle: String,
    val dishesSummary: String,
    val isHighlighted: Boolean
)

data class MessWidgetModel(
    val headerLabel: String,
    val badgeShort: String,
    val activeIndex: Int,
    val rows: List<MessMealRowModel>
)

data class DayOutlookPill(
    val dayShort: String,
    val valueLabel: String,
    val isWorkingDay: Boolean,
    val hasCalendarEvent: Boolean = false
)

data class DayOrderWidgetModel(
    val dateLabel: String,
    val dayNumberWatermark: String,
    val headline: String,
    val nextAccentLine: String,
    val metaLine: String,
    val outlookPills: List<DayOutlookPill>,
    val calendarHighlightLine: String? = null
)

data class DashboardWidgetModel(
    val studentFirstName: String,
    val syncLabel: String,
    val overallPctStr: String,
    val subjectCountStr: String,
    val below75CountStr: String,
    val hasBelow75: Boolean,
    val bannerTitle: String,
    val bannerSub: String,
    val scheduleLine1: String,
    val scheduleLine2: String
)

data class TasksWidgetRow(
    val taskId: String,
    val title: String,
    val metaLabel: String,
    val isOverdue: Boolean
)

data class TasksWidgetModel(
    val totalPendingCount: Int,
    val rows: List<TasksWidgetRow>
)

data class MoneyWidgetModel(
    val totalFormatted: String,
    val upiFormatted: String,
    val cashFormatted: String,
    val collectFormatted: String,
    val payFormatted: String,
    val topCollectFriend: String,
    val topPayFriend: String
)

object WidgetContentBuilder {

    private val headerDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.US)
    private val inrWhole = DecimalFormat("#,##,##0", DecimalFormatSymbols(Locale("en", "IN")))
    private val inrDecimal = DecimalFormat("#,##,##0.00", DecimalFormatSymbols(Locale("en", "IN")))

    fun formatInrCompact(amount: Double): String {
        val safe = abs(amount)
        val rounded = kotlin.math.round(safe * 100.0) / 100.0
        val body = if (abs(rounded - rounded.toLong().toDouble()) < 0.005) {
            inrWhole.format(rounded.toLong())
        } else {
            inrDecimal.format(rounded)
        }
        return if (amount < -0.005) "-₹$body" else "₹$body"
    }

    fun buildMessWidget(
        menu: List<DayMessMenu>,
        nowTime: LocalTime = LocalTime.now(),
        today: LocalDate = LocalDate.now()
    ): MessWidgetModel {
        val window = SrmMessMenuProvider.resolveActiveMealWindow(nowTime, today.dayOfWeek.value)
        val effectiveMenu = menu.ifEmpty { SrmMessMenuProvider.defaultWeeklyMenu() }
        val dayMenu = effectiveMenu.firstOrNull { it.dayOfWeek == window.menuDayOfWeek }
            ?: SrmMessMenuProvider.defaultWeeklyMenu().firstOrNull { it.dayOfWeek == window.menuDayOfWeek }

        val activeIndex = when (window.mealType) {
            MessMealType.BREAKFAST -> 0
            MessMealType.LUNCH -> 1
            MessMealType.SNACKS -> 2
            MessMealType.DINNER -> 3
        }

        val mealSpecs = listOf(
            Triple("Brk • 07:00", dayMenu?.breakfast.orEmpty(), 0),
            Triple("Lun • 12:00", dayMenu?.lunch.orEmpty(), 1),
            Triple("Snk • 16:15", dayMenu?.snacks.orEmpty(), 2),
            Triple("Din • 19:15", dayMenu?.dinner.orEmpty(), 3)
        )

        val rows = mealSpecs.map { (label, dishes, idx) ->
            val summary = dishes.take(2).joinToString(", ").ifBlank { "Menu unavailable" }
            MessMealRowModel(
                shortTitle = label,
                dishesSummary = summary,
                isHighlighted = idx == activeIndex
            )
        }

        val dayTitle = if (window.isTomorrow) "TOMORROW" else SrmMessMenuProvider.dayName(window.menuDayOfWeek).take(3).uppercase(Locale.US)
        return MessWidgetModel(
            headerLabel = "MESS MENU • $dayTitle",
            badgeShort = if (window.isLiveNow) "LIVE" else "NEXT",
            activeIndex = activeIndex,
            rows = rows
        )
    }

    fun buildDayOrderWidget(
        snapshot: AcademiaSnapshot?,
        semesterStartDate: LocalDate? = null,
        today: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        calendarEvents: List<SyncedCalendarEvent> = emptyList(),
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4
    ): DayOrderWidgetModel {
        val holidayDates = snapshot?.calendarDays
            ?.filter { it.isHoliday }
            ?.mapNotNull { runCatching { LocalDate.of(it.year, it.month, it.dayOfMonth) }.getOrNull() }
            ?.toSet()
            ?: emptySet()

        val liveDo = snapshot?.timeline?.currentDayOrder?.takeIf {
            snapshot.profile.isSampleDataFlag().not() && it in 1..5
        }
        val status = SrmDayOrderEngine.resolveTodayStatus(
            today = today,
            semesterStartDate = semesterStartDate,
            holidayDates = holidayDates,
            livePortalDayOrder = liveDo,
            scheduleMode = scheduleMode
        )

        val dateLabel = today.format(headerDateFormatter).uppercase(Locale.US)
        val watermark = today.dayOfMonth.toString()

        val outlookPills = (1..3).map { offset ->
            val targetDate = today.plusDays(offset.toLong())
            val dayShort = targetDate.dayOfWeek.name.take(3).lowercase(Locale.US)
                .replaceFirstChar { it.titlecase(Locale.US) }
            val futureDo = SrmDayOrderEngine.computeDayOrderForDate(
                targetDate,
                semesterStartDate,
                holidayDates,
                scheduleMode
            )
            val valLabel = when {
                futureDo != null -> "DO$futureDo"
                scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 &&
                    targetDate.isAfter(SrmDayOrderEngine.FIRST_YEAR_CUTOFF_DATE) &&
                    (semesterStartDate == null || targetDate.isBefore(semesterStartDate)) -> "End"
                targetDate in holidayDates -> "Hol"
                else -> "Off"
            }
            DayOutlookPill(
                dayShort = dayShort,
                valueLabel = valLabel,
                isWorkingDay = futureDo != null,
                hasCalendarEvent = CalendarMarkerEngine.eventsOnDate(calendarEvents, targetDate, zoneId).isNotEmpty()
            )
        }

        val resolvedSlots = if (snapshot != null && snapshot.timetable.isNotEmpty()) {
            TimetableCourseResolver.resolveSlotsForDisplay(
                timetable = snapshot.timetable,
                attendance = snapshot.attendance,
                marks = snapshot.marks
            )
        } else {
            emptyList()
        }

        val nowMs = today.atTime(nowTime).atZone(zoneId).toInstant().toEpochMilli()
        val focusEvent = CalendarMarkerEngine.pickFocusEventForDay(calendarEvents, today, nowMs, zoneId)
        val calHighlight = focusEvent?.let { ev ->
            "Cal: ${CalendarMarkerEngine.formatShortEventTime(ev, zoneId)} • ${ev.title}"
        }

        val activeDo = status.dayOrder
        if (activeDo != null) {
            val blocks = ClassNotificationScheduler.mergeDaySlotsToBlocks(today, activeDo, resolvedSlots, zoneId)
            val ongoing = blocks.firstOrNull { nowMs in it.startEpochMs until it.endEpochMs }
            val next = blocks.firstOrNull { it.startEpochMs > nowMs }
            val headline = if (status.isLastWorkingDay) "Last Working Day • DO$activeDo" else "Day Order $activeDo"
            val focus = ongoing ?: next
            val accentLine = when {
                ongoing != null -> "LIVE • ${ongoing.courseTitle}"
                next != null -> "Next: ${next.formattedStart} • ${next.courseTitle}"
                calHighlight != null -> calHighlight
                blocks.isEmpty() -> "No scheduled slots"
                else -> "All ${blocks.size} classes completed"
            }
            val metaLine = when {
                focus != null && calHighlight != null -> calHighlight
                focus != null -> "${focus.formattedStart} – ${focus.formattedEnd} • ${focus.room}"
                blocks.isEmpty() -> "Free day • Tap Planner"
                else -> "${blocks.size} classes today • Tap Planner"
            }

            return DayOrderWidgetModel(
                dateLabel = dateLabel,
                dayNumberWatermark = watermark,
                headline = headline,
                nextAccentLine = accentLine,
                metaLine = metaLine,
                outlookPills = outlookPills,
                calendarHighlightLine = calHighlight
            )
        }

        // Off-day / Weekend / Post-Term: find next active Day Order within 7 days
        var upcomingSummary: String? = null
        for (offset in 1..7) {
            val d = today.plusDays(offset.toLong())
            val nextDo = SrmDayOrderEngine.computeDayOrderForDate(d, semesterStartDate, holidayDates, scheduleMode)
            if (nextDo != null) {
                val dShort = d.dayOfWeek.name.take(3).lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
                val firstBlock = ClassNotificationScheduler.mergeDaySlotsToBlocks(d, nextDo, resolvedSlots, zoneId).firstOrNull()
                upcomingSummary = if (firstBlock != null) {
                    "Next: $dShort • Day $nextDo • ${firstBlock.formattedStart}"
                } else {
                    "Next: $dShort • Day Order $nextDo"
                }
                break
            }
        }

        val headline = when {
            status.isPostTermEnded -> "Classes Ended"
            today.dayOfWeek.value >= 6 -> "No classes today"
            else -> status.headlineLabel
        }
        val baseNextLine = upcomingSummary ?: if (status.isPostTermEnded) "Study / Exam Period" else status.subtitleLabel
        val baseMetaLine = if (status.isPostTermEnded) "1st-Year Classes Ended (Dec 7)" else "Tap to view Planner & Calendar"

        val accent = calHighlight ?: baseNextLine
        val meta = if (calHighlight != null) baseNextLine else baseMetaLine

        return DayOrderWidgetModel(
            dateLabel = dateLabel,
            dayNumberWatermark = watermark,
            headline = headline,
            nextAccentLine = accent,
            metaLine = meta,
            outlookPills = outlookPills,
            calendarHighlightLine = calHighlight
        )
    }

    fun buildDashboardWidget(
        snapshot: AcademiaSnapshot?,
        menu: List<DayMessMenu>,
        semesterStartDate: LocalDate? = null,
        today: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now(),
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        calendarEvents: List<SyncedCalendarEvent> = emptyList(),
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4
    ): DashboardWidgetModel {
        val doModel = buildDayOrderWidget(
            snapshot = snapshot,
            semesterStartDate = semesterStartDate,
            today = today,
            nowTime = nowTime,
            zoneId = zoneId,
            calendarEvents = calendarEvents,
            scheduleMode = scheduleMode
        )

        if (snapshot == null || snapshot.isSampleData || snapshot.attendance.isEmpty()) {
            return DashboardWidgetModel(
                studentFirstName = if (snapshot != null && !snapshot.isSampleData) {
                    "SLATE • ${snapshot.profile.name.trim().split(Regex("\\s+")).firstOrNull()?.uppercase(Locale.US) ?: "SRM"}"
                } else {
                    "SLATE • SRM STUDENT"
                },
                syncLabel = if (snapshot?.isSampleData == false) formatSyncLabel(snapshot.lastSyncedEpochMs, nowEpochMs) else "Not Signed In",
                overallPctStr = "--%",
                subjectCountStr = "0",
                below75CountStr = "0",
                hasBelow75 = false,
                bannerTitle = doModel.headline,
                bannerSub = doModel.nextAccentLine,
                scheduleLine1 = doModel.calendarHighlightLine ?: "Connect SRM Academia",
                scheduleLine2 = if (doModel.calendarHighlightLine != null) doModel.metaLine else "Attendance & Schedule ready after sync"
            )
        }

        val firstName = snapshot.profile.name.trim()
            .split(Regex("\\s+"))
            .firstOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "Student"

        val overallAtt = SrmCalculators.overallAttendancePercentage(snapshot.attendance)
        val overallStr = if (snapshot.attendance.isEmpty()) "--%" else String.format(Locale.US, "%.1f%%", overallAtt)
        val subjectCount = snapshot.attendance.size
        val below75 = snapshot.attendance.count { SrmCalculators.attendancePercentage(it.presentHours, it.conductedHours) < 75.0 }
        val syncAge = formatSyncLabel(snapshot.lastSyncedEpochMs, nowEpochMs)

        val holidayDates = snapshot.calendarDays
            .filter { it.isHoliday }
            .mapNotNull { runCatching { LocalDate.of(it.year, it.month, it.dayOfMonth) }.getOrNull() }
            .toSet()
        val status = SrmDayOrderEngine.resolveTodayStatus(today, semesterStartDate, holidayDates)
        val resolvedSlots = TimetableCourseResolver.resolveSlotsForDisplay(
            snapshot.timetable,
            snapshot.attendance,
            snapshot.marks
        )
        val blocks = status.dayOrder?.let { doVal ->
            ClassNotificationScheduler.mergeDaySlotsToBlocks(today, doVal, resolvedSlots, zoneId)
        }.orEmpty()

        val nowMs = today.atTime(nowTime).atZone(zoneId).toInstant().toEpochMilli()
        val activeOrUpcoming = blocks.filter { it.endEpochMs > nowMs }

        val calHighlight = doModel.calendarHighlightLine
        val line1 = when {
            activeOrUpcoming.isNotEmpty() -> "${activeOrUpcoming[0].formattedStart} • ${activeOrUpcoming[0].courseTitle}"
            calHighlight != null -> calHighlight
            status.dayOrder != null && blocks.isNotEmpty() -> "All ${blocks.size} classes completed today"
            else -> "No classes scheduled today"
        }
        val line2 = when {
            activeOrUpcoming.size >= 2 -> "${activeOrUpcoming[1].formattedStart} • ${activeOrUpcoming[1].courseTitle}"
            activeOrUpcoming.isNotEmpty() && calHighlight != null -> calHighlight
            else -> doModel.metaLine
        }

        return DashboardWidgetModel(
            studentFirstName = "SLATE • ${firstName.uppercase(Locale.US)}",
            syncLabel = syncAge,
            overallPctStr = overallStr,
            subjectCountStr = subjectCount.toString(),
            below75CountStr = below75.toString(),
            hasBelow75 = below75 > 0,
            bannerTitle = doModel.headline,
            bannerSub = doModel.nextAccentLine,
            scheduleLine1 = line1,
            scheduleLine2 = line2
        )
    }

    fun buildTasksWidget(
        tasks: List<TaskItem>,
        today: LocalDate = LocalDate.now(),
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TasksWidgetModel {
        val activeCount = tasks.count { !it.isCompleted }
        val picked = TasksEngine.selectWidgetTasks(tasks, today, zoneId, limit = 5)
        val rows = picked.map { task ->
            val deadlineLabel = TasksEngine.formatDeadlineLabel(task.dueDateMillis, null, today, zoneId)
            val subPart = if (task.subtasks.isNotEmpty()) {
                "${task.subtasks.count { it.isCompleted }}/${task.subtasks.size}"
            } else null
            val meta = listOfNotNull(subPart, deadlineLabel).joinToString(" • ")
            val isOverdue = TasksEngine.isTaskOverdue(task, nowEpochMs, zoneId)
            TasksWidgetRow(
                taskId = task.id,
                title = task.title,
                metaLabel = meta,
                isOverdue = isOverdue
            )
        }
        return TasksWidgetModel(
            totalPendingCount = activeCount,
            rows = rows
        )
    }

    fun buildMoneyWidget(
        wallets: WalletBalances,
        splits: List<SplitItem>
    ): MoneyWidgetModel {
        val snap = MoneyEngine.buildHomeMoneySnapshot(wallets, splits)
        val collectFriend = snap.topCollectFriends.firstOrNull()?.let {
            "${it.name} +${formatInrCompact(it.netAmount)}"
        } ?: "All settled"
        val payFriend = snap.topPayFriends.firstOrNull()?.let {
            "${it.name} -${formatInrCompact(it.netAmount)}"
        } ?: "All settled"

        return MoneyWidgetModel(
            totalFormatted = formatInrCompact(snap.totalBalance),
            upiFormatted = formatInrCompact(snap.upiBalance),
            cashFormatted = formatInrCompact(snap.cashBalance),
            collectFormatted = "+${formatInrCompact(snap.totalOwedToMe)}",
            payFormatted = "-${formatInrCompact(snap.totalIOwe)}",
            topCollectFriend = collectFriend,
            topPayFriend = payFriend
        )
    }

    private fun formatSyncLabel(lastSyncedMs: Long, nowMs: Long): String {
        if (lastSyncedMs <= 0L) return "Offline"
        val diffMins = ((nowMs - lastSyncedMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMins < 2L -> "Just synced"
            diffMins < 60L -> "${diffMins}m ago"
            diffMins < 24 * 60L -> "${diffMins / 60L}h ago"
            else -> "${diffMins / (24 * 60L)}d ago"
        }
    }

    private fun com.srm.academia.data.model.StudentProfile.isSampleDataFlag(): Boolean =
        registerNumber.equals("Not Signed In", ignoreCase = true) ||
            name.equals("SRM Student", ignoreCase = true) ||
            registerNumber.isBlank()
}
