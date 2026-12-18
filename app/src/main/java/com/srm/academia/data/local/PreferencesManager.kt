/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.ui.components.DayOrderScheduleMode
import com.srm.academia.ui.components.InAppLogoMode
import com.srm.academia.ui.components.LauncherIconMode
import com.srm.academia.ui.theme.AppearanceMode
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.widgets.SlateWidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "srm_preferences")

enum class PortalBackendMode {
    AUTO,
    ACADEMIA,
    STUDENT_PORTAL
}

/**
 * Strictly sanitized diagnostic metadata for background session keep-alive behavior.
 * Contains zero cookie values, JSESSIONIDs, URL query tokens, or credentials.
 */
data class PortalSessionDiagnostics(
    val sessionIssuedAtMs: Long = 0L,
    val lastPingEpochMs: Long = 0L,
    val lastPingOutcome: String = "",
    val lastNetworkType: String = ""
) {
    companion object {
        private val ALLOWED_OUTCOMES = setOf(
            "200 OK",
            "youLogin.jsp",
            "401",
            "403",
            "5xx",
            "network",
            "parse_error",
            "paused"
        )
        private val ALLOWED_NETWORKS = setOf("Wi-Fi", "Cellular", "Other", "Offline")

        fun sanitizeOutcome(raw: String): String =
            raw.trim().takeIf { it in ALLOWED_OUTCOMES } ?: "network"

        fun sanitizeNetworkType(raw: String): String =
            raw.trim().takeIf { it in ALLOWED_NETWORKS } ?: "Other"
    }
}

/**
 * Stores UI theme preferences, optional Custom JSON API Base URL, Semester Start Date,
 * offline Hostel Mess Menu, and last synced ID (never passwords).
 */
class PreferencesManager(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val LAST_EMAIL = stringPreferencesKey("last_email")
        val CUSTOM_API_BASE_URL = stringPreferencesKey("custom_api_base_url")
        val SEMESTER_START_DATE = stringPreferencesKey("semester_start_date")
        val MESS_MENU_JSON = stringPreferencesKey("mess_menu_json")
        val PRE_CLASS_REMINDERS_ENABLED = booleanPreferencesKey("pre_class_reminders_enabled")
        val ONGOING_CLASS_NOTIFICATION_ENABLED = booleanPreferencesKey("ongoing_class_notification_enabled")
        val IN_APP_LOGO_MODE = stringPreferencesKey("in_app_logo_mode")
        val LAUNCHER_ICON_MODE = stringPreferencesKey("launcher_icon_mode")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val DAY_ORDER_SCHEDULE_MODE = stringPreferencesKey("day_order_schedule_mode")
        val LAST_PORTAL_SYNC_MS = longPreferencesKey("last_portal_sync_ms")
        val GLOBAL_REMINDER_CADENCE_JSON = stringPreferencesKey("global_reminder_cadence_json")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ATTENDANCE_UPDATES_ENABLED = booleanPreferencesKey("attendance_updates_enabled")
        val TASK_MONEY_DEADLINES_ENABLED = booleanPreferencesKey("task_money_deadlines_enabled")
        val WELCOMED_REGISTER_ID = stringPreferencesKey("welcomed_srm_register_id")
        val PENDING_LOGIN_VERIFICATION = booleanPreferencesKey("pending_login_verification")
        val PORTAL_BACKEND_MODE = stringPreferencesKey("portal_backend_mode")
        val PORTAL_SESSION_EXPIRED = booleanPreferencesKey("portal_session_expired")
        val LAST_PORTAL_EMAIL_HINT = stringPreferencesKey("last_portal_email_hint")
        val BACKGROUND_KEEP_ALIVE_ENABLED = booleanPreferencesKey("background_keep_alive_enabled")
        val SESSION_ISSUED_AT_MS = longPreferencesKey("portal_session_issued_at_ms")
        val LAST_PING_MS = longPreferencesKey("portal_last_ping_ms")
        val LAST_PING_OUTCOME = stringPreferencesKey("portal_last_ping_outcome")
        val LAST_PING_NET_TYPE = stringPreferencesKey("portal_last_ping_net_type")
        val PREVIOUS_CGPA = doublePreferencesKey("previous_cgpa")
        val COMPLETED_CREDITS = doublePreferencesKey("completed_credits")
    }

    val appearanceModeFlow: Flow<AppearanceMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.APPEARANCE_MODE] ?: AppearanceMode.SYSTEM.name
        runCatching { AppearanceMode.valueOf(raw) }.getOrDefault(AppearanceMode.SYSTEM)
    }

    val themePresetFlow: Flow<ThemePreset> = context.dataStore.data.map { prefs ->
        when (val raw = prefs[Keys.THEME_PRESET] ?: ThemePreset.ROYAL_VIOLET.name) {
            "AMOLED_WHITE_GRADIENT", "WHITE_BLACK_GRADIENT" -> ThemePreset.MONOCHROME
            else -> runCatching { ThemePreset.valueOf(raw) }.getOrDefault(ThemePreset.ROYAL_VIOLET)
        }
    }

    val lastEmailFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_EMAIL] ?: ""
    }

    val customApiBaseUrlFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.CUSTOM_API_BASE_URL] ?: ""
    }

    val semesterStartDateFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.SEMESTER_START_DATE] ?: ""
    }

    val messMenuFlow: Flow<List<DayMessMenu>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.MESS_MENU_JSON].orEmpty()
        if (raw.isBlank()) {
            val fromVault = SlateVaultStorage.atomicStore(context)
                .readValidated(SlateVaultStorage.STORE_MESS, SlateVaultCodec::isValidJsonElement)
                ?.let(SlateVaultCodec::decodeMessMenu)
            fromVault ?: SrmMessMenuProvider.defaultWeeklyMenu()
        } else {
            runCatching { json.decodeFromString<List<DayMessMenu>>(raw) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: SrmMessMenuProvider.defaultWeeklyMenu()
        }
    }

    val preClassRemindersEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PRE_CLASS_REMINDERS_ENABLED] ?: true
    }

    val ongoingClassNotificationEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONGOING_CLASS_NOTIFICATION_ENABLED] ?: true
    }

    val inAppLogoModeFlow: Flow<InAppLogoMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.IN_APP_LOGO_MODE] ?: InAppLogoMode.AUTO.name
        runCatching { InAppLogoMode.valueOf(raw) }.getOrDefault(InAppLogoMode.AUTO)
    }

    val launcherIconModeFlow: Flow<LauncherIconMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.LAUNCHER_ICON_MODE] ?: LauncherIconMode.DARK.name
        runCatching { LauncherIconMode.valueOf(raw) }.getOrDefault(LauncherIconMode.DARK)
    }

    val hapticFeedbackEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.HAPTIC_FEEDBACK_ENABLED] ?: true
    }

    val dayOrderScheduleModeFlow: Flow<DayOrderScheduleMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.DAY_ORDER_SCHEDULE_MODE] ?: DayOrderScheduleMode.FIRST_YEAR_DEC4.name
        runCatching { DayOrderScheduleMode.valueOf(raw) }.getOrDefault(DayOrderScheduleMode.FIRST_YEAR_DEC4)
    }

    val lastPortalSyncMsFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_PORTAL_SYNC_MS] ?: 0L
    }

    val globalReminderCadenceFlow: Flow<ReminderCadenceConfig> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.GLOBAL_REMINDER_CADENCE_JSON].orEmpty()
        decodeCadenceOrDefault(raw)
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val attendanceUpdatesEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ATTENDANCE_UPDATES_ENABLED] ?: true
    }

    val taskMoneyDeadlinesEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.TASK_MONEY_DEADLINES_ENABLED] ?: true
    }

    val welcomedRegisterIdFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.WELCOMED_REGISTER_ID] ?: ""
    }

    val pendingLoginVerificationFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PENDING_LOGIN_VERIFICATION] ?: false
    }

    val portalBackendModeFlow: Flow<PortalBackendMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.PORTAL_BACKEND_MODE]
        runCatching { PortalBackendMode.valueOf(raw ?: PortalBackendMode.AUTO.name) }
            .getOrDefault(PortalBackendMode.AUTO)
    }

    val portalSessionExpiredFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PORTAL_SESSION_EXPIRED] ?: false
    }

    val lastPortalEmailHintFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_PORTAL_EMAIL_HINT] ?: ""
    }

    val backgroundKeepAliveEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.BACKGROUND_KEEP_ALIVE_ENABLED] ?: true
    }

    val portalSessionDiagnosticsFlow: Flow<PortalSessionDiagnostics> = context.dataStore.data.map { prefs ->
        PortalSessionDiagnostics(
            sessionIssuedAtMs = prefs[Keys.SESSION_ISSUED_AT_MS] ?: 0L,
            lastPingEpochMs = prefs[Keys.LAST_PING_MS] ?: 0L,
            lastPingOutcome = prefs[Keys.LAST_PING_OUTCOME] ?: "",
            lastNetworkType = prefs[Keys.LAST_PING_NET_TYPE] ?: ""
        )
    }

    val previousCgpaFlow: Flow<Double?> = context.dataStore.data.map { prefs ->
        prefs[Keys.PREVIOUS_CGPA]
    }

    val completedCreditsFlow: Flow<Double?> = context.dataStore.data.map { prefs ->
        prefs[Keys.COMPLETED_CREDITS]
    }

    suspend fun setPortalBackendMode(mode: PortalBackendMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PORTAL_BACKEND_MODE] = mode.name
        }
    }

    suspend fun setPortalSessionExpired(expired: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PORTAL_SESSION_EXPIRED] = expired
        }
    }

    suspend fun setLastPortalEmailHint(email: String) {
        val clean = email.trim()
        if (!clean.contains('@')) return
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PORTAL_EMAIL_HINT] = clean
        }
    }

    suspend fun setBackgroundKeepAliveEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_KEEP_ALIVE_ENABLED] = enabled
        }
    }

    suspend fun recordSessionIssued(epochMs: Long, networkType: String) {
        val cleanNet = PortalSessionDiagnostics.sanitizeNetworkType(networkType)
        context.dataStore.edit { prefs ->
            prefs[Keys.SESSION_ISSUED_AT_MS] = epochMs.coerceAtLeast(0L)
            prefs[Keys.LAST_PING_MS] = epochMs.coerceAtLeast(0L)
            prefs[Keys.LAST_PING_OUTCOME] = "200 OK"
            prefs[Keys.LAST_PING_NET_TYPE] = cleanNet
        }
    }

    suspend fun recordKeepAlivePing(epochMs: Long, sanitizedOutcome: String, networkType: String) {
        val cleanOutcome = PortalSessionDiagnostics.sanitizeOutcome(sanitizedOutcome)
        val cleanNet = PortalSessionDiagnostics.sanitizeNetworkType(networkType)
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PING_MS] = epochMs.coerceAtLeast(0L)
            prefs[Keys.LAST_PING_OUTCOME] = cleanOutcome
            prefs[Keys.LAST_PING_NET_TYPE] = cleanNet
        }
    }

    suspend fun setPriorAcademicStats(cgpa: Double?, credits: Double?) {
        context.dataStore.edit { prefs ->
            if (cgpa != null && cgpa > 0.0) {
                prefs[Keys.PREVIOUS_CGPA] = cgpa.coerceIn(0.0, 10.0)
            } else {
                prefs.remove(Keys.PREVIOUS_CGPA)
            }
            if (credits != null && credits > 0.0) {
                prefs[Keys.COMPLETED_CREDITS] = credits.coerceAtLeast(0.0)
            } else {
                prefs.remove(Keys.COMPLETED_CREDITS)
            }
        }
    }

    private fun decodeCadenceOrDefault(raw: String): ReminderCadenceConfig {
        if (raw.isBlank()) return ReminderCadenceConfig()
        return runCatching { json.decodeFromString<ReminderCadenceConfig>(raw) }
            .getOrDefault(ReminderCadenceConfig())
    }

    suspend fun syncThemeMirror() {
        val mode = appearanceModeFlow.firstOrNull() ?: AppearanceMode.SYSTEM
        val preset = themePresetFlow.firstOrNull() ?: ThemePreset.ROYAL_VIOLET
        val cadence = globalReminderCadenceFlow.firstOrNull() ?: ReminderCadenceConfig()
        val deadlinesEnabled = taskMoneyDeadlinesEnabledFlow.firstOrNull() ?: true
        context.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MIRROR_APPEARANCE, mode.name)
            .putString(KEY_MIRROR_THEME_PRESET, preset.name)
            .putString(KEY_MIRROR_GLOBAL_CADENCE, json.encodeToString(cadence))
            .putBoolean(KEY_MIRROR_DEADLINES_ENABLED, deadlinesEnabled)
            .commit()
    }

    suspend fun setAppearanceMode(mode: AppearanceMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.APPEARANCE_MODE] = mode.name
        }
        context.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MIRROR_APPEARANCE, mode.name)
            .commit()
        SlateWidgetUpdater.updateAll(context)
    }

    suspend fun setThemePreset(preset: ThemePreset) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_PRESET] = preset.name
        }
        context.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MIRROR_THEME_PRESET, preset.name)
            .commit()
        SlateWidgetUpdater.updateAll(context)
    }

    suspend fun setLastEmail(email: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_EMAIL] = email.trim()
        }
    }

    suspend fun setCustomApiBaseUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_API_BASE_URL] = url.trim().trimEnd('/')
        }
    }

    suspend fun setSemesterStartDate(isoDate: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SEMESTER_START_DATE] = isoDate.trim()
        }
    }

    suspend fun setMessMenu(menu: List<DayMessMenu>) {
        val encoded = json.encodeToString(menu)
        context.dataStore.edit { prefs ->
            prefs[Keys.MESS_MENU_JSON] = encoded
        }
        SlateVaultStorage.atomicStore(context).writeAtomic(SlateVaultStorage.STORE_MESS, encoded)
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun clearMessMenuOverride() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.MESS_MENU_JSON)
        }
        val def = SrmMessMenuProvider.defaultWeeklyMenu()
        SlateVaultStorage.atomicStore(context)
            .writeAtomic(SlateVaultStorage.STORE_MESS, SlateVaultCodec.encodeMessMenu(def))
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    companion object {
        const val THEME_MIRROR_PREFS = "slate_theme_prefs"
        const val KEY_MIRROR_APPEARANCE = "appearance_mode"
        const val KEY_MIRROR_THEME_PRESET = "theme_preset"
        const val KEY_MIRROR_GLOBAL_CADENCE = "global_reminder_cadence_json"
        const val KEY_MIRROR_DEADLINES_ENABLED = "task_money_deadlines_enabled"
        const val KEY_MIRROR_RESOLVED_SET = "resolved_tokens_set"
        const val KEY_MIRROR_RESOLVED_PRESET = "resolved_theme_preset"
        const val KEY_MIRROR_RESOLVED_DARK = "resolved_is_dark"
        const val KEY_MIRROR_RESOLVED_ACCENT = "resolved_accent_argb"
        const val KEY_MIRROR_RESOLVED_ON_ACCENT = "resolved_on_accent_argb"
        const val KEY_MIRROR_RESOLVED_GLOW = "resolved_glow_argb"
        const val KEY_MIRROR_RESOLVED_SYS_ACCENT = "resolved_sys_accent_argb"

        fun mirrorResolvedThemeTokens(
            context: Context,
            preset: ThemePreset,
            isDark: Boolean,
            accentArgb: Int,
            onAccentArgb: Int,
            glowArgb: Int,
            systemAccentArgb: Int
        ) {
            context.applicationContext
                .getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_MIRROR_RESOLVED_SET, true)
                .putString(KEY_MIRROR_RESOLVED_PRESET, preset.name)
                .putBoolean(KEY_MIRROR_RESOLVED_DARK, isDark)
                .putInt(KEY_MIRROR_RESOLVED_ACCENT, accentArgb)
                .putInt(KEY_MIRROR_RESOLVED_ON_ACCENT, onAccentArgb)
                .putInt(KEY_MIRROR_RESOLVED_GLOW, glowArgb)
                .putInt(KEY_MIRROR_RESOLVED_SYS_ACCENT, systemAccentArgb)
                .apply()
        }

        fun getAppearanceModeSync(context: Context): AppearanceMode {
            val prefs = context.applicationContext.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_MIRROR_APPEARANCE, AppearanceMode.SYSTEM.name)
            return runCatching { AppearanceMode.valueOf(raw ?: AppearanceMode.SYSTEM.name) }
                .getOrDefault(AppearanceMode.SYSTEM)
        }

        fun getThemePresetSync(context: Context): ThemePreset {
            val prefs = context.applicationContext.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_MIRROR_THEME_PRESET, ThemePreset.ROYAL_VIOLET.name)
            return when (raw) {
                "AMOLED_WHITE_GRADIENT", "WHITE_BLACK_GRADIENT" -> ThemePreset.MONOCHROME
                else -> runCatching { ThemePreset.valueOf(raw ?: ThemePreset.ROYAL_VIOLET.name) }
                    .getOrDefault(ThemePreset.ROYAL_VIOLET)
            }
        }

        fun areTaskMoneyDeadlinesEnabledSync(context: Context): Boolean {
            val prefs = context.applicationContext.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            return prefs.getBoolean(KEY_MIRROR_DEADLINES_ENABLED, true)
        }

        fun getGlobalReminderCadenceSync(context: Context): ReminderCadenceConfig {
            val prefs = context.applicationContext.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_MIRROR_GLOBAL_CADENCE, null).orEmpty()
            if (raw.isBlank()) return ReminderCadenceConfig()
            return runCatching {
                Json { ignoreUnknownKeys = true }.decodeFromString<ReminderCadenceConfig>(raw)
            }.getOrDefault(ReminderCadenceConfig())
        }
    }

    suspend fun setPreClassRemindersEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRE_CLASS_REMINDERS_ENABLED] = enabled
        }
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun setOngoingClassNotificationEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ONGOING_CLASS_NOTIFICATION_ENABLED] = enabled
        }
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun setInAppLogoMode(mode: InAppLogoMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IN_APP_LOGO_MODE] = mode.name
        }
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun setLauncherIconMode(mode: LauncherIconMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_ICON_MODE] = mode.name
        }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HAPTIC_FEEDBACK_ENABLED] = enabled
        }
    }

    suspend fun setDayOrderScheduleMode(mode: DayOrderScheduleMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAY_ORDER_SCHEDULE_MODE] = mode.name
        }
        SlateWidgetUpdater.updateAll(context)
    }

    suspend fun setLastPortalSyncMs(epochMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PORTAL_SYNC_MS] = epochMs.coerceAtLeast(0L)
        }
    }

    suspend fun setGlobalReminderCadence(config: ReminderCadenceConfig) {
        val encoded = json.encodeToString(config)
        context.dataStore.edit { prefs ->
            prefs[Keys.GLOBAL_REMINDER_CADENCE_JSON] = encoded
        }
        context.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MIRROR_GLOBAL_CADENCE, encoded)
            .commit()
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setAttendanceUpdatesEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ATTENDANCE_UPDATES_ENABLED] = enabled
        }
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun setTaskMoneyDeadlinesEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TASK_MONEY_DEADLINES_ENABLED] = enabled
        }
        context.getSharedPreferences(THEME_MIRROR_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MIRROR_DEADLINES_ENABLED, enabled)
            .commit()
        SlateVaultStorage.scheduleMirrorFullVault(context)
    }

    suspend fun setWelcomedRegisterId(registerId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WELCOMED_REGISTER_ID] = registerId.trim()
        }
    }

    suspend fun setPendingLoginVerification(pending: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PENDING_LOGIN_VERIFICATION] = pending
        }
    }

    suspend fun restoreFromBackup(
        prefsBackup: SlatePreferencesBackup,
        messMenu: List<DayMessMenu>
    ) {
        context.dataStore.edit { prefs ->
            if (messMenu.isNotEmpty()) {
                val encodedMess = json.encodeToString(messMenu)
                prefs[Keys.MESS_MENU_JSON] = encodedMess
                SlateVaultStorage.atomicStore(context).writeAtomic(SlateVaultStorage.STORE_MESS, encodedMess)
            }
            prefsBackup.appearanceMode?.let { raw ->
                runCatching { AppearanceMode.valueOf(raw) }.getOrNull()?.let {
                    prefs[Keys.APPEARANCE_MODE] = it.name
                }
            }
            prefsBackup.themePreset?.let { raw ->
                runCatching { ThemePreset.valueOf(raw) }.getOrNull()?.let {
                    prefs[Keys.THEME_PRESET] = it.name
                }
            }
            prefsBackup.inAppLogoMode?.let { raw ->
                runCatching { InAppLogoMode.valueOf(raw) }.getOrNull()?.let {
                    prefs[Keys.IN_APP_LOGO_MODE] = it.name
                }
            }
            prefsBackup.launcherIconMode?.let { raw ->
                runCatching { LauncherIconMode.valueOf(raw) }.getOrNull()?.let {
                    prefs[Keys.LAUNCHER_ICON_MODE] = it.name
                }
            }
            prefsBackup.hapticFeedbackEnabled?.let {
                prefs[Keys.HAPTIC_FEEDBACK_ENABLED] = it
            }
            prefsBackup.dayOrderScheduleMode?.let { raw ->
                runCatching { DayOrderScheduleMode.valueOf(raw) }.getOrNull()?.let {
                    prefs[Keys.DAY_ORDER_SCHEDULE_MODE] = it.name
                }
            }
            prefsBackup.semesterStartDateIso?.let {
                prefs[Keys.SEMESTER_START_DATE] = it.trim()
            }
            prefsBackup.customApiBaseUrl?.let {
                prefs[Keys.CUSTOM_API_BASE_URL] = it.trim().trimEnd('/')
            }
            prefsBackup.globalReminderCadence?.let {
                prefs[Keys.GLOBAL_REMINDER_CADENCE_JSON] = json.encodeToString(it)
            }
            prefsBackup.preClassRemindersEnabled?.let {
                prefs[Keys.PRE_CLASS_REMINDERS_ENABLED] = it
            }
            prefsBackup.ongoingClassNotificationEnabled?.let {
                prefs[Keys.ONGOING_CLASS_NOTIFICATION_ENABLED] = it
            }
            prefsBackup.attendanceUpdatesEnabled?.let {
                prefs[Keys.ATTENDANCE_UPDATES_ENABLED] = it
            }
            prefsBackup.taskMoneyDeadlinesEnabled?.let {
                prefs[Keys.TASK_MONEY_DEADLINES_ENABLED] = it
            }
        }
        syncThemeMirror()
    }

    suspend fun clearPortalSpecificState() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.LAST_EMAIL)
            prefs.remove(Keys.LAST_PORTAL_SYNC_MS)
            prefs.remove(Keys.WELCOMED_REGISTER_ID)
            prefs.remove(Keys.PENDING_LOGIN_VERIFICATION)
            prefs.remove(Keys.PORTAL_BACKEND_MODE)
            prefs.remove(Keys.PORTAL_SESSION_EXPIRED)
            prefs.remove(Keys.LAST_PORTAL_EMAIL_HINT)
            prefs.remove(Keys.SESSION_ISSUED_AT_MS)
            prefs.remove(Keys.LAST_PING_MS)
            prefs.remove(Keys.LAST_PING_OUTCOME)
            prefs.remove(Keys.LAST_PING_NET_TYPE)
            prefs.remove(Keys.PREVIOUS_CGPA)
            prefs.remove(Keys.COMPLETED_CREDITS)
        }
    }
}
