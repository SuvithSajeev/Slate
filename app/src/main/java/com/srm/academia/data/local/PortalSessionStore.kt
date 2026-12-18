/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.Keep
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide single-flight lock shared across foreground sync, WorkManager background sync,
 * and home-screen widget refreshes so concurrent requests never race or invalidate each other's session.
 */
object PortalSyncCoordinator {
    val mutex: Mutex = Mutex()
}

@Keep
@Serializable
internal data class PersistedCookieDto(
    val name: String,
    val value: String,
    val expiresAt: Long,
    val domain: String,
    val path: String,
    val secure: Boolean,
    val httpOnly: Boolean,
    val hostOnly: Boolean
)

/**
 * Pure-Kotlin cookie header merger/parser used when importing WebView CookieManager headers
 * across root (`/`), portal entry (`/srmiststudentportal/`), and home subpaths.
 */
object PortalCookieHeaderMerger {
    fun parseMergedPairs(vararg headers: String): Map<String, String> {
        val ordered = LinkedHashMap<String, String>()
        headers.forEach { raw ->
            if (raw.isBlank()) return@forEach
            raw.split(';')
                .map { it.trim() }
                .filter { it.contains('=') }
                .forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    val value = pair.substringAfter('=').trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        // Case-insensitive replace while keeping canonical latest cookie name/value
                        val existingKey = ordered.keys.firstOrNull { it.equals(name, ignoreCase = true) }
                        if (existingKey != null && existingKey != name) {
                            ordered.remove(existingKey)
                        }
                        ordered[name] = value
                    }
                }
        }
        return ordered
    }

    fun mergeToHeader(vararg headers: String): String =
        parseMergedPairs(*headers).entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/**
 * Disk-persisted OkHttp CookieJar for sp.srmist.edu.in so JSESSIONID and portal cookies
 * survive app restarts and can be silently validated on launch.
 */
class PersistentPortalCookieJar(context: Context) : CookieJar {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_COOKIES, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val cookieStore = ConcurrentHashMap<String, Cookie>()

    init {
        loadFromDisk()
    }

    @Synchronized
    private fun loadFromDisk() {
        val raw = prefs.getString(KEY_COOKIE_LIST, null).orEmpty()
        if (raw.isBlank()) return
        val dtos = runCatching { json.decodeFromString<List<PersistedCookieDto>>(raw) }
            .getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        for (dto in dtos) {
            if (dto.expiresAt < now) continue
            val builder = Cookie.Builder()
                .name(dto.name)
                .value(dto.value)
                .expiresAt(dto.expiresAt)
                .path(dto.path)
            if (dto.hostOnly) builder.hostOnlyDomain(dto.domain) else builder.domain(dto.domain)
            if (dto.secure) builder.secure()
            if (dto.httpOnly) builder.httpOnly()
            val cookie = builder.build()
            cookieStore[cookieKey(cookie)] = cookie
        }
    }

    @Synchronized
    private fun persistToDisk() {
        val now = System.currentTimeMillis()
        val dtos = cookieStore.values
            .filter { it.expiresAt >= now }
            .map { c ->
                PersistedCookieDto(
                    name = c.name,
                    value = c.value,
                    expiresAt = c.expiresAt,
                    domain = c.domain,
                    path = c.path,
                    secure = c.secure,
                    httpOnly = c.httpOnly,
                    hostOnly = c.hostOnly
                )
            }
        prefs.edit().putString(KEY_COOKIE_LIST, json.encodeToString(dtos)).commit()
    }

    private fun cookieKey(cookie: Cookie): String = "${cookie.domain.lowercase()}|${cookie.path}|${cookie.name.lowercase()}"

    private fun removeMatchingCookiesLocked(domain: String, name: String) {
        val iterator = cookieStore.entries.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next().value
            if (existing.domain.equals(domain, ignoreCase = true) &&
                existing.name.equals(name, ignoreCase = true)
            ) {
                iterator.remove()
            }
        }
    }

    private fun isTrustedCookieHost(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        return h.endsWith("srmist.edu.in") ||
            h == "zoho.com" ||
            h.endsWith(".zoho.com") ||
            h == "zoho.in" ||
            h.endsWith(".zoho.in")
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isTrustedCookieHost(url.host)) return
        val now = System.currentTimeMillis()
        for (cookie in cookies) {
            removeMatchingCookiesLocked(cookie.domain, cookie.name)
            val key = cookieKey(cookie)
            if (cookie.expiresAt >= now) {
                cookieStore[key] = cookie
            }
        }
        persistToDisk()
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isTrustedCookieHost(url.host)) return emptyList()
        val now = System.currentTimeMillis()
        val result = mutableListOf<Cookie>()
        var expiredRemoved = false
        val iterator = cookieStore.entries.iterator()
        while (iterator.hasNext()) {
            val cookie = iterator.next().value
            if (cookie.expiresAt < now) {
                iterator.remove()
                expiredRemoved = true
            } else if (cookie.matches(url)) {
                result += cookie
            }
        }
        if (expiredRemoved) persistToDisk()
        return result
    }

    @Synchronized
    fun importFromCookieManagerHeader(cookieHeader: String, domain: String = "sp.srmist.edu.in") {
        val merged = PortalCookieHeaderMerger.parseMergedPairs(cookieHeader)
        if (merged.isEmpty()) return
        merged.forEach { (name, value) ->
            removeMatchingCookiesLocked(domain, name)
            val cookie = Cookie.Builder()
                .name(name)
                .value(value)
                .hostOnlyDomain(domain)
                .path("/")
                .secure()
                .build()
            cookieStore[cookieKey(cookie)] = cookie
        }
        persistToDisk()
        recordPortalTouchMs()
    }

    @Synchronized
    fun replaceDomainCookies(domainSuffix: String, freshCookies: List<Cookie>) {
        val iterator = cookieStore.entries.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next().value
            if (existing.domain.endsWith(domainSuffix, ignoreCase = true)) {
                iterator.remove()
            }
        }
        val now = System.currentTimeMillis()
        for (cookie in freshCookies) {
            if (cookie.expiresAt >= now && cookie.domain.endsWith(domainSuffix, ignoreCase = true)) {
                removeMatchingCookiesLocked(cookie.domain, cookie.name)
                cookieStore[cookieKey(cookie)] = cookie
            }
        }
        persistToDisk()
        recordPortalTouchMs()
    }

    @Synchronized
    fun recordPortalTouchMs(epochMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_PORTAL_TOUCH_MS, epochMs).commit()
    }

    fun getLastPortalTouchMs(): Long = prefs.getLong(KEY_LAST_PORTAL_TOUCH_MS, 0L)

    @Synchronized
    fun saveWebViewUserAgent(userAgent: String) {
        val clean = userAgent.trim()
        if (clean.isBlank()) return
        prefs.edit().putString(KEY_WEBVIEW_UA, clean).commit()
    }

    fun getWebViewUserAgent(): String? =
        prefs.getString(KEY_WEBVIEW_UA, null)?.takeIf { it.isNotBlank() }

    @Synchronized
    fun hasSavedSession(): Boolean {
        val now = System.currentTimeMillis()
        return cookieStore.values.any { it.expiresAt >= now && isTrustedCookieHost(it.domain) }
    }

    @Synchronized
    fun toCookieHeader(): String {
        val now = System.currentTimeMillis()
        return cookieStore.values
            .filter { it.expiresAt >= now && isTrustedCookieHost(it.domain) }
            .distinctBy { it.name.lowercase() }
            .joinToString("; ") { "${it.name}=${it.value}" }
    }

    @Synchronized
    fun clear() {
        cookieStore.clear()
        prefs.edit()
            .remove(KEY_COOKIE_LIST)
            .remove(KEY_LAST_PORTAL_TOUCH_MS)
            .remove(KEY_WEBVIEW_UA)
            .commit()
    }

    companion object {
        private const val PREFS_COOKIES = "srm_portal_cookies"
        private const val KEY_COOKIE_LIST = "persisted_cookies_json"
        private const val KEY_LAST_PORTAL_TOUCH_MS = "last_portal_touch_ms"
        private const val KEY_WEBVIEW_UA = "webview_user_agent"

        @Volatile
        private var INSTANCE: PersistentPortalCookieJar? = null

        fun getInstance(context: Context): PersistentPortalCookieJar {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PersistentPortalCookieJar(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

/**
 * Wraps [PersistentPortalCookieJar] for silent background/cold-start OkHttp clients so
 * login/SSO redirects (`youLogin.jsp`, `LoginServlet`, `/slogin`, `accounts.zoho.*`) and
 * unauthorized 401/403 responses never overwrite persisted authenticated cookies on disk,
 * while valid 200 OK session/WAF cookie refreshes (such as `TS01840e13`) still persist.
 */
internal class GuardedSilentCookieJar(
    private val delegate: CookieJar
) : CookieJar {

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (shouldSkipResponseCookies(url.toString())) return
        delegate.saveFromResponse(url, cookies)
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        delegate.loadForRequest(url)

    companion object {
        fun shouldSkipResponseCookies(rawUrl: String, statusCode: Int = 200): Boolean {
            if (statusCode == 401 || statusCode == 403) return true
            val low = rawUrl.lowercase()
            return low.contains("youlogin.jsp") ||
                low.contains("loginservlet") ||
                low.contains("/slogin") ||
                low.contains("accounts.zoho.") ||
                low.contains("accounts.google.")
        }
    }
}

internal object PortalNetworkClassifier {
    fun detectNetworkType(context: Context?): String {
        if (context == null) return "Other"
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                ?: return@runCatching "Other"
            val active = cm.activeNetwork ?: return@runCatching "Offline"
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching "Offline"
            when {
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "Other"
                else -> "Offline"
            }
        }.getOrDefault("Other")
    }
}

/**
 * Manages disk-persisted sp.srmist.edu.in cookies and EncryptedSharedPreferences storage
 * for NetID and Password autofill inside the portal WebView.
 */
class PortalSessionStore(context: Context) {
    private val appContext = context.applicationContext
    val cookieJar: PersistentPortalCookieJar = PersistentPortalCookieJar.getInstance(appContext)

    private val securePrefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                PREFS_SECURE_CREDS,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            appContext.getSharedPreferences(PREFS_SECURE_CREDS_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    fun saveCredentials(netId: String, password: String) {
        val trimmedId = netId.trim()
        if (trimmedId.isBlank() || password.isEmpty()) return
        securePrefs.edit()
            .putString(KEY_NET_ID, trimmedId)
            .putString(KEY_PASSWORD, password)
            .apply()
    }

    fun getSavedCredentials(): Pair<String, String> {
        val netId = securePrefs.getString(KEY_NET_ID, "").orEmpty()
        val password = securePrefs.getString(KEY_PASSWORD, "").orEmpty()
        return netId to password
    }

    fun clearCredentials() {
        securePrefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_SECURE_CREDS = "srm_secure_portal_creds"
        private const val PREFS_SECURE_CREDS_FALLBACK = "srm_portal_creds_fallback"
        private const val KEY_NET_ID = "net_id"
        private const val KEY_PASSWORD = "password"
    }
}
