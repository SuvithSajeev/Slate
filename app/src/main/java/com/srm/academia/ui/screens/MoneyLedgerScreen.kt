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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.KospixCurrencyText
import com.srm.academia.ui.theme.KospixDisplayFontFamily
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.ui.viewmodel.MoneyUiState
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun MoneyLedgerScreen(
    uiState: MoneyUiState,
    themePreset: ThemePreset,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onShiftMonth: (Long) -> Unit,
    onSelectModeFilter: (PaymentMode?) -> Unit,
    onSelectCategoryFilter: (ExpenseCategory?) -> Unit,
    onOpenLogExpense: (ExpenseItem?) -> Unit,
    onDeleteExpenseWithUndo: (ExpenseItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val today = remember { LocalDate.now() }

    val monthModeExpenses = remember(uiState.expenses, uiState.selectedYearMonth, uiState.selectedModeFilter) {
        uiState.expenses.filter { exp ->
            MoneyFormatters.epochYearMonth(exp.timestamp) == uiState.selectedYearMonth &&
                (uiState.selectedModeFilter == null || exp.paymentMode == uiState.selectedModeFilter)
        }
    }

    val filteredExpenses = remember(monthModeExpenses, uiState.selectedCategoryFilter) {
        monthModeExpenses.filter { exp ->
            uiState.selectedCategoryFilter == null || exp.category == uiState.selectedCategoryFilter
        }.sortedByDescending { it.timestamp }
    }

    val breakdownTotal = remember(monthModeExpenses) { monthModeExpenses.sumOf { it.amount } }
    val categoryBreakdown = remember(monthModeExpenses, breakdownTotal) {
        monthModeExpenses
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    val groupedByDate = remember(filteredExpenses, today) {
        filteredExpenses.groupBy { MoneyFormatters.formatDayGroupHeader(it.timestamp, today) }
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
        // Header
        item {
            SlateScreenHeader(
                title = "Expenses Ledger",
                subtitle = "${filteredExpenses.size} entries • ${MoneyFormatters.formatInr(filteredExpenses.sumOf { it.amount })}",
                themePreset = themePreset,
                onAvatarClick = {
                    SlateHaptics.tick(view)
                    onOpenProfile()
                }
            ) {
                SlateTopBarActions(
                    primaryIcon = Icons.Rounded.Add,
                    primaryContentDescription = "Log Expense",
                    onPrimaryClick = { onOpenLogExpense(null) },
                    onOpenSettings = onOpenSettings,
                    onNavigateHome = onNavigateHome
                )
            }
        }

        // Month Switcher (< Dec 2026 >)
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircleGlassIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous Month",
                        onClick = {
                            SlateHaptics.tick(view)
                            onShiftMonth(-1)
                        },
                        size = 34.dp,
                        iconSize = 18.dp
                    )
                    Text(
                        text = MoneyFormatters.formatMonthShort(uiState.selectedYearMonth),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    CircleGlassIconButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "Next Month",
                        onClick = {
                            SlateHaptics.tick(view)
                            onShiftMonth(1)
                        },
                        size = 34.dp,
                        iconSize = 18.dp
                    )
                }
            }
        }

        // Filter Chips: All, UPI, Cash + Categories
        item {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    LedgerFilterChip(
                        label = "All",
                        selected = uiState.selectedModeFilter == null && uiState.selectedCategoryFilter == null,
                        onClick = {
                            onSelectModeFilter(null)
                            onSelectCategoryFilter(null)
                        }
                    )
                }
                PaymentMode.entries.forEach { mode ->
                    item(key = "mode_${mode.name}") {
                        LedgerFilterChip(
                            label = mode.displayName,
                            selected = uiState.selectedModeFilter == mode,
                            onClick = {
                                onSelectModeFilter(if (uiState.selectedModeFilter == mode) null else mode)
                            }
                        )
                    }
                }
                ExpenseCategory.entries.forEach { cat ->
                    item(key = "cat_${cat.name}") {
                        LedgerFilterChip(
                            label = cat.displayName,
                            selected = uiState.selectedCategoryFilter == cat,
                            onClick = { onSelectCategoryFilter(cat) }
                        )
                    }
                }
            }
        }

        // Category Breakdown Card
        if (categoryBreakdown.isNotEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                    hasAmbientGlow = true,
                    glowOffsetFactor = Offset(0.85f, 0.15f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Category Breakdown",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = KospixDisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.3.sp
                                ),
                                color = tokens.textPrimary
                            )
                            KospixCurrencyText(
                                amountText = MoneyFormatters.formatInr(breakdownTotal),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.accent,
                                maxFontSp = 17f,
                                minFontSp = 12f
                            )
                        }

                        categoryBreakdown.forEach { (category, catTotal) ->
                            val pct = if (breakdownTotal > 0.0) (catTotal / breakdownTotal).toFloat().coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = MoneyFormatters.categoryIcon(category),
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = category.displayName,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = tokens.textPrimary
                                        )
                                    }
                                    Text(
                                        text = "${MoneyFormatters.formatInr(catTotal)} (${(pct * 100f).roundToInt()}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.textSecondary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(tokens.inactivePillBg)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(pct)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(tokens.accent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Chronological Grouped Ledger
        if (groupedByDate.isEmpty()) {
            item {
                com.srm.academia.ui.components.SlateEmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "No expenses in ${MoneyFormatters.formatMonthShort(uiState.selectedYearMonth)}",
                    subtitle = "Tap + above to log a UPI or Cash expense."
                )
            }
        } else {
            groupedByDate.forEach { (dateLabel, dayItems) ->
                item(key = "group_$dateLabel") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.textSecondary
                            )
                            Text(
                                text = MoneyFormatters.formatInr(dayItems.sumOf { it.amount }),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textMuted
                            )
                        }
                        com.srm.academia.ui.components.GroupedListContainer {
                            dayItems.forEachIndexed { idx, expense ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenLogExpense(expense) }
                                            .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(tokens.inactivePillBg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = MoneyFormatters.categoryIcon(expense.category),
                                                contentDescription = expense.category.displayName,
                                                tint = tokens.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = expense.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                StatusPill(
                                                    text = expense.paymentMode.displayName,
                                                    tone = if (expense.paymentMode == PaymentMode.UPI) PillTone.ACCENT else PillTone.NEUTRAL
                                                )
                                                Text(
                                                    text = expense.category.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = MoneyFormatters.formatInr(expense.amount),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = tokens.textPrimary
                                        )
                                        IconButton(
                                            onClick = {
                                                SlateHaptics.heavy(view)
                                                onDeleteExpenseWithUndo(expense)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete expense",
                                                tint = tokens.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (idx < dayItems.lastIndex) {
                                        androidx.compose.material3.HorizontalDivider(
                                            thickness = 1.dp,
                                            color = tokens.groupedDivider,
                                            modifier = Modifier.padding(start = 60.dp)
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

@Composable
private fun LedgerFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) tokens.activePillBg else tokens.inactivePillBg,
        border = BorderStroke(
            1.dp,
            if (selected) tokens.activePillBg else tokens.subtleBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp
            ),
            color = if (selected) tokens.activePillFg else tokens.textSecondary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}
