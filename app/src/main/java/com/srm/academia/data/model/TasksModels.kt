/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.model

import androidx.annotation.Keep
import com.srm.academia.domain.ReminderCadenceConfig
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class TasksTab(val label: String) {
    MY_TASKS("My Tasks"),
    STARRED("Starred"),
    UPCOMING("Deadlines & Upcoming")
}

@Keep
enum class TaskRecurrence(val label: String, val badgeLabel: String) {
    NONE("Does not repeat", ""),
    DAILY("Daily", "↻ Daily"),
    WEEKDAYS("Weekdays (Mon–Fri)", "↻ Weekdays"),
    WEEKLY("Weekly", "↻ Weekly"),
    MONTHLY("Monthly", "↻ Monthly")
}

@Keep
enum class TaskRepeatMode(val label: String, val subtitle: String) {
    REMIND_UNTIL_DUE(
        "Remind until due date",
        "Keep due date fixed; tapping circle marks task Done"
    ),
    HABIT(
        "Repeat task (Habit)",
        "Logs completion to history & advances to next occurrence"
    )
}

@Keep
enum class TaskSortOption(val label: String) {
    MY_ORDER("My order"),
    DATE("Date"),
    STARRED_RECENTLY("Starred recently")
}

enum class DeadlineBucket(val label: String) {
    OVERDUE("Overdue"),
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    UPCOMING("Upcoming"),
    NO_DUE_DATE("No due date")
}

@Keep
data class SubtaskItem(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false,
    val dueDateMillis: Long? = null
)

@Keep
data class TaskList(
    val id: String,
    val name: String,
    val sortOption: TaskSortOption = TaskSortOption.MY_ORDER,
    val createdAt: Long = System.currentTimeMillis()
)

@Keep
data class TaskItem(
    val id: String,
    val listId: String,
    val title: String,
    val details: String = "",
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val isStarred: Boolean = false,
    val starredAt: Long? = null,
    val dueDateMillis: Long? = null,
    val reminderTimeMinutes: Int? = null,
    val recurrence: TaskRecurrence = TaskRecurrence.NONE,
    val repeatMode: TaskRepeatMode = TaskRepeatMode.REMIND_UNTIL_DUE,
    val sortOrder: Int = 0,
    val subtasks: List<SubtaskItem> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val reminderCadenceOverride: ReminderCadenceConfig? = null
)

data class TaskCompletionOutcome(
    val originalTask: TaskItem,
    val updatedTask: TaskItem,
    val loggedCompletedTask: TaskItem? = null
)

/**
 * Pure-Kotlin Google Tasks parity logic engine (deterministic & JVM unit-testable).
 */
object TasksEngine {

    private val dateShortFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.US)
    private val timeDisplayFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun dateStartMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun toLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun nextOccurrenceMillis(
        currentDueMillis: Long?,
        recurrence: TaskRecurrence,
        zoneId: ZoneId = ZoneId.systemDefault(),
        referenceDate: LocalDate = LocalDate.now()
    ): Long {
        val baseDate = currentDueMillis?.let { toLocalDate(it, zoneId) } ?: referenceDate
        val nextDate = when (recurrence) {
            TaskRecurrence.NONE -> baseDate
            TaskRecurrence.DAILY -> baseDate.plusDays(1)
            TaskRecurrence.WEEKDAYS -> {
                var candidate = baseDate.plusDays(1)
                while (candidate.dayOfWeek == DayOfWeek.SATURDAY || candidate.dayOfWeek == DayOfWeek.SUNDAY) {
                    candidate = candidate.plusDays(1)
                }
                candidate
            }
            TaskRecurrence.WEEKLY -> baseDate.plusWeeks(1)
            TaskRecurrence.MONTHLY -> baseDate.plusMonths(1)
        }
        return dateStartMillis(nextDate, zoneId)
    }

    /**
     * Toggles a task's completion status supporting dual repeat modes:
     * - Default / [TaskRepeatMode.REMIND_UNTIL_DUE]: checking the circle ALWAYS marks the task
     *   completed (`isCompleted = true`, `completedAt = nowMs`) without auto-advancing due date.
     * - [TaskRepeatMode.HABIT] (with active recurrence != NONE): checking the circle logs a completed
     *   historical instance in Completed AND advances the active task to its next occurrence.
     * - Unchecking a completed task always restores it back to active (`isCompleted = false`).
     */
    fun toggleTaskCompletionWithOutcome(
        task: TaskItem,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        completedLogId: String = UUID.randomUUID().toString()
    ): TaskCompletionOutcome {
        if (!task.isCompleted && task.recurrence != TaskRecurrence.NONE && task.repeatMode == TaskRepeatMode.HABIT) {
            val refDate = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            val nextDue = nextOccurrenceMillis(task.dueDateMillis, task.recurrence, zoneId, refDate)
            val completedLog = task.copy(
                id = completedLogId,
                isCompleted = true,
                completedAt = nowMs,
                recurrence = TaskRecurrence.NONE,
                repeatMode = TaskRepeatMode.REMIND_UNTIL_DUE
            )
            val advancedActive = task.copy(
                dueDateMillis = nextDue,
                isCompleted = false,
                completedAt = null,
                subtasks = task.subtasks.map { it.copy(isCompleted = false) }
            )
            return TaskCompletionOutcome(
                originalTask = task,
                updatedTask = advancedActive,
                loggedCompletedTask = completedLog
            )
        }
        val nextCompleted = !task.isCompleted
        val toggled = task.copy(
            isCompleted = nextCompleted,
            completedAt = if (nextCompleted) nowMs else null
        )
        return TaskCompletionOutcome(
            originalTask = task,
            updatedTask = toggled,
            loggedCompletedTask = null
        )
    }

    fun toggleTaskCompletion(
        task: TaskItem,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TaskItem = toggleTaskCompletionWithOutcome(task, nowMs, zoneId).updatedTask

    fun sortTasks(tasks: List<TaskItem>, option: TaskSortOption): List<TaskItem> = when (option) {
        TaskSortOption.MY_ORDER -> tasks.sortedWith(compareBy<TaskItem> { it.sortOrder }.thenBy { it.createdAt })
        TaskSortOption.DATE -> tasks.sortedWith(
            compareBy<TaskItem> { it.dueDateMillis == null }
                .thenBy { it.dueDateMillis ?: Long.MAX_VALUE }
                .thenBy { it.reminderTimeMinutes ?: Int.MAX_VALUE }
                .thenBy { it.sortOrder }
        )
        TaskSortOption.STARRED_RECENTLY -> tasks.sortedWith(
            compareByDescending<TaskItem> { it.isStarred }
                .thenByDescending { it.starredAt ?: Long.MIN_VALUE }
                .thenBy { it.sortOrder }
        )
    }

    fun classifyDeadline(
        dueDateMillis: Long?,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DeadlineBucket {
        if (dueDateMillis == null) return DeadlineBucket.NO_DUE_DATE
        val date = toLocalDate(dueDateMillis, zoneId)
        return when {
            date.isBefore(today) -> DeadlineBucket.OVERDUE
            date == today -> DeadlineBucket.TODAY
            date == today.plusDays(1) -> DeadlineBucket.TOMORROW
            else -> DeadlineBucket.UPCOMING
        }
    }

    fun isTaskOverdue(
        task: TaskItem,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (task.isCompleted) return false
        val due = task.dueDateMillis ?: return false
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val dueDate = toLocalDate(due, zoneId)
        if (dueDate.isBefore(nowZdt.toLocalDate())) return true
        val remMins = task.reminderTimeMinutes ?: return false
        if (dueDate == nowZdt.toLocalDate()) {
            val triggerZdt = dueDate.atTime(LocalTime.of((remMins / 60).coerceIn(0, 23), (remMins % 60).coerceIn(0, 59))).atZone(zoneId)
            return triggerZdt.toInstant().toEpochMilli() < nowMillis
        }
        return false
    }

    fun groupByDeadline(
        tasks: List<TaskItem>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<DeadlineBucket, List<TaskItem>> {
        val sorted = sortTasks(tasks, TaskSortOption.DATE)
        val grouped = sorted.groupBy { classifyDeadline(it.dueDateMillis, today, zoneId) }
        val ordered = linkedMapOf<DeadlineBucket, List<TaskItem>>()
        DeadlineBucket.entries.forEach { bucket ->
            val items = grouped[bucket].orEmpty()
            if (items.isNotEmpty()) ordered[bucket] = items
        }
        return ordered
    }

    fun computeTriggerEpochMillis(
        dueDateMillis: Long?,
        reminderTimeMinutes: Int?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (dueDateMillis == null || reminderTimeMinutes == null) return null
        val date = toLocalDate(dueDateMillis, zoneId)
        val time = LocalTime.of((reminderTimeMinutes / 60).coerceIn(0, 23), (reminderTimeMinutes % 60).coerceIn(0, 59))
        return date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun formatCompletedLabel(
        completedAt: Long?,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String? {
        if (completedAt == null) return null
        val date = toLocalDate(completedAt, zoneId)
        val datePart = when {
            date == today -> "Today"
            date == today.minusDays(1) -> "Yesterday"
            else -> date.format(dateShortFormatter)
        }
        return "Completed $datePart"
    }

    fun formatDeadlineLabel(
        dueDateMillis: Long?,
        reminderTimeMinutes: Int?,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String? {
        if (dueDateMillis == null) return null
        val date = toLocalDate(dueDateMillis, zoneId)
        val datePart = when {
            date == today -> "Today"
            date == today.plusDays(1) -> "Tomorrow"
            date == today.minusDays(1) -> "Yesterday"
            else -> date.format(dateShortFormatter)
        }
        return if (reminderTimeMinutes != null) {
            val t = LocalTime.of((reminderTimeMinutes / 60).coerceIn(0, 23), (reminderTimeMinutes % 60).coerceIn(0, 59))
            "$datePart • ${t.format(timeDisplayFormatter)}"
        } else {
            datePart
        }
    }

    /**
     * Promotes a nested subtask to a top-level [TaskItem] in the parent's list,
     * removing it from the parent's subtasks list cleanly.
     */
    fun promoteSubtask(
        parent: TaskItem,
        subtaskId: String,
        newSortOrder: Int,
        newId: String = UUID.randomUUID().toString(),
        nowMs: Long = System.currentTimeMillis()
    ): Pair<TaskItem, TaskItem>? {
        val target = parent.subtasks.firstOrNull { it.id == subtaskId } ?: return null
        val updatedParent = parent.copy(subtasks = parent.subtasks.filterNot { it.id == subtaskId })
        val promoted = TaskItem(
            id = newId,
            listId = parent.listId,
            title = target.title,
            isCompleted = target.isCompleted,
            completedAt = if (target.isCompleted) nowMs else null,
            dueDateMillis = target.dueDateMillis,
            sortOrder = newSortOrder,
            createdAt = nowMs
        )
        return updatedParent to promoted
    }

    fun moveSubtask(subtasks: List<SubtaskItem>, index: Int, delta: Int): List<SubtaskItem> {
        val targetIdx = index + delta
        if (index !in subtasks.indices || targetIdx !in subtasks.indices) return subtasks
        val mutable = subtasks.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(targetIdx, item)
        return mutable
    }

    fun reorderTaskInList(listTasks: List<TaskItem>, taskId: String, delta: Int): List<TaskItem> {
        val ordered = sortTasks(listTasks, TaskSortOption.MY_ORDER).toMutableList()
        val idx = ordered.indexOfFirst { it.id == taskId }
        val targetIdx = idx + delta
        if (idx !in ordered.indices || targetIdx !in ordered.indices) return listTasks
        val moved = ordered.removeAt(idx)
        ordered.add(targetIdx, moved)
        return ordered.mapIndexed { newIndex, item -> item.copy(sortOrder = newIndex) }
    }

    /**
     * Returns up to [limit] active Starred Tasks (sorted by due date then starredAt), falling back
     * to top overdue/due-today tasks if no active tasks are starred.
     */
    fun selectHomeImportantTasks(
        tasks: List<TaskItem>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 3
    ): List<TaskItem> {
        val active = tasks.filterNot { it.isCompleted }
        val starred = active.filter { it.isStarred }
        if (starred.isNotEmpty()) {
            return starred.sortedWith(
                compareBy<TaskItem> { it.dueDateMillis == null }
                    .thenBy { it.dueDateMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.starredAt ?: 0L }
            ).take(limit)
        }
        return active
            .filter {
                val bucket = classifyDeadline(it.dueDateMillis, today, zoneId)
                bucket == DeadlineBucket.OVERDUE || bucket == DeadlineBucket.TODAY
            }
            .sortedWith(compareBy<TaskItem> { it.dueDateMillis ?: Long.MAX_VALUE }.thenBy { it.reminderTimeMinutes ?: Int.MAX_VALUE })
            .take(limit)
    }

    /**
     * Selects active tasks for the Tasks Home Screen Widget: priority is starred & overdue/due-today first,
     * followed by any remaining active tasks so newly created tasks are also visible.
     */
    fun selectWidgetTasks(
        tasks: List<TaskItem>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 5
    ): List<TaskItem> {
        val active = tasks.filterNot { it.isCompleted }
        return active.sortedWith(
            compareByDescending<TaskItem> {
                val b = classifyDeadline(it.dueDateMillis, today, zoneId)
                it.isStarred || b == DeadlineBucket.OVERDUE || b == DeadlineBucket.TODAY
            }
                .thenByDescending { it.isStarred }
                .thenBy { it.dueDateMillis == null }
                .thenBy { it.dueDateMillis ?: Long.MAX_VALUE }
                .thenBy { it.sortOrder }
        ).take(limit)
    }
}
