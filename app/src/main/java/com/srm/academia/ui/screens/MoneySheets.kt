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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalView
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.components.ReminderCadenceOverrideSelector
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitEntryMode
import com.srm.academia.data.model.SplitItem
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.viewmodel.FriendSplitSummary
import com.srm.academia.ui.viewmodel.MoneyFormatters
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogExpenseBottomSheet(
    editingExpense: ExpenseItem?,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        title: String,
        amount: Double,
        category: ExpenseCategory,
        mode: PaymentMode,
        deductFromWallet: Boolean,
        existingTimestamp: Long?
    ) -> Unit,
    onRequestDelete: (ExpenseItem) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val amountFocus = remember { FocusRequester() }

    var amountText by remember(editingExpense) {
        mutableStateOf(editingExpense?.amount?.let { formatEditableAmount(it) }.orEmpty())
    }
    var titleText by remember(editingExpense) {
        mutableStateOf(editingExpense?.title.orEmpty())
    }
    var selectedMode by remember(editingExpense) {
        mutableStateOf(editingExpense?.paymentMode ?: PaymentMode.UPI)
    }
    var selectedCategory by remember(editingExpense) {
        mutableStateOf(editingExpense?.category ?: ExpenseCategory.FOOD_CANTEEN)
    }
    var deductFromWallet by remember(editingExpense) {
        mutableStateOf(editingExpense?.deductedFromWallet ?: true)
    }

    LaunchedEffect(editingExpense) {
        delay(120)
        runCatching { amountFocus.requestFocus() }
    }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val isValid = parsedAmount > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.canvasBackground,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingExpense == null) "Log Expense" else "Edit Expense",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            // Large auto-focused ₹ decimal input
            OutlinedTextField(
                value = amountText,
                onValueChange = { raw -> amountText = sanitizeDecimalInput(raw) },
                prefix = {
                    Text(
                        text = "₹ ",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                        color = tokens.accent
                    )
                },
                placeholder = {
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp),
                        color = tokens.textMuted
                    )
                },
                textStyle = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(amountFocus)
            )

            // 1-Tap UPI / Cash Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PaymentMode.entries.forEach { mode ->
                    val selected = selectedMode == mode
                    Surface(
                        onClick = { selectedMode = mode },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = if (selected) tokens.activePillFg else tokens.textSecondary
                            )
                        }
                    }
                }
            }

            // 1-Tap Category Chips
            Text(
                text = "Category",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.textSecondary
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpenseCategory.entries.forEach { category ->
                    val selected = selectedCategory == category
                    Surface(
                        onClick = { selectedCategory = category },
                        shape = RoundedCornerShape(50),
                        color = if (selected) tokens.accent.copy(alpha = if (tokens.isDark) 0.24f else 0.16f) else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (selected) tokens.accent else tokens.subtleBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = MoneyFormatters.categoryIcon(category),
                                contentDescription = null,
                                tint = if (selected) tokens.accent else tokens.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = category.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp
                                ),
                                color = if (selected) tokens.accent else tokens.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("Title / Note (optional)") },
                placeholder = { Text(selectedCategory.displayName) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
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
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.listPillSurface)
                    .border(1.dp, tokens.subtleBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Deduct from ${selectedMode.displayName} balance",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Updates ${selectedMode.displayName} & Total wallet automatically",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
                Switch(
                    checked = deductFromWallet,
                    onCheckedChange = { deductFromWallet = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.activePillFg,
                        checkedTrackColor = tokens.accent
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editingExpense != null) {
                    OutlinedButton(
                        onClick = { onRequestDelete(editingExpense) },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete",
                            tint = if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            editingExpense?.id,
                            titleText,
                            parsedAmount,
                            selectedCategory,
                            selectedMode,
                            deductFromWallet,
                            editingExpense?.timestamp
                        )
                    },
                    enabled = isValid,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.activePillBg,
                        contentColor = tokens.activePillFg
                    )
                ) {
                    Text(
                        text = if (editingExpense == null) "Save Expense" else "Update Expense",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSplitBottomSheet(
    editingSplit: SplitItem?,
    prefilledFriend: String?,
    existingFriends: List<String>,
    globalReminderCadence: ReminderCadenceConfig = ReminderCadenceConfig(),
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        friendName: String,
        description: String,
        enteredAmount: Double,
        entryMode: SplitEntryMode,
        alsoLogMyHalfAsExpense: Boolean,
        paymentMode: PaymentMode,
        existingCreatedAt: Long?,
        existingSettled: Boolean,
        existingSettledAt: Long?,
        dueDateMillis: Long?,
        reminderEnabled: Boolean,
        reminderTimeMinutes: Int?,
        reminderCadenceOverride: ReminderCadenceConfig?
    ) -> Unit,
    onDeleteSplit: (String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val amountFocus = remember { FocusRequester() }

    var amountText by remember(editingSplit) {
        mutableStateOf(editingSplit?.amount?.let { formatEditableAmount(it) }.orEmpty())
    }
    var friendText by remember(editingSplit, prefilledFriend) {
        mutableStateOf(editingSplit?.friendName ?: prefilledFriend.orEmpty())
    }
    var descText by remember(editingSplit) {
        mutableStateOf(editingSplit?.description.orEmpty())
    }
    var entryMode by remember(editingSplit) {
        mutableStateOf(
            when (editingSplit?.direction) {
                SplitDirection.I_OWE -> SplitEntryMode.I_OWE_THEM
                SplitDirection.OWED_TO_ME -> SplitEntryMode.THEY_OWE_ME
                null -> SplitEntryMode.SPLIT_FIFTY_FIFTY
            }
        )
    }
    var alsoLogHalf by remember { mutableStateOf(true) }
    var expenseMode by remember { mutableStateOf(PaymentMode.UPI) }
    var dueDateMillis by remember(editingSplit) { mutableStateOf(editingSplit?.dueDateMillis) }
    var reminderEnabled by remember(editingSplit) { mutableStateOf(editingSplit?.reminderEnabled ?: false) }
    var reminderMinutes by remember(editingSplit) { mutableStateOf(editingSplit?.reminderTimeMinutes ?: (9 * 60)) }
    var reminderCadenceOverride by remember(editingSplit) { mutableStateOf(editingSplit?.reminderCadenceOverride) }
    var showSplitDatePicker by remember { mutableStateOf(false) }
    var showSplitTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(editingSplit) {
        delay(120)
        runCatching { amountFocus.requestFocus() }
    }

    val enteredAmount = amountText.toDoubleOrNull() ?: 0.0
    val isValid = enteredAmount > 0.0 && friendText.trim().isNotBlank()
    val availableModes = if (editingSplit == null) {
        SplitEntryMode.entries
    } else {
        listOf(SplitEntryMode.THEY_OWE_ME, SplitEntryMode.I_OWE_THEM)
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
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingSplit == null) "Add Friend Split" else "Edit Split",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { raw -> amountText = sanitizeDecimalInput(raw) },
                prefix = {
                    Text(
                        text = "₹ ",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                        color = tokens.accent
                    )
                },
                placeholder = {
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp),
                        color = tokens.textMuted
                    )
                },
                textStyle = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(amountFocus)
            )

            OutlinedTextField(
                value = friendText,
                onValueChange = { friendText = it },
                label = { Text("Friend Name") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    focusedLabelColor = tokens.accent,
                    unfocusedLabelColor = tokens.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (existingFriends.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(existingFriends, key = { it.lowercase() }) { friend ->
                        val selected = friendText.trim().equals(friend, ignoreCase = true)
                        Surface(
                            onClick = { friendText = friend },
                            shape = RoundedCornerShape(50),
                            color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                            border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                        ) {
                            Text(
                                text = friend,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 3-Way Mode Selector (They Owe Me / I Owe Them / Split 50/50)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableModes.forEach { mode ->
                    val selected = entryMode == mode
                    Surface(
                        onClick = { entryMode = mode },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (editingSplit == null && entryMode == SplitEntryMode.SPLIT_FIFTY_FIFTY) {
                val halfAmount = enteredAmount / 2.0
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.listPillSurface)
                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (enteredAmount > 0.0) {
                            "${friendText.trim().ifBlank { "Friend" }} owes you ${MoneyFormatters.formatInr(halfAmount)} (50% of ${MoneyFormatters.formatInr(enteredAmount)})"
                        } else {
                            "Enter total bill amount — splits evenly 50/50"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.accent
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Also log my half as an expense",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = alsoLogHalf,
                            onCheckedChange = { alsoLogHalf = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = tokens.onAccent,
                                checkedTrackColor = tokens.accent
                            )
                        )
                    }
                    if (alsoLogHalf) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PaymentMode.entries.forEach { pm ->
                                val selectedPm = expenseMode == pm
                                Surface(
                                    onClick = { expenseMode = pm },
                                    shape = RoundedCornerShape(50),
                                    color = if (selectedPm) tokens.accent.copy(alpha = 0.22f) else tokens.inactivePillBg,
                                    border = BorderStroke(1.dp, if (selectedPm) tokens.accent else tokens.subtleBorder)
                                ) {
                                    Text(
                                        text = pm.displayName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selectedPm) tokens.accent else tokens.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = descText,
                onValueChange = { descText = it },
                label = { Text("Description (e.g. Canteen lunch)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    focusedLabelColor = tokens.accent,
                    unfocusedLabelColor = tokens.textSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Optional Settlement Due Date & Alarm Reminder
            val today = remember { LocalDate.now() }
            val tomorrow = remember { today.plusDays(1) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.listPillSurface)
                    .border(1.dp, tokens.subtleBorder, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Settlement Due Date & Alert",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.textPrimary
                        )
                        Text(
                            text = dueDateMillis?.let {
                                MoneyFormatters.formatRelativeDate(it, today)
                            } ?: "Optional due date reminder",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textSecondary
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enabled ->
                            reminderEnabled = enabled
                            if (enabled && dueDateMillis == null) {
                                dueDateMillis = MoneyEngine.dateStartMillis(tomorrow)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.activePillFg,
                            checkedTrackColor = tokens.accent
                        )
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isToday = dueDateMillis?.let { MoneyEngine.toLocalDate(it) == today } == true
                    val isTomorrow = dueDateMillis?.let { MoneyEngine.toLocalDate(it) == tomorrow } == true
                    Surface(
                        onClick = { dueDateMillis = MoneyEngine.dateStartMillis(today) },
                        shape = RoundedCornerShape(50),
                        color = if (isToday) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (isToday) tokens.activePillBg else tokens.subtleBorder)
                    ) {
                        Text(
                            "Today",
                            color = if (isToday) tokens.activePillFg else tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        onClick = { dueDateMillis = MoneyEngine.dateStartMillis(tomorrow) },
                        shape = RoundedCornerShape(50),
                        color = if (isTomorrow) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (isTomorrow) tokens.activePillBg else tokens.subtleBorder)
                    ) {
                        Text(
                            "Tomorrow",
                            color = if (isTomorrow) tokens.activePillFg else tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        onClick = { showSplitDatePicker = true },
                        shape = RoundedCornerShape(50),
                        color = tokens.inactivePillBg,
                        border = BorderStroke(1.dp, tokens.subtleBorder)
                    ) {
                        Text(
                            "Pick Date",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (reminderEnabled) {
                        Surface(
                            onClick = { showSplitTimePicker = true },
                            shape = RoundedCornerShape(50),
                            color = tokens.accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.5f))
                        ) {
                            val t = LocalTime.of((reminderMinutes / 60).coerceIn(0, 23), (reminderMinutes % 60).coerceIn(0, 59))
                            Text(
                                t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)),
                                color = tokens.accent,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (dueDateMillis != null) {
                        Surface(
                            onClick = {
                                dueDateMillis = null
                                reminderEnabled = false
                            },
                            shape = RoundedCornerShape(50),
                            color = tokens.inactivePillBg,
                            border = BorderStroke(1.dp, tokens.subtleBorder)
                        ) {
                            Text(
                                "Clear",
                                color = tokens.textMuted,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                if (reminderEnabled) {
                    ReminderCadenceOverrideSelector(
                        overrideConfig = reminderCadenceOverride,
                        globalConfig = globalReminderCadence,
                        onOverrideChange = { reminderCadenceOverride = it }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editingSplit != null) {
                    OutlinedButton(
                        onClick = { onDeleteSplit(editingSplit.id) },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete split",
                            tint = if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            editingSplit?.id,
                            friendText,
                            descText,
                            enteredAmount,
                            entryMode,
                            alsoLogHalf,
                            expenseMode,
                            editingSplit?.createdAt,
                            editingSplit?.isSettled ?: false,
                            editingSplit?.settledAt,
                            dueDateMillis,
                            reminderEnabled,
                            if (reminderEnabled) reminderMinutes else null,
                            if (reminderEnabled) reminderCadenceOverride else null
                        )
                    },
                    enabled = isValid,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.activePillBg,
                        contentColor = tokens.activePillFg
                    )
                ) {
                    Text(
                        text = if (editingSplit == null) "Save Split" else "Update Split",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    if (showSplitDatePicker) {
        SlateDatePickerDialog(
            initialDateMillis = dueDateMillis,
            onDismiss = { showSplitDatePicker = false },
            onConfirm = { picked ->
                dueDateMillis = picked
                showSplitDatePicker = false
            }
        )
    }

    if (showSplitTimePicker) {
        SlateTimePickerDialog(
            initialMinutes = reminderMinutes,
            onDismiss = { showSplitTimePicker = false },
            onConfirm = { mins ->
                reminderMinutes = mins
                showSplitTimePicker = false
            }
        )
    }
}

@Composable
fun MonthlyBudgetDialog(
    currentBudget: Double?,
    onDismiss: () -> Unit,
    onSave: (Double?) -> Unit
) {
    val tokens = LocalSrmTokens.current
    var draft by remember(currentBudget) {
        mutableStateOf(currentBudget?.let { formatEditableAmount(it) }.orEmpty())
    }
    val parsed = draft.toDoubleOrNull()
    val view = LocalView.current
    val fieldFill = tokens.modalFieldFill

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        OpaqueDialogContainer(onDismiss = onDismiss) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Monthly Budget",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Set a monthly INR cap to track your remaining daily allowance.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = sanitizeDecimalInput(it) },
                    prefix = { Text("₹ ", color = tokens.accent, fontWeight = FontWeight.Bold) },
                    label = { Text("Budget amount (e.g. 5000)") },
                    singleLine = true,
                    shape = RoundedCornerShape(OpaqueModalTokens.FieldCornerRadius),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fieldFill,
                        unfocusedContainerColor = fieldFill,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentBudget != null) {
                        TextButton(onClick = { onSave(null) }) {
                            Text("Clear", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                SlateHaptics.confirm(view)
                                onSave(parsed?.takeIf { it > 0.0 })
                            },
                            enabled = parsed != null && parsed > 0.0,
                            shape = RoundedCornerShape(50),
                            contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.activePillBg,
                                contentColor = tokens.activePillFg
                            )
                        ) {
                            Text("Save", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmSettleFriendDialog(
    friendName: String,
    openEntriesCount: Int,
    netBalance: Double,
    onDismiss: () -> Unit,
    onConfirm: (walletMode: PaymentMode?) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    var selectedWallet by remember { mutableStateOf<PaymentMode?>(PaymentMode.UPI) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        OpaqueDialogContainer(onDismiss = onDismiss) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Settle up with $friendName?",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                val directionHint = if (netBalance >= 0.0) {
                    "Marks $openEntriesCount open entries settled & credits ${MoneyFormatters.formatInr(netBalance)}."
                } else {
                    "Marks $openEntriesCount open entries settled & deducts ${MoneyFormatters.formatInr(-netBalance)}."
                }
                Text(
                    text = directionHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                Text(
                    text = "Adjust Wallet Balance",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val choices: List<Pair<String, PaymentMode?>> = listOf(
                        "UPI" to PaymentMode.UPI,
                        "Cash" to PaymentMode.CASH,
                        "Skip" to null
                    )
                    choices.forEach { (label, mode) ->
                        val selected = selectedWallet == mode
                        Surface(
                            onClick = {
                                SlateHaptics.tick(view)
                                selectedWallet = mode
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                            color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                            border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            SlateHaptics.confirm(view)
                            onConfirm(selectedWallet)
                        },
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.activePillBg,
                            contentColor = tokens.activePillFg
                        )
                    ) {
                        Text("Mark Settled", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBalancesBottomSheet(
    currentUpiBalance: Double,
    currentCashBalance: Double,
    onDismiss: () -> Unit,
    onSaveExact: (upiBalance: Double, cashBalance: Double) -> Unit,
    onTopUp: (mode: PaymentMode, amount: Double) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isTopUpMode by remember { mutableStateOf(false) }
    var upiDraft by remember(currentUpiBalance) { mutableStateOf(formatEditableAmount(currentUpiBalance)) }
    var cashDraft by remember(currentCashBalance) { mutableStateOf(formatEditableAmount(currentCashBalance)) }
    var topUpAmount by remember { mutableStateOf("") }
    var topUpMode by remember { mutableStateOf(PaymentMode.UPI) }

    val parsedUpi = upiDraft.toDoubleOrNull() ?: 0.0
    val parsedCash = cashDraft.toDoubleOrNull() ?: 0.0
    val parsedTopUp = topUpAmount.toDoubleOrNull() ?: 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.canvasBackground,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "UPI & Cash Wallets",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { isTopUpMode = false },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                    color = if (!isTopUpMode) tokens.activePillBg else tokens.inactivePillBg,
                    border = BorderStroke(1.dp, if (!isTopUpMode) tokens.activePillBg else tokens.subtleBorder)
                ) {
                    Text(
                        text = "Set Balances",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (!isTopUpMode) tokens.activePillFg else tokens.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }
                Surface(
                    onClick = { isTopUpMode = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                    color = if (isTopUpMode) tokens.activePillBg else tokens.inactivePillBg,
                    border = BorderStroke(1.dp, if (isTopUpMode) tokens.activePillBg else tokens.subtleBorder)
                ) {
                    Text(
                        text = "+ Add Money / Top-Up",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isTopUpMode) tokens.activePillFg else tokens.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }
            }

            if (!isTopUpMode) {
                OutlinedTextField(
                    value = upiDraft,
                    onValueChange = { upiDraft = sanitizeDecimalInput(it) },
                    prefix = { Text("₹ ", color = tokens.accent, fontWeight = FontWeight.Bold) },
                    label = { Text("UPI Balance") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cashDraft,
                    onValueChange = { cashDraft = sanitizeDecimalInput(it) },
                    prefix = { Text("₹ ", color = tokens.accent, fontWeight = FontWeight.Bold) },
                    label = { Text("Cash Balance") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Auto-calculated Total: ${MoneyFormatters.formatInr(parsedUpi + parsedCash)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.accent
                )
                Button(
                    onClick = { onSaveExact(parsedUpi, parsedCash) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.activePillBg,
                        contentColor = tokens.activePillFg
                    )
                ) {
                    Text("Save Wallet Balances", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMode.entries.forEach { pm ->
                        val selected = topUpMode == pm
                        Surface(
                            onClick = { topUpMode = pm },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                            color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                            border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                        ) {
                            Text(
                                text = pm.displayName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = topUpAmount,
                    onValueChange = { topUpAmount = sanitizeDecimalInput(it) },
                    prefix = { Text("₹ ", color = tokens.accent, fontWeight = FontWeight.Bold) },
                    label = { Text("Top-Up Amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onTopUp(topUpMode, parsedTopUp) },
                    enabled = parsedTopUp > 0.0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.activePillBg,
                        contentColor = tokens.activePillFg
                    )
                ) {
                    Text("Add to ${topUpMode.displayName}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ConfirmMoneyActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        OpaqueDialogContainer(onDismiss = onDismiss) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            if (isDestructive) SlateHaptics.heavy(view) else SlateHaptics.confirm(view)
                            onConfirm()
                        },
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDestructive) SemanticColors.LowRed else tokens.activePillBg,
                            contentColor = if (isDestructive) Color.White else tokens.activePillFg
                        )
                    ) {
                        Text(confirmLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    val dotIdx = filtered.indexOf('.')
    return if (dotIdx == -1) {
        filtered.take(9)
    } else {
        val before = filtered.substring(0, dotIdx).take(7)
        val after = filtered.substring(dotIdx + 1).replace(".", "").take(2)
        "$before.$after"
    }
}

private fun formatEditableAmount(amount: Double): String {
    return if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BillReminderBottomSheet(
    editingReminder: BillReminderItem?,
    globalReminderCadence: ReminderCadenceConfig = ReminderCadenceConfig(),
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        title: String,
        amount: Double,
        type: FinancialReminderType,
        dueDateMillis: Long,
        reminderTimeMinutes: Int,
        recurrence: BillRecurrence,
        reminderCadenceOverride: ReminderCadenceConfig?
    ) -> Unit,
    onDelete: (String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { LocalDate.now() }
    val tomorrow = remember { today.plusDays(1) }

    var titleText by remember(editingReminder) { mutableStateOf(editingReminder?.title.orEmpty()) }
    var amountText by remember(editingReminder) {
        mutableStateOf(editingReminder?.amount?.let { formatEditableAmount(it) }.orEmpty())
    }
    var type by remember(editingReminder) {
        mutableStateOf(editingReminder?.type ?: FinancialReminderType.PAY_BILL)
    }
    var dueDateMillis by remember(editingReminder) {
        mutableStateOf(editingReminder?.dueDateMillis ?: MoneyEngine.dateStartMillis(tomorrow))
    }
    var reminderMinutes by remember(editingReminder) {
        mutableStateOf(editingReminder?.reminderTimeMinutes ?: (9 * 60))
    }
    var recurrence by remember(editingReminder) {
        mutableStateOf(editingReminder?.recurrence ?: BillRecurrence.NONE)
    }
    var reminderCadenceOverride by remember(editingReminder) {
        mutableStateOf(editingReminder?.reminderCadenceOverride)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val isValid = titleText.isNotBlank() && parsedAmount > 0.0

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingReminder == null) "New Bill Reminder" else "Edit Bill Reminder",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("Title (e.g. Hostel Wi-Fi, Hostel Fee)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = sanitizeDecimalInput(it) },
                prefix = {
                    Text(
                        text = "₹ ",
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.accent
                    )
                },
                label = { Text("Amount") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinancialReminderType.entries.forEach { t ->
                    val selected = type == t
                    Surface(
                        onClick = { type = t },
                        shape = RoundedCornerShape(50),
                        color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                    ) {
                        Text(
                            text = t.label,
                            color = if (selected) tokens.activePillFg else tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isToday = MoneyEngine.toLocalDate(dueDateMillis) == today
                val isTomorrow = MoneyEngine.toLocalDate(dueDateMillis) == tomorrow
                Surface(
                    onClick = { dueDateMillis = MoneyEngine.dateStartMillis(today) },
                    shape = RoundedCornerShape(50),
                    color = if (isToday) tokens.activePillBg else tokens.inactivePillBg,
                    border = BorderStroke(1.dp, if (isToday) tokens.activePillBg else tokens.subtleBorder)
                ) {
                    Text(
                        text = "Today",
                        color = if (isToday) tokens.activePillFg else tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    onClick = { dueDateMillis = MoneyEngine.dateStartMillis(tomorrow) },
                    shape = RoundedCornerShape(50),
                    color = if (isTomorrow) tokens.activePillBg else tokens.inactivePillBg,
                    border = BorderStroke(1.dp, if (isTomorrow) tokens.activePillBg else tokens.subtleBorder)
                ) {
                    Text(
                        text = "Tomorrow",
                        color = if (isTomorrow) tokens.activePillFg else tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(50),
                    color = tokens.inactivePillBg,
                    border = BorderStroke(1.dp, tokens.subtleBorder)
                ) {
                    Text(
                        text = "Due • ${MoneyFormatters.formatRelativeDate(dueDateMillis, today)}",
                        color = tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(50),
                    color = tokens.accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.5f))
                ) {
                    val t = LocalTime.of((reminderMinutes / 60).coerceIn(0, 23), (reminderMinutes % 60).coerceIn(0, 59))
                    Text(
                        text = t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)),
                        color = tokens.accent,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BillRecurrence.entries.forEach { r ->
                    val selected = recurrence == r
                    Surface(
                        onClick = { recurrence = r },
                        shape = RoundedCornerShape(50),
                        color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                        border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                    ) {
                        Text(
                            text = r.label,
                            color = if (selected) tokens.activePillFg else tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            ReminderCadenceOverrideSelector(
                overrideConfig = reminderCadenceOverride,
                globalConfig = globalReminderCadence,
                onOverrideChange = { reminderCadenceOverride = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editingReminder != null) {
                    OutlinedButton(
                        onClick = { onDelete(editingReminder.id) },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, SemanticColors.LowRed.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete reminder",
                            tint = if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            editingReminder?.id,
                            titleText,
                            parsedAmount,
                            type,
                            dueDateMillis,
                            reminderMinutes,
                            recurrence,
                            reminderCadenceOverride
                        )
                    },
                    enabled = isValid,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.activePillBg,
                        contentColor = tokens.activePillFg
                    )
                ) {
                    Text(
                        text = if (editingReminder == null) "Schedule Reminder" else "Update Reminder",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        SlateDatePickerDialog(
            initialDateMillis = dueDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                dueDateMillis = picked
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

@Composable
fun AddAllowanceDialog(
    onDismiss: () -> Unit,
    onSave: (
        amount: Double,
        dateSentMillis: Long,
        paymentMode: PaymentMode,
        note: String
    ) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val todayMillis = remember { MoneyEngine.dateStartMillis(LocalDate.now()) }
    var amountText by remember { mutableStateOf("") }
    var dateSentMillis by remember { mutableStateOf(todayMillis) }
    var paymentMode by remember { mutableStateOf(PaymentMode.UPI) }
    var noteText by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val isValid = parsedAmount > 0.0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        OpaqueDialogContainer(onDismiss = onDismiss) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Add Monthly Allowance",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Logs allowance for the month and credits your selected wallet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = sanitizeDecimalInput(it) },
                    prefix = { Text("₹ ", color = tokens.accent, fontWeight = FontWeight.Bold) },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Date Sent",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textSecondary
                )
                Surface(
                    onClick = {
                        SlateHaptics.tick(view)
                        showDatePicker = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.inactivePillBg,
                    border = BorderStroke(1.dp, tokens.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = MoneyFormatters.formatAllowanceDate(dateSentMillis),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent
                        )
                    }
                }

                Text(
                    text = "Credit Wallet Mode",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMode.entries.forEach { pm ->
                        val selected = paymentMode == pm
                        Surface(
                            onClick = {
                                SlateHaptics.tick(view)
                                paymentMode = pm
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                            color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
                            border = BorderStroke(1.dp, if (selected) tokens.activePillBg else tokens.subtleBorder)
                        ) {
                            Text(
                                text = pm.displayName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) tokens.activePillFg else tokens.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("Monthly Allowance") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.subtleBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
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
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            SlateHaptics.confirm(view)
                            onSave(
                                parsedAmount,
                                dateSentMillis,
                                paymentMode,
                                noteText.ifBlank { "Monthly Allowance" }
                            )
                        },
                        enabled = isValid,
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.activePillBg,
                            contentColor = tokens.activePillFg
                        )
                    ) {
                        Text("Add Allowance", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        SlateDatePickerDialog(
            initialDateMillis = dateSentMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                dateSentMillis = picked
                showDatePicker = false
            }
        )
    }
}
