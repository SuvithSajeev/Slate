/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.srm.academia.data.calendar.GoogleCalendarBridge
import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskList
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskRepeatMode
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.data.model.TasksTab
import com.srm.academia.data.repository.TasksRepository
import com.srm.academia.domain.ActionDebounceGate
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.notifications.TaskAlarmScheduler
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class TasksUndoState(
    val message: String,
    val previousTask: TaskItem,
    val createdCompletedLogId: String? = null
)

@Immutable
data class TasksUiState(
    val activeTab: TasksTab = TasksTab.MY_TASKS,
    val lists: List<TaskList> = emptyList(),
    val selectedListId: String = TasksRepository.DEFAULT_LIST_ID,
    val tasks: List<TaskItem> = emptyList(),
    val isCompletedExpanded: Boolean = false,
    val editingTask: TaskItem? = null,
    val isQuickCreateSheetOpen: Boolean = false,
    val preselectedDueDateMillis: Long? = null,
    val isNewListDialogOpen: Boolean = false,
    val renamingList: TaskList? = null,
    val undoState: TasksUndoState? = null
) {
    val activeList: TaskList?
        get() = lists.firstOrNull { it.id == selectedListId } ?: lists.firstOrNull()

    val hasActiveOverlay: Boolean
        get() = editingTask != null || isQuickCreateSheetOpen || isNewListDialogOpen || renamingList != null

    val hasSubNavigation: Boolean
        get() = activeTab != TasksTab.MY_TASKS
}

class TasksViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TasksRepository.getInstance(application)
    private val debounceGate = ActionDebounceGate(windowMs = 350L)

    fun resetTasksData() {
        repository.resetAllData()
        activeTabFlow.value = TasksTab.MY_TASKS
        isCompletedExpandedFlow.value = false
        editingTaskFlow.value = null
        isQuickCreateSheetOpenFlow.value = false
        preselectedDueDateMillisFlow.value = null
        isNewListDialogOpenFlow.value = false
        renamingListFlow.value = null
        undoStateFlow.value = null
    }

    private val activeTabFlow = MutableStateFlow(TasksTab.MY_TASKS)
    private val isCompletedExpandedFlow = MutableStateFlow(false)
    private val editingTaskFlow = MutableStateFlow<TaskItem?>(null)
    private val isQuickCreateSheetOpenFlow = MutableStateFlow(false)
    private val preselectedDueDateMillisFlow = MutableStateFlow<Long?>(null)
    private val isNewListDialogOpenFlow = MutableStateFlow(false)
    private val renamingListFlow = MutableStateFlow<TaskList?>(null)
    private val undoStateFlow = MutableStateFlow<TasksUndoState?>(null)

    private val baseDataFlow = combine(
        activeTabFlow,
        repository.listsFlow,
        repository.selectedListIdFlow,
        repository.tasksFlow,
        isCompletedExpandedFlow
    ) { tab, lists, selectedListId, tasks, completedExpanded ->
        TasksUiState(
            activeTab = tab,
            lists = lists,
            selectedListId = selectedListId,
            tasks = tasks,
            isCompletedExpanded = completedExpanded
        )
    }

    private val overlayFlow = combine(
        editingTaskFlow,
        isQuickCreateSheetOpenFlow,
        isNewListDialogOpenFlow,
        renamingListFlow,
        undoStateFlow
    ) { editingTask, quickCreate, newListDialog, renamingList, undo ->
        listOf(editingTask, quickCreate, newListDialog, renamingList, undo)
    }

    val uiState: StateFlow<TasksUiState> = combine(
        baseDataFlow,
        overlayFlow,
        preselectedDueDateMillisFlow
    ) { base, overlay, preselectedDue ->
        @Suppress("UNCHECKED_CAST")
        base.copy(
            editingTask = overlay[0] as TaskItem?,
            isQuickCreateSheetOpen = overlay[1] as Boolean,
            preselectedDueDateMillis = preselectedDue,
            isNewListDialogOpen = overlay[2] as Boolean,
            renamingList = overlay[3] as TaskList?,
            undoState = overlay[4] as TasksUndoState?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TasksUiState(
            lists = repository.listsFlow.value,
            selectedListId = repository.selectedListIdFlow.value,
            tasks = repository.tasksFlow.value
        )
    )

    fun selectTab(tab: TasksTab) {
        activeTabFlow.value = tab
    }

    fun selectList(listId: String) {
        repository.selectList(listId)
    }

    fun toggleCompletedExpanded() {
        isCompletedExpandedFlow.value = !isCompletedExpandedFlow.value
    }

    fun openQuickCreateSheet(preselectedDueDateMillis: Long? = null) {
        preselectedDueDateMillisFlow.value = preselectedDueDateMillis
        isQuickCreateSheetOpenFlow.value = true
    }

    fun closeQuickCreateSheet() {
        isQuickCreateSheetOpenFlow.value = false
        preselectedDueDateMillisFlow.value = null
    }

    fun openTaskDetail(task: TaskItem) {
        editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == task.id } ?: task
    }

    fun closeTaskDetail() {
        editingTaskFlow.value = null
    }

    fun openNewListDialog() {
        isNewListDialogOpenFlow.value = true
    }

    fun closeNewListDialog() {
        isNewListDialogOpenFlow.value = false
    }

    fun openRenameListDialog(list: TaskList) {
        renamingListFlow.value = list
    }

    fun closeRenameListDialog() {
        renamingListFlow.value = null
    }

    fun dismissActiveOverlayOnly(): Boolean {
        if (editingTaskFlow.value != null) {
            editingTaskFlow.value = null
            return true
        }
        if (isQuickCreateSheetOpenFlow.value) {
            isQuickCreateSheetOpenFlow.value = false
            return true
        }
        if (isNewListDialogOpenFlow.value) {
            isNewListDialogOpenFlow.value = false
            return true
        }
        if (renamingListFlow.value != null) {
            renamingListFlow.value = null
            return true
        }
        return false
    }

    fun stepBackInsideModule(): Boolean {
        if (activeTabFlow.value != TasksTab.MY_TASKS) {
            activeTabFlow.value = TasksTab.MY_TASKS
            return true
        }
        return false
    }

    fun createList(name: String) {
        repository.createList(name)
        isNewListDialogOpenFlow.value = false
    }

    fun renameList(listId: String, newName: String) {
        repository.renameList(listId, newName)
        renamingListFlow.value = null
    }

    fun deleteList(listId: String): Boolean {
        val deleted = repository.deleteList(listId)
        if (deleted) {
            TaskAlarmScheduler.rescheduleAll(getApplication())
        }
        return deleted
    }

    fun deleteAllCompletedInList(listId: String): Int {
        val removed = repository.deleteAllCompletedInList(listId)
        if (removed > 0) {
            TaskAlarmScheduler.rescheduleAll(getApplication())
        }
        return removed
    }

    fun setListSortOption(listId: String, sortOption: TaskSortOption) {
        repository.setListSortOption(listId, sortOption)
    }

    fun createTask(
        title: String,
        details: String = "",
        listId: String = repository.selectedListIdFlow.value,
        dueDateMillis: Long? = null,
        reminderTimeMinutes: Int? = null,
        recurrence: TaskRecurrence = TaskRecurrence.NONE,
        repeatMode: TaskRepeatMode = TaskRepeatMode.REMIND_UNTIL_DUE,
        isStarred: Boolean = false,
        alsoAddToGoogleCalendar: Boolean = false,
        reminderCadenceOverride: ReminderCadenceConfig? = null
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val now = System.currentTimeMillis()
        val effectiveRepeatMode = if (recurrence == TaskRecurrence.NONE) {
            TaskRepeatMode.REMIND_UNTIL_DUE
        } else {
            repeatMode
        }
        val task = TaskItem(
            id = UUID.randomUUID().toString(),
            listId = listId,
            title = cleanTitle,
            details = details.trim(),
            isCompleted = false,
            completedAt = null,
            isStarred = isStarred,
            starredAt = if (isStarred) now else null,
            dueDateMillis = dueDateMillis,
            reminderTimeMinutes = if (dueDateMillis != null) reminderTimeMinutes else null,
            recurrence = recurrence,
            repeatMode = effectiveRepeatMode,
            sortOrder = repository.nextSortOrder(listId),
            subtasks = emptyList(),
            createdAt = now,
            reminderCadenceOverride = if (dueDateMillis != null) reminderCadenceOverride else null
        )
        repository.upsertTask(task)
        TaskAlarmScheduler.rescheduleAll(getApplication())
        if (alsoAddToGoogleCalendar && dueDateMillis != null) {
            GoogleCalendarBridge.insertTaskToPrimaryCalendar(
                context = getApplication(),
                title = cleanTitle,
                details = details.trim(),
                dueDateMillis = dueDateMillis,
                reminderTimeMinutes = reminderTimeMinutes
            )
        }
        isQuickCreateSheetOpenFlow.value = false
        preselectedDueDateMillisFlow.value = null
    }

    fun importCalendarEventAsTask(event: SyncedCalendarEvent) {
        val startDate = if (event.allDay) {
            java.time.Instant.ofEpochMilli(event.startEpochMs)
                .atZone(java.time.ZoneOffset.UTC)
                .toLocalDate()
        } else {
            java.time.Instant.ofEpochMilli(event.startEpochMs)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
        }
        val reminderMins = if (event.allDay) null else {
            val lt = java.time.Instant.ofEpochMilli(event.startEpochMs)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalTime()
            lt.hour * 60 + lt.minute
        }
        val targetListId = TasksRepository.DEFAULT_LIST_ID
        val now = System.currentTimeMillis()
        val task = TaskItem(
            id = UUID.randomUUID().toString(),
            listId = targetListId,
            title = event.title,
            details = event.description.ifBlank { "Imported from ${event.calendarName}" },
            isCompleted = false,
            isStarred = false,
            dueDateMillis = TasksEngine.dateStartMillis(startDate),
            reminderTimeMinutes = reminderMins,
            recurrence = TaskRecurrence.NONE,
            sortOrder = repository.nextSortOrder(targetListId),
            subtasks = emptyList(),
            createdAt = now
        )
        repository.upsertTask(task)
        TaskAlarmScheduler.rescheduleAll(getApplication())
    }

    fun saveEditedTask(updated: TaskItem, alsoAddToGoogleCalendar: Boolean = false) {
        val cleanTitle = updated.title.trim()
        if (cleanTitle.isBlank()) return
        val sanitized = updated.copy(
            title = cleanTitle,
            details = updated.details.trim(),
            reminderTimeMinutes = if (updated.dueDateMillis != null) updated.reminderTimeMinutes else null,
            repeatMode = if (updated.recurrence == TaskRecurrence.NONE) {
                TaskRepeatMode.REMIND_UNTIL_DUE
            } else {
                updated.repeatMode
            }
        )
        repository.upsertTask(sanitized)
        TaskAlarmScheduler.rescheduleAll(getApplication())
        if (alsoAddToGoogleCalendar && sanitized.dueDateMillis != null) {
            GoogleCalendarBridge.insertTaskToPrimaryCalendar(
                context = getApplication(),
                title = sanitized.title,
                details = sanitized.details,
                dueDateMillis = sanitized.dueDateMillis,
                reminderTimeMinutes = sanitized.reminderTimeMinutes
            )
        }
        editingTaskFlow.value = null
    }

    fun deleteTask(taskId: String) {
        val deleted = repository.deleteTask(taskId) ?: return
        TaskAlarmScheduler.rescheduleAll(getApplication())
        editingTaskFlow.value = null
        undoStateFlow.value = TasksUndoState(
            message = "Deleted \"${deleted.title.take(28)}\"",
            previousTask = deleted
        )
    }

    fun toggleComplete(taskId: String) {
        if (!debounceGate.tryAcquire("toggle_task_$taskId")) return
        val outcome = repository.toggleCompleteWithOutcome(taskId) ?: return
        val original = outcome.originalTask
        val updated = outcome.updatedTask
        TaskAlarmScheduler.rescheduleAll(getApplication())
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = updated
        }
        val actionLabel = if (!original.isCompleted) "Task completed" else "Task restored"
        undoStateFlow.value = TasksUndoState(
            message = actionLabel,
            previousTask = original,
            createdCompletedLogId = outcome.loggedCompletedTask?.id
        )
    }

    fun stopRepeating(taskId: String) {
        val original = repository.tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        val stopped = original.copy(
            recurrence = TaskRecurrence.NONE,
            repeatMode = TaskRepeatMode.REMIND_UNTIL_DUE
        )
        repository.upsertTask(stopped)
        TaskAlarmScheduler.rescheduleAll(getApplication())
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = stopped
        }
        undoStateFlow.value = TasksUndoState(
            message = "Repeat stopped",
            previousTask = original
        )
    }

    fun completeTaskPermanently(taskId: String) {
        val original = repository.tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        val completed = original.copy(
            isCompleted = true,
            completedAt = System.currentTimeMillis(),
            recurrence = TaskRecurrence.NONE,
            repeatMode = TaskRepeatMode.REMIND_UNTIL_DUE
        )
        repository.upsertTask(completed)
        TaskAlarmScheduler.rescheduleAll(getApplication())
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = null
        }
        undoStateFlow.value = TasksUndoState(
            message = "Task completed",
            previousTask = original
        )
    }

    fun undoLastTaskAction() {
        val undo = undoStateFlow.value ?: return
        repository.upsertTask(undo.previousTask)
        undo.createdCompletedLogId?.let { repository.deleteTask(it) }
        if (editingTaskFlow.value?.id == undo.previousTask.id) {
            editingTaskFlow.value = undo.previousTask
        }
        TaskAlarmScheduler.rescheduleAll(getApplication())
        undoStateFlow.value = null
    }

    fun dismissUndo() {
        undoStateFlow.value = null
    }

    fun toggleStar(taskId: String) {
        repository.toggleStar(taskId)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }

    fun moveTaskToList(taskId: String, targetListId: String) {
        repository.moveTaskToList(taskId, targetListId)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }

    fun reorderTask(listId: String, taskId: String, delta: Int) {
        repository.reorderTask(listId, taskId, delta)
    }

    fun addSubtask(taskId: String, title: String) {
        repository.addSubtask(taskId, title)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }

    fun toggleSubtask(taskId: String, subtaskId: String) {
        repository.toggleSubtask(taskId, subtaskId)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }

    fun deleteSubtask(taskId: String, subtaskId: String) {
        repository.deleteSubtask(taskId, subtaskId)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }

    fun moveSubtask(taskId: String, index: Int, delta: Int) {
        repository.moveSubtask(taskId, index, delta)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }

    fun promoteSubtask(taskId: String, subtaskId: String) {
        repository.promoteSubtask(taskId, subtaskId)
        if (editingTaskFlow.value?.id == taskId) {
            editingTaskFlow.value = repository.tasksFlow.value.firstOrNull { it.id == taskId }
        }
    }
}
