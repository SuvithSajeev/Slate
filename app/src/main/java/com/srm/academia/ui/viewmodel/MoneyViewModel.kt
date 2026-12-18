/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.viewmodel

import android.app.Application
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.srm.academia.data.model.AllowanceEntry
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MoneyTab
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitEntryMode
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.data.repository.MoneyRepository
import com.srm.academia.domain.ActionDebounceGate
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.SlateVaultSanitizer
import com.srm.academia.notifications.FinancialAlarmScheduler
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class FriendSplitSummary(
    val normalizedKey: String,
    val displayName: String,
    val items: List<SplitItem>,
    val netBalance: Double
)

data class MoneyUiState(
    val activeTab: MoneyTab = MoneyTab.OVERVIEW,
    val expenses: List<ExpenseItem> = emptyList(),
    val splits: List<SplitItem> = emptyList(),
    val billReminders: List<BillReminderItem> = emptyList(),
    val allowances: List<AllowanceEntry> = emptyList(),
    val walletBalances: WalletBalances = WalletBalances(),
    val monthlyBudget: Double? = null,
    val selectedYearMonth: YearMonth = YearMonth.now(),
    val selectedModeFilter: PaymentMode? = null,
    val selectedCategoryFilter: ExpenseCategory? = null,
    val showExpenseSheet: Boolean = false,
    val editingExpense: ExpenseItem? = null,
    val showSplitSheet: Boolean = false,
    val editingSplit: SplitItem? = null,
    val prefilledSplitFriend: String? = null,
    val showBillReminderSheet: Boolean = false,
    val editingBillReminder: BillReminderItem? = null,
    val showWalletSheet: Boolean = false,
    val showBudgetDialog: Boolean = false,
    val showAllowanceDialog: Boolean = false,
    val confirmingDeleteExpense: ExpenseItem? = null,
    val confirmingSettleFriend: FriendSplitSummary? = null,
    val undoDeletedExpense: ExpenseItem? = null,
    val statusBanner: String? = null
) {
    val totalBalance: Double get() = walletBalances.totalBalance

    val hasOpenOverlay: Boolean
        get() = confirmingDeleteExpense != null ||
            confirmingSettleFriend != null ||
            showBudgetDialog ||
            showAllowanceDialog ||
            showWalletSheet ||
            showExpenseSheet ||
            showSplitSheet ||
            showBillReminderSheet
}

object MoneyFormatters {
    private val inrLocale = Locale("en", "IN")
    private val wholeFormatter = DecimalFormat("#,##,##0", DecimalFormatSymbols(inrLocale))
    private val decimalFormatter = DecimalFormat("#,##,##0.00", DecimalFormatSymbols(inrLocale))
    private val monthShortFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
    private val monthFullFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
    private val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)

    fun formatInr(amount: Double): String {
        val safe = abs(amount)
        val roundedTwo = kotlin.math.round(safe * 100.0) / 100.0
        val body = if (abs(roundedTwo - roundedTwo.toLong().toDouble()) < 0.005) {
            wholeFormatter.format(roundedTwo.toLong())
        } else {
            decimalFormatter.format(roundedTwo)
        }
        return if (amount < -0.005) "-₹$body" else "₹$body"
    }

    fun formatMonthShort(ym: YearMonth): String = ym.format(monthShortFormatter)

    fun formatMonthFull(ym: YearMonth): String = ym.format(monthFullFormatter)

    fun formatAllowanceDate(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(fullDateFormatter)

    fun formatDayGroupHeader(epochMs: Long, today: LocalDate = LocalDate.now()): String {
        val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date.format(dayMonthFormatter)
        }
    }

    fun formatRelativeDate(epochMs: Long, today: LocalDate = LocalDate.now()): String {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        val date = zdt.toLocalDate()
        return when (date) {
            today -> "Today • ${zdt.format(timeFormatter)}"
            today.minusDays(1) -> "Yesterday • ${zdt.format(timeFormatter)}"
            else -> date.format(dayMonthFormatter)
        }
    }

    fun categoryIcon(category: ExpenseCategory): ImageVector = when (category) {
        ExpenseCategory.FOOD_CANTEEN -> Icons.Rounded.Fastfood
        ExpenseCategory.SNACKS_CHAI -> Icons.Rounded.LocalCafe
        ExpenseCategory.TRAVEL_AUTO -> Icons.Rounded.DirectionsCar
        ExpenseCategory.ACADEMICS_PRINT -> Icons.AutoMirrored.Rounded.MenuBook
        ExpenseCategory.SHOPPING -> Icons.Rounded.ShoppingBag
        ExpenseCategory.ENTERTAINMENT -> Icons.Rounded.Movie
        ExpenseCategory.OTHER -> Icons.Rounded.Category
    }

    fun epochYearMonth(epochMs: Long): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate())
}

class MoneyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MoneyRepository.getInstance(application)
    private val debounceGate = ActionDebounceGate(windowMs = 400L)
    private val localState = MutableStateFlow(LocalMoneyState())

    private data class LocalMoneyState(
        val activeTab: MoneyTab = MoneyTab.OVERVIEW,
        val selectedYearMonth: YearMonth = YearMonth.now(),
        val selectedModeFilter: PaymentMode? = null,
        val selectedCategoryFilter: ExpenseCategory? = null,
        val showExpenseSheet: Boolean = false,
        val editingExpense: ExpenseItem? = null,
        val showSplitSheet: Boolean = false,
        val editingSplit: SplitItem? = null,
        val prefilledSplitFriend: String? = null,
        val showBillReminderSheet: Boolean = false,
        val editingBillReminder: BillReminderItem? = null,
        val showWalletSheet: Boolean = false,
        val showBudgetDialog: Boolean = false,
        val showAllowanceDialog: Boolean = false,
        val confirmingDeleteExpense: ExpenseItem? = null,
        val confirmingSettleFriend: FriendSplitSummary? = null,
        val undoDeletedExpense: ExpenseItem? = null,
        val statusBanner: String? = null
    )

    private data class LedgerBundle(
        val expenses: List<ExpenseItem>,
        val splits: List<SplitItem>,
        val billReminders: List<BillReminderItem>,
        val budget: Double?,
        val allowances: List<AllowanceEntry>
    )

    private val ledgerDataFlow = combine(
        repository.expensesFlow,
        repository.splitsFlow,
        repository.billRemindersFlow,
        repository.monthlyBudgetFlow,
        repository.allowancesFlow
    ) { expenses, splits, billReminders, budget, allowances ->
        LedgerBundle(expenses, splits, billReminders, budget, allowances)
    }

    val uiState: StateFlow<MoneyUiState> = combine(
        ledgerDataFlow,
        repository.walletBalancesFlow,
        localState
    ) { data, wallets, local ->
        MoneyUiState(
            activeTab = local.activeTab,
            expenses = data.expenses,
            splits = data.splits,
            billReminders = data.billReminders,
            allowances = data.allowances,
            walletBalances = wallets,
            monthlyBudget = data.budget,
            selectedYearMonth = local.selectedYearMonth,
            selectedModeFilter = local.selectedModeFilter,
            selectedCategoryFilter = local.selectedCategoryFilter,
            showExpenseSheet = local.showExpenseSheet,
            editingExpense = local.editingExpense,
            showSplitSheet = local.showSplitSheet,
            editingSplit = local.editingSplit,
            prefilledSplitFriend = local.prefilledSplitFriend,
            showBillReminderSheet = local.showBillReminderSheet,
            editingBillReminder = local.editingBillReminder,
            showWalletSheet = local.showWalletSheet,
            showBudgetDialog = local.showBudgetDialog,
            showAllowanceDialog = local.showAllowanceDialog,
            confirmingDeleteExpense = local.confirmingDeleteExpense,
            confirmingSettleFriend = local.confirmingSettleFriend,
            undoDeletedExpense = local.undoDeletedExpense,
            statusBanner = local.statusBanner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MoneyUiState(walletBalances = repository.walletBalancesFlow.value)
    )

    fun selectTab(tab: MoneyTab) {
        localState.update { it.copy(activeTab = tab) }
    }

    fun shiftMonth(deltaMonths: Long) {
        localState.update { it.copy(selectedYearMonth = it.selectedYearMonth.plusMonths(deltaMonths)) }
    }

    fun setModeFilter(mode: PaymentMode?) {
        localState.update { it.copy(selectedModeFilter = mode) }
    }

    fun setCategoryFilter(category: ExpenseCategory?) {
        localState.update {
            val next = if (it.selectedCategoryFilter == category) null else category
            it.copy(selectedCategoryFilter = next)
        }
    }

    fun openLogExpense(existing: ExpenseItem? = null) {
        localState.update {
            it.copy(
                showExpenseSheet = true,
                editingExpense = existing
            )
        }
    }

    fun dismissExpenseSheet() {
        localState.update { it.copy(showExpenseSheet = false, editingExpense = null) }
    }

    fun saveExpense(
        id: String?,
        rawTitle: String,
        amount: Double,
        category: ExpenseCategory,
        paymentMode: PaymentMode,
        deductFromWallet: Boolean = true,
        existingTimestamp: Long? = null
    ) {
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return
        val debounceKey = if (id == null) "save_new_expense_${rawTitle.trim()}_$safeAmount" else "save_expense_$id"
        if (!debounceGate.tryAcquire(debounceKey)) return
        val cleanTitle = SlateVaultSanitizer.sanitizeText(rawTitle, 160).ifBlank { category.displayName }
        val item = ExpenseItem(
            id = id ?: UUID.randomUUID().toString(),
            title = cleanTitle,
            amount = safeAmount,
            category = category,
            paymentMode = paymentMode,
            timestamp = existingTimestamp ?: System.currentTimeMillis(),
            deductedFromWallet = deductFromWallet
        )
        repository.upsertExpense(item)
        localState.update {
            it.copy(
                showExpenseSheet = false,
                editingExpense = null,
                undoDeletedExpense = null,
                statusBanner = if (id == null) {
                    "Logged ${MoneyFormatters.formatInr(safeAmount)} • ${category.displayName}"
                } else {
                    "Updated \"$cleanTitle\""
                }
            )
        }
    }

    fun requestDeleteExpense(item: ExpenseItem) {
        localState.update {
            it.copy(confirmingDeleteExpense = item, showExpenseSheet = false, editingExpense = null)
        }
    }

    fun cancelDeleteExpense() {
        localState.update { it.copy(confirmingDeleteExpense = null) }
    }

    fun confirmDeleteExpense(item: ExpenseItem) {
        val removed = repository.deleteExpense(item.id)
        localState.update {
            it.copy(
                confirmingDeleteExpense = null,
                showExpenseSheet = false,
                editingExpense = null,
                undoDeletedExpense = removed,
                statusBanner = if (removed != null) "Deleted \"${removed.title}\"" else null
            )
        }
    }

    fun deleteExpenseDirectWithUndo(item: ExpenseItem) {
        val removed = repository.deleteExpense(item.id) ?: return
        localState.update {
            it.copy(
                showExpenseSheet = false,
                editingExpense = null,
                undoDeletedExpense = removed,
                statusBanner = "Deleted \"${removed.title}\""
            )
        }
    }

    fun undoLastDeletedExpense() {
        val toRestore = localState.value.undoDeletedExpense ?: return
        repository.restoreExpense(toRestore)
        localState.update {
            it.copy(
                undoDeletedExpense = null,
                statusBanner = "Restored \"${toRestore.title}\""
            )
        }
    }

    fun openAddSplit(existing: SplitItem? = null, prefillFriend: String? = null) {
        localState.update {
            it.copy(
                showSplitSheet = true,
                editingSplit = existing,
                prefilledSplitFriend = prefillFriend?.trim()?.takeIf { name -> name.isNotBlank() }
            )
        }
    }

    fun dismissSplitSheet() {
        localState.update {
            it.copy(showSplitSheet = false, editingSplit = null, prefilledSplitFriend = null)
        }
    }

    fun saveSplit(
        id: String?,
        rawFriendName: String,
        rawDescription: String,
        enteredAmount: Double,
        entryMode: SplitEntryMode,
        alsoLogMyHalfAsExpense: Boolean,
        expensePaymentMode: PaymentMode,
        existingCreatedAt: Long? = null,
        existingSettled: Boolean = false,
        existingSettledAt: Long? = null,
        dueDateMillis: Long? = null,
        reminderEnabled: Boolean = false,
        reminderTimeMinutes: Int? = null,
        reminderCadenceOverride: ReminderCadenceConfig? = null
    ) {
        val friend = rawFriendName.trim()
        if (friend.isBlank() || enteredAmount <= 0.0 || enteredAmount.isNaN()) return

        val (splitAmount, direction) = when (entryMode) {
            SplitEntryMode.THEY_OWE_ME -> enteredAmount to SplitDirection.OWED_TO_ME
            SplitEntryMode.I_OWE_THEM -> enteredAmount to SplitDirection.I_OWE
            SplitEntryMode.SPLIT_FIFTY_FIFTY -> (enteredAmount / 2.0) to SplitDirection.OWED_TO_ME
        }

        val now = System.currentTimeMillis()
        val desc = rawDescription.trim().ifBlank {
            if (entryMode == SplitEntryMode.SPLIT_FIFTY_FIFTY) "50/50 Split" else "Shared expense"
        }

        val item = SplitItem(
            id = id ?: UUID.randomUUID().toString(),
            friendName = friend,
            description = desc,
            amount = splitAmount,
            direction = direction,
            isSettled = existingSettled,
            createdAt = existingCreatedAt ?: now,
            settledAt = existingSettledAt,
            dueDateMillis = dueDateMillis,
            reminderEnabled = dueDateMillis != null && reminderEnabled,
            reminderTimeMinutes = if (dueDateMillis != null && reminderEnabled) (reminderTimeMinutes ?: (9 * 60)) else null,
            reminderCadenceOverride = if (dueDateMillis != null && reminderEnabled) reminderCadenceOverride else null
        )
        repository.upsertSplit(item)
        FinancialAlarmScheduler.rescheduleAll(getApplication())

        if (id == null && entryMode == SplitEntryMode.SPLIT_FIFTY_FIFTY && alsoLogMyHalfAsExpense) {
            repository.upsertExpense(
                ExpenseItem(
                    id = UUID.randomUUID().toString(),
                    title = "$desc (with $friend)",
                    amount = splitAmount,
                    category = ExpenseCategory.FOOD_CANTEEN,
                    paymentMode = expensePaymentMode,
                    timestamp = now
                )
            )
        }

        localState.update {
            it.copy(
                showSplitSheet = false,
                editingSplit = null,
                prefilledSplitFriend = null,
                statusBanner = if (id == null) {
                    "Saved ${MoneyFormatters.formatInr(splitAmount)} split with $friend"
                } else {
                    "Updated split with $friend"
                }
            )
        }
    }

    fun deleteSplit(id: String) {
        val removed = repository.deleteSplit(id)
        FinancialAlarmScheduler.rescheduleAll(getApplication())
        localState.update {
            it.copy(
                showSplitSheet = false,
                editingSplit = null,
                statusBanner = if (removed != null) "Removed split with ${removed.friendName}" else null
            )
        }
    }

    fun openBillReminderSheet(existing: BillReminderItem? = null) {
        localState.update {
            it.copy(showBillReminderSheet = true, editingBillReminder = existing)
        }
    }

    fun dismissBillReminderSheet() {
        localState.update {
            it.copy(showBillReminderSheet = false, editingBillReminder = null)
        }
    }

    fun saveBillReminder(
        id: String?,
        rawTitle: String,
        amount: Double,
        type: FinancialReminderType,
        dueDateMillis: Long,
        reminderTimeMinutes: Int,
        recurrence: BillRecurrence,
        linkedFriendName: String? = null,
        reminderCadenceOverride: ReminderCadenceConfig? = null
    ) {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.isBlank() || amount <= 0.0 || amount.isNaN()) return
        val item = BillReminderItem(
            id = id ?: UUID.randomUUID().toString(),
            title = cleanTitle,
            amount = amount,
            type = type,
            dueDateMillis = dueDateMillis,
            reminderTimeMinutes = reminderTimeMinutes,
            recurrence = recurrence,
            isPaidOrCompleted = false,
            linkedFriendName = linkedFriendName?.trim()?.takeIf { it.isNotBlank() },
            reminderCadenceOverride = reminderCadenceOverride
        )
        repository.upsertBillReminder(item)
        FinancialAlarmScheduler.rescheduleAll(getApplication())
        localState.update {
            it.copy(
                showBillReminderSheet = false,
                editingBillReminder = null,
                statusBanner = "Scheduled reminder: $cleanTitle"
            )
        }
    }

    fun deleteBillReminder(id: String) {
        val removed = repository.deleteBillReminder(id)
        FinancialAlarmScheduler.rescheduleAll(getApplication())
        localState.update {
            it.copy(
                showBillReminderSheet = false,
                editingBillReminder = null,
                statusBanner = if (removed != null) "Removed reminder \"${removed.title}\"" else null
            )
        }
    }

    fun markBillReminderPaid(id: String) {
        val result = repository.markBillReminderPaid(id) ?: return
        FinancialAlarmScheduler.rescheduleAll(getApplication())
        val (_, expense) = result
        localState.update {
            it.copy(
                statusBanner = if (expense != null) {
                    "Marked paid & logged ${MoneyFormatters.formatInr(expense.amount)}"
                } else {
                    "Reminder completed"
                }
            )
        }
    }

    fun requestSettleFriend(summary: FriendSplitSummary) {
        localState.update { it.copy(confirmingSettleFriend = summary) }
    }

    fun cancelSettleFriend() {
        localState.update { it.copy(confirmingSettleFriend = null) }
    }

    fun confirmSettleFriend(summary: FriendSplitSummary, walletMode: PaymentMode? = null) {
        if (!debounceGate.tryAcquire("settle_${summary.normalizedKey}")) return
        val count = repository.settleFriendSplits(summary.normalizedKey, adjustWalletMode = walletMode)
        FinancialAlarmScheduler.rescheduleAll(getApplication())
        localState.update {
            it.copy(
                confirmingSettleFriend = null,
                statusBanner = if (count > 0) {
                    if (walletMode != null) "Settled with ${summary.displayName} (${walletMode.displayName} updated)"
                    else "Settled up with ${summary.displayName}"
                } else null
            )
        }
    }

    fun openWalletSheet() {
        localState.update { it.copy(showWalletSheet = true) }
    }

    fun dismissWalletSheet() {
        localState.update { it.copy(showWalletSheet = false) }
    }

    fun saveWalletBalances(upiBalance: Double, cashBalance: Double) {
        repository.setWalletBalances(upiBalance.coerceAtLeast(0.0), cashBalance.coerceAtLeast(0.0))
        localState.update {
            it.copy(
                showWalletSheet = false,
                statusBanner = "Updated UPI & Cash wallets"
            )
        }
    }

    fun topUpWallet(mode: PaymentMode, amount: Double) {
        if (amount <= 0.0 || amount.isNaN()) return
        repository.topUpWallet(mode, amount)
        localState.update {
            it.copy(
                showWalletSheet = false,
                statusBanner = "Added ${MoneyFormatters.formatInr(amount)} to ${mode.displayName}"
            )
        }
    }

    fun openBudgetDialog() {
        localState.update { it.copy(showBudgetDialog = true) }
    }

    fun dismissBudgetDialog() {
        localState.update { it.copy(showBudgetDialog = false) }
    }

    fun saveMonthlyBudget(budget: Double?) {
        repository.setMonthlyBudget(budget)
        localState.update {
            it.copy(
                showBudgetDialog = false,
                statusBanner = if (budget != null && budget > 0.0) {
                    "Monthly budget set to ${MoneyFormatters.formatInr(budget)}"
                } else {
                    "Monthly budget cleared"
                }
            )
        }
    }

    fun openAllowanceDialog() {
        localState.update { it.copy(showAllowanceDialog = true) }
    }

    fun dismissAllowanceDialog() {
        localState.update { it.copy(showAllowanceDialog = false) }
    }

    fun addAllowance(
        amount: Double,
        dateSentMillis: Long,
        paymentMode: PaymentMode,
        note: String
    ) {
        if (amount <= 0.0 || amount.isNaN()) return
        if (!debounceGate.tryAcquire("add_allowance_${dateSentMillis}_$amount")) return
        val entry = AllowanceEntry(
            id = UUID.randomUUID().toString(),
            amount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return,
            dateSentMillis = dateSentMillis,
            paymentMode = paymentMode,
            note = SlateVaultSanitizer.sanitizeText(note, 160).ifBlank { "Monthly Allowance" },
            creditedToWallet = true,
            createdAt = System.currentTimeMillis()
        )
        repository.addAllowance(entry)
        localState.update {
            it.copy(
                showAllowanceDialog = false,
                statusBanner = "Added ${MoneyFormatters.formatInr(entry.amount)} allowance to ${paymentMode.displayName}"
            )
        }
    }

    fun deleteAllowance(id: String) {
        val removed = repository.deleteAllowance(id) ?: return
        localState.update {
            it.copy(
                statusBanner = "Removed ${MoneyFormatters.formatInr(removed.amount)} allowance"
            )
        }
    }

    fun clearBanner() {
        localState.update { it.copy(statusBanner = null, undoDeletedExpense = null) }
    }

    fun resetMoneyData() {
        repository.resetAllData()
        localState.update {
            LocalMoneyState(statusBanner = "Reset all Money data")
        }
    }

    /**
     * Dismisses open Money dialogs/sheets first, then returns from Ledger/Splits to Money Overview.
     */
    fun dismissOverlayOrStepBack(): Boolean {
        var handled = false
        localState.update { state ->
            when {
                state.confirmingDeleteExpense != null -> {
                    handled = true
                    state.copy(confirmingDeleteExpense = null)
                }
                state.confirmingSettleFriend != null -> {
                    handled = true
                    state.copy(confirmingSettleFriend = null)
                }
                state.showBudgetDialog -> {
                    handled = true
                    state.copy(showBudgetDialog = false)
                }
                state.showAllowanceDialog -> {
                    handled = true
                    state.copy(showAllowanceDialog = false)
                }
                state.showWalletSheet -> {
                    handled = true
                    state.copy(showWalletSheet = false)
                }
                state.showExpenseSheet -> {
                    handled = true
                    state.copy(showExpenseSheet = false, editingExpense = null)
                }
                state.showSplitSheet -> {
                    handled = true
                    state.copy(showSplitSheet = false, editingSplit = null, prefilledSplitFriend = null)
                }
                state.showBillReminderSheet -> {
                    handled = true
                    state.copy(showBillReminderSheet = false, editingBillReminder = null)
                }
                state.activeTab != MoneyTab.OVERVIEW -> {
                    handled = true
                    state.copy(activeTab = MoneyTab.OVERVIEW)
                }
                else -> state
            }
        }
        return handled
    }

    fun dismissActiveOverlayOnly(): Boolean {
        var handled = false
        localState.update { state ->
            when {
                state.confirmingDeleteExpense != null -> {
                    handled = true
                    state.copy(confirmingDeleteExpense = null)
                }
                state.confirmingSettleFriend != null -> {
                    handled = true
                    state.copy(confirmingSettleFriend = null)
                }
                state.showBudgetDialog -> {
                    handled = true
                    state.copy(showBudgetDialog = false)
                }
                state.showAllowanceDialog -> {
                    handled = true
                    state.copy(showAllowanceDialog = false)
                }
                state.showWalletSheet -> {
                    handled = true
                    state.copy(showWalletSheet = false)
                }
                state.showExpenseSheet -> {
                    handled = true
                    state.copy(showExpenseSheet = false, editingExpense = null)
                }
                state.showSplitSheet -> {
                    handled = true
                    state.copy(showSplitSheet = false, editingSplit = null, prefilledSplitFriend = null)
                }
                state.showBillReminderSheet -> {
                    handled = true
                    state.copy(showBillReminderSheet = false, editingBillReminder = null)
                }
                else -> state
            }
        }
        return handled
    }
}
