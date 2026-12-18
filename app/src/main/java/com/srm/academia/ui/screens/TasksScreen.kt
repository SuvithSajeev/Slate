/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.DeadlineBucket
import com.srm.academia.data.model.SubtaskItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskList
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.data.model.TasksTab
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.HeroGradientCard
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.LocalView
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.RollingTabularText
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.components.bouncyPress
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.ui.viewmodel.TasksUiState
import java.time.LocalDate

@Composable
fun TasksScreen(
    uiState: TasksUiState,
    themePreset: ThemePreset,
    onSelectList: (String) -> Unit,
    onOpenNewList: () -> Unit,
    onOpenRenameList: (TaskList) -> Unit,
    onDeleteList: (String) -> Unit,
    onDeleteAllCompleted: (String) -> Unit,
    onChangeSort: (String, TaskSortOption) -> Unit,
    onOpenQuickCreate: () -> Unit,
    onOpenTaskDetail: (TaskItem) -> Unit,
    onToggleComplete: (String) -> Unit,
    onToggleStar: (String) -> Unit,
    onReorderTask: (String, String, Int) -> Unit,
    onAddSubtask: (String, String) -> Unit,
    onToggleSubtask: (String, String) -> Unit,
    onPromoteSubtask: (String, String) -> Unit,
    onMoveSubtask: (String, Int, Int) -> Unit,
    onToggleCompletedSection: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val today = remember { LocalDate.now() }
    val activeList = uiState.activeList
    val sortOption = activeList?.sortOption ?: TaskSortOption.MY_ORDER

    var showSortMenu by remember { mutableStateOf(false) }
    var showListOptionsMenu by remember { mutableStateOf(false) }
    var inlineSubtaskParentId by remember { mutableStateOf<String?>(null) }

    val listTasks = remember(uiState.tasks, activeList?.id) {
        uiState.tasks.filter { it.listId == activeList?.id }
    }
    val activeListTasks = remember(listTasks, sortOption) {
        TasksEngine.sortTasks(listTasks.filterNot { it.isCompleted }, sortOption)
    }
    val completedListTasks = remember(listTasks) {
        listTasks.filter { it.isCompleted }.sortedByDescending { it.completedAt ?: 0L }
    }
    val starredTasks = remember(uiState.tasks) {
        TasksEngine.sortTasks(uiState.tasks.filter { it.isStarred && !it.isCompleted }, TaskSortOption.STARRED_RECENTLY)
    }
    val upcomingGrouped = remember(uiState.tasks, today) {
        TasksEngine.groupByDeadline(
            uiState.tasks.filter { !it.isCompleted && it.dueDateMillis != null },
            today = today
        )
    }
    val overdueCount = remember(uiState.tasks) {
        uiState.tasks.count { TasksEngine.isTaskOverdue(it) }
    }
    val todayCount = remember(uiState.tasks, today) {
        uiState.tasks.count {
            !it.isCompleted && TasksEngine.classifyDeadline(it.dueDateMillis, today) == DeadlineBucket.TODAY
        }
    }

    val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
    val dockClearance = com.srm.academia.ui.theme.LocalSlateDockClearance.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = layout.screenHorizontalPadding,
            end = layout.screenHorizontalPadding,
            top = 8.dp,
            bottom = dockClearance
        ),
        verticalArrangement = Arrangement.spacedBy(layout.sectionGap)
    ) {
        // Unified Liquid Glass Header
        item {
            SlateScreenHeader(
                title = when (uiState.activeTab) {
                    TasksTab.MY_TASKS -> activeList?.name ?: "My Tasks"
                    TasksTab.STARRED -> "Starred Tasks"
                    TasksTab.UPCOMING -> "Deadlines & Upcoming"
                },
                subtitle = when (uiState.activeTab) {
                    TasksTab.MY_TASKS -> "${activeListTasks.size} active • ${completedListTasks.size} done"
                    TasksTab.STARRED -> "${starredTasks.size} starred across lists"
                    TasksTab.UPCOMING -> "$todayCount due today • $overdueCount overdue"
                },
                themePreset = themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Add,
                    primaryContentDescription = "New task",
                    onPrimaryClick = onOpenQuickCreate,
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // Compact 2-Up Tonal KPI Strip (Tasks Remaining + Deadlines/Overdue)
        item {
            val primaryMetric = when (uiState.activeTab) {
                TasksTab.MY_TASKS -> activeListTasks.size
                TasksTab.STARRED -> starredTasks.size
                TasksTab.UPCOMING -> uiState.tasks.count { !it.isCompleted && it.dueDateMillis != null }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(layout.itemGap)
            ) {
                com.srm.academia.ui.components.BentoTile(
                    modifier = Modifier.weight(1.1f),
                    containerColor = tokens.bentoPrimaryContainer,
                    contentColor = tokens.onBentoPrimary,
                    borderColor = tokens.bentoPrimaryBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding),
                    onClick = {
                        SlateHaptics.tick(view)
                        onOpenQuickCreate()
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when (uiState.activeTab) {
                                TasksTab.MY_TASKS -> "Remaining"
                                TasksTab.STARRED -> "Starred"
                                TasksTab.UPCOMING -> "Scheduled"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.onBentoPrimary.copy(alpha = 0.74f)
                        )
                        RollingTabularText(
                            text = "$primaryMetric ${if (primaryMetric == 1) "Task" else "Tasks"}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = KospixDisplayFontFamily,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = tokens.onBentoPrimary
                        )
                    }
                }
                val deadlineBg = if (overdueCount > 0) tokens.bentoWarmContainer else tokens.bentoMintContainer
                val deadlineFg = if (overdueCount > 0) tokens.onBentoWarm else tokens.onBentoMint
                val deadlineBorder = if (overdueCount > 0) tokens.bentoWarmBorder else tokens.bentoMintBorder
                com.srm.academia.ui.components.BentoTile(
                    modifier = Modifier.weight(0.9f),
                    containerColor = deadlineBg,
                    contentColor = deadlineFg,
                    borderColor = deadlineBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding),
                    onClick = {
                        SlateHaptics.tick(view)
                        onOpenQuickCreate()
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (overdueCount > 0) "Attention" else "Today",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = deadlineFg.copy(alpha = 0.74f)
                        )
                        Text(
                            text = if (overdueCount > 0) "$overdueCount Overdue" else "$todayCount Due",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = KospixDisplayFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = deadlineFg,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        when (uiState.activeTab) {
            TasksTab.MY_TASKS -> {
                // Horizontal List Switcher Pills + New List + Sort / 3-Dot Menu
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(uiState.lists, key = { it.id }) { list ->
                                val selected = list.id == activeList?.id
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
                                        .clickable {
                                            SlateHaptics.tick(view)
                                            onSelectList(list.id)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = list.name,
                                        color = if (selected) tokens.accent else tokens.textSecondary,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                            item {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(tokens.cardSurface)
                                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(50))
                                        .clickable {
                                            SlateHaptics.tick(view)
                                            onOpenNewList()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "New list",
                                            tint = tokens.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "New list",
                                            color = tokens.textPrimary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(tokens.cardSurface)
                                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(50))
                                        .clickable { showSortMenu = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = "Sort",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Sort: ${sortOption.label}",
                                        color = tokens.textSecondary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    TaskSortOption.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.label) },
                                            trailingIcon = {
                                                if (option == sortOption) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null)
                                                }
                                            },
                                            onClick = {
                                                activeList?.let { onChangeSort(it.id, option) }
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            Box {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(tokens.cardSurface)
                                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(50))
                                        .clickable { showListOptionsMenu = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "List options",
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "List",
                                        color = tokens.textSecondary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                DropdownMenu(
                                    expanded = showListOptionsMenu,
                                    onDismissRequest = { showListOptionsMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rename list") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        onClick = {
                                            showListOptionsMenu = false
                                            activeList?.let(onOpenRenameList)
                                        }
                                    )
                                    if (completedListTasks.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Clear completed (${completedListTasks.size})") },
                                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                                            onClick = {
                                                showListOptionsMenu = false
                                                SlateHaptics.tick(view)
                                                activeList?.let { onDeleteAllCompleted(it.id) }
                                            }
                                        )
                                    }
                                    if (uiState.lists.size > 1 && activeList != null) {
                                        DropdownMenuItem(
                                            text = { Text("Delete list") },
                                            onClick = {
                                                showListOptionsMenu = false
                                                onDeleteList(activeList.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (sortOption == TaskSortOption.DATE) {
                    val grouped = TasksEngine.groupByDeadline(activeListTasks, today = today)
                    if (grouped.isEmpty()) {
                        item {
                            TasksEmptyStateCard(
                                title = if (completedListTasks.isEmpty()) "No tasks yet" else "All caught up!",
                                subtitle = "Create your first task with due dates, reminders, or nested subtasks.",
                                actionLabel = "Add a task",
                                onAction = onOpenQuickCreate
                            )
                        }
                    } else {
                        grouped.forEach { (bucket, itemsInBucket) ->
                            item(key = "bucket_${bucket.name}") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = bucket.label,
                                        color = if (bucket == DeadlineBucket.OVERDUE) {
                                            if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                                        } else {
                                            tokens.textSecondary
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                                    )
                                    com.srm.academia.ui.components.GroupedListContainer {
                                        itemsInBucket.forEachIndexed { idx, task ->
                                            TaskCardItem(
                                                task = task,
                                                listName = null,
                                                canReorder = false,
                                                canMoveUp = false,
                                                canMoveDown = false,
                                                isInlineSubtaskOpen = inlineSubtaskParentId == task.id,
                                                showDivider = idx < itemsInBucket.lastIndex,
                                                onOpenDetail = { onOpenTaskDetail(task) },
                                                onToggleComplete = {
                                                    SlateHaptics.confirm(view)
                                                    onToggleComplete(task.id)
                                                },
                                                onToggleStar = {
                                                    SlateHaptics.tick(view)
                                                    onToggleStar(task.id)
                                                },
                                                onMoveUp = {},
                                                onMoveDown = {},
                                                onToggleInlineSubtask = {
                                                    inlineSubtaskParentId = if (inlineSubtaskParentId == task.id) null else task.id
                                                },
                                                onAddSubtask = { title -> onAddSubtask(task.id, title) },
                                                onToggleSubtask = { subId -> onToggleSubtask(task.id, subId) },
                                                onPromoteSubtask = { subId -> onPromoteSubtask(task.id, subId) },
                                                onMoveSubtask = { subIdx, delta -> onMoveSubtask(task.id, subIdx, delta) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (activeListTasks.isEmpty()) {
                        item {
                            TasksEmptyStateCard(
                                title = if (completedListTasks.isEmpty()) "No tasks in ${activeList?.name ?: "My Tasks"}" else "All caught up!",
                                subtitle = "Tap + above to capture assignments, lab prep, or personal to-dos.",
                                actionLabel = "Add a task",
                                onAction = onOpenQuickCreate
                            )
                        }
                    } else {
                        item(key = "active_tasks_group") {
                            com.srm.academia.ui.components.GroupedListContainer {
                                activeListTasks.forEachIndexed { index, task ->
                                    TaskCardItem(
                                        task = task,
                                        listName = null,
                                        canReorder = sortOption == TaskSortOption.MY_ORDER && activeListTasks.size > 1,
                                        canMoveUp = index > 0,
                                        canMoveDown = index < activeListTasks.lastIndex,
                                        isInlineSubtaskOpen = inlineSubtaskParentId == task.id,
                                        showDivider = index < activeListTasks.lastIndex,
                                        onOpenDetail = { onOpenTaskDetail(task) },
                                        onToggleComplete = {
                                            SlateHaptics.confirm(view)
                                            onToggleComplete(task.id)
                                        },
                                        onToggleStar = {
                                            SlateHaptics.tick(view)
                                            onToggleStar(task.id)
                                        },
                                        onMoveUp = { activeList?.let { onReorderTask(it.id, task.id, -1) } },
                                        onMoveDown = { activeList?.let { onReorderTask(it.id, task.id, 1) } },
                                        onToggleInlineSubtask = {
                                            inlineSubtaskParentId = if (inlineSubtaskParentId == task.id) null else task.id
                                        },
                                        onAddSubtask = { title -> onAddSubtask(task.id, title) },
                                        onToggleSubtask = { subId -> onToggleSubtask(task.id, subId) },
                                        onPromoteSubtask = { subId -> onPromoteSubtask(task.id, subId) },
                                        onMoveSubtask = { idx, delta -> onMoveSubtask(task.id, idx, delta) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (completedListTasks.isNotEmpty()) {
                    item(key = "completed_header") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            onClick = {
                                SlateHaptics.tick(view)
                                onToggleCompletedSection()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Completed (${completedListTasks.size})",
                                    color = tokens.textSecondary,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Clear completed",
                                        color = tokens.textMuted,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                SlateHaptics.tick(view)
                                                activeList?.let { onDeleteAllCompleted(it.id) }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Icon(
                                        imageVector = if (uiState.isCompletedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = "Toggle completed",
                                        tint = tokens.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.isCompletedExpanded) {
                        item(key = "done_group") {
                            com.srm.academia.ui.components.GroupedListContainer {
                                completedListTasks.forEachIndexed { idx, task ->
                                    TaskCardItem(
                                        task = task,
                                        listName = null,
                                        canReorder = false,
                                        canMoveUp = false,
                                        canMoveDown = false,
                                        isInlineSubtaskOpen = false,
                                        showDivider = idx < completedListTasks.lastIndex,
                                        onOpenDetail = { onOpenTaskDetail(task) },
                                        onToggleComplete = {
                                            SlateHaptics.confirm(view)
                                            onToggleComplete(task.id)
                                        },
                                        onToggleStar = {
                                            SlateHaptics.tick(view)
                                            onToggleStar(task.id)
                                        },
                                        onMoveUp = {},
                                        onMoveDown = {},
                                        onToggleInlineSubtask = {},
                                        onAddSubtask = {},
                                        onToggleSubtask = { subId -> onToggleSubtask(task.id, subId) },
                                        onPromoteSubtask = { subId -> onPromoteSubtask(task.id, subId) },
                                        onMoveSubtask = { subIdx, delta -> onMoveSubtask(task.id, subIdx, delta) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            TasksTab.STARRED -> {
                if (starredTasks.isEmpty()) {
                    item {
                        TasksEmptyStateCard(
                            title = "No starred tasks",
                            subtitle = "Tap the star on any task in any list to pin it here.",
                            actionLabel = "Create starred task",
                            onAction = onOpenQuickCreate
                        )
                    }
                } else {
                    item(key = "starred_group") {
                        val listsById = uiState.lists.associateBy { it.id }
                        com.srm.academia.ui.components.GroupedListContainer {
                            starredTasks.forEachIndexed { idx, task ->
                                TaskCardItem(
                                    task = task,
                                    listName = listsById[task.listId]?.name,
                                    canReorder = false,
                                    canMoveUp = false,
                                    canMoveDown = false,
                                    isInlineSubtaskOpen = inlineSubtaskParentId == task.id,
                                    showDivider = idx < starredTasks.lastIndex,
                                    onOpenDetail = { onOpenTaskDetail(task) },
                                    onToggleComplete = {
                                        SlateHaptics.confirm(view)
                                        onToggleComplete(task.id)
                                    },
                                    onToggleStar = {
                                        SlateHaptics.tick(view)
                                        onToggleStar(task.id)
                                    },
                                    onMoveUp = {},
                                    onMoveDown = {},
                                    onToggleInlineSubtask = {
                                        inlineSubtaskParentId = if (inlineSubtaskParentId == task.id) null else task.id
                                    },
                                    onAddSubtask = { title -> onAddSubtask(task.id, title) },
                                    onToggleSubtask = { subId -> onToggleSubtask(task.id, subId) },
                                    onPromoteSubtask = { subId -> onPromoteSubtask(task.id, subId) },
                                    onMoveSubtask = { subIdx, delta -> onMoveSubtask(task.id, subIdx, delta) }
                                )
                            }
                        }
                    }
                }
            }

            TasksTab.UPCOMING -> {
                if (upcomingGrouped.isEmpty()) {
                    item {
                        TasksEmptyStateCard(
                            title = "No scheduled deadlines",
                            subtitle = "Add a date or reminder time to a task to track Today, Tomorrow, and Upcoming deadlines here.",
                            actionLabel = "Add scheduled task",
                            onAction = onOpenQuickCreate
                        )
                    }
                } else {
                    val listsById = uiState.lists.associateBy { it.id }
                    upcomingGrouped.forEach { (bucket, bucketTasks) ->
                        item(key = "up_${bucket.name}") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${bucket.label} (${bucketTasks.size})",
                                    color = if (bucket == DeadlineBucket.OVERDUE) {
                                        if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                                    } else {
                                        tokens.textSecondary
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                                )
                                com.srm.academia.ui.components.GroupedListContainer {
                                    bucketTasks.forEachIndexed { idx, task ->
                                        TaskCardItem(
                                            task = task,
                                            listName = listsById[task.listId]?.name,
                                            canReorder = false,
                                            canMoveUp = false,
                                            canMoveDown = false,
                                            isInlineSubtaskOpen = inlineSubtaskParentId == task.id,
                                            showDivider = idx < bucketTasks.lastIndex,
                                            onOpenDetail = { onOpenTaskDetail(task) },
                                            onToggleComplete = {
                                                SlateHaptics.confirm(view)
                                                onToggleComplete(task.id)
                                            },
                                            onToggleStar = {
                                                SlateHaptics.tick(view)
                                                onToggleStar(task.id)
                                            },
                                            onMoveUp = {},
                                            onMoveDown = {},
                                            onToggleInlineSubtask = {
                                                inlineSubtaskParentId = if (inlineSubtaskParentId == task.id) null else task.id
                                            },
                                            onAddSubtask = { title -> onAddSubtask(task.id, title) },
                                            onToggleSubtask = { subId -> onToggleSubtask(task.id, subId) },
                                            onPromoteSubtask = { subId -> onPromoteSubtask(task.id, subId) },
                                            onMoveSubtask = { subIdx, delta -> onMoveSubtask(task.id, subIdx, delta) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "disclaimer_caption") {
            SlateDisclaimerCaption(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCardItem(
    task: TaskItem,
    listName: String?,
    canReorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    isInlineSubtaskOpen: Boolean,
    showDivider: Boolean = false,
    onOpenDetail: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleStar: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleInlineSubtask: () -> Unit,
    onAddSubtask: (String) -> Unit,
    onToggleSubtask: (String) -> Unit,
    onPromoteSubtask: (String) -> Unit,
    onMoveSubtask: (Int, Int) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val today = remember { LocalDate.now() }
    val isOverdue = remember(task) { !task.isCompleted && TasksEngine.isTaskOverdue(task) }
    val deadlineLabel = remember(task.dueDateMillis, task.reminderTimeMinutes) {
        TasksEngine.formatDeadlineLabel(task.dueDateMillis, task.reminderTimeMinutes)
    }
    val completedLabel = remember(task.isCompleted, task.completedAt, today) {
        if (task.isCompleted) TasksEngine.formatCompletedLabel(task.completedAt, today) else null
    }
    var inlineSubtaskText by remember(task.id, isInlineSubtaskOpen) { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .bouncyPress(enabled = true)
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onToggleComplete() }
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.isCompleted) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(tokens.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Completed",
                                tint = if (tokens.isDark) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .border(1.8.dp, tokens.textSecondary.copy(alpha = 0.72f), CircleShape)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        color = if (task.isCompleted) tokens.textMuted else tokens.textPrimary,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (task.details.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = task.details,
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (completedLabel != null || deadlineLabel != null || task.recurrence.badgeLabel.isNotBlank() || !listName.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (completedLabel != null) {
                                StatusPill(text = completedLabel, tone = PillTone.SAFE)
                            }
                            if (deadlineLabel != null) {
                                StatusPill(
                                    text = deadlineLabel,
                                    tone = when {
                                        task.isCompleted -> PillTone.NEUTRAL
                                        isOverdue -> PillTone.LOW
                                        else -> PillTone.ACCENT
                                    }
                                )
                            }
                            if (task.recurrence.badgeLabel.isNotBlank()) {
                                StatusPill(text = task.recurrence.badgeLabel, tone = PillTone.NEUTRAL)
                            }
                            if (!listName.isNullOrBlank()) {
                                StatusPill(text = listName, tone = PillTone.NEUTRAL)
                            }
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { onToggleStar() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (task.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Star task",
                            tint = if (task.isStarred) tokens.accent else tokens.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (canReorder) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (canMoveUp) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .clickable { onMoveUp() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move up",
                                        tint = tokens.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            if (canMoveDown) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .clickable { onMoveDown() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move down",
                                        tint = tokens.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Indented Subtasks
            if (task.subtasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    task.subtasks.forEachIndexed { idx, sub ->
                        SubtaskRow(
                            subtask = sub,
                            canMoveUp = !task.isCompleted && idx > 0,
                            canMoveDown = !task.isCompleted && idx < task.subtasks.lastIndex,
                            onToggle = { onToggleSubtask(sub.id) },
                            onPromote = { onPromoteSubtask(sub.id) },
                            onMoveUp = { onMoveSubtask(idx, -1) },
                            onMoveDown = { onMoveSubtask(idx, 1) }
                        )
                    }
                }
            }

            if (!task.isCompleted) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 30.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isInlineSubtaskOpen) "Hide subtask input" else "+ Add subtask",
                        color = tokens.accent,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleInlineSubtask() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                AnimatedVisibility(visible = isInlineSubtaskOpen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 30.dp, top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inlineSubtaskText,
                            onValueChange = { inlineSubtaskText = it },
                            placeholder = { Text("Subtask title", fontSize = 13.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (inlineSubtaskText.isNotBlank()) {
                                        onAddSubtask(inlineSubtaskText)
                                        inlineSubtaskText = ""
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = tokens.accent,
                                unfocusedBorderColor = tokens.subtleBorder,
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (inlineSubtaskText.isNotBlank()) {
                                    onAddSubtask(inlineSubtaskText)
                                    inlineSubtaskText = ""
                                }
                            }
                        ) {
                            Text("Add", color = tokens.accent)
                        }
                    }
                }
            }
        }
        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = tokens.groupedDivider,
                modifier = Modifier.padding(start = 48.dp)
            )
        }
    }
}

@Composable
private fun SubtaskRow(
    subtask: SubtaskItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onPromote: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (tokens.isDark) Color.White.copy(alpha = 0.04f)
                else Color.Black.copy(alpha = 0.04f)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (subtask.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.SubdirectoryArrowRight,
            contentDescription = "Toggle subtask",
            tint = if (subtask.isCompleted) tokens.accent else tokens.textSecondary,
            modifier = Modifier
                .size(18.dp)
                .clickable { onToggle() }
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = subtask.title,
            color = if (subtask.isCompleted) tokens.textMuted else tokens.textPrimary,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Medium,
                textDecoration = if (subtask.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            ),
            modifier = Modifier
                .weight(1f)
                .clickable { onToggle() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (canMoveUp) {
            Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = "Move subtask up",
                tint = tokens.textMuted,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { onMoveUp() }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        if (canMoveDown) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = "Move subtask down",
                tint = tokens.textMuted,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { onMoveDown() }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
            contentDescription = "Promote to main task",
            tint = tokens.accent.copy(alpha = 0.85f),
            modifier = Modifier
                .size(16.dp)
                .clickable { onPromote() }
        )
    }
}

@Composable
private fun TasksEmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(tokens.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.TaskAlt,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                color = tokens.textPrimary,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = tokens.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(tokens.accent.copy(alpha = 0.20f))
                    .border(1.dp, tokens.accent.copy(alpha = 0.50f), RoundedCornerShape(50))
                    .clickable { onAction() }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = tokens.accent,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}
