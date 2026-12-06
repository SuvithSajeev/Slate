package com.srm.academia

import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.local.VaultTaskItemDto
import com.srm.academia.data.model.DeadlineBucket
import com.srm.academia.data.model.SubtaskItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskRepeatMode
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.TasksEngine
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasksVerificationTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun recurringTaskCompletion_completesWithoutAdvancingDueDate() {
        val fridayDec4 = LocalDate.of(2026, 12, 4)
        val fridayMillis = TasksEngine.dateStartMillis(fridayDec4, zone)

        val weekdayTask = TaskItem(
            id = "t_weekday",
            listId = "default",
            title = "Practice DSA",
            dueDateMillis = fridayMillis,
            recurrence = TaskRecurrence.WEEKDAYS,
            subtasks = listOf(SubtaskItem("s1", "Solve 2 DP problems", isCompleted = true))
        )

        val completed = TasksEngine.toggleTaskCompletion(weekdayTask, nowMs = 1_700_000_000_000L, zoneId = zone)
        assertTrue(completed.isCompleted)
        assertEquals(1_700_000_000_000L, completed.completedAt)
        assertEquals(fridayDec4, TasksEngine.toLocalDate(completed.dueDateMillis!!, zone))
        assertTrue(completed.subtasks.first().isCompleted)

        val restored = TasksEngine.toggleTaskCompletion(completed, nowMs = 1_700_000_050_000L, zoneId = zone)
        assertFalse(restored.isCompleted)
        assertNull(restored.completedAt)
        assertEquals(fridayDec4, TasksEngine.toLocalDate(restored.dueDateMillis!!, zone))

        val habitTask = weekdayTask.copy(repeatMode = TaskRepeatMode.HABIT)
        val habitOutcome = TasksEngine.toggleTaskCompletionWithOutcome(
            habitTask,
            nowMs = 1_700_000_000_000L,
            zoneId = zone,
            completedLogId = "log_1"
        )
        assertFalse(habitOutcome.updatedTask.isCompleted)
        assertEquals(LocalDate.of(2026, 12, 7), TasksEngine.toLocalDate(habitOutcome.updatedTask.dueDateMillis!!, zone))
        assertFalse(habitOutcome.updatedTask.subtasks.first().isCompleted)
        assertNotNull(habitOutcome.loggedCompletedTask)
        assertTrue(habitOutcome.loggedCompletedTask!!.isCompleted)
        assertEquals(1_700_000_000_000L, habitOutcome.loggedCompletedTask!!.completedAt)

        // Older backup DTO without repeatMode defaults to REMIND_UNTIL_DUE cleanly
        val legacyDto = SlateVaultCodec.json.decodeFromString<VaultTaskItemDto>(
            """{"id":"t_legacy","listId":"default","title":"Legacy Task","recurrence":"DAILY","isCompleted":true,"completedAt":1700000000000}"""
        )
        val restoredLegacy = with(SlateVaultCodec) { legacyDto.toDomain() }!!
        assertEquals(TaskRepeatMode.REMIND_UNTIL_DUE, restoredLegacy.repeatMode)
        assertEquals(1_700_000_000_000L, restoredLegacy.completedAt)

        val dailyNext = TasksEngine.nextOccurrenceMillis(fridayMillis, TaskRecurrence.DAILY, zone)
        assertEquals(LocalDate.of(2026, 12, 5), TasksEngine.toLocalDate(dailyNext, zone))

        val weeklyNext = TasksEngine.nextOccurrenceMillis(fridayMillis, TaskRecurrence.WEEKLY, zone)
        assertEquals(LocalDate.of(2026, 12, 11), TasksEngine.toLocalDate(weeklyNext, zone))

        val monthlyNext = TasksEngine.nextOccurrenceMillis(fridayMillis, TaskRecurrence.MONTHLY, zone)
        assertEquals(LocalDate.of(2027, 1, 4), TasksEngine.toLocalDate(monthlyNext, zone))
    }

    @Test
    fun recurrenceTriggers_fireUntilDueDateAndStopAfterward() {
        val dec10 = LocalDate.of(2026, 12, 10)
        val dueMs = TasksEngine.dateStartMillis(dec10, zone)
        val deadlineMs = com.srm.academia.domain.ReminderCadenceEngine.resolveDeadlineEpochMillis(
            dueDateMillis = dueMs,
            reminderTimeMinutes = 9 * 60,
            zoneId = zone
        )
        val nowMs = LocalDate.of(2026, 12, 6).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val slots = com.srm.academia.domain.ReminderCadenceEngine.computeRecurrenceTriggers(
            deadlineEpochMs = deadlineMs,
            recurrence = TaskRecurrence.DAILY,
            nowEpochMs = nowMs,
            zoneId = zone
        )
        assertEquals(5, slots.size) // Dec 6, 7, 8, 9, 10
        assertTrue(slots.all { it.triggerEpochMs in (nowMs + 1)..deadlineMs })
    }

    @Test
    fun nonRecurringTaskToggle_setsAndClearsCompletedAt() {
        val task = TaskItem(id = "t1", listId = "default", title = "Submit Lab Record")
        val done = TasksEngine.toggleTaskCompletion(task, nowMs = 1_700_000_000_000L, zoneId = zone)
        assertTrue(done.isCompleted)
        assertEquals(1_700_000_000_000L, done.completedAt)

        val undone = TasksEngine.toggleTaskCompletion(done, nowMs = 1_700_000_050_000L, zoneId = zone)
        assertFalse(undone.isCompleted)
        assertNull(undone.completedAt)
    }

    @Test
    fun promoteSubtaskAndReorder_preservesHierarchyCleanly() {
        val parent = TaskItem(
            id = "parent",
            listId = "list_1",
            title = "OS Project",
            sortOrder = 0,
            subtasks = listOf(
                SubtaskItem("sub_a", "Draft report"),
                SubtaskItem("sub_b", "Push GitHub tag")
            )
        )

        val promotedResult = TasksEngine.promoteSubtask(
            parent = parent,
            subtaskId = "sub_a",
            newSortOrder = 1,
            newId = "promoted_1",
            nowMs = 1000L
        )
        assertNotNull(promotedResult)
        val (updatedParent, promotedTask) = promotedResult!!
        assertEquals(listOf("sub_b"), updatedParent.subtasks.map { it.id })
        assertEquals("promoted_1", promotedTask.id)
        assertEquals("Draft report", promotedTask.title)
        assertEquals("list_1", promotedTask.listId)

        val movedSubs = TasksEngine.moveSubtask(parent.subtasks, index = 1, delta = -1)
        assertEquals(listOf("sub_b", "sub_a"), movedSubs.map { it.id })

        val reordered = TasksEngine.reorderTaskInList(
            listOf(updatedParent.copy(sortOrder = 0), promotedTask.copy(sortOrder = 1)),
            taskId = "promoted_1",
            delta = -1
        )
        assertEquals(listOf("promoted_1", "parent"), reordered.map { it.id })
        assertEquals(listOf(0, 1), reordered.map { it.sortOrder })
    }

    @Test
    fun deadlineGroupingAndSorting_ordersBucketsAndStarredProperly() {
        val today = LocalDate.of(2026, 12, 6)
        val overdue = TaskItem(
            id = "ov",
            listId = "l1",
            title = "Overdue",
            dueDateMillis = TasksEngine.dateStartMillis(today.minusDays(1), zone),
            sortOrder = 3
        )
        val todayTask = TaskItem(
            id = "td",
            listId = "l1",
            title = "Today",
            dueDateMillis = TasksEngine.dateStartMillis(today, zone),
            reminderTimeMinutes = 14 * 60,
            isStarred = true,
            starredAt = 500L,
            sortOrder = 2
        )
        val tomorrowTask = TaskItem(
            id = "tm",
            listId = "l1",
            title = "Tomorrow",
            dueDateMillis = TasksEngine.dateStartMillis(today.plusDays(1), zone),
            isStarred = true,
            starredAt = 900L,
            sortOrder = 1
        )
        val upcomingTask = TaskItem(
            id = "up",
            listId = "l1",
            title = "Upcoming",
            dueDateMillis = TasksEngine.dateStartMillis(today.plusDays(4), zone),
            sortOrder = 0
        )
        val undated = TaskItem(id = "nd", listId = "l1", title = "Someday", sortOrder = 4)

        val grouped = TasksEngine.groupByDeadline(listOf(undated, upcomingTask, tomorrowTask, todayTask, overdue), today, zone)
        assertEquals(
            listOf(
                DeadlineBucket.OVERDUE,
                DeadlineBucket.TODAY,
                DeadlineBucket.TOMORROW,
                DeadlineBucket.UPCOMING,
                DeadlineBucket.NO_DUE_DATE
            ),
            grouped.keys.toList()
        )

        val byStarred = TasksEngine.sortTasks(listOf(overdue, todayTask, tomorrowTask), TaskSortOption.STARRED_RECENTLY)
        assertEquals(listOf("tm", "td", "ov"), byStarred.map { it.id })

        val homeStarred = TasksEngine.selectHomeImportantTasks(listOf(overdue, todayTask, tomorrowTask, upcomingTask), today, zone, limit = 3)
        assertEquals(listOf("td", "tm"), homeStarred.map { it.id })

        val fallbackDueToday = TasksEngine.selectHomeImportantTasks(listOf(overdue, undated), today, zone, limit = 3)
        assertEquals(listOf("ov"), fallbackDueToday.map { it.id })

        val widgetTasks = TasksEngine.selectWidgetTasks(listOf(undated, todayTask, overdue), today, zone, limit = 5)
        assertEquals(listOf("td", "ov", "nd"), widgetTasks.map { it.id })
    }
}
