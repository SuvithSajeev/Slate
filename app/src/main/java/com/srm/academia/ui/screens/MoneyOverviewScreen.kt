/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srm.academia.data.model.AllowanceEntry
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MoneyActivityEntry
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.HeroGradientCard
import androidx.compose.ui.platform.LocalView
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.RollingTabularText
import com.srm.academia.ui.components.SlateDisclaimerCaption
import com.srm.academia.ui.components.SlateScreenHeader
import com.srm.academia.ui.components.SlateTopBarActions
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.components.bouncyPress
import com.srm.academia.ui.haptics.SlateHaptics
import com.srm.academia.ui.theme.KospixCurrencyText
import com.srm.academia.ui.theme.LocalSrmTokens
import com.srm.academia.ui.theme.SemanticColors
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.ui.viewmodel.MoneyFormatters
import com.srm.academia.ui.viewmodel.MoneyUiState
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
fun MoneyOverviewScreen(
    uiState: MoneyUiState,
    themePreset: ThemePreset,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onOpenLogExpense: (ExpenseItem?) -> Unit,
    onOpenAddSplit: (SplitItem?) -> Unit,
    onOpenBillReminder: (BillReminderItem?) -> Unit,
    onMarkBillPaid: (String) -> Unit,
    onOpenWalletSheet: () -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onOpenAddAllowance: () -> Unit = {},
    onDeleteAllowance: (String) -> Unit = {},
    onJumpToSplits: () -> Unit,
    onJumpToLedger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    val currentMonth = remember { YearMonth.now() }
    val today = remember { LocalDate.now() }

    val monthExpenses = remember(uiState.expenses, currentMonth) {
        uiState.expenses.filter { MoneyFormatters.epochYearMonth(it.timestamp) == currentMonth }
    }
    val monthAllowances = remember(uiState.allowances, currentMonth) {
        uiState.allowances
            .filter { MoneyFormatters.epochYearMonth(it.dateSentMillis) == currentMonth }
            .sortedWith(compareByDescending<AllowanceEntry> { it.dateSentMillis }.thenByDescending { it.createdAt })
    }
    val monthAllowanceTotal = remember(monthAllowances) { monthAllowances.sumOf { it.amount } }
    val monthTotal = remember(monthExpenses) { monthExpenses.sumOf { it.amount } }
    val upiTotal = remember(monthExpenses) {
        monthExpenses.filter { it.paymentMode == PaymentMode.UPI }.sumOf { it.amount }
    }
    val cashTotal = remember(monthExpenses) {
        monthExpenses.filter { it.paymentMode == PaymentMode.CASH }.sumOf { it.amount }
    }

    val openSplits = remember(uiState.splits) { uiState.splits.filterNot { it.isSettled } }
    val owedToYouList = remember(openSplits) {
        openSplits.filter { it.direction == SplitDirection.OWED_TO_ME }
    }
    val youOweList = remember(openSplits) {
        openSplits.filter { it.direction == SplitDirection.I_OWE }
    }
    val owedToYouTotal = remember(owedToYouList) { owedToYouList.sumOf { it.amount } }
    val youOweTotal = remember(youOweList) { youOweList.sumOf { it.amount } }

    val recentActivity = remember(uiState.expenses, uiState.splits) {
        val expEntries = uiState.expenses.map { MoneyActivityEntry.ExpenseActivity(it) }
        val splitEntries = uiState.splits.map { MoneyActivityEntry.SplitActivity(it) }
        (expEntries + splitEntries)
            .sortedByDescending { it.sortTimestamp }
            .take(5)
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
        // Top Header
        item {
            SlateScreenHeader(
                title = "Money & Splits",
                subtitle = "${MoneyFormatters.formatMonthFull(currentMonth)} • Offline Ledger",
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

        // 3-Up Tonal KPI Strip: Total Balance | Allowance | Monthly Spend
        item {
            val balanceTile: @Composable (Modifier) -> Unit = { tileMod ->
                com.srm.academia.ui.components.BentoTile(
                    modifier = tileMod,
                    containerColor = tokens.bentoPrimaryContainer,
                    contentColor = tokens.onBentoPrimary,
                    borderColor = tokens.bentoPrimaryBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding),
                    onClick = {
                        SlateHaptics.tick(view)
                        onOpenWalletSheet()
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Balance",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.onBentoPrimary.copy(alpha = 0.74f)
                        )
                        KospixCurrencyText(
                            amountText = MoneyFormatters.formatInr(uiState.totalBalance),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxFontSp = 18f,
                            minFontSp = 12f,
                            color = tokens.onBentoPrimary
                        )
                        Text(
                            text = "UPI ${MoneyFormatters.formatInr(uiState.walletBalances.upiBalance)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.onBentoPrimary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            val allowanceTile: @Composable (Modifier) -> Unit = { tileMod ->
                com.srm.academia.ui.components.BentoTile(
                    modifier = tileMod,
                    containerColor = tokens.bentoWarmContainer,
                    contentColor = tokens.onBentoWarm,
                    borderColor = tokens.bentoWarmBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding),
                    onClick = {
                        SlateHaptics.tick(view)
                        onOpenAddAllowance()
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Allowance",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.onBentoWarm.copy(alpha = 0.74f),
                                maxLines = 1
                            )
                            Text(
                                text = "+",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.onBentoWarm
                            )
                        }
                        KospixCurrencyText(
                            amountText = MoneyFormatters.formatInr(monthAllowanceTotal),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxFontSp = 18f,
                            minFontSp = 12f,
                            color = tokens.onBentoWarm
                        )
                        Text(
                            text = if (monthAllowanceTotal > 0.0) {
                                val rem = (monthAllowanceTotal - monthTotal).coerceAtLeast(0.0)
                                "Left ${MoneyFormatters.formatInr(rem)}"
                            } else {
                                "Tap to log"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.onBentoWarm.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            val spentTile: @Composable (Modifier) -> Unit = { tileMod ->
                com.srm.academia.ui.components.BentoTile(
                    modifier = tileMod,
                    containerColor = tokens.bentoInfoContainer,
                    contentColor = tokens.onBentoInfo,
                    borderColor = tokens.bentoInfoBorder,
                    cornerRadius = layout.bentoSmallRadius,
                    contentPadding = PaddingValues(layout.bentoTilePadding),
                    onClick = onJumpToLedger
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Spent",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.onBentoInfo.copy(alpha = 0.74f)
                        )
                        KospixCurrencyText(
                            amountText = MoneyFormatters.formatInr(monthTotal),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxFontSp = 18f,
                            minFontSp = 12f,
                            color = tokens.onBentoInfo
                        )
                        Text(
                            text = "${monthExpenses.size} entries ›",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.onBentoInfo.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (layout.allowMultiColumnBento) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(layout.itemGap)
                ) {
                    balanceTile(Modifier.weight(1f))
                    allowanceTile(Modifier.weight(1f))
                    spentTile(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(layout.itemGap)) {
                    balanceTile(Modifier.fillMaxWidth())
                    allowanceTile(Modifier.fillMaxWidth())
                    spentTile(Modifier.fillMaxWidth())
                }
            }
        }

        // Monthly Allowance & Wallet / Budget Drawer (compact flat controls)
        item {
            MonthlyAllowanceCard(
                currentMonth = currentMonth,
                monthAllowances = monthAllowances,
                monthAllowanceTotal = monthAllowanceTotal,
                monthSpentTotal = monthTotal,
                onOpenAddAllowance = onOpenAddAllowance,
                onDeleteAllowance = onDeleteAllowance
            )
        }

        item {
            val budget = uiState.monthlyBudget
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = layout.bentoSmallRadius,
                contentPadding = PaddingValues(layout.cardPadding),
                onClick = onOpenBudgetDialog
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "UPI ${MoneyFormatters.formatInr(uiState.walletBalances.upiBalance)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.textPrimary,
                                modifier = Modifier.clickable { onOpenWalletSheet() }
                            )
                            Text(
                                text = "Cash ${MoneyFormatters.formatInr(uiState.walletBalances.cashBalance)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.textSecondary,
                                modifier = Modifier.clickable { onOpenWalletSheet() }
                            )
                        }
                        Text(
                            text = "Edit Wallets",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = tokens.accent,
                            modifier = Modifier.clickable { onOpenWalletSheet() }
                        )
                    }
                    if (budget != null && budget > 0.0) {
                        val ratio = (monthTotal / budget).toFloat()
                        val clampedFill = ratio.coerceIn(0f, 1f)
                        val remaining = budget - monthTotal
                        val daysLeft = (currentMonth.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
                        val dailyAllowance = (remaining / daysLeft).coerceAtLeast(0.0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Budget ${MoneyFormatters.formatInr(budget)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (remaining >= 0.0) {
                                    "${(ratio * 100f).roundToInt()}% · ${MoneyFormatters.formatInr(dailyAllowance)}/day"
                                } else {
                                    "Over ${MoneyFormatters.formatInr(-remaining)}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                                    .fillMaxWidth(clampedFill)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        when {
                                            ratio > 1.0f -> SemanticColors.LowRed
                                            ratio >= 0.85f -> SemanticColors.BorderlineAmber
                                            else -> tokens.accent
                                        }
                                    )
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Set Monthly Budget",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Tap to set daily limit",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // Splits Summary Row (2 Equal Liquid Glass Cards)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(15.dp),
                    hasAmbientGlow = owedToYouTotal > 0.0,
                    glowOffsetFactor = Offset(0.8f, 0.2f),
                    onClick = onJumpToSplits
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Owed to You",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open Friend Splits",
                                tint = tokens.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = MoneyFormatters.formatInr(owedToYouTotal),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (owedToYouTotal > 0.0) {
                                if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
                            } else {
                                tokens.textPrimary
                            },
                            maxLines = 1
                        )
                        Text(
                            text = "${owedToYouList.size} open",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textMuted
                        )
                    }
                }

                GlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(15.dp),
                    hasAmbientGlow = youOweTotal > 0.0,
                    glowOffsetFactor = Offset(0.8f, 0.2f),
                    onClick = onJumpToSplits
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "You Owe",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open Friend Splits",
                                tint = tokens.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = MoneyFormatters.formatInr(youOweTotal),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (youOweTotal > 0.0) {
                                if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                            } else {
                                tokens.textPrimary
                            },
                            maxLines = 1
                        )
                        Text(
                            text = "${youOweList.size} open",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textMuted
                        )
                    }
                }
            }
        }

        // Quick Action Pills (+ Log Expense & + Add Split)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onOpenLogExpense(null) },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.activePillBg,
                        contentColor = tokens.activePillFg
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Log Expense",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { onOpenAddSplit(null) },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, tokens.cardBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "+ Add Split",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = tokens.textPrimary,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { onOpenBillReminder(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(50),
                border = androidx.compose.foundation.BorderStroke(1.dp, tokens.cardBorder),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "+ Bill & Split Reminder",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    color = tokens.textPrimary,
                    maxLines = 1
                )
            }
        }

        // Upcoming Bills & Payment Reminders
        val activeBills = uiState.billReminders.filterNot { it.isPaidOrCompleted }
        val dueSplits = uiState.splits.filter { !it.isSettled && it.dueDateMillis != null }
        if (activeBills.isNotEmpty() || dueSplits.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Upcoming Bills & Reminders",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "${activeBills.size + dueSplits.size} active",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary
                    )
                }
            }
            items(activeBills, key = { "bill_${it.id}" }) { bill ->
                val isOverdue = MoneyEngine.isBillOverdue(bill)
                val dueLabel = MoneyFormatters.formatRelativeDate(bill.dueDateMillis, today)
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { onOpenBillReminder(bill) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bill.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    text = dueLabel,
                                    tone = if (isOverdue) PillTone.LOW else PillTone.ACCENT
                                )
                                if (bill.recurrence.badgeLabel.isNotBlank()) {
                                    StatusPill(text = bill.recurrence.badgeLabel, tone = PillTone.NEUTRAL)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = MoneyFormatters.formatInr(bill.amount),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(tokens.accent.copy(alpha = 0.18f))
                                    .border(1.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                    .clickable { onMarkBillPaid(bill.id) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (bill.type == FinancialReminderType.PAY_BILL) "Mark Paid" else "Done",
                                    color = tokens.accent,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }
            items(dueSplits, key = { "duesplit_${it.id}" }) { split ->
                val dueMs = split.dueDateMillis ?: split.createdAt
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { onOpenAddSplit(split) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (split.direction == SplitDirection.OWED_TO_ME) {
                                    "Collect from ${split.friendName}"
                                } else {
                                    "Pay ${split.friendName}"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            StatusPill(
                                text = "Due ${MoneyFormatters.formatRelativeDate(dueMs, today)}",
                                tone = PillTone.ACCENT
                            )
                        }
                        Text(
                            text = MoneyFormatters.formatInr(split.amount),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (split.direction == SplitDirection.OWED_TO_ME) {
                                if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
                            } else {
                                if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                            }
                        )
                    }
                }
            }
        }

        // Recent Activity Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.textPrimary
                )
                if (recentActivity.isNotEmpty()) {
                    Text(
                        text = "Full Ledger",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.accent,
                        modifier = Modifier.clickable(onClick = onJumpToLedger)
                    )
                }
            }
        }

        if (recentActivity.isEmpty()) {
            item {
                com.srm.academia.ui.components.SlateEmptyStateCard(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "No activity logged yet",
                    subtitle = "Tap + Log Expense or + Add Split above to record your first entry offline."
                )
            }
        } else {
            item(key = "recent_activity_group") {
                com.srm.academia.ui.components.GroupedListContainer {
                    recentActivity.forEachIndexed { idx, entry ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            when (entry) {
                                is MoneyActivityEntry.ExpenseActivity -> RecentExpenseActivityRow(
                                    item = entry.item,
                                    today = today,
                                    onClick = { onOpenLogExpense(entry.item) }
                                )
                                is MoneyActivityEntry.SplitActivity -> RecentSplitActivityRow(
                                    item = entry.item,
                                    today = today,
                                    onClick = { onOpenAddSplit(entry.item) }
                                )
                            }
                            if (idx < recentActivity.lastIndex) {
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
private fun RecentExpenseActivityRow(
    item: ExpenseItem,
    today: LocalDate,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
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
                imageVector = MoneyFormatters.categoryIcon(item.category),
                contentDescription = item.category.displayName,
                tint = tokens.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
                    text = item.paymentMode.displayName,
                    tone = if (item.paymentMode == PaymentMode.UPI) PillTone.ACCENT else PillTone.NEUTRAL
                )
                Text(
                    text = MoneyFormatters.formatRelativeDate(item.timestamp, today),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = MoneyFormatters.formatInr(item.amount),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = tokens.textPrimary
        )
    }
}

@Composable
private fun RecentSplitActivityRow(
    item: SplitItem,
    today: LocalDate,
    onClick: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val isOwedToMe = item.direction == SplitDirection.OWED_TO_ME
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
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
                imageVector = Icons.Rounded.Group,
                contentDescription = item.friendName,
                tint = tokens.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${item.friendName} • ${item.description}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
                    text = when {
                        item.isSettled -> "Settled"
                        isOwedToMe -> "Owes you"
                        else -> "You owe"
                    },
                    tone = when {
                        item.isSettled -> PillTone.NEUTRAL
                        isOwedToMe -> PillTone.SAFE
                        else -> PillTone.LOW
                    }
                )
                Text(
                    text = MoneyFormatters.formatRelativeDate(item.createdAt, today),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textMuted
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = MoneyFormatters.formatInr(item.amount),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = when {
                item.isSettled -> tokens.textMuted
                isOwedToMe -> if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
                else -> if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
            }
        )
    }
}

@Composable
private fun MonthlyAllowanceCard(
    currentMonth: YearMonth,
    monthAllowances: List<AllowanceEntry>,
    monthAllowanceTotal: Double,
    monthSpentTotal: Double,
    onOpenAddAllowance: () -> Unit,
    onDeleteAllowance: (String) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }

    val latestEntry = monthAllowances.firstOrNull()
    val dateLine = when {
        monthAllowances.isEmpty() -> "No allowance logged this month · Tap + to add"
        monthAllowances.size == 1 && latestEntry != null ->
            "Sent on ${MoneyFormatters.formatAllowanceDate(latestEntry.dateSentMillis)} · ${latestEntry.paymentMode.displayName}"
        latestEntry != null ->
            "Latest: ${MoneyFormatters.formatAllowanceDate(latestEntry.dateSentMillis)} · ${monthAllowances.size} transfers"
        else -> ""
    }
    val remainingAllowance = monthAllowanceTotal - monthSpentTotal
    val isOverspent = remainingAllowance < -0.005

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        onClick = {
            SlateHaptics.tick(view)
            if (monthAllowances.isEmpty()) {
                onOpenAddAllowance()
            } else {
                expanded = !expanded
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Monthly Allowance",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tokens.inactivePillBg,
                        border = BorderStroke(1.dp, tokens.subtleBorder)
                    ) {
                        Text(
                            text = MoneyFormatters.formatMonthShort(currentMonth),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (monthAllowances.isNotEmpty()) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Hide allowance entries" else "View allowance entries",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Surface(
                        onClick = {
                            SlateHaptics.tick(view)
                            onOpenAddAllowance()
                        },
                        shape = CircleShape,
                        color = tokens.accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.55f))
                    ) {
                        Box(
                            modifier = Modifier.size(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Allowance",
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    KospixCurrencyText(
                        amountText = MoneyFormatters.formatInr(monthAllowanceTotal),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = tokens.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = dateLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (monthAllowanceTotal > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isOverspent) {
                            SemanticColors.LowRed.copy(alpha = 0.14f)
                        } else {
                            SemanticColors.SafeGreen.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isOverspent) SemanticColors.LowRed.copy(alpha = 0.4f)
                            else SemanticColors.SafeGreen.copy(alpha = 0.4f)
                        )
                    ) {
                        Text(
                            text = if (isOverspent) {
                                "Over ${MoneyFormatters.formatInr(-remainingAllowance)}"
                            } else {
                                "Left ${MoneyFormatters.formatInr(remainingAllowance)}"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isOverspent) {
                                if (tokens.isDark) SemanticColors.LowRedText else SemanticColors.LowRedTextLight
                            } else {
                                if (tokens.isDark) SemanticColors.SafeGreenText else SemanticColors.SafeGreenTextLight
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (monthAllowanceTotal > 0.0) {
                val spentRatio = (monthSpentTotal / monthAllowanceTotal).toFloat().coerceIn(0f, 1f)
                val remainingRatio = (1f - spentRatio).coerceIn(0f, 1f)
                val barColor = when {
                    isOverspent -> SemanticColors.LowRed
                    remainingRatio <= 0.25f -> SemanticColors.BorderlineAmber
                    else -> SemanticColors.SafeGreen
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(tokens.inactivePillBg)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(remainingRatio)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(barColor)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isOverspent) {
                                "Remaining: ₹0 (Overspent by ${MoneyFormatters.formatInr(-remainingAllowance)})"
                            } else {
                                "Remaining: ${MoneyFormatters.formatInr(remainingAllowance)}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.textSecondary
                        )
                        Text(
                            text = "Spent: ${MoneyFormatters.formatInr(monthSpentTotal)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.textMuted
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded && monthAllowances.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    monthAllowances.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.listPillSurface)
                                .border(1.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.note.ifBlank { "Monthly Allowance" },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${MoneyFormatters.formatAllowanceDate(entry.dateSentMillis)} · ${entry.paymentMode.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = MoneyFormatters.formatInr(entry.amount),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = tokens.accent
                                )
                                IconButton(
                                    onClick = {
                                        SlateHaptics.heavy(view)
                                        onDeleteAllowance(entry.id)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete allowance entry",
                                        tint = tokens.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
