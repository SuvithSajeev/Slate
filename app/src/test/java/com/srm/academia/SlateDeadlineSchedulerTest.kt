package com.srm.academia

import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.ReminderCadenceEngine
import com.srm.academia.domain.ReminderCadenceMode
import com.srm.academia.notifications.DeadlineItemType
import com.srm.academia.notifications.SlateDeadlineScheduler
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlateDeadlineSchedulerTest {

    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun resolveDeadlineEpochMillis_defaultsTo9AmWhenTimeUnset() {
        val dateStartMs = LocalDate.of(2026, 12, 10)
            .atStartOfDay(istZone)
            .toInstant()
            .toEpochMilli()

        val resolved = ReminderCadenceEngine.resolveDeadlineEpochMillis(
            dueDateMillis = dateStartMs,
            reminderTimeMinutes = null,
            zoneId = istZone
        )
        val expected = LocalDate.of(2026, 12, 10)
            .atTime(9, 0)
            .atZone(istZone)
            .toInstant()
            .toEpochMilli()

        assertEquals(expected, resolved)
    }

    @Test
    fun defaultMilestoneOffsets_produce24h12h6h1hAndDueNow_andFilterPastOffsets() {
        val nowMs = LocalDate.of(2026, 12, 10)
            .atTime(10, 0)
            .atZone(istZone)
            .toInstant()
            .toEpochMilli()
        val deadline48h = nowMs + 48 * 3_600_000L

        val allTriggers = ReminderCadenceEngine.computeTriggers(
            deadlineEpochMs = deadline48h,
            config = ReminderCadenceConfig(),
            nowEpochMs = nowMs
        )
        assertEquals(5, allTriggers.size)
        assertEquals(
            listOf("24h left", "12h left", "6h left", "1h left", "Due now"),
            allTriggers.map { it.countdownLabel }
        )
        assertEquals(deadline48h - 24 * 3_600_000L, allTriggers[0].triggerEpochMs)
        assertEquals(deadline48h - 12 * 3_600_000L, allTriggers[1].triggerEpochMs)
        assertEquals(deadline48h - 6 * 3_600_000L, allTriggers[2].triggerEpochMs)
        assertEquals(deadline48h - 1 * 3_600_000L, allTriggers[3].triggerEpochMs)
        assertEquals(deadline48h, allTriggers[4].triggerEpochMs)

        // When deadline is only 8 hours away, 24h and 12h are filtered out
        val deadline8h = nowMs + 8 * 3_600_000L
        val partialTriggers = ReminderCadenceEngine.computeTriggers(
            deadlineEpochMs = deadline8h,
            config = ReminderCadenceConfig(),
            nowEpochMs = nowMs
        )
        assertEquals(listOf("6h left", "1h left", "Due now"), partialTriggers.map { it.countdownLabel })
    }

    @Test
    fun repeatingInterval5h_respects20AlarmCap() {
        val nowMs = 1_765_000_000_000L
        val deadlineMs = nowMs + 150 * 3_600_000L // 150h away -> 30 possible slots, capped at 20

        val slots = ReminderCadenceEngine.computeTriggers(
            deadlineEpochMs = deadlineMs,
            config = ReminderCadenceConfig(
                mode = ReminderCadenceMode.REPEATING_INTERVAL,
                repeatIntervalHours = 5,
                maxAlarmsPerItem = 20
            ),
            nowEpochMs = nowMs
        )
        assertEquals(20, slots.size)
        assertEquals("Due now", slots.last().countdownLabel)
        assertEquals(deadlineMs - 5 * 3_600_000L, slots[slots.lastIndex - 1].triggerEpochMs)
    }

    @Test
    fun offAtDeadlineOnly_producesSingleDeadlineTrigger() {
        val nowMs = 1_765_000_000_000L
        val deadlineMs = nowMs + 30 * 3_600_000L
        val slots = ReminderCadenceEngine.computeTriggers(
            deadlineEpochMs = deadlineMs,
            config = ReminderCadenceConfig(mode = ReminderCadenceMode.OFF_AT_DEADLINE_ONLY),
            nowEpochMs = nowMs
        )
        assertEquals(1, slots.size)
        assertEquals(deadlineMs, slots.single().triggerEpochMs)
        assertEquals("Due now", slots.single().countdownLabel)
    }

    @Test
    fun planTaskAndMoneyAlarms_respectOverridesCompletionAndCollisionFreeCodes() {
        val nowLocal = LocalDate.of(2026, 12, 10).atTime(8, 0).atZone(istZone)
        val nowMs = nowLocal.toInstant().toEpochMilli()
        val dueDateMs = LocalDate.of(2026, 12, 12).atStartOfDay(istZone).toInstant().toEpochMilli() // 49h away at 09:00 AM

        val activeTask = TaskItem(
            id = "task-1",
            listId = "default_my_tasks",
            title = "Submit COA Record",
            details = "Get signature",
            isCompleted = false,
            dueDateMillis = dueDateMs,
            reminderTimeMinutes = null // defaults to 09:00 AM
        )
        val completedTask = activeTask.copy(id = "task-done", isCompleted = true)
        val taskAlarms = SlateDeadlineScheduler.planTaskAlarms(
            tasks = listOf(activeTask, completedTask),
            listNamesById = mapOf("default_my_tasks" to "My Tasks"),
            globalCadence = ReminderCadenceConfig(),
            nowEpochMs = nowMs,
            zoneId = istZone
        )
        assertEquals(5, taskAlarms.size)
        assertTrue(taskAlarms.all { it.itemId == "task-1" && it.requestCode in 1_100_000 until 1_300_000 })

        val split = SplitItem(
            id = "split-1",
            friendName = "Hanzel",
            description = "Mandi",
            amount = 199.0,
            direction = SplitDirection.OWED_TO_ME,
            isSettled = false,
            createdAt = nowMs,
            dueDateMillis = dueDateMs,
            reminderEnabled = true,
            reminderTimeMinutes = null,
            reminderCadenceOverride = ReminderCadenceConfig(mode = ReminderCadenceMode.OFF_AT_DEADLINE_ONLY)
        )
        val settledSplit = split.copy(id = "split-settled", isSettled = true)
        val bill = BillReminderItem(
            id = "bill-1",
            title = "Hostel WiFi",
            amount = 799.0,
            type = FinancialReminderType.PAY_BILL,
            dueDateMillis = dueDateMs,
            reminderTimeMinutes = 18 * 60,
            recurrence = BillRecurrence.MONTHLY,
            isPaidOrCompleted = false
        )
        val moneyAlarms = SlateDeadlineScheduler.planMoneyAlarms(
            splits = listOf(split, settledSplit),
            billReminders = listOf(bill),
            globalCadence = ReminderCadenceConfig(),
            nowEpochMs = nowMs,
            zoneId = istZone
        )
        // split override = 1 alarm, bill default = 5 alarms, settledSplit = 0
        assertEquals(6, moneyAlarms.size)
        assertFalse(moneyAlarms.any { it.itemId == "split-settled" })
        assertTrue(moneyAlarms.all { it.requestCode in 1_300_000 until 1_500_000 })
        assertTrue(moneyAlarms.any { it.title.contains("Hanzel") && it.itemType == DeadlineItemType.SPLIT })
        assertTrue(moneyAlarms.any { it.title.contains("Hostel WiFi") && it.itemType == DeadlineItemType.BILL_REMINDER })
    }
}
