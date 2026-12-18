/*
- Copyright (c) 2026 Suvith Sajeev Nair
- Slate (com.suvith.slate) â€” Independent Student Productivity App
- All rights reserved.
 */
package com.srm.academia.data.remote

import android.util.Base64
import com.srm.academia.data.local.GuardedSilentCookieJar
import com.srm.academia.data.local.JsonBackupManager
import com.srm.academia.data.local.PersistentPortalCookieJar
import com.srm.academia.data.local.PortalBackendMode
import okhttp3.Cookie
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.domain.CourseLookupEntry
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.domain.TimetableCourseResolver
import kotlinx.serialization.json.jsonArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.JavaNetCookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.CookieManager
import java.net.CookiePolicy
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class ManualCaptchaRequiredException(
    message: String,
    val captchaBytes: ByteArray? = null
) : Exception(message)

sealed interface ScrapeOutcome {
    data class Success(val snapshot: AcademiaSnapshot) : ScrapeOutcome
    data class Failure(val message: String, val refreshedCaptchaBytes: ByteArray? = null) : ScrapeOutcome
}

enum class SilentSessionStatus {
    NO_SAVED_SESSION,
    SYNCED,
    EXPIRED,
    INVALID_CREDENTIALS,
    PARSE_ERROR,
    NETWORK_UNAVAILABLE
}

private sealed interface SyncAttemptOutcome {
    data class Synced(val snapshot: AcademiaSnapshot) : SyncAttemptOutcome
    data object Expired : SyncAttemptOutcome
    data object NetworkUnavailable : SyncAttemptOutcome
    data object ParseError : SyncAttemptOutcome
}

private enum class EndpointFetchStatus {
    OK,
    EXPIRED,
    NETWORK_ERROR,
    NOT_FOUND
}

private data class EndpointFetchResult(
    val status: EndpointFetchStatus,
    val html: String = ""
)

private class ReauthTempCookieJar : okhttp3.CookieJar {
    private val cookies = java.util.concurrent.ConcurrentHashMap<String, Cookie>()

    override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<Cookie>) {
        val now = System.currentTimeMillis()
        for (c in cookies) {
            val key = "${c.domain.lowercase()}|${c.path}|${c.name.lowercase()}"
            if (c.expiresAt < now) {
                this.cookies.remove(key)
            } else {
                this.cookies[key] = c
            }
        }
    }

    override fun loadForRequest(url: okhttp3.HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookies.values.filter { it.expiresAt >= now && it.matches(url) }
    }

    fun snapshotCookies(): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookies.values.filter { it.expiresAt >= now }
    }
}

data class KeepAlivePingResult(
    val status: SilentSessionStatus,
    val sanitizedOutcome: String
)

data class SilentSyncResult(
    val status: SilentSessionStatus,
    val snapshot: AcademiaSnapshot? = null
)

data class PortalLoginSession(
    val client: OkHttpClient,
    val resolvedLoginUrl: String,
    val formAction: String,
    val hiddenFields: Map<String, String>,
    val userFieldName: String,
    val passFieldName: String,
    val captchaFieldName: String?,
    val captchaImageUrl: String?,
    val captchaBytes: ByteArray?,
    val nonce: String? = null,
    val expectedDomain: String = "sp.srmist.edu.in",
    val domainTokenFieldName: String? = null,
    val captchaTimingFieldName: String? = null,
    val randomDelimiter: String = "1b3d",
    val loadedAtMs: Long = System.currentTimeMillis()
)

data class CaptchaLoadResult(
    val captchaBytes: ByteArray?,
    val captchaRequired: Boolean,
    val errorMessage: String? = null
)

/**
- Pure OkHttp + Jsoup API client targeting SRM's 1st-year Student Portal
- (https://sp.srmist.edu.in/srmiststudentportal) and optional Custom JSON REST APIs.
- Credentials and CAPTCHA input are used only in memory for the HTTPS request and never saved to disk.
 */
class SrmAcademiaScraper {

    private val json = Json { ignoreUnknownKeys = true }
    @Volatile
    private var activePortalSession: PortalLoginSession? = null

    private fun buildClient(useSrmPortalSslFallback: Boolean = true): OkHttpClient {
        val cookieManager = CookieManager().apply {
            setCookiePolicy(CookiePolicy.ACCEPT_ALL)
        }
        val builder = OkHttpClient.Builder()
            .cookieJar(JavaNetCookieJar(cookieManager))
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                if (original.header("User-Agent") == null) {
                    reqBuilder.header("User-Agent", MOBILE_CHROME_UA)
                }
                if (original.header("Accept") == null) {
                    reqBuilder.header(
                        "Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8"
                    )
                }
                if (original.header("Accept-Language") == null) {
                    reqBuilder.header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                }
                if (original.header("Referer") == null &&
                    original.url.host.endsWith("srmist.edu.in", ignoreCase = true)
                ) {
                    reqBuilder.header("Referer", SP_LOGIN_URL)
                }
                if (original.url.host.endsWith("srmist.edu.in", ignoreCase = true)) {
                    reqBuilder.header("Sec-CH-UA", "\"Not/A)Brand\";v=\"8\", \"Chromium\";v=\"126\", \"Google Chrome\";v=\"126\"")
                    reqBuilder.header("Sec-CH-UA-Mobile", "?1")
                    reqBuilder.header("Sec-CH-UA-Platform", "\"Android\"")
                }
                chain.proceed(reqBuilder.build())
            }

        if (useSrmPortalSslFallback) {
            builder.configureSrmPortalSsl()
        }
        return builder.build()
    }

    /**
- Fetches https://sp.srmist.edu.in/srmiststudentportal/students/loginManager/youLogin.jsp
- with a persistent JavaNetCookieJar, extracts hidden/CSRF form fields, and downloads
- the CAPTCHA image bytes using the same active JSESSIONID cookie.
     */
    suspend fun preparePortalLoginSession(reuseExistingCookies: Boolean = false): CaptchaLoadResult =
        withContext(Dispatchers.IO) {
            try {
                val existing = activePortalSession
                val client = if (reuseExistingCookies && existing != null) {
                    existing.client
                } else {
                    buildClient(useSrmPortalSslFallback = true)
                }

                // Load the main portal URL first to establish JSESSIONID & WAF cookies before fetching youLogin.jsp / CAPTCHA
                val (entryHtml, entryResolvedUrl) = fetchResponse(client, "$SP_PORTAL_BASE/")
                val (loginHtml, resolvedLoginUrl) = if (
                    entryResolvedUrl.contains("youLogin.jsp", ignoreCase = true) &&
                    entryHtml.contains("login_form", ignoreCase = true)
                ) {
                    entryHtml to entryResolvedUrl
                } else {
                    fetchResponse(client, SP_LOGIN_URL)
                }
                if (loginHtml.isBlank()) {
                    return@withContext CaptchaLoadResult(
                        captchaBytes = null,
                        captchaRequired = false,
                        errorMessage = "Empty login HTML returned from sp.srmist.edu.in."
                    )
                }

                val loginDoc = Jsoup.parse(loginHtml, resolvedLoginUrl)
                val loginForm = loginDoc.selectFirst("form#login_form")
                    ?: loginDoc.select("form").firstOrNull { form ->
                        form.select("input[type=password]").isNotEmpty()
                    }
                    ?: loginDoc.selectFirst("form")

                val formAction = loginForm?.absUrl("action")?.takeIf { it.isNotBlank() } ?: resolvedLoginUrl

                val hiddenFields = linkedMapOf<String, String>()
                loginForm?.select("input[type=hidden]")?.forEach { input ->
                    val name = input.attr("name").trim()
                    if (name.isNotBlank()) {
                        hiddenFields[name] = input.attr("value")
                    }
                }

                val userFieldName = loginForm?.selectFirst("input#username, input[name=username], input[name=login]")
                    ?.attr("name")?.takeIf { it.isNotBlank() }
                    ?: loginForm?.select("input[type=text], input[type=email]")
                        ?.firstOrNull { el ->
                            val n = el.attr("name").lowercase()
                            val tabIdx = el.attr("tabindex")
                            !n.contains("captcha") && !n.startsWith("ph_") && tabIdx != "-1"
                        }?.attr("name")?.takeIf { it.isNotBlank() }
                    ?: "username"

                val passFieldName = loginForm?.selectFirst("input#password, input[type=password]")
                    ?.attr("name")?.takeIf { it.isNotBlank() } ?: "password"

                val captchaInputEl = loginForm?.selectFirst("input#captcha, input[name=captcha]")
                    ?: loginForm?.select("input")?.firstOrNull { el ->
                        val n = el.attr("name").lowercase()
                        val id = el.attr("id").lowercase()
                        val ph = el.attr("placeholder").lowercase()
                        (n.contains("captcha") || id.contains("captcha") || ph.contains("captcha")) && !n.startsWith("ph_")
                    }
                val captchaFieldName = captchaInputEl?.attr("name")?.takeIf { it.isNotBlank() }
                    ?: if (loginHtml.contains("captcha", ignoreCase = true)) "captcha" else null

                // SRM's youLogin.jsp renders <img id="secure_captcha" data-src="/srmiststudentportal/SCaptchaServlet?ts=...&token=...">
                val captchaImgEl = loginDoc.selectFirst("img#secure_captcha")
                    ?: loginDoc.selectFirst("img[data-src*=SCaptchaServlet], img[data-src*=captcha]")
                    ?: loginDoc.selectFirst("#capimg, #captchaImg")
                    ?: loginDoc.select("img").firstOrNull { img ->
                        val src = (img.attr("data-src") + " " + img.attr("src")).lowercase()
                        val id = img.attr("id").lowercase()
                        val alt = img.attr("alt").lowercase()
                        src.contains("captcha") || id.contains("cap") || alt.contains("captcha")
                    }

                val rawDataSrc = captchaImgEl?.attr("data-src")?.trim().orEmpty()
                val rawSrc = captchaImgEl?.attr("src")?.trim().orEmpty()
                val chosenAttr = rawDataSrc.ifBlank { rawSrc }
                val captchaImageUrl = when {
                    chosenAttr.startsWith("data:image", ignoreCase = true) -> chosenAttr
                    rawDataSrc.isNotBlank() && captchaImgEl != null ->
                        captchaImgEl.absUrl("data-src").ifBlank { resolveRelativeUrl(resolvedLoginUrl, rawDataSrc) }
                    rawSrc.isNotBlank() && captchaImgEl != null ->
                        captchaImgEl.absUrl("src").ifBlank { resolveRelativeUrl(resolvedLoginUrl, rawSrc) }
                    captchaFieldName != null -> "$SP_PORTAL_BASE/SCaptchaServlet"
                    else -> null
                }

                // Extract SECURE_CONFIG metadata needed for X-Domain-Proof header & LoginServlet domain proof
                val nonce = Regex("""nonce\s*:\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)
                val expectedDomain = Regex("""expectedDomain\s*=\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)
                    ?: "sp.srmist.edu.in"
                val domainTokenField = Regex("""domainFieldName\s*=\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)
                val captchaTimingField = Regex("""captchaFieldName\s*=\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)
                val randomDelimiter = Regex("""randomDelimiter\s*=\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)
                    ?: "1b3d"

                if (captchaImageUrl == null) {
                    activePortalSession = PortalLoginSession(
                        client = client,
                        resolvedLoginUrl = resolvedLoginUrl,
                        formAction = formAction,
                        hiddenFields = hiddenFields,
                        userFieldName = userFieldName,
                        passFieldName = passFieldName,
                        captchaFieldName = captchaFieldName,
                        captchaImageUrl = null,
                        captchaBytes = null,
                        nonce = nonce,
                        expectedDomain = expectedDomain,
                        domainTokenFieldName = domainTokenField,
                        captchaTimingFieldName = captchaTimingField,
                        randomDelimiter = randomDelimiter
                    )
                    return@withContext CaptchaLoadResult(
                        captchaBytes = null,
                        captchaRequired = false,
                        errorMessage = "No CAPTCHA <img> tag found on youLogin.jsp"
                    )
                }

                val domainProof = nonce?.let {
                    Base64.encodeToString("$it:$expectedDomain".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                }
                val downloadResult = downloadImageBytes(client, captchaImageUrl, resolvedLoginUrl, domainProof)
                val captchaBytes = downloadResult.getOrNull()
                val downloadErr = downloadResult.exceptionOrNull()?.let {
                    it.localizedMessage ?: it.javaClass.simpleName
                }

                activePortalSession = PortalLoginSession(
                    client = client,
                    resolvedLoginUrl = resolvedLoginUrl,
                    formAction = formAction,
                    hiddenFields = hiddenFields,
                    userFieldName = userFieldName,
                    passFieldName = passFieldName,
                    captchaFieldName = captchaFieldName,
                    captchaImageUrl = captchaImageUrl,
                    captchaBytes = captchaBytes,
                    nonce = nonce,
                    expectedDomain = expectedDomain,
                    domainTokenFieldName = domainTokenField,
                    captchaTimingFieldName = captchaTimingField,
                    randomDelimiter = randomDelimiter
                )

                CaptchaLoadResult(
                    captchaBytes = captchaBytes,
                    captchaRequired = captchaFieldName != null || captchaBytes != null,
                    errorMessage = if (captchaBytes == null) {
                        downloadErr ?: "Failed to decode CAPTCHA image from $captchaImageUrl"
                    } else {
                        null
                    }
                )
            } catch (ex: Exception) {
                CaptchaLoadResult(
                    captchaBytes = null,
                    captchaRequired = false,
                    errorMessage = "${ex.javaClass.simpleName}: ${ex.localizedMessage ?: "Failed to load CAPTCHA"}"
                )
            }
        }

    /**
- Silently tests the persisted sp.srmist.edu.in JSESSIONID and scrapes fresh data
- if still authenticated, without showing any popup. If the portal session expired,
- attempts silent re-authentication under a fresh clean cookie jar (when permitted
- without CAPTCHA or via Custom JSON API), persists refreshed cookies, and retries once.
- Network errors, timeouts, 5xx, and parse errors NEVER trigger logout or wipe cookies.
     */
    suspend fun trySilentSessionSync(
        cookieJar: PersistentPortalCookieJar,
        fallbackUserId: String,
        savedCredentials: Pair<String, String>? = null,
        customApiBaseUrl: String = "",
        backendMode: PortalBackendMode = PortalBackendMode.ACADEMIA
    ): SilentSyncResult = withContext(Dispatchers.IO) {
        val hasCreds = !savedCredentials?.first.isNullOrBlank() && !savedCredentials?.second.isNullOrEmpty()
        val hasCookies = cookieJar.hasSavedSession()
        if (!hasCookies && !hasCreds) {
            return@withContext SilentSyncResult(SilentSessionStatus.NO_SAVED_SESSION)
        }

        val silentClient = buildSilentClient(cookieJar)
        if (hasCookies && backendMode != PortalBackendMode.STUDENT_PORTAL) {
            val zohoSnapshot = runCatching {
                ZohoAcademiaScraper(cookieJar, silentClient).tryScrapeSilent()
            }.getOrNull()
            if (zohoSnapshot != null) {
                return@withContext SilentSyncResult(SilentSessionStatus.SYNCED, zohoSnapshot)
            }
        }
        if (hasCookies && backendMode != PortalBackendMode.ACADEMIA) {
            when (val primary = performSilentPortalFetch(silentClient, fallbackUserId)) {
                is SyncAttemptOutcome.Synced ->
                    return@withContext SilentSyncResult(SilentSessionStatus.SYNCED, primary.snapshot)
                SyncAttemptOutcome.NetworkUnavailable ->
                    return@withContext SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
                SyncAttemptOutcome.ParseError ->
                    return@withContext SilentSyncResult(SilentSessionStatus.PARSE_ERROR)
                SyncAttemptOutcome.Expired -> Unit
            }
        }

        // Session expired (or custom API refresh): try Custom JSON API if configured
        if (customApiBaseUrl.isNotBlank() && hasCreds) {
            val netId = savedCredentials!!.first
            val pwd = savedCredentials.second
            return@withContext when (val customOutcome = fetchFromCustomJsonApi(customApiBaseUrl, netId, pwd)) {
                is ScrapeOutcome.Success -> SilentSyncResult(SilentSessionStatus.SYNCED, customOutcome.snapshot)
                is ScrapeOutcome.Failure -> {
                    val msg = customOutcome.message.lowercase()
                    if (msg.contains("unauthorized") || msg.contains("invalid credentials") || msg.contains("401")) {
                        cookieJar.clear()
                        SilentSyncResult(SilentSessionStatus.INVALID_CREDENTIALS)
                    } else {
                        SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
                    }
                }
            }
        }

        if (!hasCreds) {
            return@withContext SilentSyncResult(SilentSessionStatus.EXPIRED)
        }

        if (backendMode != PortalBackendMode.STUDENT_PORTAL) {
            var accountNotFoundOnZoho = false
            val zohoOutcome = try {
                ZohoAcademiaScraper(cookieJar, silentClient)
                    .loginAndScrape(savedCredentials!!.first, savedCredentials.second)
            } catch (_: ZohoChallengeRequiredException) {
                return@withContext SilentSyncResult(SilentSessionStatus.EXPIRED)
            }
            when (zohoOutcome) {
                is ScrapeOutcome.Success ->
                    return@withContext SilentSyncResult(SilentSessionStatus.SYNCED, zohoOutcome.snapshot)
                is ScrapeOutcome.Failure -> {
                    val msg = zohoOutcome.message
                    if (msg.contains("Account not found", ignoreCase = true) ||
                        msg.contains("not available", ignoreCase = true)
                    ) {
                        accountNotFoundOnZoho = true
                    } else if (msg.contains("Incorrect password", ignoreCase = true)) {
                        return@withContext SilentSyncResult(SilentSessionStatus.INVALID_CREDENTIALS)
                    } else if (backendMode == PortalBackendMode.ACADEMIA) {
                        return@withContext SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
                    }
                }
            }
            if (backendMode == PortalBackendMode.ACADEMIA && !accountNotFoundOnZoho) {
                return@withContext SilentSyncResult(SilentSessionStatus.EXPIRED)
            }
        }

        val ocrOutcome = try {
            syncWithStudentPortalAutoOcr(
                registerOrNetId = savedCredentials!!.first.substringBefore('@'),
                password = savedCredentials.second,
                persistToCookieJar = cookieJar
            )
        } catch (_: ManualCaptchaRequiredException) {
            null
        }
        if (ocrOutcome is ScrapeOutcome.Success) {
            return@withContext SilentSyncResult(SilentSessionStatus.SYNCED, ocrOutcome.snapshot)
        }

        val reauthResult = attemptSilentPortalReLogin(
            targetCookieJar = cookieJar,
            netId = savedCredentials!!.first,
            password = savedCredentials.second
        )
        if (reauthResult != null) {
            return@withContext reauthResult
        }

        // Refreshed cookies persisted â€” retry the portal fetch ONCE
        val retryClient = buildSilentClient(cookieJar)
        when (val retry = performSilentPortalFetch(retryClient, fallbackUserId)) {
            is SyncAttemptOutcome.Synced -> SilentSyncResult(SilentSessionStatus.SYNCED, retry.snapshot)
            SyncAttemptOutcome.NetworkUnavailable -> SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
            SyncAttemptOutcome.ParseError -> SilentSyncResult(SilentSessionStatus.PARSE_ERROR)
            SyncAttemptOutcome.Expired -> SilentSyncResult(SilentSessionStatus.EXPIRED)
        }
    }

    /**
- Lightweight single-request keep-alive ping against HRDSystem.jsp using the persisted
- CookieJar (without scraping Profile, Attendance, Marks, or Timetable).
- Never clears cookies or saved credentials on any outcome.
     */
    suspend fun pingKeepAlive(cookieJar: PersistentPortalCookieJar): SilentSessionStatus =
        pingKeepAliveDetailed(cookieJar).status

    suspend fun pingKeepAliveDetailed(cookieJar: PersistentPortalCookieJar): KeepAlivePingResult =
        withContext(Dispatchers.IO) {
            if (!cookieJar.hasSavedSession()) {
                return@withContext KeepAlivePingResult(SilentSessionStatus.NO_SAVED_SESSION, "paused")
            }
            val client = buildSilentClient(cookieJar)
            val req = Request.Builder()
                .url(SP_HOME_URL)
                .get()
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Referer", "$SP_PORTAL_BASE/")
                .build()

            val (statusCode, finalUrl, html) = try {
                client.newCall(req).execute().use { resp ->
                    Triple(resp.code, resp.request.url.toString(), resp.body?.string().orEmpty())
                }
            } catch (_: java.io.IOException) {
                return@withContext KeepAlivePingResult(SilentSessionStatus.NETWORK_UNAVAILABLE, "network")
            } catch (_: Exception) {
                return@withContext KeepAlivePingResult(SilentSessionStatus.NETWORK_UNAVAILABLE, "network")
            }

            if (statusCode >= 500) {
                return@withContext KeepAlivePingResult(SilentSessionStatus.NETWORK_UNAVAILABLE, "5xx")
            }
            if (isPrimaryPortalExpired(statusCode, finalUrl, html)) {
                val label = when {
                    statusCode == 401 -> "401"
                    else -> "youLogin.jsp"
                }
                return@withContext KeepAlivePingResult(SilentSessionStatus.EXPIRED, label)
            }
            if (statusCode == 403) {
                return@withContext KeepAlivePingResult(SilentSessionStatus.PARSE_ERROR, "403")
            }
            if (isLikelyPortalErrorOrCaptiveHtml(html)) {
                return@withContext KeepAlivePingResult(SilentSessionStatus.PARSE_ERROR, "parse_error")
            }
            KeepAlivePingResult(SilentSessionStatus.SYNCED, "200 OK")
        }

    private fun isPrimaryPortalExpired(statusCode: Int, finalUrl: String, html: String): Boolean {
        if (statusCode == 401) return true
        // HTTP 403 without a login redirect or login HTML can be transient WAF throttling;
        // only classify as EXPIRED when URL or body confirms a login redirect/form.
        if (statusCode == 403) {
            return isExpiredSessionResponse(200, finalUrl, html)
        }
        return isExpiredSessionResponse(statusCode, finalUrl, html)
    }

    private fun buildSilentClient(cookieJar: okhttp3.CookieJar): OkHttpClient {
        val persistentJar = cookieJar as? PersistentPortalCookieJar
        val resolvedUa = persistentJar?.getWebViewUserAgent()?.takeIf { it.isNotBlank() } ?: MOBILE_CHROME_UA
        val effectiveJar = if (persistentJar != null) GuardedSilentCookieJar(persistentJar) else cookieJar
        return OkHttpClient.Builder()
            .cookieJar(effectiveJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                if (original.header("User-Agent") == null) {
                    reqBuilder.header("User-Agent", resolvedUa)
                }
                if (original.header("Accept") == null) {
                    reqBuilder.header(
                        "Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8"
                    )
                }
                if (original.header("Accept-Language") == null) {
                    reqBuilder.header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                }
                if (original.header("Referer") == null &&
                    original.url.host.endsWith("srmist.edu.in", ignoreCase = true)
                ) {
                    reqBuilder.header("Referer", SP_HOME_URL)
                }
                chain.proceed(reqBuilder.build())
            }
            .apply {
                if (persistentJar != null) {
                    addNetworkInterceptor { chain ->
                        val response = chain.proceed(chain.request())
                        val reqUrl = response.request.url.toString()
                        if (GuardedSilentCookieJar.shouldSkipResponseCookies(reqUrl, response.code)) {
                            response.newBuilder()
                                .removeHeader("Set-Cookie")
                                .build()
                        } else {
                            response
                        }
                    }
                }
            }
            .configureSrmPortalSsl()
            .build()
    }

    private fun performSilentPortalFetch(
        silentClient: OkHttpClient,
        fallbackUserId: String
    ): SyncAttemptOutcome {
        val homeReq = Request.Builder()
            .url(SP_HOME_URL)
            .get()
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Referer", "$SP_PORTAL_BASE/")
            .build()

        val (statusCode, finalUrl, homeHtml) = try {
            silentClient.newCall(homeReq).execute().use { resp ->
                Triple(resp.code, resp.request.url.toString(), resp.body?.string().orEmpty())
            }
        } catch (_: java.io.IOException) {
            return SyncAttemptOutcome.NetworkUnavailable
        } catch (_: Exception) {
            return SyncAttemptOutcome.NetworkUnavailable
        }

        if (statusCode >= 500) {
            return SyncAttemptOutcome.NetworkUnavailable
        }
        if (isPrimaryPortalExpired(statusCode, finalUrl, homeHtml)) {
            return SyncAttemptOutcome.Expired
        }
        if (statusCode == 403 || isLikelyPortalErrorOrCaptiveHtml(homeHtml)) {
            return SyncAttemptOutcome.NetworkUnavailable
        }

        return scrapeAuthenticatedPortalWithClient(
            client = silentClient,
            cookieHeader = "",
            portalHomeHtml = homeHtml,
            fallbackUserId = fallbackUserId
        )
    }

    /**
- Attempts silent form re-authentication using a fresh temporary cookie jar (never sending stale/expired
- SRM or Zoho cookies) and a newly fetched login/CSRF token.
- Returns null when re-login succeeded and refreshed cookies were persisted; otherwise returns the exact
- non-destructive [SilentSyncResult] error classification.
     */
    private fun attemptSilentPortalReLogin(
        targetCookieJar: PersistentPortalCookieJar,
        netId: String,
        password: String
    ): SilentSyncResult? {
        val cleanUserId = if (netId.trim().endsWith("@srmist.edu.in", ignoreCase = true)) {
            netId.trim().substringBefore("@")
        } else {
            netId.trim()
        }
        if (cleanUserId.isBlank() || password.isEmpty()) {
            return SilentSyncResult(SilentSessionStatus.EXPIRED)
        }

        val tempJar = ReauthTempCookieJar()
        val reauthClient = buildSilentClient(tempJar)

        val (entryStatus, entryUrl, entryHtml) = try {
            reauthClient.newCall(
                Request.Builder()
                    .url("$SP_PORTAL_BASE/")
                    .header("User-Agent", MOBILE_CHROME_UA)
                    .build()
            ).execute().use { r ->
                Triple(r.code, r.request.url.toString(), r.body?.string().orEmpty())
            }
        } catch (_: java.io.IOException) {
            return SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
        }

        if (entryStatus >= 500) {
            return SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
        }

        val (loginStatus, resolvedLoginUrl, loginHtml) = if (
            entryUrl.contains("youLogin.jsp", ignoreCase = true) &&
            entryHtml.contains("login_form", ignoreCase = true)
        ) {
            Triple(entryStatus, entryUrl, entryHtml)
        } else {
            try {
                reauthClient.newCall(
                    Request.Builder()
                        .url(SP_LOGIN_URL)
                        .header("User-Agent", MOBILE_CHROME_UA)
                        .header("Referer", "$SP_PORTAL_BASE/")
                        .build()
                ).execute().use { r ->
                    Triple(r.code, r.request.url.toString(), r.body?.string().orEmpty())
                }
            } catch (_: java.io.IOException) {
                return SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
            }
        }

        if (loginStatus >= 500 || loginHtml.isBlank()) {
            return SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
        }

        val loginDoc = Jsoup.parse(loginHtml, resolvedLoginUrl)
        val loginForm = loginDoc.selectFirst("form#login_form")
            ?: loginDoc.select("form").firstOrNull { it.select("input[type=password]").isNotEmpty() }
            ?: loginDoc.selectFirst("form")
            ?: return SilentSyncResult(SilentSessionStatus.EXPIRED)

        val hasCaptchaInput = loginForm.select("input").any { el ->
            val n = el.attr("name").lowercase()
            val id = el.attr("id").lowercase()
            val ph = el.attr("placeholder").lowercase()
            (n.contains("captcha") || id.contains("captcha") || ph.contains("captcha")) && !n.startsWith("ph_")
        }
        val hasCaptchaImg = loginDoc.selectFirst("img#secure_captcha, img[data-src*=SCaptchaServlet], img[data-src*=captcha], #capimg, #captchaImg") != null
        if (hasCaptchaInput || hasCaptchaImg || containsActiveCaptcha(loginHtml)) {
            // Do not bypass/solve human CAPTCHA; keep saved credentials & cached data intact.
            return SilentSyncResult(SilentSessionStatus.EXPIRED)
        }

        val formAction = loginForm.absUrl("action").takeIf { it.isNotBlank() } ?: resolvedLoginUrl
        val formBuilder = FormBody.Builder()
        loginForm.select("input[type=hidden]").forEach { input ->
            val name = input.attr("name").trim()
            if (name.isNotBlank()) formBuilder.add(name, input.attr("value"))
        }
        val userFieldName = loginForm.selectFirst("input#username, input[name=username], input[name=login]")
            ?.attr("name")?.takeIf { it.isNotBlank() } ?: "username"
        val passFieldName = loginForm.selectFirst("input#password, input[type=password]")
            ?.attr("name")?.takeIf { it.isNotBlank() } ?: "password"
        formBuilder.add(userFieldName, cleanUserId)
        formBuilder.add(passFieldName, password)

        val expectedDomain = Regex("""expectedDomain\s*=\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)
            ?: "sp.srmist.edu.in"
        Regex("""domainFieldName\s*=\s*'([^']+)'""").find(loginHtml)?.groupValues?.getOrNull(1)?.let { fieldName ->
            val encodedHost = Base64.encodeToString(expectedDomain.reversed().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            formBuilder.add(fieldName, encodedHost)
        }

        val postRequest = Request.Builder()
            .url(formAction)
            .header("User-Agent", MOBILE_CHROME_UA)
            .header("Referer", resolvedLoginUrl)
            .header("Origin", SP_ORIGIN)
            .post(formBuilder.build())
            .build()

        val (postStatus, postFinalUrl, postHtml) = try {
            reauthClient.newCall(postRequest).execute().use { r ->
                Triple(r.code, r.request.url.toString(), r.body?.string().orEmpty())
            }
        } catch (_: java.io.IOException) {
            return SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
        }

        if (postStatus >= 500) {
            return SilentSyncResult(SilentSessionStatus.NETWORK_UNAVAILABLE)
        }
        if (hasExplicitInvalidCredentials(postHtml)) {
            targetCookieJar.clear()
            return SilentSyncResult(SilentSessionStatus.INVALID_CREDENTIALS)
        }
        if (isExpiredSessionResponse(postStatus, postFinalUrl, postHtml)) {
            return SilentSyncResult(SilentSessionStatus.EXPIRED)
        }

        val freshCookies = tempJar.snapshotCookies()
        if (freshCookies.isEmpty()) {
            return SilentSyncResult(SilentSessionStatus.EXPIRED)
        }
        targetCookieJar.replaceDomainCookies("srmist.edu.in", freshCookies)
        return null
    }

    private fun scrapeAuthenticatedPortalWithClient(
        client: OkHttpClient,
        cookieHeader: String,
        portalHomeHtml: String,
        fallbackUserId: String
    ): SyncAttemptOutcome {
        return try {
            val discoveredLinks = discoverPortalLinks(portalHomeHtml, SP_PORTAL_BASE)
            val profileUrl = discoveredLinks.firstOrNull {
                it.contains("Personal", ignoreCase = true) || it.contains("Profile", ignoreCase = true)
            } ?: SP_PROFILE_URL
            val attendanceUrl = discoveredLinks.firstOrNull { it.contains("Attendance", ignoreCase = true) }
                ?: SP_ATTENDANCE_URL
            val marksUrl = discoveredLinks.firstOrNull {
                it.contains("Mark", ignoreCase = true) || it.contains("Internal", ignoreCase = true)
            } ?: SP_MARKS_URL
            val timetableUrl = discoveredLinks.firstOrNull {
                it.contains("TimeTable", ignoreCase = true) || it.contains("Timetable", ignoreCase = true)
            } ?: SP_TIMETABLE_URL
            val courseDetailsUrl = discoveredLinks.firstOrNull {
                (it.contains("Course", ignoreCase = true) || it.contains("Curriculum", ignoreCase = true) || it.contains("Credit", ignoreCase = true)) &&
                    !it.contains("Attendance", ignoreCase = true) &&
                    !it.contains("Mark", ignoreCase = true) &&
                    !it.contains("TimeTable", ignoreCase = true)
            }

            val profileRes = fetchEndpointDetailed(client, cookieHeader, listOf(profileUrl, SP_PROFILE_URL, SP_PROFILE_ALT_URL))
            val attRes = fetchEndpointDetailed(client, cookieHeader, listOf(attendanceUrl, SP_ATTENDANCE_URL, SP_ATTENDANCE_ALT_URL))
            val marksRes = fetchEndpointDetailed(client, cookieHeader, listOf(marksUrl, SP_MARKS_URL, SP_MARKS_ALT_URL))
            val ttRes = fetchEndpointDetailed(client, cookieHeader, listOf(timetableUrl, SP_TIMETABLE_URL, SP_TIMETABLE_ALT_URL))
            val courseRes = if (!courseDetailsUrl.isNullOrBlank()) {
                fetchEndpointDetailed(client, cookieHeader, listOf(courseDetailsUrl))
            } else {
                EndpointFetchResult(EndpointFetchStatus.NOT_FOUND)
            }

            val subStatuses = listOf(profileRes.status, attRes.status, marksRes.status, ttRes.status)
            val coreStatuses = listOf(attRes.status, marksRes.status, ttRes.status)

            val profileHtml = profileRes.html
            val attendanceHtml = attRes.html
            val marksHtml = marksRes.html
            val timetableHtml = ttRes.html
            val courseDetailsHtml = courseRes.html

            val combinedLegendHtml = listOf(timetableHtml, portalHomeHtml, attendanceHtml, marksHtml, courseDetailsHtml)
                .filter { it.isNotBlank() }
                .joinToString("\n")

            val rawAttendance = parseAttendanceHtml(attendanceHtml).ifEmpty { parseAttendanceHtml(portalHomeHtml) }
            val baseMarks = parseMarksHtml(marksHtml)
                .ifEmpty { parseMarksHtml(attendanceHtml) }
                .ifEmpty { parseMarksHtml(portalHomeHtml) }
            val rawMarks = mergeComponentWiseMarks(
                baseMarks,
                fetchComponentWiseMarksMap(client, cookieHeader, marksHtml, attendanceHtml, portalHomeHtml)
            )
            val legendMeta = extractCourseLegend(combinedLegendHtml)
            val parsedAttendance = enrichAttendanceMetadata(rawAttendance, legendMeta, rawMarks)
            val parsedMarks = enrichMarksMetadata(rawMarks, legendMeta, parsedAttendance)
            val parsedTimetable = parseTimetableHtml(
                html = timetableHtml,
                attendance = parsedAttendance,
                marks = parsedMarks,
                extraLegendHtml = combinedLegendHtml
            ).ifEmpty {
                parseTimetableHtml(
                    html = portalHomeHtml,
                    attendance = parsedAttendance,
                    marks = parsedMarks,
                    extraLegendHtml = combinedLegendHtml
                )
            }
            val parsedProfile = parseProfileHtml(
                html = listOf(profileHtml, attendanceHtml, portalHomeHtml)
                    .filter { it.isNotBlank() }
                    .joinToString("\n"),
                fallbackId = fallbackUserId
            )

            if (parsedAttendance.isEmpty() && parsedMarks.isEmpty() && parsedTimetable.isEmpty() && profileHtml.isBlank()) {
                return when {
                    coreStatuses.all { it == EndpointFetchStatus.EXPIRED } -> SyncAttemptOutcome.Expired
                    subStatuses.any { it == EndpointFetchStatus.NETWORK_ERROR } -> SyncAttemptOutcome.NetworkUnavailable
                    else -> SyncAttemptOutcome.ParseError
                }
            }

            val livePortalDo = extractPortalDayOrder(portalHomeHtml) ?: extractPortalDayOrder(timetableHtml)
            val today = LocalDate.now()
            val todayStatus = SrmDayOrderEngine.resolveTodayStatus(today = today, livePortalDayOrder = livePortalDo)
            val calendarDays = SrmDayOrderEngine.buildMonthCalendar(today = today, livePortalTodayDo = todayStatus.dayOrder)

            SyncAttemptOutcome.Synced(
                AcademiaSnapshot(
                    profile = parsedProfile,
                    attendance = parsedAttendance,
                    marks = parsedMarks,
                    timetable = parsedTimetable,
                    calendarDays = calendarDays,
                    timeline = SemesterTimeline(
                        semesterStartLabel = "Sem Start",
                        lastWorkingDayLabel = "Dec 7",
                        currentDayOrder = todayStatus.dayOrder ?: 0,
                        totalInstructionalDays = 90,
                        completedInstructionalDays = 66,
                        remainingHolidays = calendarDays.count { it.isHoliday }
                    ),
                    lastSyncedEpochMs = System.currentTimeMillis(),
                    isSampleData = false
                )
            )
        } catch (_: java.io.IOException) {
            SyncAttemptOutcome.NetworkUnavailable
        } catch (_: Exception) {
            SyncAttemptOutcome.ParseError
        }
    }

    private fun fetchEndpointDetailed(
        client: OkHttpClient,
        cookieHeader: String,
        candidates: List<String>
    ): EndpointFetchResult {
        var sawNetworkError = false
        var sawExpired = false
        for (url in candidates.distinct()) {
            val req = Request.Builder()
                .url(url)
                .apply {
                    if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                }
                .header("Referer", SP_HOME_URL)
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    val finalUrl = resp.request.url.toString()
                    val code = resp.code
                    val html = resp.body?.string().orEmpty()
                    if (code >= 500) {
                        sawNetworkError = true
                        return@use
                    }
                    if (isExpiredSessionResponse(code, finalUrl, html)) {
                        sawExpired = true
                        return@use
                    }
                    if (resp.isSuccessful && html.isNotBlank() && !html.contains("404 Not Found", ignoreCase = true)) {
                        return EndpointFetchResult(EndpointFetchStatus.OK, html)
                    }
                }
            } catch (_: java.io.IOException) {
                sawNetworkError = true
            }
        }
        return when {
            sawExpired -> EndpointFetchResult(EndpointFetchStatus.EXPIRED)
            sawNetworkError -> EndpointFetchResult(EndpointFetchStatus.NETWORK_ERROR)
            else -> EndpointFetchResult(EndpointFetchStatus.NOT_FOUND)
        }
    }

    /**
- Fetches Student Profile, Attendance, Marks, and Timetable using authenticated cookies
- obtained from the background WebView login session. Also accepts pre-fetched HTML pages
- (e.g. via same-origin WebView fetch fallback when campus Wi-Fi blocks OkHttp TLS).
     */
    suspend fun fetchWithAuthenticatedSession(
        userId: String,
        cookieHeader: String,
        portalHomeHtml: String,
        prefetchedProfileHtml: String = "",
        prefetchedAttendanceHtml: String = "",
        prefetchedMarksHtml: String = "",
        prefetchedTimetableHtml: String = "",
        clientOverride: OkHttpClient? = null,
        onProgress: (String) -> Unit = {}
    ): ScrapeOutcome = withContext(Dispatchers.IO) {
        try {
            if (isLikelyPortalErrorOrCaptiveHtml(portalHomeHtml) &&
                prefetchedAttendanceHtml.isBlank() &&
                prefetchedMarksHtml.isBlank() &&
                prefetchedTimetableHtml.isBlank()
            ) {
                return@withContext ScrapeOutcome.Failure(
                    "Portal session interrupted (captive portal or login screen). Preserving cached data."
                )
            }

            val client = clientOverride ?: buildClient(useSrmPortalSslFallback = true)
            val discoveredLinks = discoverPortalLinks(portalHomeHtml, SP_PORTAL_BASE)

            val profileUrl = discoveredLinks.firstOrNull {
                it.contains("Personal", ignoreCase = true) || it.contains("Profile", ignoreCase = true)
            } ?: SP_PROFILE_URL
            val attendanceUrl = discoveredLinks.firstOrNull { it.contains("Attendance", ignoreCase = true) }
                ?: SP_ATTENDANCE_URL
            val marksUrl = discoveredLinks.firstOrNull {
                it.contains("Mark", ignoreCase = true) || it.contains("Internal", ignoreCase = true)
            } ?: SP_MARKS_URL
            val timetableUrl = discoveredLinks.firstOrNull {
                it.contains("TimeTable", ignoreCase = true) || it.contains("Timetable", ignoreCase = true)
            } ?: SP_TIMETABLE_URL
            val courseDetailsUrl = discoveredLinks.firstOrNull {
                (it.contains("Course", ignoreCase = true) || it.contains("Curriculum", ignoreCase = true) || it.contains("Credit", ignoreCase = true)) &&
                    !it.contains("Attendance", ignoreCase = true) &&
                    !it.contains("Mark", ignoreCase = true) &&
                    !it.contains("TimeTable", ignoreCase = true)
            }

            onProgress("Fetching Student Profile...")
            val profileHtml = prefetchedProfileHtml.ifBlank {
                fetchEndpointWithCookieFallback(client, cookieHeader, listOf(profileUrl, SP_PROFILE_URL, SP_PROFILE_ALT_URL))
            }

            onProgress("Fetching Attendance & Internal Marks...")
            val attendanceHtml = prefetchedAttendanceHtml.ifBlank {
                fetchEndpointWithCookieFallback(client, cookieHeader, listOf(attendanceUrl, SP_ATTENDANCE_URL, SP_ATTENDANCE_ALT_URL))
            }
            val marksHtml = prefetchedMarksHtml.ifBlank {
                fetchEndpointWithCookieFallback(client, cookieHeader, listOf(marksUrl, SP_MARKS_URL, SP_MARKS_ALT_URL))
            }

            onProgress("Fetching Timetable...")
            val timetableHtml = prefetchedTimetableHtml.ifBlank {
                fetchEndpointWithCookieFallback(client, cookieHeader, listOf(timetableUrl, SP_TIMETABLE_URL, SP_TIMETABLE_ALT_URL))
            }
            val courseDetailsHtml = if (!courseDetailsUrl.isNullOrBlank()) {
                fetchEndpointWithCookieFallback(client, cookieHeader, listOf(courseDetailsUrl))
            } else {
                ""
            }
            val combinedLegendHtml = listOf(timetableHtml, portalHomeHtml, attendanceHtml, marksHtml, courseDetailsHtml)
                .filter { it.isNotBlank() }
                .joinToString("\n")

            val rawAttendance = parseAttendanceHtml(attendanceHtml)
                .ifEmpty { parseAttendanceHtml(portalHomeHtml) }
            val baseMarks = parseMarksHtml(marksHtml)
                .ifEmpty { parseMarksHtml(attendanceHtml) }
                .ifEmpty { parseMarksHtml(portalHomeHtml) }
            val rawMarks = mergeComponentWiseMarks(
                baseMarks,
                fetchComponentWiseMarksMap(client, cookieHeader, marksHtml, attendanceHtml, portalHomeHtml)
            )
            val legendMeta = extractCourseLegend(combinedLegendHtml)
            val parsedAttendance = enrichAttendanceMetadata(rawAttendance, legendMeta, rawMarks)
            val parsedMarks = enrichMarksMetadata(rawMarks, legendMeta, parsedAttendance)
            val parsedTimetable = parseTimetableHtml(
                html = timetableHtml,
                attendance = parsedAttendance,
                marks = parsedMarks,
                extraLegendHtml = combinedLegendHtml
            ).ifEmpty {
                parseTimetableHtml(
                    html = portalHomeHtml,
                    attendance = parsedAttendance,
                    marks = parsedMarks,
                    extraLegendHtml = combinedLegendHtml
                )
            }
            val parsedProfile = parseProfileHtml(
                html = listOf(profileHtml, attendanceHtml, portalHomeHtml)
                    .filter { it.isNotBlank() }
                    .joinToString("\n"),
                fallbackId = userId
            )

            if (parsedAttendance.isEmpty() && parsedMarks.isEmpty() && parsedTimetable.isEmpty() && profileHtml.isBlank()) {
                return@withContext ScrapeOutcome.Failure(
                    "Authenticated with sp.srmist.edu.in, but could not parse student tables."
                )
            }

            val livePortalDo = extractPortalDayOrder(portalHomeHtml)
                ?: extractPortalDayOrder(timetableHtml)
            val today = LocalDate.now()
            val todayStatus = SrmDayOrderEngine.resolveTodayStatus(
                today = today,
                livePortalDayOrder = livePortalDo
            )
            val calendarDays = SrmDayOrderEngine.buildMonthCalendar(
                today = today,
                livePortalTodayDo = todayStatus.dayOrder
            )

            val snapshot = AcademiaSnapshot(
                profile = parsedProfile,
                attendance = parsedAttendance,
                marks = parsedMarks,
                timetable = parsedTimetable,
                calendarDays = calendarDays,
                timeline = SemesterTimeline(
                    semesterStartLabel = "Sem Start",
                    lastWorkingDayLabel = "Dec 7",
                    currentDayOrder = todayStatus.dayOrder ?: 0,
                    totalInstructionalDays = 90,
                    completedInstructionalDays = 66,
                    remainingHolidays = calendarDays.count { it.isHoliday }
                ),
                lastSyncedEpochMs = System.currentTimeMillis(),
                isSampleData = false
            )
            ScrapeOutcome.Success(snapshot)
        } catch (ex: Exception) {
            ScrapeOutcome.Failure(ex.localizedMessage ?: "Failed to parse SRM portal data.")
        }
    }

    private fun fetchEndpointWithCookieFallback(
        client: OkHttpClient,
        cookieHeader: String,
        candidates: List<String>
    ): String {
        for (url in candidates.distinct()) {
            val req = Request.Builder()
                .url(url)
                .apply {
                    if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
                }
                .header("Referer", SP_HOME_URL)
                .build()
            val html = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")
            if (html.isNotBlank() &&
                !html.contains("404 Not Found", ignoreCase = true) &&
                Jsoup.parse(html).select("input[type=password]").isEmpty()
            ) {
                return html
            }
        }
        return ""
    }

    private fun fetchComponentWiseMarksMap(
        client: OkHttpClient,
        cookieHeader: String,
        vararg candidateHtmls: String
    ): Map<String, List<MarkComponent>> {
        val marksHtml = candidateHtmls.firstOrNull {
            it.contains("funViewComponentWiseMarks", ignoreCase = true)
        } ?: return emptyMap()

        val doc = Jsoup.parse(marksHtml)
        val csrfSalt = candidateHtmls.firstNotNullOfOrNull { html ->
            Jsoup.parse(html).selectFirst("input#csrfPreventionSalt, input[name=csrfPreventionSalt]")
                ?.attr("value")?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()

        // Prime session state just like HRDSystem.jsp's funShow(13, studentInternalMarkDetails.jsp)
        runCatching {
            val primeBody = FormBody.Builder()
                .add("iden", "13")
                .add("filter", "")
                .add("hdnFormDetails", "1")
                .add("csrfPreventionSalt", csrfSalt)
                .build()
            val primeReq = Request.Builder()
                .url(SP_MARKS_URL)
                .apply { if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader) }
                .header("Origin", SP_ORIGIN)
                .header("Referer", SP_HOME_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .post(primeBody)
                .build()
            client.newCall(primeReq).execute().close()
        }

        val onclickRegex = Regex(
            """funViewComponentWiseMarks\(\s*['"]([^'"]+)['"]\s*,\s*['"]([^'"]+)['"]\s*,\s*['"][^'"]*['"]\s*,\s*['"]?([^'")\s]+)['"]?\s*\)"""
        )
        val result = linkedMapOf<String, List<MarkComponent>>()

        for (el in doc.select("[onclick*=funViewComponentWiseMarks]")) {
            val match = onclickRegex.find(el.attr("onclick")) ?: continue
            val subjectId = match.groupValues[1].trim()
            val subjectCode = cleanCourseCode(match.groupValues[2]).uppercase()
            val status = match.groupValues[3].trim().ifBlank { "1" }
            if (subjectId.isBlank() || subjectCode.isBlank() || result.containsKey(subjectCode)) continue

            val formBody = FormBody.Builder()
                .add("iden", "1")
                .add("hdnSubjectId", subjectId)
                .add("status", status)
                .apply { if (csrfSalt.isNotBlank()) add("csrfPreventionSalt", csrfSalt) }
                .build()

            val req = Request.Builder()
                .url(SP_MARKS_INNER_URL)
                .apply { if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader) }
                .header("Origin", SP_ORIGIN)
                .header("Referer", SP_HOME_URL)
                .header("Accept", "text/html, */*; q=0.01")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(formBody)
                .build()

            val innerHtml = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            }.getOrDefault("")

            val parsed = parseInnerMarkComponentsHtml(innerHtml)
            if (parsed.isNotEmpty()) {
                result[subjectCode] = parsed
            }
        }
        return result
    }

    private fun mergeComponentWiseMarks(
        marks: List<SubjectMarks>,
        detailMap: Map<String, List<MarkComponent>>
    ): List<SubjectMarks> {
        if (detailMap.isEmpty()) return marks
        return marks.map { item ->
            val detailed = detailMap[item.courseCode.trim().uppercase()]
            if (!detailed.isNullOrEmpty()) {
                val uniqueDetailed = detailed.distinctBy { comp ->
                    val normName = comp.name.replace('\u00A0', ' ').trim().replace(Regex("\\s+"), " ").uppercase()
                    "$normName|${String.format(java.util.Locale.US, "%.2f", comp.scored)}|${String.format(java.util.Locale.US, "%.2f", comp.maxMarks)}"
                }
                item.copy(components = uniqueDetailed)
            } else item
        }
    }

    suspend fun syncWithZohoAcademia(
        emailOrNetId: String,
        password: String,
        cookieJar: PersistentPortalCookieJar,
        onProgress: (String) -> Unit = {}
    ): ScrapeOutcome {
        return ZohoAcademiaScraper(cookieJar, buildSilentClient(cookieJar))
            .loginAndScrape(emailOrNetId, password, onProgress)
    }

    /**
- 6-attempt silent OCR retry loop for sp.srmist.edu.in.
- Fetches a fresh SCaptchaServlet image, solves it on-device with ML Kit OCR,
- and submits youLogin.jsp. Throws ManualCaptchaRequiredException if all attempts fail.
     */
    suspend fun syncWithStudentPortalAutoOcr(
        registerOrNetId: String,
        password: String,
        persistToCookieJar: PersistentPortalCookieJar? = null,
        onProgress: (String) -> Unit = {}
    ): ScrapeOutcome = withContext(Dispatchers.IO) {
        var lastCaptchaBytes: ByteArray? = null
        val maxAttempts = 6
        var attempt = 0
        var blankReads = 0

        while (attempt < maxAttempts) {
            val challenge = preparePortalLoginSession(reuseExistingCookies = (attempt + blankReads) > 0)
            lastCaptchaBytes = challenge.captchaBytes ?: lastCaptchaBytes
            val bytes = challenge.captchaBytes
            if (bytes == null) {
                attempt++
                continue
            }

            val ocrText = try {
                CaptchaOcrSolver.solve(bytes)
            } catch (unavailable: CaptchaOcrModuleUnavailableException) {
                throw ManualCaptchaRequiredException(
                    unavailable.message ?: "OCR module unavailable.",
                    lastCaptchaBytes
                )
            }

            if (ocrText.isNullOrBlank()) {
                blankReads++
                if (blankReads >= 4) break
                continue
            }

            attempt++
            onProgress("Verifying portal session ($attempt/$maxAttempts)...")

            // Respect guardloginbottom.js minimum elapsed time (~1.2s) so LoginServlet accepts the token
            val loadedAt = activePortalSession?.loadedAtMs ?: 0L
            val elapsedMs = System.currentTimeMillis() - loadedAt
            if (elapsedMs in 0..1199L) {
                kotlinx.coroutines.delay(1200L - elapsedMs)
            }

            when (val outcome = syncWithStudentPortal(registerOrNetId, password, ocrText, onProgress, persistToCookieJar)) {
                is ScrapeOutcome.Success -> return@withContext outcome
                is ScrapeOutcome.Failure -> {
                    lastCaptchaBytes = outcome.refreshedCaptchaBytes ?: lastCaptchaBytes
                    if (outcome.message.contains("Invalid", ignoreCase = true) &&
                        !outcome.message.contains("captcha", ignoreCase = true)
                    ) {
                        return@withContext outcome
                    }
                }
            }
        }
        throw ManualCaptchaRequiredException(
            "Automatic CAPTCHA verification failed after $maxAttempts attempts.",
            lastCaptchaBytes
        )
    }

    /**
- Authenticates purely via OkHttp against https://sp.srmist.edu.in/srmiststudentportal
- using the active JSESSIONID cookie + human-entered CAPTCHA text, then fetches
- Student Profile, Attendance, Internal Marks, and Timetable endpoints directly.
     */
    suspend fun syncWithStudentPortal(
        registerOrNetId: String,
        password: String,
        captchaText: String,
        onProgress: (String) -> Unit = {},
        persistToCookieJar: PersistentPortalCookieJar? = null
    ): ScrapeOutcome = withContext(Dispatchers.IO) {
        val userId = registerOrNetId.trim()
        if (userId.isBlank() || password.isEmpty()) {
            return@withContext ScrapeOutcome.Failure("Enter your Register Number / NetID and password.")
        }

        try {
            if (activePortalSession == null) {
                onProgress("Initializing session with sp.srmist.edu.in...")
                val prep = preparePortalLoginSession(reuseExistingCookies = false)
                if (prep.errorMessage != null) {
                    return@withContext ScrapeOutcome.Failure(prep.errorMessage)
                }
            }

            val session = activePortalSession
                ?: return@withContext ScrapeOutcome.Failure("Could not initialize sp.srmist.edu.in session.")

            if (session.captchaFieldName != null && captchaText.trim().isBlank()) {
                return@withContext ScrapeOutcome.Failure(
                    message = "Please enter the CAPTCHA text shown in the image.",
                    refreshedCaptchaBytes = session.captchaBytes
                )
            }

            val cleanUserId = if (userId.endsWith("@srmist.edu.in", ignoreCase = true)) {
                userId.substringBefore("@")
            } else {
                userId
            }

            val formBuilder = FormBody.Builder()
            session.hiddenFields.forEach { (k, v) -> formBuilder.add(k, v) }
            formBuilder.add(session.userFieldName, cleanUserId)
            formBuilder.add(session.passFieldName, password)
            if (session.captchaFieldName != null) {
                formBuilder.add(session.captchaFieldName, captchaText.trim())
            } else if (captchaText.isNotBlank()) {
                formBuilder.add("captcha", captchaText.trim())
            }

            // Include guardlogin.js / guardloginbottom.js domain proof & interaction fields when present
            session.domainTokenFieldName?.let { fieldName ->
                val reversedHost = session.expectedDomain.reversed()
                val encodedHost = Base64.encodeToString(reversedHost.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                formBuilder.add(fieldName, encodedHost)
            }
            session.captchaTimingFieldName?.let { fieldName ->
                val elapsedSec = ((System.currentTimeMillis() - session.loadedAtMs) / 1000L).coerceAtLeast(2L)
                val timingPayload = "$elapsedSec${session.randomDelimiter}3"
                val encodedTiming = Base64.encodeToString(timingPayload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                formBuilder.add(fieldName, encodedTiming)
            }

            onProgress("Signing in to sp.srmist.edu.in...")
            val postRequest = Request.Builder()
                .url(session.formAction)
                .header("User-Agent", MOBILE_CHROME_UA)
                .header("Referer", session.resolvedLoginUrl)
                .header("Origin", SP_ORIGIN)
                .post(formBuilder.build())
                .build()

            val postHtml = session.client.newCall(postRequest).execute().use { it.body?.string().orEmpty() }
            val postLower = postHtml.lowercase()
            val stillHasPasswordForm = Jsoup.parse(postHtml).select("input[type=password]").isNotEmpty()

            if (postLower.contains("invalid captcha") ||
                postLower.contains("wrong captcha") ||
                (stillHasPasswordForm && postLower.contains("captcha") && postLower.contains("invalid"))
            ) {
                val refreshed = preparePortalLoginSession(reuseExistingCookies = true)
                return@withContext ScrapeOutcome.Failure(
                    message = "Incorrect CAPTCHA. A new CAPTCHA has been loaded â€” please try again.",
                    refreshedCaptchaBytes = refreshed.captchaBytes
                )
            }

            if (stillHasPasswordForm || (postLower.contains("invalid") && (postLower.contains("password") || postLower.contains("user") || postLower.contains("login")))) {
                val refreshed = preparePortalLoginSession(reuseExistingCookies = true)
                return@withContext ScrapeOutcome.Failure(
                    message = "Login rejected by sp.srmist.edu.in. Verify your Register Number/NetID, password, and CAPTCHA.",
                    refreshedCaptchaBytes = refreshed.captchaBytes
                )
            }

            val client = session.client
            val portalHomeHtml = if (postHtml.contains("Attendance", ignoreCase = true) ||
                postHtml.contains("HRDSystem", ignoreCase = true) ||
                postHtml.contains("Student", ignoreCase = true)
            ) {
                postHtml
            } else {
                fetchResponse(client, SP_HOME_URL).first
            }

            val discoveredLinks = discoverPortalLinks(portalHomeHtml, SP_PORTAL_BASE)

            val profileUrl = discoveredLinks.firstOrNull {
                it.contains("Personal", ignoreCase = true) || it.contains("Profile", ignoreCase = true)
            } ?: SP_PROFILE_URL
            val attendanceUrl = discoveredLinks.firstOrNull { it.contains("Attendance", ignoreCase = true) }
                ?: SP_ATTENDANCE_URL
            val marksUrl = discoveredLinks.firstOrNull {
                it.contains("Mark", ignoreCase = true) || it.contains("Internal", ignoreCase = true)
            } ?: SP_MARKS_URL
            val timetableUrl = discoveredLinks.firstOrNull {
                it.contains("TimeTable", ignoreCase = true) || it.contains("Timetable", ignoreCase = true)
            } ?: SP_TIMETABLE_URL

            onProgress("Fetching Student Profile...")
            val profileHtml = fetchEndpointWithFallback(
                client,
                listOf(profileUrl, SP_PROFILE_URL, SP_PROFILE_ALT_URL)
            )

            onProgress("Fetching Attendance & Internal Marks...")
            val attendanceHtml = fetchEndpointWithFallback(
                client,
                listOf(attendanceUrl, SP_ATTENDANCE_URL, SP_ATTENDANCE_ALT_URL)
            )
            val marksHtml = fetchEndpointWithFallback(
                client,
                listOf(marksUrl, SP_MARKS_URL, SP_MARKS_ALT_URL)
            )

            onProgress("Fetching Timetable...")
            val timetableHtml = fetchEndpointWithFallback(
                client,
                listOf(timetableUrl, SP_TIMETABLE_URL, SP_TIMETABLE_ALT_URL)
            )

            val rawAttendance = parseAttendanceHtml(attendanceHtml)
            val baseMarks = parseMarksHtml(marksHtml).ifEmpty { parseMarksHtml(attendanceHtml) }
            val rawMarks = mergeComponentWiseMarks(
                baseMarks,
                fetchComponentWiseMarksMap(client, "", marksHtml, attendanceHtml, portalHomeHtml)
            )
            val combinedLegendHtml = listOf(timetableHtml, portalHomeHtml, attendanceHtml, marksHtml)
                .filter { it.isNotBlank() }
                .joinToString("\n")
            val legendMeta = extractCourseLegend(combinedLegendHtml)
            val parsedAttendance = enrichAttendanceMetadata(rawAttendance, legendMeta, rawMarks)
            val parsedMarks = enrichMarksMetadata(rawMarks, legendMeta, parsedAttendance)
            val parsedTimetable = parseTimetableHtml(
                html = timetableHtml,
                attendance = parsedAttendance,
                marks = parsedMarks,
                extraLegendHtml = combinedLegendHtml
            )
            val parsedProfile = parseProfileHtml(
                html = listOf(profileHtml, attendanceHtml, portalHomeHtml)
                    .filter { it.isNotBlank() }
                    .joinToString("\n"),
                fallbackId = userId
            )

            if (parsedAttendance.isEmpty() && parsedMarks.isEmpty() && parsedTimetable.isEmpty() && profileHtml.isBlank()) {
                val refreshed = preparePortalLoginSession(reuseExistingCookies = true)
                return@withContext ScrapeOutcome.Failure(
                    message = "Signed in, but sp.srmist.edu.in returned empty student tables.",
                    refreshedCaptchaBytes = refreshed.captchaBytes
                )
            }

            val livePortalDo = extractPortalDayOrder(portalHomeHtml)
                ?: extractPortalDayOrder(timetableHtml)
            val today = LocalDate.now()
            val todayStatus = SrmDayOrderEngine.resolveTodayStatus(
                today = today,
                livePortalDayOrder = livePortalDo
            )
            val calendarDays = SrmDayOrderEngine.buildMonthCalendar(
                today = today,
                livePortalTodayDo = todayStatus.dayOrder
            )

            val snapshot = AcademiaSnapshot(
                profile = parsedProfile,
                attendance = parsedAttendance,
                marks = parsedMarks,
                timetable = parsedTimetable,
                calendarDays = calendarDays,
                timeline = SemesterTimeline(
                    semesterStartLabel = "Sem Start",
                    lastWorkingDayLabel = "Dec 7",
                    currentDayOrder = todayStatus.dayOrder ?: 0,
                    totalInstructionalDays = 90,
                    completedInstructionalDays = 66,
                    remainingHolidays = calendarDays.count { it.isHoliday }
                ),
                lastSyncedEpochMs = System.currentTimeMillis(),
                isSampleData = false
            )
            val spUrl = SP_HOME_URL.toHttpUrlOrNull()
            if (persistToCookieJar != null && spUrl != null) {
                val spCookies = session.client.cookieJar.loadForRequest(spUrl)
                if (spCookies.isNotEmpty()) {
                    persistToCookieJar.replaceDomainCookies("sp.srmist.edu.in", spCookies)
                    persistToCookieJar.recordPortalTouchMs()
                }
            }
            ScrapeOutcome.Success(snapshot)
        } catch (ex: Exception) {
            ScrapeOutcome.Failure(ex.localizedMessage ?: "Network error connecting to sp.srmist.edu.in.")
        }
    }

    /**
- Fetches attendance, marks, and planner JSON directly from an external/local REST API
- (e.g., The Campus Web or self-hosted SRM JSON API).
     */
    suspend fun fetchFromCustomJsonApi(
        rawBaseUrl: String,
        registerOrNetId: String = "",
        password: String = "",
        onProgress: (String) -> Unit = {}
    ): ScrapeOutcome = withContext(Dispatchers.IO) {
        val normalizedBase = normalizeBaseUrl(rawBaseUrl)
            ?: return@withContext ScrapeOutcome.Failure("Invalid Custom JSON API Base URL.")

        val client = buildClient(useSrmPortalSslFallback = false)
        try {
            // Optional authentication step if credentials were provided
            var authHeaderToken: String? = null
            if (registerOrNetId.isNotBlank() && password.isNotEmpty()) {
                onProgress("Authenticating with Custom JSON API...")
                val loginPayload = """{"username":"${escapeJson(registerOrNetId.trim())}","regNo":"${escapeJson(registerOrNetId.trim())}","email":"${escapeJson(registerOrNetId.trim())}","password":"${escapeJson(password)}"}"""
                for (path in listOf("/api/login", "/login", "/auth/login", "/api/auth")) {
                    val resp = runCatching {
                        client.newCall(
                            Request.Builder()
                                .url("$normalizedBase$path")
                                .header("User-Agent", MOBILE_CHROME_UA)
                                .post(loginPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                                .build()
                        ).execute()
                    }.getOrNull()

                    val body = resp?.use { r -> if (r.isSuccessful) r.body?.string().orEmpty() else "" }.orEmpty()
                    if (body.isNotBlank()) {
                        // If login endpoint directly returned full snapshot JSON, parse immediately
                        JsonBackupManager.importFromJson(body).getOrNull()?.let {
                            return@withContext ScrapeOutcome.Success(it)
                        }
                        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                        authHeaderToken = obj?.get("token")?.jsonPrimitive?.contentOrNull
                            ?: obj?.get("accessToken")?.jsonPrimitive?.contentOrNull
                        if (obj != null) break
                    }
                }
            }

            onProgress("Fetching JSON from Custom API...")
            // 1. Try direct URL or full snapshot endpoints
            val snapshotEndpoints = listOf("", "/snapshot", "/api/snapshot", "/api/all", "/all", "/api/student/all")
            for (suffix in snapshotEndpoints) {
                val url = "$normalizedBase$suffix"
                val body = fetchJsonText(client, url, authHeaderToken) ?: continue
                JsonBackupManager.importFromJson(body).getOrNull()?.let {
                    return@withContext ScrapeOutcome.Success(it)
                }
                parseFlexibleRestBundle(body, registerOrNetId)?.let {
                    return@withContext ScrapeOutcome.Success(it)
                }
            }

            // 2. Try modular REST endpoints (/attendance, /marks, /timetable, /planner)
            val attBody = fetchFirstJson(client, normalizedBase, listOf("/attendance", "/api/attendance"), authHeaderToken)
            val marksBody = fetchFirstJson(client, normalizedBase, listOf("/marks", "/api/marks"), authHeaderToken)
            val ttBody = fetchFirstJson(client, normalizedBase, listOf("/timetable", "/api/timetable"), authHeaderToken)
            val plannerBody = fetchFirstJson(client, normalizedBase, listOf("/planner", "/api/planner", "/calendar"), authHeaderToken)
            val profileBody = fetchFirstJson(client, normalizedBase, listOf("/profile", "/api/profile", "/user", "/api/user"), authHeaderToken)

            val attendance = attBody?.let { parseJsonAttendanceList(it) }.orEmpty()
            val marks = marksBody?.let { parseJsonMarksList(it) }.orEmpty()
            val timetable = ttBody?.let { parseJsonTimetableList(it) }.orEmpty()
            val calendar = plannerBody?.let { parseJsonCalendarList(it) }.orEmpty()

            if (attendance.isEmpty() && marks.isEmpty() && timetable.isEmpty()) {
                return@withContext ScrapeOutcome.Failure(
                    "No valid attendance, marks, or snapshot JSON returned by $normalizedBase."
                )
            }

            val profile = profileBody?.let { parseJsonProfile(it, registerOrNetId) }
                ?: StudentProfile(
                    name = "SRM Student",
                    registerNumber = registerOrNetId.ifBlank { "RA2311003010000" },
                    program = "B.Tech",
                    department = "SRMIST",
                    semester = "Current Semester",
                    batch = "Batch 1"
                )

            val today = LocalDate.now()
            val resolvedCalendar = calendar.ifEmpty { SrmDayOrderEngine.buildMonthCalendar(today = today) }
            val todayStatus = SrmDayOrderEngine.resolveTodayStatus(today = today)
            ScrapeOutcome.Success(
                AcademiaSnapshot(
                    profile = profile,
                    attendance = attendance,
                    marks = marks,
                    timetable = timetable,
                    calendarDays = resolvedCalendar,
                    timeline = SemesterTimeline(
                        semesterStartLabel = "Sem Start",
                        lastWorkingDayLabel = "Dec 7",
                        currentDayOrder = todayStatus.dayOrder ?: 0,
                        totalInstructionalDays = 90,
                        completedInstructionalDays = 66,
                        remainingHolidays = resolvedCalendar.count { it.isHoliday }
                    ),
                    lastSyncedEpochMs = System.currentTimeMillis(),
                    isSampleData = false
                )
            )
        } catch (ex: Exception) {
            ScrapeOutcome.Failure(ex.localizedMessage ?: "Failed to reach Custom JSON API at $normalizedBase.")
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        val base = baseUrl.toHttpUrlOrNull() ?: return relative
        return base.resolve(relative)?.toString() ?: relative
    }

    private fun downloadImageBytes(
        client: OkHttpClient,
        imageUrl: String,
        referer: String,
        domainProofHeader: String? = null
    ): Result<ByteArray> = runCatching {
        if (imageUrl.startsWith("data:image", ignoreCase = true)) {
            val base64Part = imageUrl.substringAfter("base64,", "")
            require(base64Part.isNotBlank()) { "Empty inline base64 CAPTCHA image." }
            return@runCatching Base64.decode(base64Part, Base64.DEFAULT)
        }
        val reqBuilder = Request.Builder()
            .url(imageUrl)
            .header("User-Agent", MOBILE_CHROME_UA)
            .header("Referer", referer)
            .header("Accept", "image/png,image/jpeg,image/*,*/*")
        if (!domainProofHeader.isNullOrBlank()) {
            reqBuilder.header("X-Domain-Proof", domainProofHeader)
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} loading CAPTCHA from $imageUrl")
            }
            val contentType = resp.header("Content-Type").orEmpty()
            val bytes = resp.body?.bytes() ?: error("Empty CAPTCHA response body")
            if (contentType.contains("text/html", ignoreCase = true)) {
                error("Portal returned HTML instead of CAPTCHA image ($contentType)")
            }
            require(bytes.isNotEmpty()) { "Empty CAPTCHA image bytes" }
            bytes
        }
    }

    private fun fetchResponse(client: OkHttpClient, url: String): Pair<String, String> {
        val resp = client.newCall(
            Request.Builder()
                .url(url)
                .build()
        ).execute()
        return resp.use { r ->
            if (!r.isSuccessful) {
                error("HTTP ${r.code} ${r.message} from ${r.request.url}")
            }
            (r.body?.string().orEmpty()) to r.request.url.toString()
        }
    }

    private fun fetchEndpointWithFallback(client: OkHttpClient, candidates: List<String>): String {
        for (url in candidates.distinct()) {
            val html = runCatching { fetchResponse(client, url).first }.getOrDefault("")
            if (html.isNotBlank() && !html.contains("404 Not Found", ignoreCase = true)) {
                return html
            }
        }
        return ""
    }

    private fun discoverPortalLinks(html: String, baseUrl: String): List<String> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, baseUrl)
        return doc.select("a[href], frame[src], iframe[src]")
            .mapNotNull { el ->
                val link = el.absUrl("href").ifBlank { el.absUrl("src") }
                link.takeIf { it.isNotBlank() && !it.startsWith("javascript:", ignoreCase = true) }
            }
            .distinct()
    }

    private fun containsActiveCaptcha(html: String): Boolean {
        if (html.isBlank()) return false
        val lower = html.lowercase()
        return lower.contains("g-recaptcha") ||
            lower.contains("h-captcha") ||
            lower.contains("ccaptcha") ||
            lower.contains("txtcaptcha") ||
            lower.contains("captcha_digest") ||
            lower.contains("hip_required") ||
            lower.contains("verify you are human") ||
            Regex("""<img[^>]+src=["'][^"']*captcha[^"']*["']""", RegexOption.IGNORE_CASE).containsMatchIn(html)
    }

    private fun normalizeBaseUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.toHttpUrlOrNull()?.toString()?.trimEnd('/')
    }

    private fun fetchJsonText(client: OkHttpClient, url: String, bearerToken: String?): String? {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", MOBILE_CHROME_UA)
        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        return runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.startsWith("{") || body.startsWith("[")) body else null
            }
        }.getOrNull()
    }

    private fun fetchFirstJson(
        client: OkHttpClient,
        baseUrl: String,
        paths: List<String>,
        bearerToken: String?
    ): String? {
        for (p in paths) {
            fetchJsonText(client, "$baseUrl$p", bearerToken)?.let { return it }
        }
        return null
    }

    private fun parseFlexibleRestBundle(rawJson: String, fallbackId: String): AcademiaSnapshot? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val attendance = (root["attendance"] ?: root["subjects"] ?: root["courses"])
            ?.let { parseJsonAttendanceElement(it) }.orEmpty()
        val marks = (root["marks"] ?: root["internalMarks"] ?: root["assessments"])
            ?.let { parseJsonMarksElement(it) }.orEmpty()
        val timetable = (root["timetable"] ?: root["schedule"])
            ?.let { parseJsonTimetableElement(it) }.orEmpty()
        val calendar = (root["calendarDays"] ?: root["calendar"] ?: root["planner"])
            ?.let { parseJsonCalendarElement(it) }.orEmpty()

        if (attendance.isEmpty() && marks.isEmpty() && timetable.isEmpty()) return null

        val profileEl = root["profile"] ?: root["student"] ?: root["user"]
        val profile = (profileEl as? JsonObject)?.let { parseProfileJsonObject(it, fallbackId) }
            ?: StudentProfile(
                name = "SRM Student",
                registerNumber = fallbackId.ifBlank { "RA2311003010000" },
                program = "B.Tech",
                department = "SRMIST",
                semester = "Current Semester",
                batch = "Batch 1"
            )

        return AcademiaSnapshot(
            profile = profile,
            attendance = attendance,
            marks = marks,
            timetable = timetable,
            calendarDays = calendar.ifEmpty { buildDefaultCalendar() },
            timeline = SemesterTimeline(
                semesterStartLabel = "Sem Start",
                lastWorkingDayLabel = "Last Day",
                currentDayOrder = timetable.firstOrNull()?.dayOrder ?: 1,
                totalInstructionalDays = 90,
                completedInstructionalDays = 45,
                remainingHolidays = calendar.count { it.isHoliday }
            ),
            lastSyncedEpochMs = System.currentTimeMillis(),
            isSampleData = false
        )
    }

    private fun parseJsonAttendanceList(raw: String): List<SubjectAttendance> {
        val el = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arrayEl = (el as? JsonObject)?.let { it["attendance"] ?: it["data"] ?: it["subjects"] } ?: el
        return parseJsonAttendanceElement(arrayEl)
    }

    private fun parseJsonAttendanceElement(el: JsonElement): List<SubjectAttendance> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val code = obj.str("courseCode", "course_code", "code") ?: return@mapNotNull null
            val title = cleanCourseTitle(obj.str("courseTitle", "course_title", "title", "name") ?: code, code)
                .ifBlank { code }
            val conducted = obj.int("conductedHours", "hoursConducted", "conducted", "total") ?: return@mapNotNull null
            val absent = obj.int("absentHours", "hoursAbsent", "absent")
                ?: obj.int("presentHours", "present")?.let { (conducted - it).coerceAtLeast(0) }
                ?: 0
            val perfFaculty = obj.str("facultyName", "faculty", "staff")?.let(::cleanFacultyName).orEmpty()
            SubjectAttendance(
                courseCode = code,
                courseTitle = title,
                category = inferCourseType(obj.str("category", "type").orEmpty(), code),
                faculty = perfFaculty,
                slot = obj.str("slot") ?: "",
                room = obj.str("room", "roomNo") ?: "",
                conductedHours = conducted,
                absentHours = absent,
                credits = obj.double("credits", "credit") ?: 3.0,
                facultyName = perfFaculty
            )
        }
    }

    private fun parseJsonMarksList(raw: String): List<SubjectMarks> {
        val el = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arrayEl = (el as? JsonObject)?.let { it["marks"] ?: it["data"] ?: it["internalMarks"] } ?: el
        return parseJsonMarksElement(arrayEl)
    }

    private fun parseJsonMarksElement(el: JsonElement): List<SubjectMarks> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val code = obj.str("courseCode", "course_code", "code") ?: return@mapNotNull null
            val title = cleanCourseTitle(obj.str("courseTitle", "course_title", "title", "name") ?: code, code)
                .ifBlank { code }
            val comps = (obj["components"] as? JsonArray)?.mapNotNull { compEl ->
                val cObj = compEl as? JsonObject ?: return@mapNotNull null
                val name = cObj.str("name", "test") ?: return@mapNotNull null
                val scored = cObj.double("scored", "obtained", "marks") ?: return@mapNotNull null
                val max = cObj.double("maxMarks", "max", "total") ?: return@mapNotNull null
                MarkComponent(name, scored, max)
            }.orEmpty()
            val finalComps = comps.ifEmpty {
                val scored = obj.double("scored", "totalScored", "obtained") ?: return@mapNotNull null
                val max = obj.double("maxMarks", "totalMax", "total") ?: 100.0
                listOf(MarkComponent("Total", scored, max))
            }
            SubjectMarks(
                courseCode = code,
                courseTitle = title,
                courseType = obj.str("courseType", "type") ?: "Theory",
                credits = obj.double("credits", "credit") ?: 3.0,
                components = finalComps,
                facultyName = obj.str("facultyName", "faculty", "staff")?.let(::cleanFacultyName).orEmpty()
            )
        }
    }

    private fun parseJsonTimetableList(raw: String): List<TimetableSlot> {
        val el = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arrayEl = (el as? JsonObject)?.let { it["timetable"] ?: it["data"] ?: it["schedule"] } ?: el
        return parseJsonTimetableElement(arrayEl)
    }

    private fun parseJsonTimetableElement(el: JsonElement): List<TimetableSlot> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapIndexedNotNull { idx, item ->
            val obj = item as? JsonObject ?: return@mapIndexedNotNull null
            val dayOrder = obj.int("dayOrder", "day_order", "day") ?: return@mapIndexedNotNull null
            val code = obj.str("courseCode", "course_code", "code") ?: "COURSE"
            val title = cleanCourseTitle(obj.str("courseTitle", "course_title", "title", "subject") ?: code, code)
                .ifBlank { code }
            TimetableSlot(
                id = obj.str("id") ?: "do$dayOrder-$idx",
                dayOrder = dayOrder,
                hourOrder = obj.int("hourOrder", "hour") ?: (idx + 1),
                timeSlot = obj.str("timeSlot", "time") ?: "08:00 - 08:50",
                courseCode = code,
                courseTitle = title,
                room = obj.str("room", "roomNo") ?: "SRM Campus",
                slotCode = obj.str("slotCode", "slot") ?: "H${idx + 1}",
                status = ClassStatus.UPCOMING,
                facultyName = obj.str("facultyName", "faculty", "staff")?.let(::cleanFacultyName).orEmpty()
            )
        }
    }

    private fun parseJsonCalendarList(raw: String): List<CalendarDayOrder> {
        val el = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arrayEl = (el as? JsonObject)?.let { it["calendarDays"] ?: it["planner"] ?: it["data"] } ?: el
        return parseJsonCalendarElement(arrayEl)
    }

    private fun parseJsonCalendarElement(el: JsonElement): List<CalendarDayOrder> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val day = obj.int("dayOfMonth", "day", "date") ?: return@mapNotNull null
            val dayOrder = obj.int("dayOrder", "day_order")
            val note = obj.str("note", "event", "description") ?: ""
            val isHoliday = obj["isHoliday"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
                ?: (dayOrder == null && note.contains("holiday", ignoreCase = true))
            CalendarDayOrder(
                dayOfMonth = day,
                monthLabel = obj.str("monthLabel", "month") ?: "Sem",
                dayOrder = dayOrder,
                isHoliday = isHoliday,
                isWeekend = obj["isWeekend"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                isToday = obj["isToday"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                note = note.ifBlank { dayOrder?.let { "Day Order $it" } ?: "Holiday" }
            )
        }
    }

    private fun parseJsonProfile(raw: String, fallbackId: String): StudentProfile? {
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val target = (obj["profile"] ?: obj["student"] ?: obj["data"]) as? JsonObject ?: obj
        return parseProfileJsonObject(target, fallbackId)
    }

    private fun parseProfileJsonObject(obj: JsonObject, fallbackId: String): StudentProfile {
        return StudentProfile(
            name = obj.str("name", "studentName", "fullName") ?: "SRM Student",
            registerNumber = obj.str("registerNumber", "regNo", "registrationNumber")
                ?: fallbackId.ifBlank { "Not Signed In" },
            program = obj.str("program", "degree") ?: "B.Tech",
            department = obj.str("department", "branch") ?: "SRMIST KTR",
            semester = obj.str("semester", "sem") ?: "1st Year",
            batch = obj.str("batch") ?: "Batch 1",
            email = obj.str("email") ?: "",
            gender = obj.str("gender") ?: "",
            dateOfBirth = obj.str("dateOfBirth", "dob") ?: "",
            institutionName = obj.str("institutionName", "institution") ?: "",
            classSection = obj.str("classSection", "section", "class") ?: "",
            facultyAdvisor = obj.str("facultyAdvisor", "advisor") ?: "",
            phoneNumber = obj.str("phoneNumber", "phone", "mobile") ?: "",
            parentName = obj.str("parentName", "guardianName", "fatherName") ?: "",
            parentPhone = obj.str("parentPhone", "guardianPhone", "fatherMobile") ?: ""
        )
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val v = this[k]?.jsonPrimitive?.contentOrNull?.trim()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun JsonObject.int(vararg keys: String): Int? {
        for (k in keys) {
            val v = this[k]?.jsonPrimitive?.intOrNull
                ?: this[k]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            if (v != null) return v
        }
        return null
    }

    private fun JsonObject.double(vararg keys: String): Double? {
        for (k in keys) {
            val v = this[k]?.jsonPrimitive?.doubleOrNull
                ?: this[k]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            if (v != null) return v
        }
        return null
    }

    private fun escapeJson(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun extractPortalDayOrder(html: String): Int? {
        if (html.isBlank()) return null
        val text = runCatching { Jsoup.parse(html).text() }.getOrDefault(html)
        val patterns = listOf(
            Regex("""(?:Today'?s?\s*)?(?:Current\s*)?Day\s*Order\s*[:\-\u2013]\s*([1-5])\b""", RegexOption.IGNORE_CASE),
            Regex("""\bDO\s*[:\-\u2013]\s*([1-5])\b""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val found = p.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (found != null && found in 1..5) return found
        }
        return null
    }

    suspend fun fetchCustomMessMenu(rawBaseUrl: String): List<DayMessMenu>? = withContext(Dispatchers.IO) {
        val normalizedBase = normalizeBaseUrl(rawBaseUrl) ?: return@withContext null
        val client = buildClient(useSrmPortalSslFallback = false)
        val body = fetchFirstJson(
            client,
            normalizedBase,
            listOf("/mess", "/api/mess", "/mess-menu", "/api/mess-menu"),
            bearerToken = null
        ) ?: return@withContext null
        parseJsonMessMenu(body)?.takeIf { it.isNotEmpty() }
    }

    private fun parseJsonMessMenu(raw: String): List<DayMessMenu>? {
        val el = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return null
        val arr = when (el) {
            is JsonArray -> el
            is JsonObject -> (el["messMenu"] ?: el["menu"] ?: el["days"] ?: el["data"]) as? JsonArray
            else -> null
        } ?: return null

        val dayNameToNum = mapOf(
            "monday" to 1, "mon" to 1,
            "tuesday" to 2, "tue" to 2,
            "wednesday" to 3, "wed" to 3,
            "thursday" to 4, "thu" to 4,
            "friday" to 5, "fri" to 5,
            "saturday" to 6, "sat" to 6,
            "sunday" to 7, "sun" to 7
        )

        fun JsonObject.mealList(vararg keys: String): List<String> {
            for (k in keys) {
                val v = this[k] ?: continue
                when (v) {
                    is JsonArray -> return v.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }.filter { it.isNotBlank() }
                    else -> {
                        val str = v.jsonPrimitive.contentOrNull?.trim().orEmpty()
                        if (str.isNotBlank()) {
                            return str.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }
                        }
                    }
                }
            }
            return emptyList()
        }

        return arr.mapIndexedNotNull { idx, item ->
            val obj = item as? JsonObject ?: return@mapIndexedNotNull null
            val dow = obj.int("dayOfWeek", "dayNumber")
                ?: obj.str("day", "dayName", "weekday")?.lowercase()?.let { dayNameToNum[it] }
                ?: (idx + 1).takeIf { it in 1..7 }
                ?: return@mapIndexedNotNull null
            if (dow !in 1..7) return@mapIndexedNotNull null
            DayMessMenu(
                dayOfWeek = dow,
                breakfast = obj.mealList("breakfast", "Breakfast"),
                lunch = obj.mealList("lunch", "Lunch"),
                snacks = obj.mealList("snacks", "Snacks"),
                dinner = obj.mealList("dinner", "Dinner")
            )
        }
    }

    private fun buildDefaultCalendar(): List<CalendarDayOrder> =
        SrmDayOrderEngine.buildMonthCalendar(today = LocalDate.now())

    companion object {
        private const val SP_ORIGIN = "https://sp.srmist.edu.in"
        private const val SP_PORTAL_BASE = "$SP_ORIGIN/srmiststudentportal"
        private const val SP_LOGIN_URL = "$SP_PORTAL_BASE/students/loginManager/youLogin.jsp"
        private const val SP_HOME_URL = "$SP_PORTAL_BASE/students/template/HRDSystem.jsp"
        private const val SP_ATTENDANCE_URL = "$SP_PORTAL_BASE/students/report/studentAttendanceDetails.jsp"
        private const val SP_ATTENDANCE_ALT_URL = "$SP_PORTAL_BASE/students/transaction/studentAttendanceDetails.jsp"
        private const val SP_MARKS_URL = "$SP_PORTAL_BASE/students/report/studentInternalMarkDetails.jsp"
        private const val SP_MARKS_ALT_URL = "$SP_PORTAL_BASE/students/report/studentMarksDetails.jsp"
        private const val SP_MARKS_INNER_URL = "$SP_PORTAL_BASE/students/report/studentInternalMarkDetailsInner.jsp"
        private const val SP_TIMETABLE_URL = "$SP_PORTAL_BASE/students/report/studentTimeTableDetails.jsp"
        private const val SP_TIMETABLE_ALT_URL = "$SP_PORTAL_BASE/students/report/studentTimeTable.jsp"
        private const val SP_PROFILE_URL = "$SP_PORTAL_BASE/students/report/studentPersonalDetails.jsp"
        private const val SP_PROFILE_ALT_URL = "$SP_PORTAL_BASE/students/report/studentProfile.jsp"

        private const val MOBILE_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun cleanCourseCode(raw: String): String {
            val firstToken = raw.trim().split(Regex("\\s+|\\(")).firstOrNull().orEmpty()
            return firstToken.replace(Regex("[^A-Za-z0-9]"), "")
        }

        private val TRAILING_VIEW_DETAILS_REGEX =
            Regex("""(?:\s*[-â€“â€”|:]\s*)?(?:View\s+Details|Details)\s*$""", RegexOption.IGNORE_CASE)
        private val TRAILING_SLASH_MARK_REGEX =
            Regex("""\s*[-â€“â€”|:]\s*\d+(?:\.\d+)?\s*/\s*\d+(?:\.\d+)?(?:\s*%)?\s*$""")
        private val TRAILING_MULTI_NUMERIC_COLS_REGEX =
            Regex("""(?:\s*[-â€“â€”|:]\s*\d+(?:\.\d+)?%?){2,}\s*$""")

        fun cleanCourseTitle(raw: String, courseCode: String = ""): String {
            if (raw.isBlank()) return ""
            var cleaned = Parser.unescapeEntities(raw, false)
                .replace('\u00A0', ' ')
                .replace(Regex("""</?script[^>]*>""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (courseCode.isNotBlank() && cleaned.startsWith(courseCode, ignoreCase = true)) {
                cleaned = cleaned.removePrefix(courseCode).trim(' ', '-', ':', '|', '\u2013', '\u2014')
            }
            // Iteratively strip trailing portal row artifacts such as:
            // " - 43 - 34 - 9 - 79.07 - 0.00 - 79.07" or " - 97.73 / 100.00 - View Details"
            repeat(5) {
                val before = cleaned
                cleaned = cleaned
                    .replace(TRAILING_VIEW_DETAILS_REGEX, "")
                    .replace(TRAILING_SLASH_MARK_REGEX, "")
                    .replace(TRAILING_MULTI_NUMERIC_COLS_REGEX, "")
                    .trim(' ', '-', ':', '|', '\u2013', '\u2014')
                if (cleaned == before) return@repeat
            }
            return cleaned
        }

        fun cleanFacultyName(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val stripped = Parser.unescapeEntities(raw, false)
                .replace('\u00A0', ' ')
                .replace(Regex("""</?script[^>]*>""", RegexOption.IGNORE_CASE), "")
                // Strip portal employee IDs such as "[ 10228 ]", "[10228]", or truncated trailing "["
                .replace(Regex("""\[\s*\d*\s*(?:\]|$)"""), " ")
                .replace(Regex("""\b(dr|prof|professor|mr|mrs|ms|miss|shri|smt|er|rev)\.([A-Za-z])""", RegexOption.IGNORE_CASE), "$1. $2")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '-', ':', '|', ',', '[', ']')
            if (stripped.isBlank() ||
                stripped.equals("NA", ignoreCase = true) ||
                stripped.equals("N/A", ignoreCase = true) ||
                stripped.equals("TBA", ignoreCase = true) ||
                stripped.all { it == '-' || it == '.' }
            ) {
                return ""
            }
            val honorificCasing = mapOf(
                "DR." to "Dr.", "DR" to "Dr.",
                "PROF." to "Prof.", "PROF" to "Prof.",
                "MR." to "Mr.", "MR" to "Mr.",
                "MRS." to "Mrs.", "MRS" to "Mrs.",
                "MS." to "Ms.", "MS" to "Ms."
            )
            return stripped.split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { token ->
                    val upper = token.uppercase(Locale.US)
                    honorificCasing[upper] ?: if (token.length > 1 && token == upper && token.any(Char::isLetter)) {
                        token.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
                    } else {
                        token
                    }
                }
        }

        fun isExpiredSessionResponse(statusCode: Int, finalUrl: String, html: String): Boolean {
            if (statusCode == 401 || statusCode == 403) return true
            val lowUrl = finalUrl.lowercase()
            if (lowUrl.contains("youlogin.jsp") ||
                lowUrl.contains("accounts.zoho.") ||
                lowUrl.contains("loginservlet")
            ) {
                return true
            }
            if (html.isBlank()) return false
            val lowHtml = html.lowercase()
            val hasPortalContent = lowHtml.contains("studentattendance") ||
                lowHtml.contains("internalmark") ||
                lowHtml.contains("timetable")
            if (hasPortalContent) return false

            if (lowHtml.contains("youlogin.jsp") ||
                lowHtml.contains("accounts.zoho.") ||
                lowHtml.contains("session expired")
            ) {
                return true
            }
            return Jsoup.parse(html).select("input[type=password]").isNotEmpty()
        }

        fun hasExplicitInvalidCredentials(html: String): Boolean {
            if (html.isBlank()) return false
            val low = html.lowercase()
            return low.contains("invalid password") ||
                low.contains("invalid user") ||
                low.contains("invalid username") ||
                low.contains("incorrect password") ||
                low.contains("incorrect username") ||
                low.contains("wrong password") ||
                low.contains("invalid credentials") ||
                low.contains("authentication failed") ||
                (low.contains("invalid") && (low.contains("password") || low.contains("login")))
        }

        fun isLikelyPortalErrorOrCaptiveHtml(html: String): Boolean {
            if (html.isBlank()) return true
            val low = html.lowercase()
            if (low.contains("captive portal") ||
                low.contains("wi-fi login") ||
                low.contains("wifi login") ||
                low.contains("hotspot login") ||
                low.contains("sophos") ||
                low.contains("cyberoam") ||
                low.contains("aruba") ||
                low.contains("fortigate")
            ) {
                return true
            }
            if ((low.contains("401") && low.contains("unauthorized")) ||
                (low.contains("403") && low.contains("forbidden")) ||
                (low.contains("500") && low.contains("internal server error")) ||
                (low.contains("502") && low.contains("bad gateway")) ||
                (low.contains("503") && low.contains("unavailable"))
            ) {
                return true
            }
            val doc = Jsoup.parse(html)
            if (doc.select("input[type=password]").isNotEmpty() &&
                !low.contains("studentattendance") &&
                !low.contains("internalmark") &&
                !low.contains("timetable")
            ) {
                return true
            }
            return false
        }

        fun parseProfileHtml(html: String, fallbackId: String = ""): StudentProfile {
            if (html.isBlank()) {
                return StudentProfile(
                    name = "SRM Student",
                    registerNumber = fallbackId.ifBlank { "Not Signed In" },
                    program = "B.Tech",
                    department = "SRMIST KTR",
                    semester = "SRMIST Kattankulathur",
                    batch = ""
                )
            }
            val doc = Jsoup.parse(html)
            val kv = mutableMapOf<String, String>()

            // 1. Table row key/value pairs
            for (row in doc.select("table tr")) {
                val cells = row.select("td, th")
                var i = 0
                while (i < cells.size - 1) {
                    val key = cells[i].text().trim().lowercase().removeSuffix(":").trim()
                    val value = cells[i + 1].text().trim()
                    if (key.isNotBlank() && value.isNotBlank() && !value.endsWith(":")) {
                        kv.putIfAbsent(key, value)
                        i += 2
                    } else {
                        i += 1
                    }
                }
            }

            // 2. Bootstrap / JSP form-group / label-value pairs
            for (group in doc.select(".form-group, .row")) {
                val label = group.selectFirst("label, b, strong")?.text()?.trim()?.lowercase()?.removeSuffix(":")?.trim()
                val valueEl = group.select("span, p, div.col-sm-8, div.col-md-8, div.col-6").lastOrNull()
                val value = valueEl?.text()?.trim()
                if (!label.isNullOrBlank() && !value.isNullOrBlank() && value.lowercase() != label) {
                    kv.putIfAbsent(label, value)
                }
            }

            fun pick(vararg keys: String): String {
                for (k in keys) {
                    kv[k]?.takeIf { it.isNotBlank() }?.let { return it }
                    val fuzzy = kv.entries.firstOrNull { it.key.contains(k) }?.value
                    if (!fuzzy.isNullOrBlank()) return fuzzy
                }
                return ""
            }

            val bodyText = doc.body().text()
            val regFromRegex = Regex("""\bRA\d{10,16}\b""").find(bodyText)?.value

            return StudentProfile(
                name = pick("student name", "full name", "name").ifBlank { "SRM Student" },
                registerNumber = pick("registration number", "register number", "reg. no", "reg no", "register no")
                    .ifBlank { regFromRegex ?: fallbackId.ifBlank { "SRM Student" } },
                program = pick("program", "degree", "course").ifBlank { "B.Tech" },
                department = pick("department", "branch", "specialization").ifBlank { "SRMIST" },
                semester = pick("semester", "current semester", "sem").ifBlank { "1st Year" },
                batch = pick("batch").ifBlank { "Batch 1" },
                email = pick("email", "official email", "student email", "personal email"),
                gender = pick("gender", "sex"),
                dateOfBirth = pick("date of birth", "dob", "birth date"),
                institutionName = pick("institution name", "institution", "college", "campus")
                    .ifBlank { "SRM Institute of Science and Technology" },
                classSection = pick("class & section", "class and section", "section", "class"),
                facultyAdvisor = pick("faculty advisor", "class advisor", "advisor", "mentor"),
                phoneNumber = pick("phone number", "mobile number", "student mobile", "mobile no", "contact no", "phone"),
                parentName = pick("parent name", "father name", "mother name", "guardian name", "parent/guardian"),
                parentPhone = pick("parent phone", "parent mobile", "father mobile", "guardian mobile", "parent contact")
            )
        }

        private fun inferCourseType(rawType: String, code: String): String {
            val trimmed = rawType.trim()
            if (trimmed.isNotBlank() && !trimmed.equals("Theory", ignoreCase = true)) {
                return trimmed
            }
            val upper = code.trim().uppercase()
            return when {
                upper.endsWith("L") -> "Lab"
                upper.endsWith("J") -> "Joint"
                upper.endsWith("P") -> "Practical"
                trimmed.isNotBlank() -> trimmed
                else -> "Theory"
            }
        }

        private fun inferDefaultCredits(code: String, courseType: String): Double {
            if (courseType.contains("lab", ignoreCase = true) || code.uppercase().endsWith("L")) return 2.0
            return 3.0
        }

        private fun parseScrapedCredits(raw: String?): Double? {
            if (raw.isNullOrBlank()) return null
            val num = Regex("""\d+(?:\.\d+)?""").find(raw.trim())?.value?.toDoubleOrNull() ?: return null
            return num.takeIf { it in 0.5..12.0 }
        }

        private fun enrichAttendanceMetadata(
            attendance: List<SubjectAttendance>,
            legend: List<CourseLookupEntry>,
            marks: List<SubjectMarks>
        ): List<SubjectAttendance> {
            val creditsByCode = linkedMapOf<String, Double>()
            val typeByCode = linkedMapOf<String, String>()
            val facultyByCode = linkedMapOf<String, String>()
            legend.forEach { entry ->
                val c = entry.courseCode.uppercase()
                if (c.isNotBlank()) {
                    entry.credits?.let { creditsByCode.putIfAbsent(c, it) }
                    if (entry.courseType.isNotBlank()) typeByCode.putIfAbsent(c, entry.courseType)
                    if (entry.facultyName.isNotBlank()) facultyByCode.putIfAbsent(c, entry.facultyName)
                }
            }
            marks.forEach { m ->
                val c = m.courseCode.uppercase()
                if (m.credits > 0.0) creditsByCode.putIfAbsent(c, m.credits)
                if (m.facultyName.isNotBlank()) facultyByCode.putIfAbsent(c, m.facultyName)
            }
            return attendance.map { att ->
                val key = att.courseCode.uppercase()
                val resolvedType = inferCourseType(typeByCode[key].orEmpty().ifBlank { att.category }, att.courseCode)
                val resolvedCredits = creditsByCode[key] ?: att.credits
                val resolvedFaculty = att.resolvedFaculty.ifBlank { facultyByCode[key].orEmpty() }
                att.copy(
                    category = resolvedType,
                    credits = resolvedCredits,
                    faculty = resolvedFaculty,
                    facultyName = resolvedFaculty
                )
            }
        }

        private fun enrichMarksMetadata(
            marks: List<SubjectMarks>,
            legend: List<CourseLookupEntry>,
            attendance: List<SubjectAttendance>
        ): List<SubjectMarks> {
            val lookup = TimetableCourseResolver.buildCourseLookup(
                legendEntries = legend,
                attendance = attendance,
                marks = marks
            )
            val creditsByCode = linkedMapOf<String, Double>()
            val typeByCode = linkedMapOf<String, String>()
            val facultyByCode = linkedMapOf<String, String>()
            legend.forEach { entry ->
                val c = entry.courseCode.uppercase()
                if (c.isNotBlank()) {
                    entry.credits?.let { creditsByCode[c] = it }
                    if (entry.courseType.isNotBlank()) typeByCode[c] = entry.courseType
                    if (entry.facultyName.isNotBlank()) facultyByCode.putIfAbsent(c, entry.facultyName)
                }
            }
            val attendanceTitleByCode = linkedMapOf<String, String>()
            attendance.forEach { att ->
                val c = att.courseCode.uppercase()
                if (att.credits > 0.0) creditsByCode.putIfAbsent(c, att.credits)
                if (att.category.isNotBlank()) typeByCode.putIfAbsent(c, att.category)
                if (att.resolvedFaculty.isNotBlank()) facultyByCode.putIfAbsent(c, att.resolvedFaculty)
                val attTitle = cleanCourseTitle(att.courseTitle, att.courseCode)
                if (attTitle.isNotBlank() && !TimetableCourseResolver.looksLikeCourseCodeOnly(attTitle)) {
                    attendanceTitleByCode.putIfAbsent(c, attTitle)
                }
            }
            return marks.map { item ->
                val key = item.courseCode.uppercase()
                val meta = lookup.byCode[key]
                val cleanItemTitle = cleanCourseTitle(item.courseTitle, item.courseCode)
                val cleanMetaTitle = meta?.courseTitle
                    ?.let { cleanCourseTitle(it, item.courseCode) }
                    ?.takeIf { it.isNotBlank() && !TimetableCourseResolver.looksLikeCourseCodeOnly(it) }
                val resolvedTitle = attendanceTitleByCode[key]
                    ?: cleanMetaTitle
                    ?: cleanItemTitle.ifBlank { item.courseCode }
                val resolvedType = inferCourseType(typeByCode[key].orEmpty().ifBlank { item.courseType }, item.courseCode)
                val resolvedCredits = creditsByCode[key] ?: item.credits
                val resolvedFaculty = item.facultyName.ifBlank {
                    meta?.facultyName.orEmpty().ifBlank { facultyByCode[key].orEmpty() }
                }
                item.copy(
                    courseTitle = resolvedTitle,
                    courseType = resolvedType,
                    credits = resolvedCredits,
                    facultyName = resolvedFaculty
                )
            }
        }

        fun parseAttendanceHtml(html: String): List<SubjectAttendance> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html)
            doc.select("script, style").remove()
            val items = mutableListOf<SubjectAttendance>()
            for (table in doc.select("table")) {
                val headerRow = table.select("tr").firstOrNull { row ->
                    val text = row.text().lowercase()
                    (text.contains("course") || text.contains("subject") || text.contains("code")) &&
                        (text.contains("conducted") || text.contains("max") || text.contains("att") || text.contains("present"))
                } ?: continue

                val headers = headerRow.select("th, td").map { it.text().trim().lowercase() }
                val codeIdx = headers.indexOfFirst { it.contains("code") }
                val titleIdx = headers.indexOfFirst {
                    (it.contains("title") || it.contains("description") || it.contains("subject") || it.contains("name")) &&
                        !it.contains("faculty") && !it.contains("staff") && !it.contains("teacher") && !it.contains("student")
                }
                val catIdx = headers.indexOfFirst { it.contains("category") || it.contains("type") }
                val creditIdx = headers.indexOfFirst { it.contains("credit") || it == "cr" || it == "cr." || it == "c" }
                val facultyIdx = headers.indexOfFirst {
                    it.contains("faculty name") || it.contains("faculty") || it.contains("staff") || it.contains("instructor")
                }
                val slotIdx = headers.indexOfFirst { it.contains("slot") }
                val roomIdx = headers.indexOfFirst { it.contains("room") }
                val conductedIdx = headers.indexOfFirst {
                    (it.contains("conducted") || it.contains("max") || it.contains("total")) &&
                        !it.contains("%") && !it.contains("percent") && !it.contains("avg")
                }
                val absentIdx = headers.indexOfFirst {
                    it.contains("absent") && !it.contains("%") && !it.contains("percent")
                }
                val presentIdx = headers.indexOfFirst {
                    (it.contains("present") || it.contains("attended") || it.contains("att.")) &&
                        !it.contains("%") && !it.contains("percent") && !it.contains("avg")
                }

                if (conductedIdx < 0) continue

                val rows = table.select("tr").dropWhile { it != headerRow }.drop(1)
                for (row in rows) {
                    runCatching {
                        val cols = row.select("> td").map { it.text().trim() }
                            .ifEmpty { row.select("td").map { it.text().trim() } }
                        if (cols.size <= conductedIdx) return@runCatching

                        val firstCol = cols.firstOrNull().orEmpty().trim()
                        val rawCode = cols.getOrNull(codeIdx).orEmpty().trim()
                        if (TimetableCourseResolver.isSummaryCourse(firstCol) ||
                            (codeIdx >= 0 && TimetableCourseResolver.isSummaryCourse(rawCode))
                        ) {
                            return@runCatching
                        }

                        val code = TimetableCourseResolver.extractCourseCode(rawCode)
                            ?: cleanCourseCode(rawCode).ifBlank {
                                cols.getOrNull(titleIdx)?.let { TimetableCourseResolver.extractCourseCode(it) }.orEmpty()
                            }
                        val title = cleanCourseTitle(cols.getOrNull(titleIdx).orEmpty(), code).ifBlank { code }
                        if (TimetableCourseResolver.isSummaryCourse(code, title)) {
                            return@runCatching
                        }

                        val category = inferCourseType(cols.getOrNull(catIdx).orEmpty(), code)
                        val scrapedCredits = if (creditIdx >= 0) parseScrapedCredits(cols.getOrNull(creditIdx)) else null
                        val conducted = cols.getOrNull(conductedIdx)?.toDoubleOrNull()?.toInt()
                            ?.takeIf { it > 0 } ?: return@runCatching
                        val absent = when {
                            absentIdx >= 0 -> (cols.getOrNull(absentIdx)?.toDoubleOrNull()?.toInt() ?: 0)
                                .coerceIn(0, conducted)
                            presentIdx >= 0 -> {
                                val present = (cols.getOrNull(presentIdx)?.toDoubleOrNull()?.toInt() ?: conducted)
                                    .coerceIn(0, conducted)
                                (conducted - present).coerceAtLeast(0)
                            }
                            else -> 0
                        }
                        val facultyClean = cleanFacultyName(cols.getOrNull(facultyIdx))

                        if (code.isNotBlank() && conducted > 0) {
                            items += SubjectAttendance(
                                courseCode = code,
                                courseTitle = title,
                                category = category,
                                faculty = facultyClean,
                                slot = cols.getOrNull(slotIdx).orEmpty(),
                                room = cols.getOrNull(roomIdx).orEmpty(),
                                conductedHours = conducted,
                                absentHours = absent,
                                credits = scrapedCredits ?: inferDefaultCredits(code, category),
                                facultyName = facultyClean
                            )
                        }
                    }
                }
            }
            return items.distinctBy { "${it.courseCode}_${it.category}_${it.slot}" }
        }

        private class MarksAccumulator(
            val courseCode: String,
            var courseTitle: String,
            var courseType: String,
            var credits: Double?,
            var facultyName: String = "",
            val components: MutableList<MarkComponent> = mutableListOf(),
            var summaryComponent: MarkComponent? = null
        )

        fun parseMarksHtml(html: String): List<SubjectMarks> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html)
            doc.select("script, style").remove()
            val grouped = linkedMapOf<String, MarksAccumulator>()

            for (table in doc.select("table")) {
                val headerRow = table.select("tr").firstOrNull { row ->
                    val text = row.text().lowercase()
                    text.contains("code") &&
                        (text.contains("mark") || text.contains("test") || text.contains("ft-") ||
                            text.contains("ca-") || text.contains("ct-") || text.contains("cla") ||
                            text.contains("internal") || text.contains("assessment"))
                } ?: continue

                val rawHeaders = headerRow.select("th, td").map { it.text().trim() }
                val headers = rawHeaders.map { it.lowercase() }
                val codeIdx = headers.indexOfFirst { it.contains("code") }
                val titleIdx = headers.indexOfFirst {
                    (it.contains("title") || it.contains("subject") || it.contains("description") || it.contains("name")) &&
                        !it.contains("faculty") && !it.contains("staff") && !it.contains("teacher") &&
                        !it.contains("student") && !it.contains("exam") && !it.contains("component") &&
                        !it.contains("test") && !it.contains("assessment")
                }
                val facultyIdx = headers.indexOfFirst {
                    it.contains("faculty name") || it.contains("faculty") || it.contains("staff") || it.contains("instructor")
                }
                val typeIdx = headers.indexOfFirst { it.contains("type") || it.contains("category") }
                val creditIdx = headers.indexOfFirst { it.contains("credit") || it == "cr" || it == "cr." || it == "c" }
                val perfIdx = headers.indexOfFirst { it.contains("performance") }
                val componentNameIdx = headers.indexOfFirst {
                    it != headers.getOrNull(titleIdx) &&
                        (it.contains("component") || it.contains("assessment") || it.contains("exam") ||
                            it.contains("test") || it.contains("evaluation") || it.contains("particular") ||
                            it.contains("cla"))
                }
                val slashScoreColIdx = headers.indexOfFirst {
                    (it.contains("mark") && it.contains("max")) || it.contains("scored / max") || it.contains("mark/max")
                }
                val maxMarkIdx = headers.indexOfFirst {
                    it != headers.getOrNull(slashScoreColIdx) &&
                        (it.contains("max") || it.contains("out of")) &&
                        !it.contains("%")
                }
                val obtainedMarkIdx = headers.indexOfFirst {
                    it != headers.getOrNull(slashScoreColIdx) &&
                        it != headers.getOrNull(maxMarkIdx) &&
                        (it.contains("mark") || it.contains("scored") || it.contains("obtained")) &&
                        !it.contains("max") && !it.contains("%")
                }

                if (codeIdx < 0) continue

                var activeCode = ""
                var activeTitle = ""
                var activeType = ""
                var activeCredits: Double? = null
                var activeFaculty = ""

                val rows = table.select("tr").dropWhile { it != headerRow }.drop(1)
                for (row in rows) {
                    runCatching {
                        val cols = row.select("> td").ifEmpty { row.select("td") }
                        if (cols.isEmpty()) return@runCatching

                        // Account for rowspan-shifted continuation rows where leading columns are omitted
                        val colShift = (rawHeaders.size - cols.size).coerceAtLeast(0)
                        fun cellAt(headerIdx: Int): Element? {
                            if (headerIdx < 0) return null
                            val actualIdx = headerIdx - colShift
                            return if (actualIdx in cols.indices) cols[actualIdx] else null
                        }

                        val firstCellText = cols.firstOrNull()?.text()?.trim().orEmpty()
                        val codeCellText = if (colShift == 0 && codeIdx in cols.indices) cols[codeIdx].text().trim() else ""

                        if (TimetableCourseResolver.isSummaryCourse(firstCellText) ||
                            (codeCellText.isNotBlank() && TimetableCourseResolver.isSummaryCourse(codeCellText))
                        ) {
                            activeCode = ""
                            return@runCatching
                        }

                        val rowCode = if (codeCellText.isNotBlank()) {
                            TimetableCourseResolver.extractCourseCode(codeCellText) ?: cleanCourseCode(codeCellText)
                        } else if (colShift > 0 || codeCellText.isBlank()) {
                            activeCode
                        } else {
                            ""
                        }

                        if (rowCode.isBlank() || TimetableCourseResolver.isSummaryCourse(rowCode)) return@runCatching

                        if (codeCellText.isNotBlank()) {
                            activeCode = rowCode
                            activeTitle = cleanCourseTitle(cellAt(titleIdx)?.text().orEmpty(), rowCode)
                                .ifBlank { rowCode }
                            activeType = inferCourseType(cellAt(typeIdx)?.text()?.trim().orEmpty(), rowCode)
                            activeCredits = if (creditIdx >= 0) parseScrapedCredits(cellAt(creditIdx)?.text()) else null
                            activeFaculty = cleanFacultyName(cellAt(facultyIdx)?.text())
                        }

                        val resolvedTitle = cleanCourseTitle(cellAt(titleIdx)?.text().orEmpty(), rowCode)
                            .takeIf { it.isNotBlank() && !TimetableCourseResolver.isSummaryCourse(rowCode, it) }
                            ?: activeTitle.ifBlank { rowCode }
                        val resolvedType = inferCourseType(
                            cellAt(typeIdx)?.text()?.trim().orEmpty().ifBlank { activeType },
                            rowCode
                        )
                        val resolvedCredits = (if (creditIdx >= 0) parseScrapedCredits(cellAt(creditIdx)?.text()) else null)
                            ?: activeCredits
                        val resolvedFaculty = cleanFacultyName(cellAt(facultyIdx)?.text()).ifBlank { activeFaculty }

                        val acc = grouped.getOrPut(rowCode) {
                            MarksAccumulator(
                                courseCode = rowCode,
                                courseTitle = resolvedTitle,
                                courseType = resolvedType,
                                credits = resolvedCredits,
                                facultyName = resolvedFaculty
                            )
                        }
                        if (acc.facultyName.isBlank() && resolvedFaculty.isNotBlank()) {
                            acc.facultyName = resolvedFaculty
                        }
                        if (resolvedTitle.length > acc.courseTitle.length && !TimetableCourseResolver.looksLikeCourseCodeOnly(resolvedTitle)) {
                            acc.courseTitle = resolvedTitle
                        }
                        if (acc.credits == null && resolvedCredits != null) {
                            acc.credits = resolvedCredits
                        }

                        val rowComponents = mutableListOf<MarkComponent>()
                        if (perfIdx >= 0) {
                            cellAt(perfIdx)?.let { perfCell ->
                                rowComponents += parseComponentsFromCell(perfCell)
                            }
                        }

                        if (rowComponents.isEmpty() && componentNameIdx >= 0 && (slashScoreColIdx >= 0 || (obtainedMarkIdx >= 0 && maxMarkIdx >= 0))) {
                            val compLabelRaw = cellAt(componentNameIdx)?.text()?.trim().orEmpty()
                            val compLabel = compLabelRaw.ifBlank { "Part ${acc.components.size + 1}" }
                            val parsedPair = if (slashScoreColIdx >= 0) {
                                val txt = cellAt(slashScoreColIdx)?.text()?.trim().orEmpty()
                                Regex("""(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""").find(txt)?.let { m ->
                                    val sc = m.groupValues[1].toDoubleOrNull()
                                    val mx = m.groupValues[2].toDoubleOrNull()
                                    if (sc != null && mx != null && mx > 0.0) sc to mx else null
                                }
                            } else {
                                val sc = cellAt(obtainedMarkIdx)?.text()?.trim()?.toDoubleOrNull()
                                val mx = cellAt(maxMarkIdx)?.text()?.trim()?.toDoubleOrNull()
                                if (sc != null && mx != null && mx > 0.0) sc to mx else null
                            }
                            if (parsedPair != null) {
                                if (compLabel.equals("Total", ignoreCase = true) ||
                                    compLabel.equals("Grand Total", ignoreCase = true) ||
                                    compLabel.equals("Internal Total", ignoreCase = true)
                                ) {
                                    acc.summaryComponent = MarkComponent(compLabel, parsedPair.first, parsedPair.second)
                                } else {
                                    rowComponents += MarkComponent(compLabel, parsedPair.first, parsedPair.second)
                                }
                            }
                        }

                        if (rowComponents.isEmpty() && perfIdx < 0) {
                            // Parse single/multi-column marks (e.g. CT-1 (15) | CT-2 (15) or Mark / Max. Mark across rows)
                            val explicitCompName = cellAt(componentNameIdx)?.text()?.trim().orEmpty()
                            for (cIdx in headers.indices) {
                                if (cIdx == codeIdx || cIdx == titleIdx || cIdx == typeIdx || cIdx == creditIdx || cIdx == componentNameIdx) continue
                                val hdr = rawHeaders[cIdx]
                                val hdrLow = headers[cIdx]
                                if (hdrLow.contains("total") || hdrLow.contains("s.no") || hdrLow.contains("sl") || hdrLow.contains("%")) continue
                                val cellText = cellAt(cIdx)?.text()?.trim().orEmpty()
                                val slashMatch = Regex("""(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""").find(cellText)
                                if (slashMatch != null) {
                                    val sc = slashMatch.groupValues[1].toDoubleOrNull()
                                    val mx = slashMatch.groupValues[2].toDoubleOrNull()
                                    if (sc != null && mx != null && mx > 0.0) {
                                        val label = when {
                                            explicitCompName.isNotBlank() -> explicitCompName
                                            hdrLow.contains("mark") && hdrLow.contains("max") -> "Internal"
                                            else -> hdr.substringBefore("(").trim()
                                        }
                                        rowComponents += MarkComponent(label, sc, mx)
                                    }
                                } else if (cIdx != maxMarkIdx) {
                                    val scored = cellText.toDoubleOrNull() ?: continue
                                    val maxFromExplicit = if (maxMarkIdx >= 0) cellAt(maxMarkIdx)?.text()?.trim()?.toDoubleOrNull() else null
                                    val maxFromHdr = maxFromExplicit ?: Regex("""\((\d+(?:\.\d+)?)\)|/\s*(\d+(?:\.\d+)?)""")
                                        .find(hdr)?.let { m ->
                                            (m.groupValues[1].ifBlank { m.groupValues[2] }).toDoubleOrNull()
                                        } ?: 20.0
                                    if (maxFromHdr > 0.0) {
                                        val label = when {
                                            explicitCompName.isNotBlank() -> explicitCompName
                                            hdrLow.contains("mark") -> "Internal"
                                            else -> hdr.substringBefore("(").trim()
                                        }
                                        rowComponents += MarkComponent(label, scored, maxFromHdr)
                                    }
                                }
                            }
                        }

                        for (comp in rowComponents) {
                            val isTotalLabel = comp.name.equals("Total", ignoreCase = true) ||
                                comp.name.equals("Grand Total", ignoreCase = true)
                            if (isTotalLabel) {
                                acc.summaryComponent = comp
                            } else {
                                val uniqueName = if (acc.components.any { it.name.equals(comp.name, ignoreCase = true) }) {
                                    "${comp.name} #${acc.components.size + 1}"
                                } else {
                                    comp.name
                                }
                                // Skip exact duplicate component entries when HTML repeats tables
                                val isExactDup = acc.components.any {
                                    it.name.equals(comp.name, ignoreCase = true) &&
                                        it.scored == comp.scored &&
                                        it.maxMarks == comp.maxMarks
                                }
                                if (!isExactDup) {
                                    acc.components += comp.copy(name = uniqueName)
                                }
                            }
                        }
                    }
                }
            }

            return grouped.values.mapNotNull { acc ->
                val finalComponents = if (acc.components.isNotEmpty()) {
                    acc.components.toList()
                } else {
                    listOfNotNull(acc.summaryComponent)
                }
                if (finalComponents.isEmpty()) return@mapNotNull null
                SubjectMarks(
                    courseCode = acc.courseCode,
                    courseTitle = acc.courseTitle,
                    courseType = acc.courseType,
                    credits = acc.credits ?: inferDefaultCredits(acc.courseCode, acc.courseType),
                    components = finalComponents,
                    facultyName = acc.facultyName
                )
            }
        }

        fun parseInnerMarkComponentsHtml(html: String): List<MarkComponent> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html)
            doc.select("script, style").remove()
            val components = mutableListOf<MarkComponent>()
            val slashRegex = Regex("""(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""")

            for (table in doc.select("table")) {
                val headerRow = table.select("tr").firstOrNull { row ->
                    val t = row.text().lowercase()
                    t.contains("component") && (t.contains("mark") || t.contains("max"))
                } ?: continue
                // Skip outer layout wrapper tables so nested component tables are parsed only once.
                if (headerRow.closest("table") !== table) continue

                val headers = headerRow.select("th, td").map { it.text().trim().lowercase() }
                val compIdx = headers.indexOfFirst { it.contains("component") }
                val markIdx = headers.indexOfFirst { it.contains("mark") || it.contains("max") }
                if (compIdx < 0 || markIdx < 0) continue

                val rows = table.select("tr").dropWhile { it != headerRow }.drop(1)
                for (row in rows) {
                    if (row.closest("table") !== table) continue
                    val cols = row.select("> td").ifEmpty { row.select("td") }.map { it.text().trim() }
                    if (cols.size <= maxOf(compIdx, markIdx)) continue
                    val compName = cols[compIdx]
                        .replace('\u00A0', ' ')
                        .trim()
                        .replace(Regex("\\s+"), " ")
                    if (compName.isBlank() ||
                        compName.equals("Total", ignoreCase = true) ||
                        compName.equals("Grand Total", ignoreCase = true)
                    ) continue

                    val match = slashRegex.find(cols[markIdx]) ?: continue
                    val scored = match.groupValues[1].toDoubleOrNull() ?: continue
                    val max = match.groupValues[2].toDoubleOrNull() ?: continue
                    if (max <= 0.0) continue

                    val isDup = components.any {
                        it.name.equals(compName, ignoreCase = true) &&
                            it.scored == scored &&
                            it.maxMarks == max
                    }
                    if (!isDup) {
                        val uniqueName = if (components.any { it.name.equals(compName, ignoreCase = true) }) {
                            "$compName #${components.size + 1}"
                        } else {
                            compName
                        }
                        components += MarkComponent(uniqueName, scored, max)
                    }
                }
            }
            return components
        }

        private fun parseComponentsFromCell(cell: Element): List<MarkComponent> {
            val nestedCells = cell.select("table td").ifEmpty {
                cell.select("td").filter { it !== cell }
            }
            val zohoPattern = Regex("""([A-Za-z0-9\-]+)\s*/\s*(\d+(?:\.\d+)?)\s+(\d+(?:\.\d+)?)""")
            val fromNested = nestedCells.mapNotNull { nested ->
                zohoPattern.find(nested.text().trim())?.let { m ->
                    val max = m.groupValues[2].toDoubleOrNull() ?: return@let null
                    val scored = m.groupValues[3].toDoubleOrNull() ?: return@let null
                    if (max > 0.0) MarkComponent(m.groupValues[1], scored, max) else null
                }
            }
            if (fromNested.isNotEmpty()) return fromNested.distinctBy { it.name }

            val rawText = cell.text().trim()
            val slashPattern = Regex("""([A-Za-z0-9\-]+)\s*[:\-]?\s*(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""")
            return slashPattern.findAll(rawText).mapNotNull { m ->
                val scored = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
                val max = m.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
                if (max > 0.0) MarkComponent(m.groupValues[1], scored, max) else null
            }.toList()
        }

        /**
- Extracts registered course code, full subject title, slot letter(s), and room
- from SRM's timetable legend tables (or course registration summaries).
         */
        fun extractCourseLegend(html: String): List<CourseLookupEntry> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html)
            val entries = mutableListOf<CourseLookupEntry>()
            val dayOrderRowRegex = Regex("""^(?:Day\s*(?:Order)?\s*[:\-]?\s*\d|DO\s*[:\-]?\s*\d|Monday|Tuesday|Wednesday|Thursday|Friday)$""", RegexOption.IGNORE_CASE)

            for (table in doc.select("table")) {
                runCatching {
                    val firstCells = table.select("tr").mapNotNull { it.select("th, td").firstOrNull()?.text()?.trim() }
                    if (firstCells.count { dayOrderRowRegex.matches(it) } >= 3) {
                        // Skip the Day Order matrix grid itself
                        return@runCatching
                    }

                    val headerRow = table.select("tr").firstOrNull { row ->
                        val text = row.text().lowercase()
                        (text.contains("code") && (text.contains("title") || text.contains("name") || text.contains("subject") || text.contains("course") || text.contains("slot"))) ||
                            (text.contains("slot") && (text.contains("course") || text.contains("subject") || text.contains("title")))
                    }

                    if (headerRow != null) {
                        val headers = headerRow.select("th, td").map { it.text().trim().lowercase() }
                        val codeIdx = headers.indexOfFirst { it.contains("code") }
                        val titleIdx = headers.indexOfFirst {
                            (it.contains("title") || it.contains("subject") || it.contains("description") || it.contains("course name") || it.contains("name")) &&
                                !it.contains("faculty") && !it.contains("staff") && !it.contains("teacher") && !it.contains("student")
                        }
                        val slotIdx = headers.indexOfFirst { it.contains("slot") }
                        val roomIdx = headers.indexOfFirst { it.contains("room") || it.contains("venue") || it.contains("hall") || it.contains("location") }
                        val creditIdx = headers.indexOfFirst { it.contains("credit") || it == "cr" || it == "cr." || it == "c" }
                        val typeIdx = headers.indexOfFirst { it.contains("type") || it.contains("category") }
                        val facultyIdx = headers.indexOfFirst {
                            it.contains("faculty name") || it.contains("faculty") || it.contains("staff") || it.contains("instructor")
                        }

                        val rows = table.select("tr").dropWhile { it != headerRow }.drop(1)
                        for (row in rows) {
                            runCatching {
                                val cols = row.select("> td").map { it.text().trim() }
                                    .ifEmpty { row.select("td").map { it.text().trim() } }
                                if (cols.isEmpty()) return@runCatching

                                val rawCodeCol = if (codeIdx >= 0) cols.getOrNull(codeIdx).orEmpty() else ""
                                val rawTitleCol = if (titleIdx >= 0) cols.getOrNull(titleIdx).orEmpty() else ""
                                if (TimetableCourseResolver.isSummaryCourse(cols.firstOrNull().orEmpty()) ||
                                    (codeIdx >= 0 && rawCodeCol.isNotBlank() && TimetableCourseResolver.isSummaryCourse(rawCodeCol))
                                ) {
                                    return@runCatching
                                }
                                val code = TimetableCourseResolver.extractCourseCode(rawCodeCol)
                                    ?: TimetableCourseResolver.extractCourseCode(rawTitleCol)
                                    ?: cleanCourseCode(rawCodeCol).takeIf { it.isNotBlank() && it.any(Char::isDigit) }
                                    ?: ""
                                var title = cleanCourseTitle(rawTitleCol, code)
                                if (title.isBlank() && rawCodeCol.length > code.length + 2) {
                                    title = cleanCourseTitle(
                                        rawCodeCol.replace(code, "", ignoreCase = true),
                                        code
                                    )
                                }

                                val slot = if (slotIdx >= 0) cols.getOrNull(slotIdx).orEmpty() else ""
                                val room = if (roomIdx >= 0) cols.getOrNull(roomIdx).orEmpty().takeUnless { it == "-" || it.equals("NA", true) }.orEmpty() else ""
                                val credits = if (creditIdx >= 0) parseScrapedCredits(cols.getOrNull(creditIdx)) else null
                                val courseType = if (typeIdx >= 0) cols.getOrNull(typeIdx).orEmpty() else ""
                                val facultyClean = cleanFacultyName(if (facultyIdx >= 0) cols.getOrNull(facultyIdx) else null)
                                if (code.isNotBlank() || (title.isNotBlank() && slot.isNotBlank())) {
                                    entries += CourseLookupEntry(
                                        courseCode = code,
                                        courseTitle = title.ifBlank { code },
                                        slotRaw = slot,
                                        room = room,
                                        credits = credits,
                                        courseType = courseType,
                                        facultyName = facultyClean
                                    )
                                }
                            }
                        }
                    } else {
                        // Fallback: scan key/legend rows containing inline "Slot : Code - Title" or "Code - Title"
                        val inlinePattern = Regex(
                            """^(?:([A-G]|P\d{1,2}(?:\s*[\u2013\u2014\-]\s*P?\d{1,2})?)\s*[:\-]\s*)?(\d{2}[A-Z]{2,6}\d{3,4}[A-Z]?)\s*[:\u2013\u2014\-]\s*(.+)$""",
                            RegexOption.IGNORE_CASE
                        )
                        for (row in table.select("tr")) {
                            runCatching {
                                val cols = row.select("td, th").map { it.text().trim() }.filter { it.isNotBlank() }
                                val joined = cols.joinToString(" - ")
                                val m = inlinePattern.find(joined)
                                if (m != null) {
                                    val slot = m.groupValues[1].trim()
                                    val code = m.groupValues[2].uppercase().trim()
                                    val cleanedSecondCol = cols.getOrNull(1)?.takeIf { col ->
                                        cols.size >= 3 && col.any { ch -> ch.isLetter() } &&
                                            !TimetableCourseResolver.looksLikeCourseCodeOnly(col)
                                    }
                                    val rawLegendTitle = cleanedSecondCol ?: m.groupValues[3].trim()
                                    val title = cleanCourseTitle(rawLegendTitle, code)
                                    if (code.isNotBlank() && title.isNotBlank()) {
                                        entries += CourseLookupEntry(courseCode = code, courseTitle = title, slotRaw = slot)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return entries
        }

        fun parseTimetableHtml(
            html: String,
            attendance: List<SubjectAttendance> = emptyList(),
            marks: List<SubjectMarks> = emptyList(),
            extraLegendHtml: String = ""
        ): List<TimetableSlot> {
            if (html.isBlank()) return emptyList()
            val doc = Jsoup.parse(html)
            doc.select("script, style").remove()
            val cleanAttendance = attendance.map { att ->
                val cleaned = cleanCourseTitle(att.courseTitle, att.courseCode).ifBlank { att.courseCode }
                att.copy(courseTitle = cleaned)
            }
            val attTitleByCode = cleanAttendance.associate {
                it.courseCode.uppercase() to it.courseTitle
            }.filterValues { it.isNotBlank() && !TimetableCourseResolver.looksLikeCourseCodeOnly(it) }
            val cleanMarks = marks.map { m ->
                val resolved = attTitleByCode[m.courseCode.uppercase()]
                    ?: cleanCourseTitle(m.courseTitle, m.courseCode).ifBlank { m.courseCode }
                m.copy(courseTitle = resolved)
            }
            val legendEntries = extractCourseLegend(html) + extractCourseLegend(extraLegendHtml)
            val lookupIndex = TimetableCourseResolver.buildCourseLookup(
                legendEntries = legendEntries,
                attendance = cleanAttendance,
                marks = cleanMarks
            )

            val slots = mutableListOf<TimetableSlot>()
            val defaultTimeLabels = listOf(
                "08:00 - 08:50", "08:50 - 09:40", "09:45 - 10:35", "10:40 - 11:30",
                "11:35 - 12:25", "12:30 - 13:20", "13:25 - 14:15", "14:20 - 15:10",
                "15:10 - 16:00", "16:00 - 16:50", "16:50 - 17:40", "17:40 - 18:30"
            )
            val weekdayToDo = mapOf(
                "monday" to 1, "mon" to 1,
                "tuesday" to 2, "tue" to 2,
                "wednesday" to 3, "wed" to 3,
                "thursday" to 4, "thu" to 4,
                "friday" to 5, "fri" to 5
            )
            val timeRangeRegex = Regex("""(\d{1,2}[:.]\d{2})\s*(?:[\u2013\u2014\-]|to)+\s*(\d{1,2}[:.]\d{2})""", RegexOption.IGNORE_CASE)
            val roomTokenRegex = Regex("""\b(?:TP|UB|TECH\s*PARK|CLS|LAB|LH|AUD)[\s\-]*[A-Z0-9]+\b""", RegexOption.IGNORE_CASE)

            for (table in doc.select("table")) {
                var parsedHeaderTimes: List<String> = emptyList()
                for (row in table.select("tr")) {
                    runCatching {
                        val expandedCells = mutableListOf<String>()
                        for (cellEl in row.select("> td, > th").ifEmpty { row.select("td, th") }) {
                            val span = cellEl.attr("colspan").toIntOrNull()?.coerceIn(1, 6) ?: 1
                            val txt = cellEl.text().trim()
                            repeat(span) { expandedCells += txt }
                        }
                        if (expandedCells.isEmpty()) return@runCatching

                        val first = expandedCells.first()
                        val doMatch = Regex("""(?:Day\s*(?:Order)?\s*[:\-]?\s*|DO\s*[:\-]?\s*)(\d)""", RegexOption.IGNORE_CASE)
                            .find(first)
                        val dayOrder = doMatch?.groupValues?.get(1)?.toIntOrNull()
                            ?: weekdayToDo[first.lowercase().trim()]

                        if (dayOrder == null) {
                            val candidateTimes = expandedCells.drop(1).map { cellTxt ->
                                timeRangeRegex.find(cellTxt)?.let { m ->
                                    "${m.groupValues[1].replace('.', ':')} - ${m.groupValues[2].replace('.', ':')}"
                                } ?: ""
                            }
                            if (candidateTimes.count { it.isNotBlank() } >= 3) {
                                parsedHeaderTimes = candidateTimes
                            }
                            return@runCatching
                        }
                        if (dayOrder !in 1..5) return@runCatching

                        expandedCells.drop(1).forEachIndexed { idx, cell ->
                            val trimmed = cell.trim()
                            if (trimmed.isBlank() || trimmed == "-" || trimmed == "--" || trimmed == "---" || trimmed.equals("X", ignoreCase = true)) {
                                return@forEachIndexed
                            }

                            val timeLabel = parsedHeaderTimes.getOrNull(idx)?.takeIf { it.isNotBlank() }
                                ?: defaultTimeLabels.getOrElse(idx) { "Hour ${idx + 1}" }
                            val hourNumber = idx + 1
                            val hourBadge = "H$hourNumber"

                            val matched = TimetableCourseResolver.resolveEntryForCell(trimmed, lookupIndex)
                            if (matched != null) {
                                val cleanedMatchedTitle = cleanCourseTitle(matched.courseTitle, matched.courseCode)
                                val title = attTitleByCode[matched.courseCode.uppercase()]
                                    ?: cleanedMatchedTitle
                                        .takeIf { it.isNotBlank() && !TimetableCourseResolver.looksLikeCourseCodeOnly(it) && !TimetableCourseResolver.looksLikeRawSlotCode(it) }
                                    ?: matched.courseCode
                                val room = matched.room.ifBlank {
                                    roomTokenRegex.find(trimmed)?.value?.trim().orEmpty()
                                }.ifBlank { "SRM Campus" }
                                slots += TimetableSlot(
                                    id = "do$dayOrder-$hourNumber",
                                    dayOrder = dayOrder,
                                    hourOrder = hourNumber,
                                    timeSlot = timeLabel,
                                    courseCode = matched.courseCode,
                                    courseTitle = title,
                                    room = room,
                                    slotCode = hourBadge,
                                    status = ClassStatus.UPCOMING,
                                    facultyName = matched.facultyName
                                )
                            } else if (TimetableCourseResolver.looksLikeRawSlotCode(trimmed)) {
                                // Hide unassigned afternoon/lab slot codes (e.g., P6-P10) when course table is known
                                if (!lookupIndex.hasCourses) {
                                    slots += TimetableSlot(
                                        id = "do$dayOrder-$hourNumber",
                                        dayOrder = dayOrder,
                                        hourOrder = hourNumber,
                                        timeSlot = timeLabel,
                                        courseCode = "",
                                        courseTitle = "Free Period",
                                        room = "SRM Campus",
                                        slotCode = hourBadge,
                                        status = ClassStatus.UPCOMING
                                    )
                                }
                            } else {
                                val extractedCode = TimetableCourseResolver.extractCourseCode(trimmed)
                                val remainderTitle = if (!extractedCode.isNullOrBlank()) {
                                    trimmed.replace(extractedCode, "", ignoreCase = true)
                                        .replace(roomTokenRegex, "")
                                        .trim(' ', '-', ':', '/', '|', '(', ')')
                                } else {
                                    trimmed
                                }
                                val finalCode = extractedCode ?: cleanCourseCode(trimmed).ifBlank { trimmed.take(10) }
                                val finalTitle = cleanCourseTitle(remainderTitle, finalCode)
                                    .takeIf { it.length > 2 && !TimetableCourseResolver.looksLikeRawSlotCode(it) }
                                    ?: finalCode
                                val room = roomTokenRegex.find(trimmed)?.value?.trim().orEmpty().ifBlank { "SRM Campus" }
                                slots += TimetableSlot(
                                    id = "do$dayOrder-$hourNumber",
                                    dayOrder = dayOrder,
                                    hourOrder = hourNumber,
                                    timeSlot = timeLabel,
                                    courseCode = finalCode,
                                    courseTitle = finalTitle,
                                    room = room,
                                    slotCode = hourBadge,
                                    status = ClassStatus.UPCOMING
                                )
                            }
                        }
                    }
                }
            }
            return slots.distinctBy { it.id }
        }
    }
}

/**
- Configures OkHttpClient.Builder with SRM's SSL fallback for incomplete intermediate chains on *.srmist.edu.in.
 */
internal fun OkHttpClient.Builder.configureSrmPortalSsl(): OkHttpClient.Builder {
    val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
        init(null as KeyStore?)
    }
    val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()

    // SRMIST's sp.srmist.edu.in frequently serves an incomplete intermediate SSL chain;
    // verify standard trust first, and allow incomplete chain fallback specifically for *.srmist.edu.in.
    val portalTrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            defaultTm?.checkClientTrusted(chain, authType)
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            try {
                defaultTm?.checkServerTrusted(chain, authType)
            } catch (ex: CertificateException) {
                if (chain.isNullOrEmpty()) throw ex
                val leaf = chain.firstOrNull() ?: throw ex
                leaf.checkValidity()
                val leafSubject = leaf.subjectX500Principal?.name.orEmpty()
                val hasSrmHost = leafSubject.contains("srmist.edu.in", ignoreCase = true) ||
                    leaf.subjectAlternativeNames
                        ?.any { san -> san.getOrNull(1)?.toString()?.contains("srmist.edu.in", ignoreCase = true) == true } == true
                if (!hasSrmHost) {
                    throw ex
                }
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> =
            defaultTm?.acceptedIssuers ?: emptyArray()
    }

    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(portalTrustManager), SecureRandom())
    }
    sslSocketFactory(sslContext.socketFactory, portalTrustManager)
    hostnameVerifier { hostname, session ->
        javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session) &&
            (hostname.equals("sp.srmist.edu.in", ignoreCase = true) ||
                hostname.endsWith(".srmist.edu.in", ignoreCase = true))
    }
    return this
}
