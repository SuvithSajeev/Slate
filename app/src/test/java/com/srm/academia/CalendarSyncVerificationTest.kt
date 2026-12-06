package com.srm.academia

import com.srm.academia.data.calendar.CalendarMarkerEngine
import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TasksEngine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarSyncVerificationTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun markedDayNumbers_combinesPendingTasksUnpaidBillsTimedAndAllDayGoogleEvents() {
        val dec7 = LocalDate.of(2026, 12, 7)
        val dec10 = LocalDate.of(2026, 12, 10)
        val dec12 = LocalDate.of(2026, 12, 12)
        val dec15 = LocalDate.of(2026, 12, 15)

        val tasks = listOf(
            TaskItem(
                id = "pending_task",
                listId = "default",
                title = "Submit COA Report",
                isCompleted = false,
                dueDateMillis = TasksEngine.dateStartMillis(dec7, zone)
            ),
            TaskItem(
                id = "done_task",
                listId = "default",
                title = "Already Finished",
                isCompleted = true,
                dueDateMillis = TasksEngine.dateStartMillis(dec15, zone)
            )
        )

        val bills = listOf(
            BillReminderItem(
                id = "unpaid_bill",
                title = "Mess Fee",
                amount = 1200.0,
                type = FinancialReminderType.PAY_BILL,
                dueDateMillis = MoneyEngine.dateStartMillis(dec10, zone),
                recurrence = BillRecurrence.NONE,
                isPaidOrCompleted = false
            ),
            BillReminderItem(
                id = "paid_bill",
                title = "Paid Mobile",
                amount = 299.0,
                type = FinancialReminderType.PAY_BILL,
                dueDateMillis = MoneyEngine.dateStartMillis(dec15, zone),
                recurrence = BillRecurrence.NONE,
                isPaidOrCompleted = true
            )
        )

        val dec12UtcStart = dec12.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dec12UtcEnd = dec12.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dec7TimedStart = LocalDateTime.of(2026, 12, 7, 14, 0).atZone(zone).toInstant().toEpochMilli()
        val dec7TimedEnd = LocalDateTime.of(2026, 12, 7, 15, 30).atZone(zone).toInstant().toEpochMilli()

        val events = listOf(
            SyncedCalendarEvent(
                id = 1L,
                title = "Convocation Rehearsal",
                description = "",
                startEpochMs = dec12UtcStart,
                endEpochMs = dec12UtcEnd,
                allDay = true,
                displayColor = 0xFF6D44E5.toInt(),
                calendarName = "University"
            ),
            SyncedCalendarEvent(
                id = 2L,
                title = "IEEE Meet",
                description = "TP 402",
                startEpochMs = dec7TimedStart,
                endEpochMs = dec7TimedEnd,
                allDay = false,
                displayColor = 0xFF10B981.toInt(),
                calendarName = "Clubs"
            )
        )

        val marked = CalendarMarkerEngine.markedDayNumbersForMonth(
            year = 2026,
            month = 12,
            tasks = tasks,
            reminders = bills,
            events = events,
            zoneId = zone
        )

        assertEquals(setOf(7, 10, 12), marked)

        assertEquals(1, CalendarMarkerEngine.tasksDueOnDate(tasks, dec7, zone).size)
        assertEquals(1, CalendarMarkerEngine.billsDueOnDate(bills, dec10, zone).size)
        assertEquals(0, CalendarMarkerEngine.billsDueOnDate(bills, dec15, zone).size)

        val dec12Events = CalendarMarkerEngine.eventsOnDate(events, dec12, zone)
        assertEquals(1, dec12Events.size)
        assertEquals("All Day", CalendarMarkerEngine.formatEventTimeRange(dec12Events.first(), zone))

        val dec7Events = CalendarMarkerEngine.eventsOnDate(events, dec7, zone)
        assertEquals(1, dec7Events.size)
        val rangeLabel = CalendarMarkerEngine.formatEventTimeRange(dec7Events.first(), zone)
        assertTrue(rangeLabel.contains("2:00") && rangeLabel.contains("3:30"))

        val eventDays = CalendarMarkerEngine.eventDayNumbersForMonth(2026, 12, events, zone)
        assertEquals(setOf(7, 12), eventDays)

        val focusTimed = CalendarMarkerEngine.pickFocusEventForDay(
            events = events,
            date = dec7,
            nowEpochMs = LocalDateTime.of(2026, 12, 7, 14, 15).atZone(zone).toInstant().toEpochMilli(),
            zoneId = zone
        )
        assertEquals("IEEE Meet", focusTimed?.title)
        assertEquals("All Day", CalendarMarkerEngine.formatShortEventTime(dec12Events.first(), zone))
        assertNull(CalendarMarkerEngine.pickFocusEventForDay(emptyList(), dec7, 0L, zone))
    }
}
