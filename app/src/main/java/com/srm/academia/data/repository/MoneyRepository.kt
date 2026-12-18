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
import com.srm.academia.data.model.AllowanceEntry
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.domain.SlateVaultSanitizer
import com.srm.academia.widgets.SlateWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Singleton offline Money, Splits & Financial Reminders persistence backed by SharedPreferences + org.json.
 * Starts completely empty with zero dummy data.
 */
class MoneyRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val atomicStore = SlateVaultStorage.atomicStore(appContext)
    private val initialPayload = atomicStore
        .readValidated(SlateVaultStorage.STORE_MONEY, SlateVaultCodec::isValidJsonElement)
        ?.let(SlateVaultCodec::parseMoneyStoreJson)

    private val _expensesFlow = MutableStateFlow(loadExpenses())
    val expensesFlow: StateFlow<List<ExpenseItem>> = _expensesFlow.asStateFlow()

    private val _splitsFlow = MutableStateFlow(loadSplits())
    val splitsFlow: StateFlow<List<SplitItem>> = _splitsFlow.asStateFlow()

    private val _monthlyBudgetFlow = MutableStateFlow(loadMonthlyBudget())
    val monthlyBudgetFlow: StateFlow<Double?> = _monthlyBudgetFlow.asStateFlow()

    private val _billRemindersFlow = MutableStateFlow(loadBillReminders())
    val billRemindersFlow: StateFlow<List<BillReminderItem>> = _billRemindersFlow.asStateFlow()

    private val _walletBalancesFlow = MutableStateFlow(loadWalletBalances())
    val walletBalancesFlow: StateFlow<WalletBalances> = _walletBalancesFlow.asStateFlow()

    private val _allowancesFlow = MutableStateFlow(loadAllowances())
    val allowancesFlow: StateFlow<List<AllowanceEntry>> = _allowancesFlow.asStateFlow()

    fun setWalletBalances(upiBalance: Double, cashBalance: Double) {
        val next = WalletBalances(
            upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(upiBalance),
            cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(cashBalance)
        )
        _walletBalancesFlow.value = next
        saveWalletBalances(next)
        SlateWidgetUpdater.updateAll(appContext)
    }

    fun topUpWallet(mode: PaymentMode, amount: Double) {
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return
        val next = MoneyEngine.topUpWallet(_walletBalancesFlow.value, mode, safeAmount)
        _walletBalancesFlow.value = next
        saveWalletBalances(next)
        SlateWidgetUpdater.updateAll(appContext)
    }

    @Synchronized
    fun addAllowance(entry: AllowanceEntry) {
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(entry.amount) ?: return
        val cleanEntry = entry.copy(
            amount = safeAmount,
            note = SlateVaultSanitizer.sanitizeText(entry.note, 160).ifBlank { "Monthly Allowance" }
        )
        val nextWallets = MoneyEngine.applyAllowanceToWallets(_walletBalancesFlow.value, cleanEntry)
        if (nextWallets != _walletBalancesFlow.value) {
            _walletBalancesFlow.value = nextWallets
            saveWalletBalances(nextWallets)
        }
        val updated = (_allowancesFlow.value.filterNot { it.id == cleanEntry.id } + cleanEntry)
            .sortedWith(compareByDescending<AllowanceEntry> { it.dateSentMillis }.thenByDescending { it.createdAt })
        _allowancesFlow.value = updated
        saveAllowances(updated)
        SlateWidgetUpdater.updateAll(appContext)
    }

    @Synchronized
    fun deleteAllowance(id: String): AllowanceEntry? {
        val target = _allowancesFlow.value.firstOrNull { it.id == id } ?: return null
        val nextWallets = MoneyEngine.revertAllowanceFromWallets(_walletBalancesFlow.value, target)
        if (nextWallets != _walletBalancesFlow.value) {
            _walletBalancesFlow.value = nextWallets
            saveWalletBalances(nextWallets)
        }
        val updated = _allowancesFlow.value.filterNot { it.id == id }
        _allowancesFlow.value = updated
        saveAllowances(updated)
        SlateWidgetUpdater.updateAll(appContext)
        return target
    }

    @Synchronized
    fun upsertExpense(item: ExpenseItem) {
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(item.amount) ?: return
        val cleanItem = item.copy(
            title = SlateVaultSanitizer.sanitizeText(item.title, 256).ifBlank { item.category.displayName },
            amount = safeAmount
        )
        val previous = _expensesFlow.value.firstOrNull { it.id == cleanItem.id }
        var nextWallets = _walletBalancesFlow.value
        if (previous != null) {
            nextWallets = MoneyEngine.revertExpenseFromWallets(nextWallets, previous)
        }
        nextWallets = MoneyEngine.applyExpenseToWallets(nextWallets, cleanItem)
        if (nextWallets != _walletBalancesFlow.value) {
            _walletBalancesFlow.value = nextWallets
            saveWalletBalances(nextWallets)
        }

        val updated = (_expensesFlow.value.filterNot { it.id == cleanItem.id } + cleanItem)
            .sortedByDescending { it.timestamp }
        _expensesFlow.value = updated
        saveExpenses(updated)
        SlateWidgetUpdater.updateAll(appContext)
    }

    fun deleteExpense(id: String): ExpenseItem? {
        val target = _expensesFlow.value.firstOrNull { it.id == id } ?: return null
        val nextWallets = MoneyEngine.revertExpenseFromWallets(_walletBalancesFlow.value, target)
        if (nextWallets != _walletBalancesFlow.value) {
            _walletBalancesFlow.value = nextWallets
            saveWalletBalances(nextWallets)
        }
        val updated = _expensesFlow.value.filterNot { it.id == id }
        _expensesFlow.value = updated
        saveExpenses(updated)
        SlateWidgetUpdater.updateAll(appContext)
        return target
    }

    fun restoreExpense(item: ExpenseItem) {
        upsertExpense(item)
    }

    fun upsertSplit(item: SplitItem) {
        val updated = (_splitsFlow.value.filterNot { it.id == item.id } + item)
            .sortedByDescending { it.createdAt }
        _splitsFlow.value = updated
        saveSplits(updated)
        SlateWidgetUpdater.updateAll(appContext)
    }

    fun deleteSplit(id: String): SplitItem? {
        val target = _splitsFlow.value.firstOrNull { it.id == id } ?: return null
        val updated = _splitsFlow.value.filterNot { it.id == id }
        _splitsFlow.value = updated
        saveSplits(updated)
        SlateWidgetUpdater.updateAll(appContext)
        return target
    }

    @Synchronized
    fun settleFriendSplits(
        normalizedFriendName: String,
        settledAtMs: Long = System.currentTimeMillis(),
        adjustWalletMode: PaymentMode? = null
    ): Int {
        var settledCount = 0
        var netSettled = 0.0
        val updated = _splitsFlow.value.map { split ->
            if (!split.isSettled && split.friendName.trim().lowercase() == normalizedFriendName) {
                settledCount++
                netSettled += if (split.direction == SplitDirection.OWED_TO_ME) split.amount else -split.amount
                split.copy(isSettled = true, settledAt = settledAtMs)
            } else {
                split
            }
        }
        if (settledCount > 0) {
            val nextWallets = MoneyEngine.applySplitSettlementToWallets(_walletBalancesFlow.value, netSettled, adjustWalletMode)
            if (nextWallets != _walletBalancesFlow.value) {
                _walletBalancesFlow.value = nextWallets
                saveWalletBalances(nextWallets)
            }
            _splitsFlow.value = updated
            saveSplits(updated)
            SlateWidgetUpdater.updateAll(appContext)
        }
        return settledCount
    }

    fun setMonthlyBudget(budget: Double?) {
        val clean = budget?.takeIf { it > 0.0 }
        _monthlyBudgetFlow.value = clean
        if (clean == null) {
            prefs.edit().remove(KEY_MONTHLY_BUDGET).commit()
        } else {
            prefs.edit().putString(KEY_MONTHLY_BUDGET, clean.toString()).commit()
        }
        persistAtomicSnapshot(budgetOverride = clean)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    fun upsertBillReminder(item: BillReminderItem) {
        val updated = (_billRemindersFlow.value.filterNot { it.id == item.id } + item)
            .sortedBy { it.dueDateMillis }
        _billRemindersFlow.value = updated
        saveBillReminders(updated)
    }

    fun deleteBillReminder(id: String): BillReminderItem? {
        val target = _billRemindersFlow.value.firstOrNull { it.id == id } ?: return null
        val updated = _billRemindersFlow.value.filterNot { it.id == id }
        _billRemindersFlow.value = updated
        saveBillReminders(updated)
        return target
    }

    fun markBillReminderPaid(
        id: String,
        paymentMode: PaymentMode = PaymentMode.UPI
    ): Pair<BillReminderItem, ExpenseItem?>? {
        val target = _billRemindersFlow.value.firstOrNull { it.id == id } ?: return null
        val (updatedReminder, loggedExpense) = MoneyEngine.markReminderPaidAndBuildExpense(
            reminder = target,
            paymentMode = paymentMode
        )
        upsertBillReminder(updatedReminder)
        if (loggedExpense != null) {
            upsertExpense(loggedExpense)
        }
        return updatedReminder to loggedExpense
    }

    private fun loadExpenses(): List<ExpenseItem> {
        val fromVault = initialPayload?.expenses
            ?.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            ?.sortedByDescending { it.timestamp }
        if (fromVault != null && fromVault.isNotEmpty()) return fromVault

        val raw = prefs.getString(KEY_EXPENSES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val amount = obj.optDouble("amount", -1.0)
                if (amount.isNaN() || amount <= 0.0) return@mapNotNull null
                val category = runCatching {
                    ExpenseCategory.valueOf(obj.optString("category", ExpenseCategory.OTHER.name))
                }.getOrDefault(ExpenseCategory.OTHER)
                val mode = runCatching {
                    PaymentMode.valueOf(obj.optString("paymentMode", PaymentMode.UPI.name))
                }.getOrDefault(PaymentMode.UPI)
                ExpenseItem(
                    id = id,
                    title = obj.optString("title", category.displayName),
                    amount = amount,
                    category = category,
                    paymentMode = mode,
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    deductedFromWallet = obj.optBoolean("deductedFromWallet", false)
                )
            }.sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    private fun saveExpenses(items: List<ExpenseItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("amount", item.amount)
                    put("category", item.category.name)
                    put("paymentMode", item.paymentMode.name)
                    put("timestamp", item.timestamp)
                    put("deductedFromWallet", item.deductedFromWallet)
                }
            )
        }
        prefs.edit().putString(KEY_EXPENSES, arr.toString()).commit()
        persistAtomicSnapshot(expensesOverride = items)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun loadSplits(): List<SplitItem> {
        val fromVault = initialPayload?.splits
            ?.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            ?.sortedByDescending { it.createdAt }
        if (fromVault != null && fromVault.isNotEmpty()) return fromVault

        val raw = prefs.getString(KEY_SPLITS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val friend = obj.optString("friendName").trim()
                if (friend.isBlank()) return@mapNotNull null
                val amount = obj.optDouble("amount", -1.0)
                if (amount.isNaN() || amount <= 0.0) return@mapNotNull null
                val dir = runCatching {
                    SplitDirection.valueOf(obj.optString("direction", SplitDirection.OWED_TO_ME.name))
                }.getOrDefault(SplitDirection.OWED_TO_ME)
                val settledAt = if (obj.has("settledAt") && !obj.isNull("settledAt")) {
                    obj.optLong("settledAt")
                } else {
                    null
                }
                val dueDateMillis = if (obj.has("dueDateMillis") && !obj.isNull("dueDateMillis")) {
                    obj.optLong("dueDateMillis")
                } else {
                    null
                }
                val reminderTimeMinutes = if (obj.has("reminderTimeMinutes") && !obj.isNull("reminderTimeMinutes")) {
                    obj.optInt("reminderTimeMinutes")
                } else {
                    null
                }
                SplitItem(
                    id = id,
                    friendName = friend,
                    description = obj.optString("description", ""),
                    amount = amount,
                    direction = dir,
                    isSettled = obj.optBoolean("isSettled", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    settledAt = settledAt,
                    dueDateMillis = dueDateMillis,
                    reminderEnabled = obj.optBoolean("reminderEnabled", false),
                    reminderTimeMinutes = reminderTimeMinutes,
                    reminderCadenceOverride = obj.optString("reminderCadenceOverrideJson", "")
                        .takeIf { it.isNotBlank() }
                        ?.let { SlateVaultCodec.decodeReminderCadence(it) }
                )
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    private fun saveSplits(items: List<SplitItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("friendName", item.friendName)
                    put("description", item.description)
                    put("amount", item.amount)
                    put("direction", item.direction.name)
                    put("isSettled", item.isSettled)
                    put("createdAt", item.createdAt)
                    if (item.settledAt != null) put("settledAt", item.settledAt) else put("settledAt", JSONObject.NULL)
                    if (item.dueDateMillis != null) put("dueDateMillis", item.dueDateMillis) else put("dueDateMillis", JSONObject.NULL)
                    put("reminderEnabled", item.reminderEnabled)
                    if (item.reminderTimeMinutes != null) put("reminderTimeMinutes", item.reminderTimeMinutes) else put("reminderTimeMinutes", JSONObject.NULL)
                    put(
                        "reminderCadenceOverrideJson",
                        item.reminderCadenceOverride?.let { SlateVaultCodec.encodeReminderCadence(it) } ?: JSONObject.NULL
                    )
                }
            )
        }
        prefs.edit().putString(KEY_SPLITS, arr.toString()).commit()
        persistAtomicSnapshot(splitsOverride = items)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun loadBillReminders(): List<BillReminderItem> {
        val fromVault = initialPayload?.billReminders
            ?.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            ?.sortedBy { it.dueDateMillis }
        if (fromVault != null && fromVault.isNotEmpty()) return fromVault

        val raw = prefs.getString(KEY_BILL_REMINDERS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val amount = obj.optDouble("amount", -1.0)
                if (amount.isNaN() || amount <= 0.0) return@mapNotNull null
                val type = runCatching {
                    FinancialReminderType.valueOf(obj.optString("type", FinancialReminderType.PAY_BILL.name))
                }.getOrDefault(FinancialReminderType.PAY_BILL)
                val recurrence = runCatching {
                    BillRecurrence.valueOf(obj.optString("recurrence", BillRecurrence.NONE.name))
                }.getOrDefault(BillRecurrence.NONE)
                val friend = if (obj.has("linkedFriendName") && !obj.isNull("linkedFriendName")) {
                    obj.optString("linkedFriendName").takeIf { it.isNotBlank() }
                } else {
                    null
                }
                BillReminderItem(
                    id = id,
                    title = title,
                    amount = amount,
                    type = type,
                    dueDateMillis = obj.optLong("dueDateMillis", System.currentTimeMillis()),
                    reminderTimeMinutes = obj.optInt("reminderTimeMinutes", 9 * 60),
                    recurrence = recurrence,
                    isPaidOrCompleted = obj.optBoolean("isPaidOrCompleted", false),
                    linkedFriendName = friend,
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    reminderCadenceOverride = obj.optString("reminderCadenceOverrideJson", "")
                        .takeIf { it.isNotBlank() }
                        ?.let { SlateVaultCodec.decodeReminderCadence(it) }
                )
            }.sortedBy { it.dueDateMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveBillReminders(items: List<BillReminderItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("amount", item.amount)
                    put("type", item.type.name)
                    put("dueDateMillis", item.dueDateMillis)
                    put("reminderTimeMinutes", item.reminderTimeMinutes)
                    put("recurrence", item.recurrence.name)
                    put("isPaidOrCompleted", item.isPaidOrCompleted)
                    if (item.linkedFriendName != null) put("linkedFriendName", item.linkedFriendName) else put("linkedFriendName", JSONObject.NULL)
                    put("createdAt", item.createdAt)
                    put(
                        "reminderCadenceOverrideJson",
                        item.reminderCadenceOverride?.let { SlateVaultCodec.encodeReminderCadence(it) } ?: JSONObject.NULL
                    )
                }
            )
        }
        prefs.edit().putString(KEY_BILL_REMINDERS, arr.toString()).commit()
        persistAtomicSnapshot(remindersOverride = items)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun loadMonthlyBudget(): Double? {
        val fromVault = initialPayload?.monthlyBudget?.takeIf { it > 0.0 }
        if (fromVault != null) return fromVault
        val raw = prefs.getString(KEY_MONTHLY_BUDGET, null) ?: return null
        return raw.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    private fun loadWalletBalances(): WalletBalances {
        if (initialPayload != null) {
            return WalletBalances(
                upiBalance = initialPayload.upiBalance,
                cashBalance = initialPayload.cashBalance
            )
        }
        val raw = prefs.getString(KEY_WALLET_BALANCES, null).orEmpty()
        if (raw.isBlank()) return WalletBalances()
        return runCatching {
            val obj = JSONObject(raw)
            val upi = if (obj.has("upi")) obj.optDouble("upi", 0.0) else obj.optDouble("upiBalance", 0.0)
            val cash = if (obj.has("cash")) obj.optDouble("cash", 0.0) else obj.optDouble("cashBalance", 0.0)
            WalletBalances(
                upiBalance = if (upi.isNaN()) 0.0 else upi,
                cashBalance = if (cash.isNaN()) 0.0 else cash
            )
        }.getOrDefault(WalletBalances())
    }

    private fun saveWalletBalances(wallets: WalletBalances) {
        val obj = JSONObject().apply {
            put("upi", wallets.upiBalance)
            put("cash", wallets.cashBalance)
        }
        prefs.edit().putString(KEY_WALLET_BALANCES, obj.toString()).commit()
        persistAtomicSnapshot(walletsOverride = wallets)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun loadAllowances(): List<AllowanceEntry> {
        val fromVault = initialPayload?.allowances
            ?.mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            ?.sortedWith(compareByDescending<AllowanceEntry> { it.dateSentMillis }.thenByDescending { it.createdAt })
        if (fromVault != null && fromVault.isNotEmpty()) return fromVault

        val raw = prefs.getString(KEY_ALLOWANCES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val amount = obj.optDouble("amount", -1.0)
                if (amount.isNaN() || amount <= 0.0) return@mapNotNull null
                val mode = runCatching {
                    PaymentMode.valueOf(obj.optString("paymentMode", PaymentMode.UPI.name))
                }.getOrDefault(PaymentMode.UPI)
                AllowanceEntry(
                    id = id,
                    amount = amount,
                    dateSentMillis = obj.optLong("dateSentMillis", System.currentTimeMillis()),
                    paymentMode = mode,
                    note = obj.optString("note", "Monthly Allowance").ifBlank { "Monthly Allowance" },
                    creditedToWallet = obj.optBoolean("creditedToWallet", true),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            }.sortedWith(compareByDescending<AllowanceEntry> { it.dateSentMillis }.thenByDescending { it.createdAt })
        }.getOrDefault(emptyList())
    }

    private fun saveAllowances(items: List<AllowanceEntry>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("amount", item.amount)
                    put("dateSentMillis", item.dateSentMillis)
                    put("paymentMode", item.paymentMode.name)
                    put("note", item.note)
                    put("creditedToWallet", item.creditedToWallet)
                    put("createdAt", item.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_ALLOWANCES, arr.toString()).commit()
        persistAtomicSnapshot(allowancesOverride = items)
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
    }

    private fun persistAtomicSnapshot(
        expensesOverride: List<ExpenseItem> = _expensesFlow.value,
        splitsOverride: List<SplitItem> = _splitsFlow.value,
        remindersOverride: List<BillReminderItem> = _billRemindersFlow.value,
        walletsOverride: WalletBalances = _walletBalancesFlow.value,
        budgetOverride: Double? = _monthlyBudgetFlow.value,
        allowancesOverride: List<AllowanceEntry> = _allowancesFlow.value
    ) {
        val json = SlateVaultCodec.toMoneyStoreJson(
            expenses = expensesOverride,
            splits = splitsOverride,
            billReminders = remindersOverride,
            wallets = walletsOverride,
            monthlyBudget = budgetOverride,
            allowances = allowancesOverride
        )
        atomicStore.writeAtomic(SlateVaultStorage.STORE_MONEY, json)
    }

    fun restoreFromVaultPayload(payload: SlateUnifiedVaultPayload) {
        val expenses = payload.expenses
            .mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            .sortedByDescending { it.timestamp }
        val splits = payload.splits
            .mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            .sortedByDescending { it.createdAt }
        val reminders = payload.billReminders
            .mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            .sortedBy { it.dueDateMillis }
        val wallets = WalletBalances(
            upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(payload.upiBalance),
            cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(payload.cashBalance)
        )
        val budget = payload.monthlyBudget?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) }
        val allowances = payload.allowances
            .mapNotNull { with(SlateVaultCodec) { it.toDomain() } }
            .sortedWith(compareByDescending<AllowanceEntry> { it.dateSentMillis }.thenByDescending { it.createdAt })

        val expArr = JSONArray()
        expenses.forEach { item ->
            expArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("amount", item.amount)
                    put("category", item.category.name)
                    put("paymentMode", item.paymentMode.name)
                    put("timestamp", item.timestamp)
                    put("deductedFromWallet", item.deductedFromWallet)
                }
            )
        }
        val splitsArr = JSONArray()
        splits.forEach { item ->
            splitsArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("friendName", item.friendName)
                    put("description", item.description)
                    put("amount", item.amount)
                    put("direction", item.direction.name)
                    put("isSettled", item.isSettled)
                    put("createdAt", item.createdAt)
                    if (item.settledAt != null) put("settledAt", item.settledAt) else put("settledAt", JSONObject.NULL)
                    if (item.dueDateMillis != null) put("dueDateMillis", item.dueDateMillis) else put("dueDateMillis", JSONObject.NULL)
                    put("reminderEnabled", item.reminderEnabled)
                    if (item.reminderTimeMinutes != null) put("reminderTimeMinutes", item.reminderTimeMinutes) else put("reminderTimeMinutes", JSONObject.NULL)
                    put(
                        "reminderCadenceOverrideJson",
                        item.reminderCadenceOverride?.let { SlateVaultCodec.encodeReminderCadence(it) } ?: JSONObject.NULL
                    )
                }
            )
        }
        val remArr = JSONArray()
        reminders.forEach { item ->
            remArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("amount", item.amount)
                    put("type", item.type.name)
                    put("dueDateMillis", item.dueDateMillis)
                    put("reminderTimeMinutes", item.reminderTimeMinutes)
                    put("recurrence", item.recurrence.name)
                    put("isPaidOrCompleted", item.isPaidOrCompleted)
                    if (item.linkedFriendName != null) put("linkedFriendName", item.linkedFriendName) else put("linkedFriendName", JSONObject.NULL)
                    put("createdAt", item.createdAt)
                    put(
                        "reminderCadenceOverrideJson",
                        item.reminderCadenceOverride?.let { SlateVaultCodec.encodeReminderCadence(it) } ?: JSONObject.NULL
                    )
                }
            )
        }
        val walletObj = JSONObject().apply {
            put("upi", wallets.upiBalance)
            put("cash", wallets.cashBalance)
        }
        val allowanceArr = JSONArray()
        allowances.forEach { item ->
            allowanceArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("amount", item.amount)
                    put("dateSentMillis", item.dateSentMillis)
                    put("paymentMode", item.paymentMode.name)
                    put("note", item.note)
                    put("creditedToWallet", item.creditedToWallet)
                    put("createdAt", item.createdAt)
                }
            )
        }

        val editor = prefs.edit()
            .putString(KEY_EXPENSES, expArr.toString())
            .putString(KEY_SPLITS, splitsArr.toString())
            .putString(KEY_BILL_REMINDERS, remArr.toString())
            .putString(KEY_WALLET_BALANCES, walletObj.toString())
            .putString(KEY_ALLOWANCES, allowanceArr.toString())
        if (budget == null) {
            editor.remove(KEY_MONTHLY_BUDGET)
        } else {
            editor.putString(KEY_MONTHLY_BUDGET, budget.toString())
        }
        editor.commit()

        _expensesFlow.value = expenses
        _splitsFlow.value = splits
        _billRemindersFlow.value = reminders
        _walletBalancesFlow.value = wallets
        _monthlyBudgetFlow.value = budget
        _allowancesFlow.value = allowances

        persistAtomicSnapshot(
            expensesOverride = expenses,
            splitsOverride = splits,
            remindersOverride = reminders,
            walletsOverride = wallets,
            budgetOverride = budget,
            allowancesOverride = allowances
        )
    }

    @Synchronized
    fun resetAllData() {
        prefs.edit().clear().commit()
        val zeroWallets = WalletBalances(upiBalance = 0.0, cashBalance = 0.0)
        _expensesFlow.value = emptyList()
        _splitsFlow.value = emptyList()
        _billRemindersFlow.value = emptyList()
        _walletBalancesFlow.value = zeroWallets
        _monthlyBudgetFlow.value = null
        _allowancesFlow.value = emptyList()
        persistAtomicSnapshot(
            expensesOverride = emptyList(),
            splitsOverride = emptyList(),
            remindersOverride = emptyList(),
            walletsOverride = zeroWallets,
            budgetOverride = null,
            allowancesOverride = emptyList()
        )
        SlateVaultStorage.scheduleMirrorFullVault(appContext)
        SlateWidgetUpdater.updateAll(appContext)
    }

    companion object {
        private const val PREFS_NAME = "srm_money_splits_prefs"
        private const val KEY_EXPENSES = "expenses_json"
        private const val KEY_SPLITS = "splits_json"
        private const val KEY_MONTHLY_BUDGET = "monthly_budget"
        private const val KEY_BILL_REMINDERS = "bill_reminders_json"
        private const val KEY_WALLET_BALANCES = "wallet_balances_json"
        private const val KEY_ALLOWANCES = "allowances_json"

        @Volatile
        private var INSTANCE: MoneyRepository? = null

        fun getInstance(context: Context): MoneyRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: MoneyRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
