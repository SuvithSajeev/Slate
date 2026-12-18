/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.domain

import java.net.URI
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap

/**
 * Security boundary validator for SRM Academia WebView navigation, OkHttp sync, and JS bridge invocation.
 */
object PortalUrlSecurity {

    private val TRUSTED_EXACT_HOSTS = setOf(
        "sp.srmist.edu.in",
        "academia.srmist.edu.in"
    )

    private val TRUSTED_DIRECTORY_HOSTS = setOf(
        "www.srmist.edu.in",
        "srmist.edu.in"
    )

    fun isTrustedPortalUrl(rawUrl: String?): Boolean {
        val uri = parseSafeHttpsUri(rawUrl) ?: return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host in TRUSTED_EXACT_HOSTS) return true
        return host.endsWith(".srmist.edu.in") && host.length > ".srmist.edu.in".length
    }

    fun isTrustedDirectoryUrl(rawUrl: String?): Boolean {
        val uri = parseSafeHttpsUri(rawUrl) ?: return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return host in TRUSTED_DIRECTORY_HOSTS
    }

    private fun parseSafeHttpsUri(rawUrl: String?): URI? {
        val candidate = rawUrl?.trim().orEmpty()
        if (candidate.isEmpty() || candidate.length > 2048) return null
        if (candidate.contains('\u0000') || candidate.any { it.isISOControl() }) return null

        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https") return null

        // Block userinfo credential confusion such as https://www.srmist.edu.in@evil.com/
        if (!uri.rawUserInfo.isNullOrEmpty() || !uri.userInfo.isNullOrEmpty()) return null
        return uri
    }

    fun isAboutBlank(rawUrl: String?): Boolean =
        rawUrl?.trim()?.equals("about:blank", ignoreCase = true) == true
}

/**
 * Hybrid background + foreground sync schedule rules:
 * - ON_START / ON_RESUME cooldown = 10 minutes
 * - WorkManager periodic keep-alive = daytime 08:00..20:59 local time, 15-minute interval + exponential backoff
 * - Background full data refresh staleness threshold = 60 minutes
 */
object PortalSyncPolicy {

    const val ON_START_COOLDOWN_MS: Long = 10L * 60L * 1000L
    const val FOREGROUND_KEEP_ALIVE_INTERVAL_MS: Long = 9L * 60L * 1000L
    const val FOREGROUND_KEEP_ALIVE_POLL_MS: Long = 60L * 1000L
    const val CLASS_END_SYNC_WARM_WINDOW_MS: Long = 15L * 60L * 1000L
    const val CLASS_END_SYNC_DELAY_MINUTES: Long = 8L
    const val WORKER_KEEP_ALIVE_INTERVAL_MINUTES: Long = 15L
    const val WORKER_INTERVAL_HOURS: Long = 1L
    const val BACKGROUND_DATA_REFRESH_INTERVAL_MS: Long = 60L * 60L * 1000L
    const val WORKER_BACKOFF_INITIAL_SECONDS: Long = 60L

    fun isDaytimeSyncWindow(localTime: LocalTime = LocalTime.now()): Boolean {
        return localTime.hour in 8..20
    }

    fun shouldTriggerOnStartSync(
        lastSyncEpochMs: Long,
        nowEpochMs: Long,
        hasSignedInSession: Boolean,
        isSyncInProgress: Boolean
    ): Boolean {
        if (!hasSignedInSession || isSyncInProgress) return false
        if (lastSyncEpochMs <= 0L) return true
        val elapsed = nowEpochMs - lastSyncEpochMs
        return elapsed < 0L || elapsed >= ON_START_COOLDOWN_MS
    }

    fun shouldRunForegroundKeepAlive(
        lastPortalTouchEpochMs: Long,
        nowEpochMs: Long,
        hasSignedInSession: Boolean,
        isSessionExpired: Boolean,
        isSyncInProgress: Boolean
    ): Boolean {
        if (!hasSignedInSession || isSessionExpired || isSyncInProgress) return false
        if (lastPortalTouchEpochMs <= 0L) return true
        val elapsed = nowEpochMs - lastPortalTouchEpochMs
        return elapsed < 0L || elapsed >= FOREGROUND_KEEP_ALIVE_INTERVAL_MS
    }

    fun shouldScheduleBackgroundKeepAlive(
        hasSignedInSession: Boolean,
        keepAliveEnabled: Boolean,
        isSessionExpired: Boolean
    ): Boolean = hasSignedInSession && keepAliveEnabled && !isSessionExpired

    fun shouldRunWorkerKeepAlive(
        isDaytime: Boolean,
        keepAliveEnabled: Boolean,
        hasSignedInSession: Boolean,
        isSessionExpired: Boolean
    ): Boolean = isDaytime && keepAliveEnabled && hasSignedInSession && !isSessionExpired

    fun shouldOpenLoginDirectlyOnManualSync(
        isSampleData: Boolean,
        hasResumableAuth: Boolean,
        isKnownExpired: Boolean,
        hasCustomApiUrl: Boolean,
        hasSavedCredentials: Boolean
    ): Boolean {
        if (isSampleData && !hasResumableAuth) return true
        return isKnownExpired && !hasCustomApiUrl && !hasSavedCredentials
    }

    fun shouldScheduleClassEndOpportunisticSync(
        lastPortalTouchEpochMs: Long,
        nowEpochMs: Long,
        hasSavedSession: Boolean,
        isValidInstructionalDay: Boolean,
        localTime: LocalTime = LocalTime.now()
    ): Boolean {
        if (!hasSavedSession || !isValidInstructionalDay) return false
        if (!isDaytimeSyncWindow(localTime)) return false
        if (lastPortalTouchEpochMs <= 0L) return false
        val elapsed = nowEpochMs - lastPortalTouchEpochMs
        return elapsed in 0L..CLASS_END_SYNC_WARM_WINDOW_MS
    }

    fun shouldFetchFullSnapshotInBackground(
        lastSyncEpochMs: Long,
        nowEpochMs: Long,
        forceRefresh: Boolean = false
    ): Boolean {
        if (forceRefresh || lastSyncEpochMs <= 0L) return true
        val elapsed = nowEpochMs - lastSyncEpochMs
        return elapsed < 0L || elapsed >= BACKGROUND_DATA_REFRESH_INTERVAL_MS
    }
}

/**
 * Defensive sanitizer & boundary validator for offline Vault JSON and Money/Tasks inputs.
 */
object SlateVaultSanitizer {

    const val MAX_VAULT_BYTES: Int = 2 * 1024 * 1024
    const val MAX_FIELD_CHARS: Int = 512
    const val MAX_MONETARY_VALUE: Double = 10_000_000.0

    fun isSafePayloadSize(rawJson: String): Boolean {
        return rawJson.isNotBlank() && rawJson.toByteArray(Charsets.UTF_8).size <= MAX_VAULT_BYTES
    }

    fun sanitizeMoneyAmount(value: Double, allowZero: Boolean = false): Double? {
        if (value.isNaN() || value.isInfinite()) return null
        if (if (allowZero) value < 0.0 else value <= 0.0) return null
        if (value > MAX_MONETARY_VALUE) return null
        return value
    }

    fun sanitizeWalletBalance(value: Double): Double {
        if (value.isNaN() || value.isInfinite() || value < 0.0) return 0.0
        return value.coerceAtMost(MAX_MONETARY_VALUE)
    }

    fun sanitizeText(raw: String, maxChars: Int = MAX_FIELD_CHARS): String {
        val cleaned = buildString(raw.length.coerceAtMost(maxChars)) {
            for (ch in raw) {
                if (length >= maxChars) break
                if (ch == '\n' || ch == '\t' || !ch.isISOControl()) {
                    append(ch)
                }
            }
        }
        return cleaned.trim()
    }

    fun containsForbiddenSecrets(rawJson: String): Boolean {
        val lower = rawJson.lowercase()
        val forbiddenKeys = listOf(
            "\"password\"",
            "\"portalpassword\"",
            "\"cookieheader\"",
            "\"jsessionid\"",
            "\"zccpn\"",
            "\"__session\""
        )
        return forbiddenKeys.any { lower.contains(it) }
    }
}

/**
 * Prevents duplicate writes caused by rapid multi-tap UI storms (e.g. 20 taps inside < 400ms).
 */
class ActionDebounceGate(private val windowMs: Long = 400L) {
    private val lastActionTimes = ConcurrentHashMap<String, Long>()

    fun tryAcquire(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        while (true) {
            val prev = lastActionTimes[key]
            if (prev != null && nowMs >= prev && (nowMs - prev) < windowMs) {
                return false
            }
            if (prev == null) {
                if (lastActionTimes.putIfAbsent(key, nowMs) == null) return true
            } else {
                if (lastActionTimes.replace(key, prev, nowMs)) return true
            }
        }
    }
}
