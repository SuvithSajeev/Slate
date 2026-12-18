/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.repository

import android.content.Context
import com.srm.academia.data.local.SlateUnifiedVaultPayload
import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.local.SlateVaultStorage
import com.srm.academia.data.model.SubtaskItem
import com.srm.academia.data.model.TaskCompletionOutcome
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskList
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskRepeatMode
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.widgets.SlateWidgetUpdater
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Singleton offline Tasks & Reminders repository backed by SharedPreferences + org.json.
 * Starts with an empty default "My Tasks" list and zero dummy items.
 */
class TasksRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val atomicStore = SlateVaultStorage.atomicStore(appContext)
    private val initialPayload = atomicStore
        .readValidated(SlateVaultStorage.STORE_TASKS, SlateVaultCodec::isValidJsonElement)
        ?.let(SlateVaultCodec::parseTasksStoreJson)

    private val _listsFlow = MutableStateFlow(loadLists())
    val listsFlow: StateFlow<List<TaskList>> = _listsFlow.asStateFlow()

    private val _tasksFlow = MutableStateFlow(loadTasks())
    val tasksFlow: StateFlow<List<TaskItem>> = _tasksFlow.asStateFlow()

    private val _selectedListIdFlow = MutableStateFlow(loadSelectedListId(_listsFlow.value))
    val selectedListIdFlow: StateFlow<String> = _selectedListIdFlow.asStateFlow()

    fun selectList(listId: String) {
        if (_listsFlow.value.any { it.id == listId }) {
            _selectedListIdFlow.value = listId
            prefs.edit().putString(KEY_SELECTED_LIST, listId).commit()
            persistAtomicSnapshot()
        }
    }

    fun createList(name: String): TaskList? {
        val clean = name.trim()
        if (clean.isBlank()) return null
        val created = TaskList(
            id = UUID.randomUUID().toString(),
            name = clean,
            sortOption = TaskSortOption.MY_ORDER,
            createdAt = System.currentTimeMillis()
        )
        val updated = _listsFlow.value + created
        _listsFlow.value = updated
        saveLists(updated)
        selectList(created.id)
        return created
    }

    fun renameList(listId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        val updated = _listsFlow.value.map { if (it.id == listId) it.copy(name = clean) else it }
        _listsFlow.value = updated
        saveLists(updated)
    }

    fun deleteList(listId: String): Boolean {
        if (_listsFlow.value.size <= 1) return false
        val remainingLists = _listsFlow.value.filterNot { it.id == listId }
        val remainingTasks = _tasksFlow.value.filterNot { it.listId == listId }
        _listsFlow.value = remainingLists
        _tasksFlow.value = remainingTasks
        saveLists(remainingLists)
        saveTasks(remainingTasks)
        if (_selectedListIdFlow.value == listId) {
            val fallback = remainingLists.first().id
            _selectedListIdFlow.value = fallback
            prefs.edit().putString(KEY_SELECTED_LIST, fallback).commit()
        }
        persistAtomicSnapshot()
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
        return true
    }

    fun setListSortOption(listId: String, sortOption: TaskSortOption) {
        val updated = _listsFlow.value.map { if (it.id == listId) it.copy(sortOption = sortOption) else it }
        _listsFlow.value = updated
        saveLists(updated)
    }

    fun nextSortOrder(listId: String): Int =
        (_tasksFlow.value.filter { it.listId == listId }.maxOfOrNull { it.sortOrder } ?: -1) + 1

    fun upsertTask(task: TaskItem) {
        val updated = (_tasksFlow.value.filterNot { it.id == task.id } + task)
        _tasksFlow.value = updated
        saveTasks(updated)
    }

    fun deleteTask(taskId: String): TaskItem? {
        val target = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return null
        val updated = _tasksFlow.value.filterNot { it.id == taskId }
        _tasksFlow.value = updated
        saveTasks(updated)
        return target
    }

    fun deleteAllCompletedInList(listId: String): Int {
        val before = _tasksFlow.value.size
        val updated = _tasksFlow.value.filterNot { it.listId == listId && it.isCompleted }
        val removed = before - updated.size
        if (removed > 0) {
            _tasksFlow.value = updated
            saveTasks(updated)
        }
        return removed
    }

    fun toggleCompleteWithOutcome(taskId: String): TaskCompletionOutcome? {
        val original = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return null
        val outcome = TasksEngine.toggleTaskCompletionWithOutcome(original)
        val filtered = _tasksFlow.value.filterNot { it.id == original.id }
        val updated = buildList {
            addAll(filtered)
            add(outcome.updatedTask)
            outcome.loggedCompletedTask?.let { add(it) }
        }
        _tasksFlow.value = updated
        saveTasks(updated)
        return outcome
    }

    fun toggleComplete(taskId: String): Pair<TaskItem, TaskItem>? {
        val outcome = toggleCompleteWithOutcome(taskId) ?: return null
        return outcome.originalTask to outcome.updatedTask
    }

    fun toggleStar(taskId: String) {
        val target = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        val nextStar = !target.isStarred
        upsertTask(
            target.copy(
                isStarred = nextStar,
                starredAt = if (nextStar) System.currentTimeMillis() else null
            )
        )
    }

    fun moveTaskToList(taskId: String, targetListId: String) {
        if (_listsFlow.value.none { it.id == targetListId }) return
        val target = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        if (target.listId == targetListId) return
        upsertTask(
            target.copy(
                listId = targetListId,
                sortOrder = nextSortOrder(targetListId)
            )
        )
    }

    fun reorderTask(listId: String, taskId: String, delta: Int) {
        val activeInList = _tasksFlow.value.filter { it.listId == listId && !it.isCompleted }
        val reordered = TasksEngine.reorderTaskInList(activeInList, taskId, delta)
        val reorderedMap = reordered.associateBy { it.id }
        val updated = _tasksFlow.value.map { reorderedMap[it.id] ?: it }
        _tasksFlow.value = updated
        saveTasks(updated)
    }

    fun addSubtask(taskId: String, title: String, dueDateMillis: Long? = null) {
        val clean = title.trim()
        if (clean.isBlank()) return
        val parent = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        val sub = SubtaskItem(
            id = UUID.randomUUID().toString(),
            title = clean,
            isCompleted = false,
            dueDateMillis = dueDateMillis
        )
        upsertTask(parent.copy(subtasks = parent.subtasks + sub))
    }

    fun toggleSubtask(taskId: String, subtaskId: String) {
        val parent = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        val updatedSubs = parent.subtasks.map { sub ->
            if (sub.id == subtaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
        }
        upsertTask(parent.copy(subtasks = updatedSubs))
    }

    fun deleteSubtask(taskId: String, subtaskId: String) {
        val parent = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        upsertTask(parent.copy(subtasks = parent.subtasks.filterNot { it.id == subtaskId }))
    }

    fun moveSubtask(taskId: String, index: Int, delta: Int) {
        val parent = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return
        upsertTask(parent.copy(subtasks = TasksEngine.moveSubtask(parent.subtasks, index, delta)))
    }

    fun promoteSubtask(taskId: String, subtaskId: String): TaskItem? {
        val parent = _tasksFlow.value.firstOrNull { it.id == taskId } ?: return null
        val (updatedParent, promoted) = TasksEngine.promoteSubtask(
            parent = parent,
            subtaskId = subtaskId,
            newSortOrder = nextSortOrder(parent.listId)
        ) ?: return null
        val updated = _tasksFlow.value.map { if (it.id == updatedParent.id) updatedParent else it } + promoted
        _tasksFlow.value = updated
        saveTasks(updated)
        return promoted
    }

    private fun loadLists(): List<TaskList> {
        val fromVault = initialPayload?.lists
            ?.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            ?.takeIf { it.isNotEmpty() }
        if (fromVault != null) return fromVault

        val raw = prefs.getString(KEY_LISTS, null).orEmpty()
        val parsed = if (raw.isBlank()) emptyList() else runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val sort = runCatching {
                    TaskSortOption.valueOf(obj.optString("sortOption", TaskSortOption.MY_ORDER.name))
                }.getOrDefault(TaskSortOption.MY_ORDER)
                TaskList(
                    id = id,
                    name = name,
                    sortOption = sort,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) return parsed
        val defaultList = TaskList(id = DEFAULT_LIST_ID, name = "My Tasks", sortOption = TaskSortOption.MY_ORDER)
        saveLists(listOf(defaultList))
        return listOf(defaultList)
    }

    private fun saveLists(lists: List<TaskList>) {
        val arr = JSONArray()
        lists.forEach { list ->
            arr.put(
                JSONObject().apply {
                    put("id", list.id)
                    put("name", list.name)
                    put("sortOption", list.sortOption.name)
                    put("createdAt", list.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_LISTS, arr.toString()).commit()
        persistAtomicSnapshot(listsOverride = lists)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun loadSelectedListId(lists: List<TaskList>): String {
        val saved = initialPayload?.selectedListId?.takeIf { s -> lists.any { it.id == s } }
            ?: prefs.getString(KEY_SELECTED_LIST, null)
        return if (saved != null && lists.any { it.id == saved }) saved else lists.first().id
    }

    private fun loadTasks(): List<TaskItem> {
        val fromVault = initialPayload?.tasks
            ?.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
        if (fromVault != null && (fromVault.isNotEmpty() || initialPayload.tasks.isEmpty())) {
            if (fromVault.isNotEmpty()) return fromVault
        }

        val raw = prefs.getString(KEY_TASKS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val subsArr = obj.optJSONArray("subtasks") ?: JSONArray()
                val subs = (0 until subsArr.length()).mapNotNull { sIdx ->
                    val sObj = subsArr.optJSONObject(sIdx) ?: return@mapNotNull null
                    val sId = sObj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val sTitle = sObj.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    SubtaskItem(
                        id = sId,
                        title = sTitle,
                        isCompleted = sObj.optBoolean("isCompleted", false),
                        dueDateMillis = if (sObj.has("dueDateMillis") && !sObj.isNull("dueDateMillis")) {
                            sObj.optLong("dueDateMillis")
                        } else null
                    )
                }
                TaskItem(
                    id = id,
                    listId = obj.optString("listId", DEFAULT_LIST_ID),
                    title = title,
                    details = obj.optString("details", ""),
                    isCompleted = obj.optBoolean("isCompleted", false),
                    completedAt = if (obj.has("completedAt") && !obj.isNull("completedAt")) {
                        obj.optLong("completedAt")
                    } else null,
                    isStarred = obj.optBoolean("isStarred", false),
                    starredAt = if (obj.has("starredAt") && !obj.isNull("starredAt")) {
                        obj.optLong("starredAt")
                    } else null,
                    dueDateMillis = if (obj.has("dueDateMillis") && !obj.isNull("dueDateMillis")) {
                        obj.optLong("dueDateMillis")
                    } else null,
                    reminderTimeMinutes = if (obj.has("reminderTimeMinutes") && !obj.isNull("reminderTimeMinutes")) {
                        obj.optInt("reminderTimeMinutes")
                    } else null,
                    recurrence = runCatching {
                        TaskRecurrence.valueOf(obj.optString("recurrence", TaskRecurrence.NONE.name))
                    }.getOrDefault(TaskRecurrence.NONE),
                    repeatMode = runCatching {
                        TaskRepeatMode.valueOf(obj.optString("repeatMode", TaskRepeatMode.REMIND_UNTIL_DUE.name))
                    }.getOrDefault(TaskRepeatMode.REMIND_UNTIL_DUE),
                    sortOrder = obj.optInt("sortOrder", idx),
                    subtasks = subs,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    reminderCadenceOverride = obj.optString("reminderCadenceOverrideJson", "")
                        .takeIf { it.isNotBlank() }
                        ?.let { SlateVaultCodec.decodeReminderCadence(it) }
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveTasks(tasks: List<TaskItem>) {
        val arr = JSONArray()
        tasks.forEach { task ->
            val subsArr = JSONArray()
            task.subtasks.forEach { sub ->
                subsArr.put(
                    JSONObject().apply {
                        put("id", sub.id)
                        put("title", sub.title)
                        put("isCompleted", sub.isCompleted)
                        put("dueDateMillis", sub.dueDateMillis ?: JSONObject.NULL)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", task.id)
                    put("listId", task.listId)
                    put("title", task.title)
                    put("details", task.details)
                    put("isCompleted", task.isCompleted)
                    put("completedAt", task.completedAt ?: JSONObject.NULL)
                    put("isStarred", task.isStarred)
                    put("starredAt", task.starredAt ?: JSONObject.NULL)
                    put("dueDateMillis", task.dueDateMillis ?: JSONObject.NULL)
                    put("reminderTimeMinutes", task.reminderTimeMinutes ?: JSONObject.NULL)
                    put("recurrence", task.recurrence.name)
                    put("repeatMode", task.repeatMode.name)
                    put("sortOrder", task.sortOrder)
                    put("subtasks", subsArr)
                    put("createdAt", task.createdAt)
                    put(
                        "reminderCadenceOverrideJson",
                        task.reminderCadenceOverride?.let { SlateVaultCodec.encodeReminderCadence(it) } ?: JSONObject.NULL
                    )
                }
            )
        }
        prefs.edit().putString(KEY_TASKS, arr.toString()).commit()
        persistAtomicSnapshot(tasksOverride = tasks)
        SlateWidgetUpdater.updateAll(appContext)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun persistAtomicSnapshot(
        listsOverride: List<TaskList> = _listsFlow.value,
        tasksOverride: List<TaskItem> = _tasksFlow.value,
        selectedOverride: String = _selectedListIdFlow.value
    ) {
        val json = SlateVaultCodec.toTasksStoreJson(listsOverride, tasksOverride, selectedOverride)
        atomicStore.writeAtomic(SlateVaultStorage.STORE_TASKS, json)
    }

    fun restoreFromVaultPayload(payload: SlateUnifiedVaultPayload) {
        val restoredLists = payload.lists
            .mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            .ifEmpty { listOf(TaskList(id = DEFAULT_LIST_ID, name = "My Tasks")) }
        val restoredTasks = payload.tasks.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
        val selected = payload.selectedListId.takeIf { s -> restoredLists.any { it.id == s } }
            ?: restoredLists.first().id

        val listsArr = JSONArray()
        restoredLists.forEach { list ->
            listsArr.put(
                JSONObject().apply {
                    put("id", list.id)
                    put("name", list.name)
                    put("sortOption", list.sortOption.name)
                    put("createdAt", list.createdAt)
                }
            )
        }
        val tasksArr = JSONArray()
        restoredTasks.forEach { task ->
            val subsArr = JSONArray()
            task.subtasks.forEach { sub ->
                subsArr.put(
                    JSONObject().apply {
                        put("id", sub.id)
                        put("title", sub.title)
                        put("isCompleted", sub.isCompleted)
                        put("dueDateMillis", sub.dueDateMillis ?: JSONObject.NULL)
                    }
                )
            }
            tasksArr.put(
                JSONObject().apply {
                    put("id", task.id)
                    put("listId", task.listId)
                    put("title", task.title)
                    put("details", task.details)
                    put("isCompleted", task.isCompleted)
                    put("completedAt", task.completedAt ?: JSONObject.NULL)
                    put("isStarred", task.isStarred)
                    put("starredAt", task.starredAt ?: JSONObject.NULL)
                    put("dueDateMillis", task.dueDateMillis ?: JSONObject.NULL)
                    put("reminderTimeMinutes", task.reminderTimeMinutes ?: JSONObject.NULL)
                    put("recurrence", task.recurrence.name)
                    put("repeatMode", task.repeatMode.name)
                    put("sortOrder", task.sortOrder)
                    put("subtasks", subsArr)
                    put("createdAt", task.createdAt)
                    put(
                        "reminderCadenceOverrideJson",
                        task.reminderCadenceOverride?.let { SlateVaultCodec.encodeReminderCadence(it) } ?: JSONObject.NULL
                    )
                }
            )
        }
        prefs.edit()
            .putString(KEY_LISTS, listsArr.toString())
            .putString(KEY_TASKS, tasksArr.toString())
            .putString(KEY_SELECTED_LIST, selected)
            .commit()

        _listsFlow.value = restoredLists
        _tasksFlow.value = restoredTasks
        _selectedListIdFlow.value = selected
        persistAtomicSnapshot(
            listsOverride = restoredLists,
            tasksOverride = restoredTasks,
            selectedOverride = selected
        )
    }

    @Synchronized
    fun resetAllData() {
        prefs.edit().clear().commit()
        val defaultList = TaskList(id = DEFAULT_LIST_ID, name = "My Tasks", sortOption = TaskSortOption.MY_ORDER)
        val freshLists = listOf(defaultList)
        _listsFlow.value = freshLists
        _tasksFlow.value = emptyList()
        _selectedListIdFlow.value = DEFAULT_LIST_ID
        saveLists(freshLists)
        saveTasks(emptyList())
        persistAtomicSnapshot(
            listsOverride = freshLists,
            tasksOverride = emptyList(),
            selectedOverride = DEFAULT_LIST_ID
        )
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
        SlateWidgetUpdater.updateAll(appContext)
    }

    companion object {
        const val DEFAULT_LIST_ID = "default_my_tasks"
        private const val PREFS_NAME = "srm_slate_tasks_prefs"
        private const val KEY_LISTS = "task_lists_json"
        private const val KEY_TASKS = "tasks_json"
        private const val KEY_SELECTED_LIST = "selected_list_id"

        @Volatile
        private var INSTANCE: TasksRepository? = null

        fun getInstance(context: Context): TasksRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TasksRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
