/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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

        // Hero Bento Card: Total Available Balance (UPI + Cash) + This Month's Spend & Budget
        item {
            HeroGradientCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(18.dp),
                onClick = {
                    SlateHaptics.tick(view)
                    onOpenWalletSheet()
                }
            ) {
                val heroInkBrush = remember(tokens.heroInkGradientStart, tokens.heroInkGradientEnd) {
                    Brush.linearGradient(
                        colors = listOf(tokens.heroInkGradientStart, tokens.heroInkGradientEnd)
                    )
                }
                val budget = uiState.monthlyBudget

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TOTAL AVAILABLE BALANCE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp
                            ),
                            color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                        )
                        Box(
                            modifier = Modifier
                                .bouncyPress(enabled = true)
                                .clip(RoundedCornerShape(50))
                                .background(tokens.heroChipBg)
                                .border(1.dp, tokens.heroChipBorder, RoundedCornerShape(50))
                                .clickable {
                                    SlateHaptics.tick(view)
                                    onOpenWalletSheet()
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Edit Wallets",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                ),
                                color = tokens.heroChipText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    RollingTabularText(
                        text = MoneyFormatters.formatInr(uiState.totalBalance),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.0).sp,
                            brush = heroInkBrush
                        ),
                        color = tokens.heroChipText
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // UPI & Cash Balance Inner Bento Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.heroChipBg)
                                .border(1.dp, tokens.heroChipBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    SlateHaptics.tick(view)
                                    onOpenWalletSheet()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "UPI",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                            )
                            RollingTabularText(
                                text = MoneyFormatters.formatInr(uiState.walletBalances.upiBalance),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tokens.heroChipText
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(tokens.heroChipBg)
                                .border(1.dp, tokens.heroChipBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    SlateHaptics.tick(view)
                                    onOpenWalletSheet()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Cash",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                            )
                            RollingTabularText(
                                text = MoneyFormatters.formatInr(uiState.walletBalances.cashBalance),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tokens.heroChipText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // This Month's Spend & Ledger Jump Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.heroChipBg.copy(alpha = 0.65f))
                            .border(0.5.dp, tokens.heroChipBorder, RoundedCornerShape(12.dp))
                            .clickable(onClick = onJumpToLedger)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "This Month's Spend",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                            )
                            Text(
                                text = "${MoneyFormatters.formatInr(monthTotal)} • UPI ${MoneyFormatters.formatInr(upiTotal)} | Cash ${MoneyFormatters.formatInr(cashTotal)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = tokens.heroChipText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${monthExpenses.size} entries ›",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.heroChipText
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Interactive Monthly Budget Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.heroChipBg)
                            .border(1.dp, tokens.heroChipBorder, RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenBudgetDialog)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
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
                                    color = tokens.heroChipText
                                )
                                Text(
                                    text = if (remaining >= 0.0) {
                                        "${(ratio * 100f).roundToInt()}% used • ${MoneyFormatters.formatInr(dailyAllowance)}/day left"
                                    } else {
                                        "Over budget by ${MoneyFormatters.formatInr(-remaining)}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(7.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(tokens.heroChipText.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(clampedFill)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            when {
                                                ratio > 1.0f -> SemanticColors.LowRed
                                                ratio >= 0.85f -> SemanticColors.BorderlineAmber
                                                else -> tokens.heroChipText
                                            }
                                        )
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Set Monthly Budget",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.heroChipText
                                )
                                Text(
                                    text = "Tap to track daily allowance",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.heroInkSecondary.copy(alpha = tokens.heroInkSecondaryAlpha)
                                )
                            }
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
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(tokens.inactivePillBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "No activity logged yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Tap + Log Expense or + Add Split above to record your first entry offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }
        } else {
            items(recentActivity, key = { it.keyId }) { entry ->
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
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.listPillSurface)
            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tokens.inactivePillBg)
                .border(1.dp, tokens.subtleBorder, CircleShape),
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
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.listPillSurface)
            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tokens.inactivePillBg)
                .border(1.dp, tokens.subtleBorder, CircleShape),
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
