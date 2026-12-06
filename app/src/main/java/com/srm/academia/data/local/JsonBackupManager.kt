/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.local

import androidx.annotation.Keep
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.domain.SlateVaultSanitizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Keep
@Serializable
data class SlateFullBackupBundle(
    val schemaVersion: Int = 2,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val academia: AcademiaSnapshot,
    val vault: SlateUnifiedVaultPayload = SlateUnifiedVaultPayload(),
    val preferences: SlatePreferencesBackup? = null
)

@Keep
data class ImportedSlateBackup(
    val academia: AcademiaSnapshot,
    val vault: SlateUnifiedVaultPayload?,
    val preferences: SlatePreferencesBackup? = null,
    val isUnifiedBundle: Boolean
)

object JsonBackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun exportToJson(snapshot: AcademiaSnapshot): String {
        return json.encodeToString(snapshot)
    }

    fun exportFullBackupToJson(
        snapshot: AcademiaSnapshot,
        vault: SlateUnifiedVaultPayload,
        preferences: SlatePreferencesBackup? = null
    ): String {
        val cleanVault = vault.copy(
            upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(vault.upiBalance),
            cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(vault.cashBalance),
            monthlyBudget = vault.monthlyBudget?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) },
            globalReminderCadence = preferences?.globalReminderCadence ?: vault.globalReminderCadence,
            preClassRemindersEnabled = preferences?.preClassRemindersEnabled ?: vault.preClassRemindersEnabled,
            ongoingClassNotificationEnabled = preferences?.ongoingClassNotificationEnabled ?: vault.ongoingClassNotificationEnabled,
            attendanceUpdatesEnabled = preferences?.attendanceUpdatesEnabled ?: vault.attendanceUpdatesEnabled,
            taskMoneyDeadlinesEnabled = preferences?.taskMoneyDeadlinesEnabled ?: vault.taskMoneyDeadlinesEnabled
        )
        val effectivePreferences = (preferences ?: SlatePreferencesBackup()).let { p ->
            p.copy(
                globalReminderCadence = p.globalReminderCadence ?: cleanVault.globalReminderCadence,
                preClassRemindersEnabled = p.preClassRemindersEnabled ?: cleanVault.preClassRemindersEnabled,
                ongoingClassNotificationEnabled = p.ongoingClassNotificationEnabled ?: cleanVault.ongoingClassNotificationEnabled,
                attendanceUpdatesEnabled = p.attendanceUpdatesEnabled ?: cleanVault.attendanceUpdatesEnabled,
                taskMoneyDeadlinesEnabled = p.taskMoneyDeadlinesEnabled ?: cleanVault.taskMoneyDeadlinesEnabled
            )
        }
        return json.encodeToString(
            SlateFullBackupBundle(
                schemaVersion = 2,
                exportedAtEpochMs = System.currentTimeMillis(),
                academia = snapshot,
                vault = cleanVault,
                preferences = effectivePreferences
            )
        )
    }

    fun importFullBackupFromJson(rawJson: String): Result<ImportedSlateBackup> = runCatching {
        require(SlateVaultSanitizer.isSafePayloadSize(rawJson)) {
            "Backup JSON exceeds maximum allowed 2MB size or is empty."
        }
        val element = json.parseToJsonElement(rawJson)
        val obj = element as? JsonObject

        if (obj != null && obj.containsKey("academia")) {
            val bundle = json.decodeFromString<SlateFullBackupBundle>(rawJson)
            val cleanVault = bundle.vault.copy(
                upiBalance = SlateVaultSanitizer.sanitizeWalletBalance(bundle.vault.upiBalance),
                cashBalance = SlateVaultSanitizer.sanitizeWalletBalance(bundle.vault.cashBalance),
                monthlyBudget = bundle.vault.monthlyBudget?.let { SlateVaultSanitizer.sanitizeMoneyAmount(it) }
            )
            val resolvedPrefs = (bundle.preferences ?: SlatePreferencesBackup()).let { p ->
                p.copy(
                    globalReminderCadence = p.globalReminderCadence ?: cleanVault.globalReminderCadence,
                    preClassRemindersEnabled = p.preClassRemindersEnabled ?: cleanVault.preClassRemindersEnabled,
                    ongoingClassNotificationEnabled = p.ongoingClassNotificationEnabled ?: cleanVault.ongoingClassNotificationEnabled,
                    attendanceUpdatesEnabled = p.attendanceUpdatesEnabled ?: cleanVault.attendanceUpdatesEnabled,
                    taskMoneyDeadlinesEnabled = p.taskMoneyDeadlinesEnabled ?: cleanVault.taskMoneyDeadlinesEnabled
                )
            }

            val hasAcademiaData = bundle.academia.attendance.isNotEmpty() ||
                bundle.academia.marks.isNotEmpty() ||
                bundle.academia.timetable.isNotEmpty() ||
                bundle.academia.calendarDays.isNotEmpty()
            val hasVaultData = cleanVault.tasks.isNotEmpty() ||
                cleanVault.lists.isNotEmpty() ||
                cleanVault.expenses.isNotEmpty() ||
                cleanVault.splits.isNotEmpty() ||
                cleanVault.billReminders.isNotEmpty() ||
                cleanVault.messMenu.isNotEmpty() ||
                cleanVault.upiBalance > 0.0 ||
                cleanVault.cashBalance > 0.0 ||
                (cleanVault.monthlyBudget ?: 0.0) > 0.0 ||
                bundle.preferences != null

            require(hasAcademiaData || hasVaultData) {
                "Unified backup JSON does not contain any Slate records."
            }
            val normalizedAcademia = bundle.academia.copy(
                lastSyncedEpochMs = if (bundle.academia.lastSyncedEpochMs > 0L) {
                    bundle.academia.lastSyncedEpochMs
                } else {
                    System.currentTimeMillis()
                },
                isSampleData = !hasAcademiaData
            )
            ImportedSlateBackup(
                academia = normalizedAcademia,
                vault = cleanVault,
                preferences = resolvedPrefs,
                isUnifiedBundle = true
            )
        } else {
            val parsed = json.decodeFromString<AcademiaSnapshot>(rawJson)
            require(parsed.attendance.isNotEmpty() || parsed.marks.isNotEmpty()) {
                "Backup JSON does not contain attendance or marks records."
            }
            val normalized = parsed.copy(
                lastSyncedEpochMs = if (parsed.lastSyncedEpochMs > 0L) {
                    parsed.lastSyncedEpochMs
                } else {
                    System.currentTimeMillis()
                },
                isSampleData = false
            )
            ImportedSlateBackup(
                academia = normalized,
                vault = null,
                preferences = null,
                isUnifiedBundle = false
            )
        }
    }

    fun importFromJson(rawJson: String): Result<AcademiaSnapshot> =
        importFullBackupFromJson(rawJson).map { it.academia }
}
