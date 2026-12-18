/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.model

import androidx.annotation.Keep
import com.srm.academia.domain.ReminderCadenceConfig
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

enum class AppModule {
    PORTAL,
    MONEY,
    TASKS
}

enum class MoneyTab(val label: String) {
    OVERVIEW("Money Overview"),
    LEDGER("Expenses Ledger"),
    SPLITS("Friend Splits")
}

@Keep
enum class ExpenseCategory(val displayName: String) {
    FOOD_CANTEEN("Food & Canteen"),
    SNACKS_CHAI("Snacks & Chai"),
    TRAVEL_AUTO("Travel & Auto"),
    ACADEMICS_PRINT("Academics & Print"),
    SHOPPING("Shopping"),
    ENTERTAINMENT("Entertainment"),
    OTHER("Other")
}

@Keep
enum class PaymentMode(val displayName: String) {
    UPI("UPI"),
    CASH("Cash")
}

@Keep
enum class SplitDirection {
    OWED_TO_ME,
    I_OWE
}

enum class SplitEntryMode(val displayName: String) {
    THEY_OWE_ME("They Owe Me"),
    I_OWE_THEM("I Owe Them"),
    SPLIT_FIFTY_FIFTY("Split 50/50")
}

@Keep
enum class FinancialReminderType(val label: String) {
    PAY_BILL("Pay Bill"),
    COLLECT_SPLIT("Collect / Settle")
}

@Keep
enum class BillRecurrence(val label: String, val badgeLabel: String) {
    NONE("One-time", ""),
    MONTHLY("Monthly", "↻ Monthly")
}

@Keep
data class WalletBalances(
    val upiBalance: Double = 0.0,
    val cashBalance: Double = 0.0
) {
    val totalBalance: Double get() = upiBalance + cashBalance
}

data class HomeFriendPreview(
    val name: String,
    val netAmount: Double
)

data class HomeMoneySnapshot(
    val upiBalance: Double,
    val cashBalance: Double,
    val totalBalance: Double,
    val totalOwedToMe: Double,
    val totalIOwe: Double,
    val topCollectFriends: List<HomeFriendPreview>,
    val topPayFriends: List<HomeFriendPreview>
)

@Keep
data class AllowanceEntry(
    val id: String,
    val amount: Double,
    val dateSentMillis: Long,
    val paymentMode: PaymentMode = PaymentMode.UPI,
    val note: String = "Monthly Allowance",
    val creditedToWallet: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Keep
data class ExpenseItem(
    val id: String,
    val title: String,
    val amount: Double,
    val category: ExpenseCategory,
    val paymentMode: PaymentMode,
    val timestamp: Long,
    val deductedFromWallet: Boolean = false
)

@Keep
data class SplitItem(
    val id: String,
    val friendName: String,
    val description: String,
    val amount: Double,
    val direction: SplitDirection,
    val isSettled: Boolean,
    val createdAt: Long,
    val settledAt: Long? = null,
    val dueDateMillis: Long? = null,
    val reminderEnabled: Boolean = false,
    val reminderTimeMinutes: Int? = null,
    val reminderCadenceOverride: ReminderCadenceConfig? = null
)

@Keep
data class BillReminderItem(
    val id: String,
    val title: String,
    val amount: Double,
    val type: FinancialReminderType = FinancialReminderType.PAY_BILL,
    val dueDateMillis: Long,
    val reminderTimeMinutes: Int = 9 * 60,
    val recurrence: BillRecurrence = BillRecurrence.NONE,
    val isPaidOrCompleted: Boolean = false,
    val linkedFriendName: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val reminderCadenceOverride: ReminderCadenceConfig? = null
)

sealed interface MoneyActivityEntry {
    val sortTimestamp: Long
    val keyId: String

    data class ExpenseActivity(val item: ExpenseItem) : MoneyActivityEntry {
        override val sortTimestamp: Long get() = item.timestamp
        override val keyId: String get() = "exp_${item.id}"
    }

    data class SplitActivity(val item: SplitItem) : MoneyActivityEntry {
        override val sortTimestamp: Long get() = item.createdAt
        override val keyId: String get() = "spl_${item.id}"
    }
}

/**
 * Pure-Kotlin Financial Reminder & Settlement engine (JVM unit-testable without Android/org.json).
 */
object MoneyEngine {

    fun dateStartMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun toLocalDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun nextMonthlyDateMillis(
        dueDateMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val next = toLocalDate(dueDateMillis, zoneId).plusMonths(1)
        return dateStartMillis(next, zoneId)
    }

    fun computeBillTriggerEpochMillis(
        dueDateMillis: Long,
        reminderTimeMinutes: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val date = toLocalDate(dueDateMillis, zoneId)
        val time = LocalTime.of((reminderTimeMinutes / 60).coerceIn(0, 23), (reminderTimeMinutes % 60).coerceIn(0, 59))
        return date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun isBillOverdue(
        reminder: BillReminderItem,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (reminder.isPaidOrCompleted) return false
        return computeBillTriggerEpochMillis(reminder.dueDateMillis, reminder.reminderTimeMinutes, zoneId) < nowMillis
    }

    /**
     * Marks a [BillReminderItem] as paid/completed (or advances `MONTHLY` recurrence to the next month)
     * and creates a corresponding [ExpenseItem] if type == [FinancialReminderType.PAY_BILL].
     */
    fun markReminderPaidAndBuildExpense(
        reminder: BillReminderItem,
        paymentMode: PaymentMode = PaymentMode.UPI,
        deductFromWallet: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
        expenseId: String = UUID.randomUUID().toString(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<BillReminderItem, ExpenseItem?> {
        val updatedReminder = if (reminder.recurrence == BillRecurrence.MONTHLY) {
            reminder.copy(
                dueDateMillis = nextMonthlyDateMillis(reminder.dueDateMillis, zoneId),
                isPaidOrCompleted = false
            )
        } else {
            reminder.copy(isPaidOrCompleted = true)
        }
        val loggedExpense = if (reminder.type == FinancialReminderType.PAY_BILL) {
            ExpenseItem(
                id = expenseId,
                title = reminder.title,
                amount = reminder.amount,
                category = ExpenseCategory.OTHER,
                paymentMode = paymentMode,
                timestamp = nowMillis,
                deductedFromWallet = deductFromWallet
            )
        } else {
            null
        }
        return updatedReminder to loggedExpense
    }

    fun applyExpenseToWallets(
        wallets: WalletBalances,
        expense: ExpenseItem
    ): WalletBalances {
        if (!expense.deductedFromWallet || expense.amount <= 0.0) return wallets
        return when (expense.paymentMode) {
            PaymentMode.UPI -> wallets.copy(upiBalance = wallets.upiBalance - expense.amount)
            PaymentMode.CASH -> wallets.copy(cashBalance = wallets.cashBalance - expense.amount)
        }
    }

    fun revertExpenseFromWallets(
        wallets: WalletBalances,
        expense: ExpenseItem
    ): WalletBalances {
        if (!expense.deductedFromWallet || expense.amount <= 0.0) return wallets
        return when (expense.paymentMode) {
            PaymentMode.UPI -> wallets.copy(upiBalance = wallets.upiBalance + expense.amount)
            PaymentMode.CASH -> wallets.copy(cashBalance = wallets.cashBalance + expense.amount)
        }
    }

    fun topUpWallet(
        wallets: WalletBalances,
        mode: PaymentMode,
        amount: Double
    ): WalletBalances {
        if (amount <= 0.0 || amount.isNaN()) return wallets
        return when (mode) {
            PaymentMode.UPI -> wallets.copy(upiBalance = wallets.upiBalance + amount)
            PaymentMode.CASH -> wallets.copy(cashBalance = wallets.cashBalance + amount)
        }
    }

    fun applyAllowanceToWallets(
        wallets: WalletBalances,
        entry: AllowanceEntry
    ): WalletBalances {
        if (!entry.creditedToWallet || entry.amount <= 0.0 || entry.amount.isNaN()) return wallets
        return topUpWallet(wallets, entry.paymentMode, entry.amount)
    }

    fun revertAllowanceFromWallets(
        wallets: WalletBalances,
        entry: AllowanceEntry
    ): WalletBalances {
        if (!entry.creditedToWallet || entry.amount <= 0.0 || entry.amount.isNaN()) return wallets
        return when (entry.paymentMode) {
            PaymentMode.UPI -> wallets.copy(upiBalance = (wallets.upiBalance - entry.amount).coerceAtLeast(0.0))
            PaymentMode.CASH -> wallets.copy(cashBalance = (wallets.cashBalance - entry.amount).coerceAtLeast(0.0))
        }
    }

    /**
     * When [netBalance] > 0 (friend owed me), settling credits +[netBalance] into [walletMode].
     * When [netBalance] < 0 (I owed friend), settling deducts [netBalance] from [walletMode].
     */
    fun applySplitSettlementToWallets(
        wallets: WalletBalances,
        netBalance: Double,
        walletMode: PaymentMode?
    ): WalletBalances {
        if (walletMode == null || kotlin.math.abs(netBalance) < 0.005) return wallets
        return when (walletMode) {
            PaymentMode.UPI -> wallets.copy(upiBalance = wallets.upiBalance + netBalance)
            PaymentMode.CASH -> wallets.copy(cashBalance = wallets.cashBalance + netBalance)
        }
    }

    fun buildHomeMoneySnapshot(
        wallets: WalletBalances,
        splits: List<SplitItem>
    ): HomeMoneySnapshot {
        val openSplits = splits.filterNot { it.isSettled }
        val perFriend = openSplits
            .groupBy { it.friendName.trim().lowercase() }
            .values
            .map { group ->
                val displayName = group.map { it.friendName.trim() }
                    .firstOrNull { it.firstOrNull()?.isUpperCase() == true }
                    ?: group.first().friendName.trim()
                val net = group.sumOf { item ->
                    if (item.direction == SplitDirection.OWED_TO_ME) item.amount else -item.amount
                }
                HomeFriendPreview(displayName, net)
            }
        val collectFriends = perFriend
            .filter { it.netAmount > 0.005 }
            .sortedByDescending { it.netAmount }
        val payFriends = perFriend
            .filter { it.netAmount < -0.005 }
            .map { it.copy(netAmount = kotlin.math.abs(it.netAmount)) }
            .sortedByDescending { it.netAmount }
        return HomeMoneySnapshot(
            upiBalance = wallets.upiBalance,
            cashBalance = wallets.cashBalance,
            totalBalance = wallets.totalBalance,
            totalOwedToMe = collectFriends.sumOf { it.netAmount },
            totalIOwe = payFriends.sumOf { it.netAmount },
            topCollectFriends = collectFriends.take(2),
            topPayFriends = payFriends.take(2)
        )
    }
}
