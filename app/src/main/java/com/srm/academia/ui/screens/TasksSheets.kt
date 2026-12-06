/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalView
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.data.calendar.GoogleCalendarBridge
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskList
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskRepeatMode
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.ui.components.ReminderCadenceOverrideSelector
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCreateTaskBottomSheet(
    lists: List<TaskList>,
    defaultListId: String,
    initialStarred: Boolean,
    initialDueDateMillis: Long? = null,
    globalReminderCadence: ReminderCadenceConfig = ReminderCadenceConfig(),
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        details: String,
        listId: String,
        dueDateMillis: Long?,
        reminderTimeMinutes: Int?,
        recurrence: TaskRecurrence,
        repeatMode: TaskRepeatMode,
        isStarred: Boolean,
        alsoAddToGoogleCalendar: Boolean,
        reminderCadenceOverride: ReminderCadenceConfig?
    ) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }
    val canWriteCalendar = remember { GoogleCalendarBridge.hasWritePermission(context) }

    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var selectedListId by remember(defaultListId) { mutableStateOf(defaultListId) }
    var dueDateMillis by remember(initialDueDateMillis) { mutableStateOf(initialDueDateMillis) }
    var reminderMinutes by remember { mutableStateOf<Int?>(null) }
    var recurrence by remember { mutableStateOf(TaskRecurrence.NONE) }
    var repeatMode by remember { mutableStateOf(TaskRepeatMode.REMIND_UNTIL_DUE) }
    var isStarred by remember(initialStarred) { mutableStateOf(initialStarred) }
    var alsoAddToGoogleCalendar by remember { mutableStateOf(false) }
    var reminderCadenceOverride by remember { mutableStateOf<ReminderCadenceConfig?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.canvasBackground,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "New Task",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = tokens.textPrimary
                )
                TextButton(onClick = { isStarred = !isStarred }) {
                    Icon(
                        imageVector = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "Star",
                        tint = if (isStarred) tokens.accent else tokens.textSecondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isStarred) "Starred" else "Star",
                        color = if (isStarred) tokens.accent else tokens.textSecondary
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task title") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = sheetFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )

            OutlinedTextField(
                value = details,
                onValueChange = { details = it },
                label = { Text("Add details / notes (optional)") },
                minLines = 2,
                maxLines = 4,
                colors = sheetFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            // List Selection
            if (lists.size > 1) {
                Text(
                    text = "List",
                    color = tokens.textSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lists.forEach { list ->
                        SelectablePill(
                            label = list.name,
                            selected = selectedListId == list.id,
                            onClick = { selectedListId = list.id }
                        )
                    }
                }
            }

            TaskDateAndReminderControls(
                dueDateMillis = dueDateMillis,
                reminderTimeMinutes = reminderMinutes,
                recurrence = recurrence,
                repeatMode = repeatMode,
                onSetDueDate = {
                    dueDateMillis = it
                    if (it == null) reminderMinutes = null
                },
                onOpenDatePicker = { showDatePicker = true },
                onOpenTimePicker = {
                    if (dueDateMillis == null) {
                        dueDateMillis = TasksEngine.dateStartMillis(LocalDate.now())
                    }
                    showTimePicker = true
                },
                onClearReminder = { reminderMinutes = null },
                onSelectRecurrence = {
                    recurrence = it
                    if (it != TaskRecurrence.NONE && dueDateMillis == null) {
                        dueDateMillis = TasksEngine.dateStartMillis(LocalDate.now())
                    }
                },
                onSelectRepeatMode = { repeatMode = it }
            )

            if (dueDateMillis != null) {
                ReminderCadenceOverrideSelector(
                    overrideConfig = reminderCadenceOverride,
                    globalConfig = globalReminderCadence,
                    onOverrideChange = { reminderCadenceOverride = it }
                )
            }

            if (dueDateMillis != null && canWriteCalendar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.listPillSurface)
                        .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Also add to Google Calendar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                    Switch(
                        checked = alsoAddToGoogleCalendar,
                        onCheckedChange = { alsoAddToGoogleCalendar = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.activePillFg,
                            checkedTrackColor = tokens.accent
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, tokens.subtleBorder)
                ) {
                    Text("Cancel", color = tokens.textSecondary)
                }
                Button(
                    onClick = {
                        onCreate(
                            title,
                            details,
                            selectedListId,
                            dueDateMillis,
                            reminderMinutes,
                            recurrence,
                            if (recurrence == TaskRecurrence.NONE) TaskRepeatMode.REMIND_UNTIL_DUE else repeatMode,
                            isStarred,
                            alsoAddToGoogleCalendar,
                            reminderCadenceOverride
                        )
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = if (tokens.isDark) Color.Black else Color.White
                    )
                ) {
                    Text("Save Task", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        SlateDatePickerDialog(
            initialDateMillis = dueDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedMillis ->
                dueDateMillis = pickedMillis
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        SlateTimePickerDialog(
            initialMinutes = reminderMinutes,
            onDismiss = { showTimePicker = false },
            onConfirm = { mins ->
                reminderMinutes = mins
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailBottomSheet(
    task: TaskItem,
    lists: List<TaskList>,
    globalReminderCadence: ReminderCadenceConfig = ReminderCadenceConfig(),
    onDismiss: () -> Unit,
    onSave: (TaskItem, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onStopRepeating: (String) -> Unit,
    onCompletePermanently: (String) -> Unit,
    onMoveToList: (String, String) -> Unit,
    onAddSubtask: (String, String) -> Unit,
    onToggleSubtask: (String, String) -> Unit,
    onDeleteSubtask: (String, String) -> Unit,
    onPromoteSubtask: (String, String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canWriteCalendar = remember { GoogleCalendarBridge.hasWritePermission(context) }

    var title by remember(task.id) { mutableStateOf(task.title) }
    var details by remember(task.id) { mutableStateOf(task.details) }
    var isStarred by remember(task.id) { mutableStateOf(task.isStarred) }
    var dueDateMillis by remember(task.id) { mutableStateOf(task.dueDateMillis) }
    var reminderMinutes by remember(task.id) { mutableStateOf(task.reminderTimeMinutes) }
    var recurrence by remember(task.id) { mutableStateOf(task.recurrence) }
    var repeatMode by remember(task.id) { mutableStateOf(task.repeatMode) }
    var selectedListId by remember(task.id, task.listId) { mutableStateOf(task.listId) }
    var alsoAddToGoogleCalendar by remember(task.id) { mutableStateOf(false) }
    var reminderCadenceOverride by remember(task.id) { mutableStateOf(task.reminderCadenceOverride) }
    var newSubtaskTitle by remember(task.id) { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.canvasBackground,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Task Details",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    if (task.isCompleted) {
                        val completedText = TasksEngine.formatCompletedLabel(task.completedAt) ?: "Completed"
                        Text(
                            text = completedText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { isStarred = !isStarred }) {
                        Icon(
                            imageVector = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Star",
                            tint = if (isStarred) tokens.accent else tokens.textSecondary
                        )
                    }
                    TextButton(onClick = { onDelete(task.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete task",
                            tint = if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                colors = sheetFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = details,
                onValueChange = { details = it },
                label = { Text("Details & notes") },
                minLines = 2,
                maxLines = 4,
                colors = sheetFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            // Move to another list
            if (lists.size > 1) {
                Text(
                    text = "Move to list",
                    color = tokens.textSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lists.forEach { list ->
                        SelectablePill(
                            label = list.name,
                            selected = selectedListId == list.id,
                            onClick = {
                                selectedListId = list.id
                                onMoveToList(task.id, list.id)
                            }
                        )
                    }
                }
            }

            TaskDateAndReminderControls(
                dueDateMillis = dueDateMillis,
                reminderTimeMinutes = reminderMinutes,
                recurrence = recurrence,
                repeatMode = repeatMode,
                onSetDueDate = {
                    dueDateMillis = it
                    if (it == null) reminderMinutes = null
                },
                onOpenDatePicker = { showDatePicker = true },
                onOpenTimePicker = {
                    if (dueDateMillis == null) {
                        dueDateMillis = TasksEngine.dateStartMillis(LocalDate.now())
                    }
                    showTimePicker = true
                },
                onClearReminder = { reminderMinutes = null },
                onSelectRecurrence = {
                    recurrence = it
                    if (it != TaskRecurrence.NONE && dueDateMillis == null) {
                        dueDateMillis = TasksEngine.dateStartMillis(LocalDate.now())
                    }
                },
                onSelectRepeatMode = { repeatMode = it }
            )

            if (!task.isCompleted && task.recurrence != TaskRecurrence.NONE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            recurrence = TaskRecurrence.NONE
                            repeatMode = TaskRepeatMode.REMIND_UNTIL_DUE
                            onStopRepeating(task.id)
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, tokens.subtleBorder)
                    ) {
                        Text("Stop repeating", color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onCompletePermanently(task.id) },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.55f))
                    ) {
                        Text("Complete permanently", color = tokens.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (dueDateMillis != null) {
                ReminderCadenceOverrideSelector(
                    overrideConfig = reminderCadenceOverride,
                    globalConfig = globalReminderCadence,
                    onOverrideChange = { reminderCadenceOverride = it }
                )
            }

            if (dueDateMillis != null && canWriteCalendar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.listPillSurface)
                        .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Also add to Google Calendar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                    Switch(
                        checked = alsoAddToGoogleCalendar,
                        onCheckedChange = { alsoAddToGoogleCalendar = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.activePillFg,
                            checkedTrackColor = tokens.accent
                        )
                    )
                }
            }

            // Subtasks Manager inside Detail Sheet
            Text(
                text = "Subtasks (${task.subtasks.size})",
                color = tokens.textSecondary,
                style = MaterialTheme.typography.labelLarge
            )
            task.subtasks.forEach { sub ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (tokens.isDark) Color.White.copy(alpha = 0.05f)
                            else Color.Black.copy(alpha = 0.04f)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sub.isCompleted) "✓ ${sub.title}" else "• ${sub.title}",
                        color = if (sub.isCompleted) tokens.textMuted else tokens.textPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onToggleSubtask(task.id, sub.id) }
                    )
                    Icon(
                        imageVector = Icons.Rounded.DriveFileMove,
                        contentDescription = "Promote to main task",
                        tint = tokens.accent,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onPromoteSubtask(task.id, sub.id) }
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete subtask",
                        tint = tokens.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onDeleteSubtask(task.id, sub.id) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newSubtaskTitle,
                    onValueChange = { newSubtaskTitle = it },
                    placeholder = { Text("Add subtask", fontSize = 13.sp) },
                    singleLine = true,
                    colors = sheetFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        if (newSubtaskTitle.isNotBlank()) {
                            onAddSubtask(task.id, newSubtaskTitle)
                            newSubtaskTitle = ""
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = tokens.accent)
                    Text("Add", color = tokens.accent)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, tokens.subtleBorder)
                ) {
                    Text("Close", color = tokens.textSecondary)
                }
                Button(
                    onClick = {
                        onSave(
                            task.copy(
                                listId = selectedListId,
                                title = title,
                                details = details,
                                isStarred = isStarred,
                                starredAt = if (isStarred) (task.starredAt ?: System.currentTimeMillis()) else null,
                                dueDateMillis = dueDateMillis,
                                reminderTimeMinutes = if (dueDateMillis != null) reminderMinutes else null,
                                recurrence = recurrence,
                                repeatMode = if (recurrence == TaskRecurrence.NONE) {
                                    TaskRepeatMode.REMIND_UNTIL_DUE
                                } else {
                                    repeatMode
                                },
                                reminderCadenceOverride = if (dueDateMillis != null) reminderCadenceOverride else null
                            ),
                            alsoAddToGoogleCalendar
                        )
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = if (tokens.isDark) Color.Black else Color.White
                    )
                ) {
                    Text("Save Changes", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        SlateDatePickerDialog(
            initialDateMillis = dueDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedMillis ->
                dueDateMillis = pickedMillis
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        SlateTimePickerDialog(
            initialMinutes = reminderMinutes,
            onDismiss = { showTimePicker = false },
            onConfirm = { mins ->
                reminderMinutes = mins
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskDateAndReminderControls(
    dueDateMillis: Long?,
    reminderTimeMinutes: Int?,
    recurrence: TaskRecurrence,
    repeatMode: TaskRepeatMode,
    onSetDueDate: (Long?) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit,
    onClearReminder: () -> Unit,
    onSelectRecurrence: (TaskRecurrence) -> Unit,
    onSelectRepeatMode: (TaskRepeatMode) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val today = remember { LocalDate.now() }
    val tomorrow = remember { today.plusDays(1) }
    val todayMillis = remember(today) { TasksEngine.dateStartMillis(today) }
    val tomorrowMillis = remember(tomorrow) { TasksEngine.dateStartMillis(tomorrow) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.CalendarToday,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Due Date & Reminder",
                color = tokens.textSecondary,
                style = MaterialTheme.typography.labelLarge
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectablePill(
                label = "Today",
                selected = dueDateMillis != null && TasksEngine.toLocalDate(dueDateMillis) == today,
                onClick = { onSetDueDate(todayMillis) }
            )
            SelectablePill(
                label = "Tomorrow",
                selected = dueDateMillis != null && TasksEngine.toLocalDate(dueDateMillis) == tomorrow,
                onClick = { onSetDueDate(tomorrowMillis) }
            )
            SelectablePill(
                label = TasksEngine.formatDeadlineLabel(dueDateMillis, null) ?: "Pick Date",
                selected = dueDateMillis != null &&
                    TasksEngine.toLocalDate(dueDateMillis) != today &&
                    TasksEngine.toLocalDate(dueDateMillis) != tomorrow,
                onClick = onOpenDatePicker
            )
            if (dueDateMillis != null) {
                SelectablePill(
                    label = "Clear Date",
                    selected = false,
                    onClick = { onSetDueDate(null) }
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val timeText = reminderTimeMinutes?.let { mins ->
                val t = LocalTime.of((mins / 60).coerceIn(0, 23), (mins % 60).coerceIn(0, 59))
                "Alert • ${t.format(timeFormatter)}"
            } ?: "Add Reminder Time"
            Surface(
                shape = RoundedCornerShape(50),
                color = if (reminderTimeMinutes != null) tokens.accent.copy(alpha = 0.18f) else tokens.cardSurface,
                border = BorderStroke(
                    1.dp,
                    if (reminderTimeMinutes != null) tokens.accent.copy(alpha = 0.65f) else tokens.subtleBorder
                ),
                modifier = Modifier.clickable { onOpenTimePicker() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (reminderTimeMinutes != null) tokens.accent else tokens.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = timeText,
                        color = if (reminderTimeMinutes != null) tokens.accent else tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }
            if (reminderTimeMinutes != null) {
                TextButton(onClick = onClearReminder) {
                    Text("Clear time", color = tokens.textMuted, fontSize = 12.sp)
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Repeat,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Repeat",
                color = tokens.textSecondary,
                style = MaterialTheme.typography.labelLarge
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TaskRecurrence.entries.forEach { option ->
                SelectablePill(
                    label = option.label,
                    selected = recurrence == option,
                    onClick = { onSelectRecurrence(option) }
                )
            }
        }

        if (recurrence != TaskRecurrence.NONE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.listPillSurface)
                    .border(0.5.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Repeat behavior",
                    color = tokens.textSecondary,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                TaskRepeatMode.entries.forEach { mode ->
                    val selected = repeatMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) tokens.accent.copy(alpha = if (tokens.isDark) 0.18f else 0.12f)
                                else Color.Transparent
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) tokens.accent.copy(alpha = 0.65f) else tokens.subtleBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectRepeatMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(50))
                                .border(
                                    width = if (selected) 5.dp else 1.5.dp,
                                    color = if (selected) tokens.accent else tokens.textMuted,
                                    shape = RoundedCornerShape(50)
                                )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                color = if (selected) tokens.accent else tokens.textPrimary,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            )
                            Text(
                                text = mode.subtitle,
                                color = tokens.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskListNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val fieldFill = if (tokens.isDark) OpaqueModalTokens.DarkFieldFill else OpaqueModalTokens.LightFieldFill
    var name by remember(initialName) { mutableStateOf(initialName) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        OpaqueDialogContainer(onDismiss = onDismiss) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("List name") },
                    singleLine = true,
                    shape = RoundedCornerShape(OpaqueModalTokens.FieldCornerRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fieldFill,
                        unfocusedContainerColor = fieldFill,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary,
                        focusedLabelColor = tokens.accent,
                        unfocusedLabelColor = tokens.textSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            SlateHaptics.confirm(view)
                            onConfirm(name)
                        },
                        enabled = name.isNotBlank(),
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = if (tokens.isDark) Color.Black else Color.White
                        )
                    ) {
                        Text(confirmLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlateDatePickerDialog(
    initialDateMillis: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initialUtc = remember(initialDateMillis) {
        val local = initialDateMillis?.let { TasksEngine.toLocalDate(it) } ?: LocalDate.now()
        local.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = datePickerState.selectedDateMillis ?: initialUtc
                    val localDate = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                    onConfirm(TasksEngine.dateStartMillis(localDate, ZoneId.systemDefault()))
                }
            ) {
                Text("OK", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlateTimePickerDialog(
    initialMinutes: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val initialHour = (initialMinutes ?: 9 * 60) / 60
    val initialMinute = (initialMinutes ?: 9 * 60) % 60
    val state = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = false
    )

    val modalSurface = if (tokens.isDark) OpaqueModalTokens.DarkSurface else OpaqueModalTokens.LightSurface
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = modalSurface,
        title = { Text("Select Reminder Time", color = tokens.textPrimary) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text("Set", color = tokens.accent, maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false)
            }
        }
    )
}

@Composable
private fun SelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) tokens.accent.copy(alpha = if (tokens.isDark) 0.24f else 0.16f)
                else tokens.cardSurface
            )
            .border(
                1.dp,
                if (selected) tokens.accent.copy(alpha = 0.72f) else tokens.subtleBorder,
                RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) tokens.accent else tokens.textSecondary,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}

@Composable
private fun sheetFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalSrmTokens.current.accent,
    unfocusedBorderColor = LocalSrmTokens.current.subtleBorder,
    focusedTextColor = LocalSrmTokens.current.textPrimary,
    unfocusedTextColor = LocalSrmTokens.current.textPrimary,
    focusedLabelColor = LocalSrmTokens.current.accent,
    unfocusedLabelColor = LocalSrmTokens.current.textSecondary
)
