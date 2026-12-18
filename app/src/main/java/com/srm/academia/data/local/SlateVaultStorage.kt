/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.local

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.Keep
import com.srm.academia.data.model.AllowanceEntry
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.SubtaskItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskList
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskRepeatMode
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.data.repository.MoneyRepository
import com.srm.academia.data.repository.TasksRepository
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.SlateVaultSanitizer
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Keep
@Serializable
data class VaultSubtaskDto(
    val id: String = "",
    val title: String = "",
    val isCompleted: Boolean = false,
    val dueDateMillis: Long? = null
)

@Keep
@Serializable
data class VaultTaskListDto(
    val id: String = "",
    val name: String = "",
    val sortOption: String = TaskSortOption.MY_ORDER.name,
    val createdAt: Long = 0L
)

@Keep
@Serializable
data class VaultTaskItemDto(
    val id: String = "",
    val listId: String = TasksRepository.DEFAULT_LIST_ID,
    val title: String = "",
    val details: String = "",
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val isStarred: Boolean = false,
    val starredAt: Long? = null,
    val dueDateMillis: Long? = null,
    val reminderTimeMinutes: Int? = null,
    val recurrence: String = TaskRecurrence.NONE.name,
    val repeatMode: String = TaskRepeatMode.REMIND_UNTIL_DUE.name,
    val sortOrder: Int = 0,
    val subtasks: List<VaultSubtaskDto> = emptyList(),
    val createdAt: Long = 0L,
    val reminderCadenceOverride: ReminderCadenceConfig? = null
)

@Keep
@Serializable
data class VaultExpenseDto(
    val id: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val category: String = ExpenseCategory.OTHER.name,
    val paymentMode: String = PaymentMode.UPI.name,
    val timestamp: Long = 0L,
    val deductedFromWallet: Boolean = false
)

@Keep
@Serializable
data class VaultSplitDto(
    val id: String = "",
    val friendName: String = "",
    val description: String = "",
    val amount: Double = 0.0,
    val direction: String = SplitDirection.OWED_TO_ME.name,
    val isSettled: Boolean = false,
    val createdAt: Long = 0L,
    val settledAt: Long? = null,
    val dueDateMillis: Long? = null,
    val reminderEnabled: Boolean = false,
    val reminderTimeMinutes: Int? = null,
    val reminderCadenceOverride: ReminderCadenceConfig? = null
)

@Keep
@Serializable
data class VaultBillReminderDto(
    val id: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val type: String = FinancialReminderType.PAY_BILL.name,
    val dueDateMillis: Long = 0L,
    val reminderTimeMinutes: Int = 9 * 60,
    val recurrence: String = BillRecurrence.NONE.name,
    val isPaidOrCompleted: Boolean = false,
    val linkedFriendName: String? = null,
    val createdAt: Long = 0L,
    val reminderCadenceOverride: ReminderCadenceConfig? = null
)

@Keep
@Serializable
data class SlateTasksStorePayload(
    val lists: List<VaultTaskListDto> = emptyList(),
    val tasks: List<VaultTaskItemDto> = emptyList(),
    val selectedListId: String = TasksRepository.DEFAULT_LIST_ID
)

@Keep
@Serializable
data class VaultAllowanceDto(
    val id: String = "",
    val amount: Double = 0.0,
    val dateSentMillis: Long = 0L,
    val paymentMode: String = PaymentMode.UPI.name,
    val note: String = "Monthly Allowance",
    val creditedToWallet: Boolean = true,
    val createdAt: Long = 0L
)

@Keep
@Serializable
data class SlateMoneyStorePayload(
    val expenses: List<VaultExpenseDto> = emptyList(),
    val splits: List<VaultSplitDto> = emptyList(),
    val billReminders: List<VaultBillReminderDto> = emptyList(),
    val upiBalance: Double = 0.0,
    val cashBalance: Double = 0.0,
    val monthlyBudget: Double? = null,
    val allowances: List<VaultAllowanceDto> = emptyList()
)

@Keep
@Serializable
data class SlatePreferencesBackup(
    val appearanceMode: String? = null,
    val themePreset: String? = null,
    val inAppLogoMode: String? = null,
    val launcherIconMode: String? = null,
    val hapticFeedbackEnabled: Boolean? = null,
    val dayOrderScheduleMode: String? = null,
    val semesterStartDateIso: String? = null,
    val customApiBaseUrl: String? = null,
    val globalReminderCadence: ReminderCadenceConfig? = null,
    val preClassRemindersEnabled: Boolean? = null,
    val ongoingClassNotificationEnabled: Boolean? = null,
    val attendanceUpdatesEnabled: Boolean? = null,
    val taskMoneyDeadlinesEnabled: Boolean? = null
)

@Keep
@Serializable
data class SlateUnifiedVaultPayload(
    val schemaVersion: Int = 2,
    val updatedAt: Long = 0L,
    val lists: List<VaultTaskListDto> = emptyList(),
    val tasks: List<VaultTaskItemDto> = emptyList(),
    val selectedListId: String = TasksRepository.DEFAULT_LIST_ID,
    val expenses: List<VaultExpenseDto> = emptyList(),
    val splits: List<VaultSplitDto> = emptyList(),
    val billReminders: List<VaultBillReminderDto> = emptyList(),
    val upiBalance: Double = 0.0,
    val cashBalance: Double = 0.0,
    val monthlyBudget: Double? = null,
    val allowances: List<VaultAllowanceDto> = emptyList(),
    val messMenu: List<DayMessMenu> = emptyList(),
    val globalReminderCadence: ReminderCadenceConfig? = null,
    val preClassRemindersEnabled: Boolean? = null,
    val ongoingClassNotificationEnabled: Boolean? = null,
    val attendanceUpdatesEnabled: Boolean? = null,
    val taskMoneyDeadlinesEnabled: Boolean? = null
)

/**
 * Pure-Kotlin dual-file atomic disk writer (.json.tmp -> fd.sync() -> .json.bak -> atomic rename)
 * plus defensive kotlinx.serialization codecs (100% JVM unit-testable).
 */
class SlateAtomicFileStore(private val vaultDir: File) {

    @Synchronized
    fun writeAtomic(storeName: String, payloadJson: String, updateBackup: Boolean = true): Boolean = runCatching {
        if (!vaultDir.exists()) vaultDir.mkdirs()
        val tmpFile = File(vaultDir, "$storeName.json.tmp")
        val liveFile = File(vaultDir, "$storeName.json")
        val bakFile = File(vaultDir, "$storeName.json.bak")

        FileOutputStream(tmpFile).use { fos ->
            fos.write(payloadJson.toByteArray(Charsets.UTF_8))
            fos.flush()
            fos.fd.sync()
        }

        if (updateBackup && liveFile.exists() && liveFile.length() > 0L) {
            runCatching {
                liveFile.copyTo(bakFile, overwrite = true)
            }
        }

        if (!tmpFile.renameTo(liveFile)) {
            if (liveFile.exists()) liveFile.delete()
            if (!tmpFile.renameTo(liveFile)) {
                tmpFile.copyTo(liveFile, overwrite = true)
                tmpFile.delete()
            }
        }
        true
    }.getOrDefault(false)

    @Synchronized
    fun readValidated(storeName: String, validator: (String) -> Boolean): String? {
        val liveFile = File(vaultDir, "$storeName.json")
        if (liveFile.exists()) {
            val raw = runCatching { liveFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!raw.isNullOrBlank() && validator(raw)) {
                return raw
            }
        }

        val bakFile = File(vaultDir, "$storeName.json.bak")
        if (bakFile.exists()) {
            val bakRaw = runCatching { bakFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!bakRaw.isNullOrBlank() && validator(bakRaw)) {
                // Heal live file without overwriting valid backup with corrupt live contents
                runCatching { writeAtomic(storeName, bakRaw, updateBackup = false) }
                return bakRaw
            }
        }
        return null
    }
}

object SlateVaultCodec {

    val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun isValidJsonElement(raw: String): Boolean = SlateVaultSanitizer.isSafePayloadSize(raw) && runCatching {
        json.parseToJsonElement(raw)
        true
    }.getOrDefault(false)

    fun toTasksStoreJson(
        lists: List<TaskList>,
        tasks: List<TaskItem>,
        selectedListId: String
    ): String = json.encodeToString(
        SlateTasksStorePayload(
            lists = lists.map { VaultTaskListDto(it.id, it.name, it.sortOption.name, it.createdAt) },
            tasks = tasks.map { it.toDto() },
            selectedListId = selectedListId
        )
    )

    fun parseTasksStoreJson(raw: String): SlateTasksStorePayload? =
        if (!SlateVaultSanitizer.isSafePayloadSize(raw)) null
        else runCatching {
            json.decodeFromString<SlateTasksStorePayload>(raw)
        }.getOrNull()

    fun toMoneyStoreJson(
        expenses: List<ExpenseItem>,
        splits: List<SplitItem>,
        billReminders: List<BillReminderItem>,
        wallets: WalletBalances,
        monthlyBudget: Double?,
        allowances: List<AllowanceEntry> = emptyList()
    ): String = json.encodeToString(
        SlateMoneyStorePayload(
            expenses = expenses.map { it.toDto() },
            splits = splits.map { it.toDto() },
            billReminders = billReminders.map { it.toDto() },
            upiBalance = wallets.upiBalance,
            cashBalance = wallets.cashBalance,
            monthlyBudget = monthlyBudget,
            allowances = allowances.map { it.toDto() }
        )
    )

    fun parseMoneyStoreJson(raw: String): SlateMoneyStorePayload? =
        if (!SlateVaultSanitizer.isSafePayloadSize(raw)) null
        else runCatching {
            val decoded = json.decodeFromString<SlateMoneyStorePayload>(raw)
            decoded.copy(
                upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(decoded.upiBalance),
                cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(decoded.cashBalance),
                monthlyBudget = decoded.monthlyBudget?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) }
            )
        }.getOrNull()

    fun encodeMessMenu(menu: List<DayMessMenu>): String = json.encodeToString(menu)

    fun decodeMessMenu(raw: String): List<DayMessMenu>? = runCatching {
        json.decodeFromString<List<DayMessMenu>>(raw).takeIf { it.isNotEmpty() }
    }.getOrNull()

    fun encodeReminderCadence(config: ReminderCadenceConfig): String = json.encodeToString(config)

    fun decodeReminderCadence(raw: String): ReminderCadenceConfig? =
        if (raw.isBlank()) null
        else runCatching { json.decodeFromString<ReminderCadenceConfig>(raw) }.getOrNull()

    fun encodeUnifiedVault(payload: SlateUnifiedVaultPayload): String = json.encodeToString(payload)

    fun decodeUnifiedVault(raw: String): SlateUnifiedVaultPayload? =
        if (!SlateVaultSanitizer.isSafePayloadSize(raw)) null
        else runCatching {
            val decoded = json.decodeFromString<SlateUnifiedVaultPayload>(raw)
            decoded.copy(
                upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(decoded.upiBalance),
                cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(decoded.cashBalance),
                monthlyBudget = decoded.monthlyBudget?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) }
            )
        }.getOrNull()

    fun TaskItem.toDto(): VaultTaskItemDto = VaultTaskItemDto(
        id = id,
        listId = listId,
        title = title,
        details = details,
        isCompleted = isCompleted,
        completedAt = completedAt,
        isStarred = isStarred,
        starredAt = starredAt,
        dueDateMillis = dueDateMillis,
        reminderTimeMinutes = reminderTimeMinutes,
        recurrence = recurrence.name,
        repeatMode = repeatMode.name,
        sortOrder = sortOrder,
        subtasks = subtasks.map { VaultSubtaskDto(it.id, it.title, it.isCompleted, it.dueDateMillis) },
        createdAt = createdAt,
        reminderCadenceOverride = reminderCadenceOverride
    )

    fun VaultTaskListDto.toDomain(): TaskList? {
        val cleanId = SlateVaultSanitizer.sanitizeText(id, 128)
        val cleanName = SlateVaultSanitizer.sanitizeText(name, 128)
        if (cleanId.isBlank() || cleanName.isBlank()) return null
        val sort = runCatching { TaskSortOption.valueOf(sortOption) }.getOrDefault(TaskSortOption.MY_ORDER)
        return TaskList(id = cleanId, name = cleanName, sortOption = sort, createdAt = createdAt.coerceAtLeast(0L))
    }

    fun VaultTaskItemDto.toDomain(): TaskItem? {
        val cleanId = SlateVaultSanitizer.sanitizeText(id, 128)
        val cleanTitle = SlateVaultSanitizer.sanitizeText(title, 256)
        if (cleanId.isBlank() || cleanTitle.isBlank()) return null
        val rec = runCatching { TaskRecurrence.valueOf(recurrence) }.getOrDefault(TaskRecurrence.NONE)
        val mode = runCatching { TaskRepeatMode.valueOf(repeatMode) }.getOrDefault(TaskRepeatMode.REMIND_UNTIL_DUE)
        return TaskItem(
            id = cleanId,
            listId = SlateVaultSanitizer.sanitizeText(listId, 128).ifBlank { TasksRepository.DEFAULT_LIST_ID },
            title = cleanTitle,
            details = SlateVaultSanitizer.sanitizeText(details, 512),
            isCompleted = isCompleted,
            completedAt = completedAt,
            isStarred = isStarred,
            starredAt = starredAt,
            dueDateMillis = dueDateMillis,
            reminderTimeMinutes = reminderTimeMinutes?.takeIf { it in 0..1439 },
            recurrence = rec,
            repeatMode = mode,
            sortOrder = sortOrder,
            subtasks = subtasks.mapNotNull { sub ->
                val sId = SlateVaultSanitizer.sanitizeText(sub.id, 128)
                val sTitle = SlateVaultSanitizer.sanitizeText(sub.title, 256)
                if (sId.isBlank() || sTitle.isBlank()) null
                else SubtaskItem(sId, sTitle, sub.isCompleted, sub.dueDateMillis)
            },
            createdAt = createdAt.coerceAtLeast(0L),
            reminderCadenceOverride = reminderCadenceOverride
        )
    }

    fun ExpenseItem.toDto(): VaultExpenseDto = VaultExpenseDto(
        id = id,
        title = title,
        amount = amount,
        category = category.name,
        paymentMode = paymentMode.name,
        timestamp = timestamp,
        deductedFromWallet = deductedFromWallet
    )

    fun VaultExpenseDto.toDomain(): ExpenseItem? {
        val cleanId = SlateVaultSanitizer.sanitizeText(id, 128)
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return null
        if (cleanId.isBlank()) return null
        val cat = runCatching { ExpenseCategory.valueOf(category) }.getOrDefault(ExpenseCategory.OTHER)
        val pm = runCatching { PaymentMode.valueOf(paymentMode) }.getOrDefault(PaymentMode.UPI)
        val cleanTitle = SlateVaultSanitizer.sanitizeText(title, 256).ifBlank { cat.displayName }
        return ExpenseItem(
            id = cleanId,
            title = cleanTitle,
            amount = safeAmount,
            category = cat,
            paymentMode = pm,
            timestamp = timestamp.coerceAtLeast(0L),
            deductedFromWallet = deductedFromWallet
        )
    }

    fun SplitItem.toDto(): VaultSplitDto = VaultSplitDto(
        id = id,
        friendName = friendName,
        description = description,
        amount = amount,
        direction = direction.name,
        isSettled = isSettled,
        createdAt = createdAt,
        settledAt = settledAt,
        dueDateMillis = dueDateMillis,
        reminderEnabled = reminderEnabled,
        reminderTimeMinutes = reminderTimeMinutes,
        reminderCadenceOverride = reminderCadenceOverride
    )

    fun VaultSplitDto.toDomain(): SplitItem? {
        val cleanId = SlateVaultSanitizer.sanitizeText(id, 128)
        val cleanFriend = SlateVaultSanitizer.sanitizeText(friendName, 128)
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return null
        if (cleanId.isBlank() || cleanFriend.isBlank()) return null
        val dir = runCatching { SplitDirection.valueOf(direction) }.getOrDefault(SplitDirection.OWED_TO_ME)
        return SplitItem(
            id = cleanId,
            friendName = cleanFriend,
            description = SlateVaultSanitizer.sanitizeText(description, 256),
            amount = safeAmount,
            direction = dir,
            isSettled = isSettled,
            createdAt = createdAt.coerceAtLeast(0L),
            settledAt = settledAt,
            dueDateMillis = dueDateMillis,
            reminderEnabled = reminderEnabled,
            reminderTimeMinutes = reminderTimeMinutes?.takeIf { it in 0..1439 },
            reminderCadenceOverride = reminderCadenceOverride
        )
    }

    fun BillReminderItem.toDto(): VaultBillReminderDto = VaultBillReminderDto(
        id = id,
        title = title,
        amount = amount,
        type = type.name,
        dueDateMillis = dueDateMillis,
        reminderTimeMinutes = reminderTimeMinutes,
        recurrence = recurrence.name,
        isPaidOrCompleted = isPaidOrCompleted,
        linkedFriendName = linkedFriendName,
        createdAt = createdAt,
        reminderCadenceOverride = reminderCadenceOverride
    )

    fun VaultBillReminderDto.toDomain(): BillReminderItem? {
        val cleanId = SlateVaultSanitizer.sanitizeText(id, 128)
        val cleanTitle = SlateVaultSanitizer.sanitizeText(title, 256)
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return null
        if (cleanId.isBlank() || cleanTitle.isBlank()) return null
        val t = runCatching { FinancialReminderType.valueOf(type) }.getOrDefault(FinancialReminderType.PAY_BILL)
        val rec = runCatching { BillRecurrence.valueOf(recurrence) }.getOrDefault(BillRecurrence.NONE)
        return BillReminderItem(
            id = cleanId,
            title = cleanTitle,
            amount = safeAmount,
            type = t,
            dueDateMillis = dueDateMillis.coerceAtLeast(0L),
            reminderTimeMinutes = reminderTimeMinutes.coerceIn(0, 1439),
            recurrence = rec,
            isPaidOrCompleted = isPaidOrCompleted,
            linkedFriendName = linkedFriendName?.let { SlateVaultSanitizer.sanitizeText(it, 128).takeIf { s -> s.isNotBlank() } },
            createdAt = createdAt.coerceAtLeast(0L),
            reminderCadenceOverride = reminderCadenceOverride
        )
    }

    fun AllowanceEntry.toDto(): VaultAllowanceDto = VaultAllowanceDto(
        id = id,
        amount = amount,
        dateSentMillis = dateSentMillis,
        paymentMode = paymentMode.name,
        note = note,
        creditedToWallet = creditedToWallet,
        createdAt = createdAt
    )

    fun VaultAllowanceDto.toDomain(): AllowanceEntry? {
        val cleanId = SlateVaultSanitizer.sanitizeText(id, 128)
        val safeAmount = SlateVaultSanitizer.sanitizeMoneyAmount(amount) ?: return null
        if (cleanId.isBlank()) return null
        val pm = runCatching { PaymentMode.valueOf(paymentMode) }.getOrDefault(PaymentMode.UPI)
        val cleanNote = SlateVaultSanitizer.sanitizeText(note, 160).ifBlank { "Monthly Allowance" }
        return AllowanceEntry(
            id = cleanId,
            amount = safeAmount,
            dateSentMillis = dateSentMillis.coerceAtLeast(0L),
            paymentMode = pm,
            note = cleanNote,
            creditedToWallet = creditedToWallet,
            createdAt = createdAt.coerceAtLeast(0L)
        )
    }
}

object SlateVaultStorage {

    private const val VAULT_META_PREFS = "slate_vault_meta_prefs"
    private const val KEY_LAST_BACKUP_MS = "last_vault_backup_epoch_ms"
    private const val VAULT_BACKUP_FILENAME = "slate_vault_backup.json"
    private const val VAULT_RELATIVE_DIR = "Documents/Slate"

    const val STORE_TASKS = "tasks_store"
    const val STORE_MONEY = "money_store"
    const val STORE_MESS = "mess_menu_store"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _lastBackupEpochMsFlow = MutableStateFlow(0L)
    val lastBackupEpochMsFlow: StateFlow<Long> = _lastBackupEpochMsFlow.asStateFlow()

    fun atomicStore(context: Context): SlateAtomicFileStore =
        SlateAtomicFileStore(File(context.applicationContext.filesDir, "slate_vault"))

    fun initTimestamp(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(VAULT_META_PREFS, Context.MODE_PRIVATE)
        _lastBackupEpochMsFlow.value = prefs.getLong(KEY_LAST_BACKUP_MS, 0L)
    }

    fun scheduleMirrorFullVault(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            mirrorFullVaultNow(appContext)
        }
    }

    suspend fun buildCurrentVaultPayload(context: Context): SlateUnifiedVaultPayload =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val tasksRepo = TasksRepository.getInstance(appContext)
            val moneyRepo = MoneyRepository.getInstance(appContext)
            val prefsManager = PreferencesManager(appContext)
            val messMenu = runCatching { prefsManager.messMenuFlow.firstOrNull().orEmpty() }
                .getOrDefault(emptyList())
            val globalCadence = runCatching { prefsManager.globalReminderCadenceFlow.firstOrNull() }.getOrNull()
            val preClassEnabled = runCatching { prefsManager.preClassRemindersEnabledFlow.firstOrNull() }.getOrNull()
            val ongoingEnabled = runCatching { prefsManager.ongoingClassNotificationEnabledFlow.firstOrNull() }.getOrNull()
            val attendanceEnabled = runCatching { prefsManager.attendanceUpdatesEnabledFlow.firstOrNull() }.getOrNull()
            val deadlinesEnabled = runCatching { prefsManager.taskMoneyDeadlinesEnabledFlow.firstOrNull() }.getOrNull()

            val now = System.currentTimeMillis()
            SlateUnifiedVaultPayload(
                schemaVersion = 2,
                updatedAt = now,
                lists = tasksRepo.listsFlow.value.map {
                    VaultTaskListDto(it.id, it.name, it.sortOption.name, it.createdAt)
                },
                tasks = with(SlateVaultCodec) { tasksRepo.tasksFlow.value.map { it.toDto() } },
                selectedListId = tasksRepo.selectedListIdFlow.value,
                expenses = with(SlateVaultCodec) { moneyRepo.expensesFlow.value.map { it.toDto() } },
                splits = with(SlateVaultCodec) { moneyRepo.splitsFlow.value.map { it.toDto() } },
                billReminders = with(SlateVaultCodec) { moneyRepo.billRemindersFlow.value.map { it.toDto() } },
                upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(moneyRepo.walletBalancesFlow.value.upiBalance),
                cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(moneyRepo.walletBalancesFlow.value.cashBalance),
                monthlyBudget = moneyRepo.monthlyBudgetFlow.value?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) },
                allowances = with(SlateVaultCodec) { moneyRepo.allowancesFlow.value.map { it.toDto() } },
                messMenu = messMenu,
                globalReminderCadence = globalCadence,
                preClassRemindersEnabled = preClassEnabled,
                ongoingClassNotificationEnabled = ongoingEnabled,
                attendanceUpdatesEnabled = attendanceEnabled,
                taskMoneyDeadlinesEnabled = deadlinesEnabled
            )
        }

    suspend fun buildCurrentPreferencesBackup(context: Context): SlatePreferencesBackup =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val prefsManager = PreferencesManager(appContext)
            SlatePreferencesBackup(
                appearanceMode = runCatching { prefsManager.appearanceModeFlow.firstOrNull()?.name }.getOrNull(),
                themePreset = runCatching { prefsManager.themePresetFlow.firstOrNull()?.name }.getOrNull(),
                inAppLogoMode = runCatching { prefsManager.inAppLogoModeFlow.firstOrNull()?.name }.getOrNull(),
                launcherIconMode = runCatching { prefsManager.launcherIconModeFlow.firstOrNull()?.name }.getOrNull(),
                hapticFeedbackEnabled = runCatching { prefsManager.hapticFeedbackEnabledFlow.firstOrNull() }.getOrNull(),
                dayOrderScheduleMode = runCatching { prefsManager.dayOrderScheduleModeFlow.firstOrNull()?.name }.getOrNull(),
                semesterStartDateIso = runCatching { prefsManager.semesterStartDateFlow.firstOrNull() }.getOrNull(),
                customApiBaseUrl = runCatching { prefsManager.customApiBaseUrlFlow.firstOrNull() }.getOrNull(),
                globalReminderCadence = runCatching { prefsManager.globalReminderCadenceFlow.firstOrNull() }.getOrNull(),
                preClassRemindersEnabled = runCatching { prefsManager.preClassRemindersEnabledFlow.firstOrNull() }.getOrNull(),
                ongoingClassNotificationEnabled = runCatching { prefsManager.ongoingClassNotificationEnabledFlow.firstOrNull() }.getOrNull(),
                attendanceUpdatesEnabled = runCatching { prefsManager.attendanceUpdatesEnabledFlow.firstOrNull() }.getOrNull(),
                taskMoneyDeadlinesEnabled = runCatching { prefsManager.taskMoneyDeadlinesEnabledFlow.firstOrNull() }.getOrNull()
            )
        }

    suspend fun restoreUnifiedPayload(
        context: Context,
        payload: SlateUnifiedVaultPayload,
        preferencesBackup: SlatePreferencesBackup? = null
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val cleanPayload = payload.copy(
            upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(payload.upiBalance),
            cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(payload.cashBalance),
            monthlyBudget = payload.monthlyBudget?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) }
        )
        TasksRepository.getInstance(appContext).restoreFromVaultPayload(cleanPayload)
        MoneyRepository.getInstance(appContext).restoreFromVaultPayload(cleanPayload)

        val effectivePrefs = SlatePreferencesBackup(
            appearanceMode = preferencesBackup?.appearanceMode,
            themePreset = preferencesBackup?.themePreset,
            inAppLogoMode = preferencesBackup?.inAppLogoMode,
            launcherIconMode = preferencesBackup?.launcherIconMode,
            hapticFeedbackEnabled = preferencesBackup?.hapticFeedbackEnabled,
            dayOrderScheduleMode = preferencesBackup?.dayOrderScheduleMode,
            semesterStartDateIso = preferencesBackup?.semesterStartDateIso,
            customApiBaseUrl = preferencesBackup?.customApiBaseUrl,
            globalReminderCadence = preferencesBackup?.globalReminderCadence ?: cleanPayload.globalReminderCadence,
            preClassRemindersEnabled = preferencesBackup?.preClassRemindersEnabled ?: cleanPayload.preClassRemindersEnabled,
            ongoingClassNotificationEnabled = preferencesBackup?.ongoingClassNotificationEnabled ?: cleanPayload.ongoingClassNotificationEnabled,
            attendanceUpdatesEnabled = preferencesBackup?.attendanceUpdatesEnabled ?: cleanPayload.attendanceUpdatesEnabled,
            taskMoneyDeadlinesEnabled = preferencesBackup?.taskMoneyDeadlinesEnabled ?: cleanPayload.taskMoneyDeadlinesEnabled
        )
        PreferencesManager(appContext).restoreFromBackup(effectivePrefs, cleanPayload.messMenu)

        val encoded = SlateVaultCodec.encodeUnifiedVault(cleanPayload)
        atomicStore(appContext).writeAtomic("unified_vault", encoded)
        mirrorFullVaultNow(appContext)
        Unit
    }

    suspend fun mirrorFullVaultNow(context: Context): Boolean {
        val appContext = context.applicationContext
        val payload = buildCurrentVaultPayload(appContext)
        val now = payload.updatedAt

        val encoded = SlateVaultCodec.encodeUnifiedVault(payload)
        // Always write unified internal copy too
        atomicStore(appContext).writeAtomic("unified_vault", encoded)

        val wroteExternal = writeExternalVaultMediaStore(appContext, encoded)
        if (wroteExternal) {
            appContext.getSharedPreferences(VAULT_META_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_BACKUP_MS, now)
                .commit()
            _lastBackupEpochMsFlow.value = now
        }
        return wroteExternal
    }

    suspend fun autoRestoreIfInternalEmpty(context: Context): Boolean {
        val appContext = context.applicationContext
        initTimestamp(appContext)
        val tasksRepo = TasksRepository.getInstance(appContext)
        val moneyRepo = MoneyRepository.getInstance(appContext)

        val hasInternalData = tasksRepo.tasksFlow.value.isNotEmpty() ||
            moneyRepo.expensesFlow.value.isNotEmpty() ||
            moneyRepo.allowancesFlow.value.isNotEmpty() ||
            moneyRepo.splitsFlow.value.isNotEmpty() ||
            moneyRepo.billRemindersFlow.value.isNotEmpty() ||
            moneyRepo.walletBalancesFlow.value.upiBalance != 0.0 ||
            moneyRepo.walletBalancesFlow.value.cashBalance != 0.0

        if (hasInternalData) return false
        return restoreFromExternalVault(appContext)
    }

    suspend fun restoreFromExternalVault(context: Context): Boolean {
        val appContext = context.applicationContext
        val rawExternal = readExternalVaultMediaStore(appContext)
            ?: atomicStore(appContext).readValidated("unified_vault", SlateVaultCodec::isValidJsonElement)
            ?: return false

        val payload = SlateVaultCodec.decodeUnifiedVault(rawExternal) ?: return false
        restoreUnifiedPayload(appContext, payload)
        return true
    }

    private fun writeExternalVaultMediaStore(context: Context, jsonText: String): Boolean {
        return runCatching {
            val bytes = jsonText.toByteArray(Charsets.UTF_8)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val relPath = "${Environment.DIRECTORY_DOCUMENTS}/Slate/"
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val args = arrayOf(VAULT_BACKUP_FILENAME, "%Documents/Slate%")

                val existingUri = resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(0)
                        ContentUris.withAppendedId(collection, id)
                    } else null
                }

                val targetUri = existingUri ?: resolver.insert(
                    collection,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, VAULT_BACKUP_FILENAME)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                ) ?: return@runCatching false

                resolver.openOutputStream(targetUri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                if (existingUri == null) {
                    resolver.update(
                        targetUri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null
                    )
                }
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Slate")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, VAULT_BACKUP_FILENAME)
                FileOutputStream(file).use { out ->
                    out.write(bytes)
                    out.flush()
                    out.fd.sync()
                }
                true
            }
        }.getOrDefault(false)
    }

    private fun readExternalVaultMediaStore(context: Context): String? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val args = arrayOf(VAULT_BACKUP_FILENAME, "%Documents/Slate%")

                val existingUri = resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        ContentUris.withAppendedId(collection, cursor.getLong(0))
                    } else null
                } ?: return@runCatching null

                resolver.openInputStream(existingUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } else {
                @Suppress("DEPRECATION")
                val file = File(
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Slate"),
                    VAULT_BACKUP_FILENAME
                )
                if (file.exists()) file.readText(Charsets.UTF_8) else null
            }
        }.getOrNull()
    }
}
