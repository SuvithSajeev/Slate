/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.srm.academia.data.model.SyncState
import com.srm.academia.data.remote.configureSrmPortalSsl
import com.srm.academia.data.local.PersistentPortalCookieJar
import com.srm.academia.data.local.PortalCookieHeaderMerger
import com.srm.academia.data.local.PortalBackendMode
import com.srm.academia.data.local.PortalSessionStore
import com.srm.academia.data.local.PreferencesManager
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.remote.ManualCaptchaRequiredException
import com.srm.academia.data.remote.ScrapeOutcome
import com.srm.academia.data.remote.SrmAcademiaScraper
import com.srm.academia.data.remote.ZohoAcademiaScraper
import com.srm.academia.data.remote.ZohoChallengeRequiredException
import com.srm.academia.domain.PortalUrlSecurity
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.srm.academia.ui.components.CircleGlassIconButton
import com.srm.academia.ui.components.GlassCard
import com.srm.academia.ui.components.OpaqueDialogContainer
import com.srm.academia.ui.components.OpaqueModalTokens
import com.srm.academia.ui.components.PillTone
import com.srm.academia.ui.components.SlateMorphLoader
import com.srm.academia.ui.components.StatusPill
import com.srm.academia.ui.theme.LocalSrmTokens
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val PORTAL_ROOT_URL = "https://sp.srmist.edu.in/"
private const val PORTAL_ENTRY_URL = "https://sp.srmist.edu.in/srmiststudentportal/"
private const val PORTAL_HOME_URL = "https://sp.srmist.edu.in/srmiststudentportal/students/template/HRDSystem.jsp"
private const val PORTAL_LOGIN_URL = "https://sp.srmist.edu.in/srmiststudentportal/students/loginManager/youLogin.jsp"

private val GOOGLE_AUTH_HOST_REGEX = Regex(
    """^(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)*google\.(?:com|co\.[a-z]{2}|com\.[a-z]{2}|[a-z]{2})$"""
)
private val GSTATIC_OR_GOOGLEUSERCONTENT_REGEX = Regex(
    """^(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)*(?:gstatic\.com|googleusercontent\.com)$"""
)

internal fun isTrustedGoogleAuthUrl(rawUrl: String?): Boolean {
    val candidate = rawUrl?.trim().orEmpty()
    if (candidate.isEmpty() || candidate.length > 2048) return false
    if (candidate.contains('\u0000') || candidate.any { it.isISOControl() }) return false
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (!uri.rawUserInfo.isNullOrEmpty() || !uri.userInfo.isNullOrEmpty()) return false
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    if (host.isEmpty() || host.contains("..")) return false
    return GOOGLE_AUTH_HOST_REGEX.matches(host) ||
        GSTATIC_OR_GOOGLEUSERCONTENT_REGEX.matches(host) ||
        host == "accounts.youtube.com"
}

internal fun redactUrlForDisplay(rawUrl: String?): String {
    val candidate = rawUrl?.trim().orEmpty()
    if (candidate.isEmpty()) return ""
    val uri = runCatching { URI(candidate) }.getOrNull()
    if (uri != null && !uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
        val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
        return "${uri.scheme.lowercase()}://${uri.host.lowercase()}$path"
    }
    return candidate.substringBefore('?').substringBefore('#')
}
private const val PORTAL_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private class PortalInMemoryCookieJar : CookieJar {
    private val cookieStore = ConcurrentHashMap<String, Cookie>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!url.host.endsWith("srmist.edu.in", ignoreCase = true)) return
        val now = System.currentTimeMillis()
        val webCookieManager = CookieManager.getInstance()
        var updated = false
        for (cookie in cookies) {
            val key = "${cookie.domain}|${cookie.path}|${cookie.name}"
            if (cookie.expiresAt < now) {
                cookieStore.remove(key)
            } else {
                cookieStore[key] = cookie
            }
            webCookieManager.setCookie(url.toString(), cookie.toString())
            updated = true
        }
        if (updated) {
            webCookieManager.flush()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!url.host.endsWith("srmist.edu.in", ignoreCase = true)) return emptyList()
        val now = System.currentTimeMillis()
        // If a native WebView POST rotated JSESSIONID in CookieManager, sync the new value into our jar
        val webCookies = CookieManager.getInstance().getCookie(url.toString()).orEmpty()
        if (webCookies.isNotBlank() && cookieStore.isNotEmpty()) {
            val webJsession = webCookies.split(';')
                .map { it.trim() }
                .firstOrNull { it.startsWith("JSESSIONID=", ignoreCase = true) }
                ?.substringAfter('=')
                ?.trim()
            if (!webJsession.isNullOrBlank()) {
                val jarEntry = cookieStore.entries.firstOrNull {
                    it.value.name.equals("JSESSIONID", ignoreCase = true)
                }
                if (jarEntry != null && jarEntry.value.value != webJsession) {
                    val old = jarEntry.value
                    cookieStore[jarEntry.key] = Cookie.Builder()
                        .name(old.name)
                        .value(webJsession)
                        .domain(old.domain)
                        .path(old.path)
                        .apply {
                            if (old.secure) secure()
                            if (old.httpOnly) httpOnly()
                        }
                        .build()
                }
            }
        }

        val matching = mutableListOf<Cookie>()
        val iterator = cookieStore.entries.iterator()
        while (iterator.hasNext()) {
            val cookie = iterator.next().value
            if (cookie.expiresAt < now) {
                iterator.remove()
            } else if (cookie.matches(url)) {
                matching.add(cookie)
            }
        }
        return matching
    }

    fun clear() {
        cookieStore.clear()
    }

    fun toCookieHeader(): String {
        val now = System.currentTimeMillis()
        return cookieStore.values
            .filter { it.expiresAt >= now && it.domain.endsWith("srmist.edu.in", ignoreCase = true) }
            .distinctBy { it.name.lowercase() }
            .joinToString("; ") { "${it.name}=${it.value}" }
    }
}

private fun isLoginDocumentRequest(@Suppress("UNUSED_PARAMETER") request: WebResourceRequest?): Boolean {
    // Never intercept youLogin.jsp via OkHttp so native GIS (Google Workspace), WAF cookies,
    // X-Frame-Options, Referrer-Policy, and CSP nonces stay completely untouched.
    return false
}

private fun isCaptchaImageRequest(request: WebResourceRequest?): Boolean {
    if (request == null || !request.method.equals("GET", ignoreCase = true)) return false
    val uri = request.url ?: return false
    val host = uri.host.orEmpty()
    if (!host.equals("sp.srmist.edu.in", ignoreCase = true)) return false

    val fullUrl = uri.toString()
    val path = uri.path.orEmpty().lowercase()
    if (path.endsWith(".css") || path.endsWith(".js")) return false
    if (fullUrl.contains("captcha", ignoreCase = true)) return true

    val excludedAssets = listOf(".png", ".css", ".js", ".svg", ".ico")
    if (excludedAssets.any { path.endsWith(it) }) return false

    val acceptHeader = request.requestHeaders
        ?.entries
        ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
        ?.value
        .orEmpty()
    return acceptHeader.contains("image/", ignoreCase = true)
}

private fun fetchPortalResourceViaOkHttp(
    client: OkHttpClient,
    url: String,
    requestHeaders: Map<String, String>?,
    isDocument: Boolean,
    onNon200OrError: (String) -> Unit
): WebResourceResponse {
    val cookieManager = CookieManager.getInstance()

    return try {
        val accept = if (isDocument) {
            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8"
        } else {
            "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
        }
        val referer = if (isDocument) PORTAL_ENTRY_URL else PORTAL_LOGIN_URL

        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Referer", referer)
            .header("Accept", accept)
            .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("User-Agent", PORTAL_CHROME_UA)

        // Preserve legitimate page headers (e.g. X-Domain-Proof) while dropping WebView-identifying ones
        requestHeaders?.forEach { (key, value) ->
            val lower = key.lowercase()
            if (lower != "host" &&
                lower != "cookie" &&
                lower != "origin" &&
                lower != "referer" &&
                lower != "user-agent" &&
                lower != "accept" &&
                lower != "accept-language" &&
                lower != "x-requested-with" &&
                lower != "connection" &&
                lower != "content-length" &&
                !lower.startsWith("sec-ch-")
            ) {
                reqBuilder.header(key, value)
            }
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val finalUrl = resp.request.url.toString()
            val setCookies = resp.headers("Set-Cookie")
            if (setCookies.isNotEmpty()) {
                setCookies.forEach { cookie ->
                    cookieManager.setCookie(finalUrl, cookie)
                }
                cookieManager.flush()
            }

            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val mediaType = resp.body?.contentType()
            val defaultMime = if (isDocument) "text/html" else "image/jpeg"
            val mimeType = mediaType?.let { "${it.type}/${it.subtype}" }
                ?: resp.header("Content-Type")?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                ?: defaultMime
            val encoding = mediaType?.charset()?.name() ?: if (isDocument) "UTF-8" else null

            if (resp.code != 200) {
                val snippet = bytes.toString(Charsets.UTF_8)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(100)
                val detail = buildString {
                    append("HTTP ${resp.code} at ${redactUrlForDisplay(url)}")
                    if (snippet.isNotBlank()) append(" • $snippet")
                }
                onNon200OrError(detail)
            }

            val responseHeaders = linkedMapOf<String, String>()
            for (i in 0 until resp.headers.size) {
                val name = resp.headers.name(i)
                if (!name.equals("Set-Cookie", ignoreCase = true) &&
                    !name.equals("Content-Encoding", ignoreCase = true) &&
                    !name.equals("Transfer-Encoding", ignoreCase = true)
                ) {
                    responseHeaders[name] = resp.headers.value(i)
                }
            }

            WebResourceResponse(
                mimeType,
                encoding,
                resp.code,
                resp.message.ifBlank { if (resp.code == 200) "OK" else "HTTP ${resp.code}" },
                responseHeaders,
                ByteArrayInputStream(bytes)
            )
        }
    } catch (e: Exception) {
        val msg = e.message?.replace(Regex("\\s+"), " ")?.trim()?.take(100).orEmpty()
        val label = if (isDocument) "Login page error" else "CAPTCHA error"
        onNon200OrError("$label at ${redactUrlForDisplay(url)}${if (msg.isNotBlank()) " • $msg" else ""}")
        val errBytes = msg.toByteArray(Charsets.UTF_8)
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            502,
            "OkHttp Bridge Error",
            emptyMap(),
            ByteArrayInputStream(errBytes)
        )
    }
}

private class PortalJsBridge(
    private val isTrustedOrigin: () -> Boolean,
    private val onCaptchaDiagnostic: (String) -> Unit,
    private val onCaptureCredentials: (netId: String, password: String) -> Unit,
    private val onDeliver: (
        detectedUser: String,
        home: String,
        profile: String,
        attendance: String,
        marks: String,
        timetable: String
    ) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun deliverCaptchaDiagnostic(msg: String) {
        mainHandler.post {
            if (isTrustedOrigin()) {
                onCaptchaDiagnostic(msg)
            }
        }
    }

    @JavascriptInterface
    fun captureCredentials(netId: String, password: String) {
        mainHandler.post {
            if (isTrustedOrigin()) {
                onCaptureCredentials(netId, password)
            }
        }
    }

    @JavascriptInterface
    fun deliverPages(
        detectedUser: String,
        home: String,
        profile: String,
        attendance: String,
        marks: String,
        timetable: String
    ) {
        mainHandler.post {
            if (isTrustedOrigin()) {
                onDeliver(detectedUser, home, profile, attendance, marks, timetable)
            }
        }
    }
}

private enum class LoginPortalSurface {
    ACADEMIA,
    MANUAL_CAPTCHA,
    WEBVIEW
}

@Composable
fun LoginSyncDialog(
    initialRegisterId: String,
    emailHint: String = "",
    savedPortalCredentials: Pair<String, String> = "" to "",
    customApiBaseUrl: String,
    portalBackendMode: PortalBackendMode = PortalBackendMode.AUTO,
    isSessionExpired: Boolean = false,
    captchaImageBytes: ByteArray? = null,
    isLoadingCaptcha: Boolean = false,
    captchaError: String? = null,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onLoadCaptcha: (refresh: Boolean) -> Unit = {},
    onClearSyncError: () -> Unit = {},
    onCapturePortalCredentials: (netId: String, password: String) -> Unit = { _, _ -> },
    onSyncCustomApi: (registerOrNetId: String, password: String) -> Unit,
    onSubmitStudentPortalCaptcha: (registerOrNetId: String, password: String, captchaText: String) -> Unit = { _, _, _ -> },
    onPortalSyncing: (String) -> Unit,
    onPortalSyncError: (String) -> Unit,
    onAuthenticatedSnapshot: (loginId: String, snapshot: AcademiaSnapshot) -> Unit = { _, _ -> },
    onAuthenticatedPortalData: (
        registerOrNetId: String,
        cookieHeader: String,
        portalHomeHtml: String,
        profileHtml: String,
        attendanceHtml: String,
        marksHtml: String,
        timetableHtml: String
    ) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenJsonImport: () -> Unit
) {
    if (customApiBaseUrl.isNotBlank()) {
        CustomApiSyncDialog(
            initialRegisterId = initialRegisterId,
            customApiBaseUrl = customApiBaseUrl,
            syncState = syncState,
            onDismiss = onDismiss,
            onSync = onSyncCustomApi,
            onOpenSettings = onOpenSettings,
            onOpenJsonImport = onOpenJsonImport
        )
    } else {
        var surfaceMode by remember(portalBackendMode) {
            mutableStateOf(
                if (portalBackendMode == PortalBackendMode.STUDENT_PORTAL) {
                    LoginPortalSurface.WEBVIEW
                } else {
                    LoginPortalSurface.ACADEMIA
                }
            )
        }
        when (surfaceMode) {
            LoginPortalSurface.MANUAL_CAPTCHA -> {
                ManualStudentPortalCaptchaDialog(
                    initialRegisterId = initialRegisterId,
                    savedPortalCredentials = savedPortalCredentials,
                    isSessionExpired = isSessionExpired,
                    captchaImageBytes = captchaImageBytes,
                    isLoadingCaptcha = isLoadingCaptcha,
                    captchaError = captchaError,
                    syncState = syncState,
                    onDismiss = onDismiss,
                    onLoadCaptcha = onLoadCaptcha,
                    onClearSyncError = onClearSyncError,
                    onSubmit = onSubmitStudentPortalCaptcha,
                    onSwitchToWebView = { surfaceMode = LoginPortalSurface.WEBVIEW },
                    onSwitchToAcademia = { surfaceMode = LoginPortalSurface.ACADEMIA }
                )
            }
            LoginPortalSurface.WEBVIEW -> {
                VisibleStudentPortalDialog(
                    fallbackRegisterId = initialRegisterId,
                    emailHint = emailHint,
                    isSessionExpired = isSessionExpired,
                    savedPortalCredentials = savedPortalCredentials,
                    syncState = syncState,
                    onDismiss = onDismiss,
                    onCapturePortalCredentials = onCapturePortalCredentials,
                    onPortalSyncing = onPortalSyncing,
                    onPortalSyncError = onPortalSyncError,
                    onAuthenticatedPortalData = onAuthenticatedPortalData
                )
            }
            LoginPortalSurface.ACADEMIA -> {
                AcademiaLoginDialog(
                    initialIdentifier = initialRegisterId.ifBlank { savedPortalCredentials.first },
                    initialPassword = savedPortalCredentials.second,
                    onDismiss = onDismiss,
                    onSwitchToStudentPortal = { surfaceMode = LoginPortalSurface.WEBVIEW },
                    onCapturePortalCredentials = onCapturePortalCredentials,
                    onPortalSyncing = onPortalSyncing,
                    onPortalSyncError = onPortalSyncError,
                    onAuthenticatedSnapshot = onAuthenticatedSnapshot
                )
            }
        }
    }
}

@Composable
private fun ManualStudentPortalCaptchaDialog(
    initialRegisterId: String,
    savedPortalCredentials: Pair<String, String>,
    isSessionExpired: Boolean,
    captchaImageBytes: ByteArray?,
    isLoadingCaptcha: Boolean,
    captchaError: String?,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onLoadCaptcha: (refresh: Boolean) -> Unit,
    onClearSyncError: () -> Unit,
    onSubmit: (registerOrNetId: String, password: String, captchaText: String) -> Unit,
    onSwitchToWebView: () -> Unit,
    onSwitchToAcademia: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    val hasSavedCreds = savedPortalCredentials.first.isNotBlank() && savedPortalCredentials.second.isNotEmpty()
    var registerId by remember(savedPortalCredentials, initialRegisterId) {
        mutableStateOf(savedPortalCredentials.first.ifBlank { initialRegisterId })
    }
    var password by remember(savedPortalCredentials) {
        mutableStateOf(savedPortalCredentials.second)
    }
    var showCredentialFields by remember(hasSavedCreds) { mutableStateOf(!hasSavedCreds) }
    var captchaText by remember { mutableStateOf("") }
    val captchaFocusRequester = remember { FocusRequester() }
    val isSyncing = syncState is SyncState.Syncing

    LaunchedEffect(Unit) {
        onLoadCaptcha(false)
    }

    LaunchedEffect(syncState) {
        if (syncState is SyncState.Error) {
            captchaText = ""
        }
    }

    LaunchedEffect(captchaImageBytes, showCredentialFields) {
        if (captchaImageBytes != null && !isSyncing) {
            delay(140)
            runCatching { captchaFocusRequester.requestFocus() }
        }
    }

    val captchaBitmap = remember(captchaImageBytes) {
        captchaImageBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
    val canSubmit = !isSyncing &&
        registerId.isNotBlank() &&
        password.isNotEmpty() &&
        captchaText.trim().isNotEmpty()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accent,
        unfocusedBorderColor = tokens.subtleBorder,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        focusedLabelColor = tokens.accent,
        unfocusedLabelColor = tokens.textSecondary
    )

    Dialog(
        onDismissRequest = { if (!isSyncing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !isSyncing,
            dismissOnClickOutside = !isSyncing
        )
    ) {
        OpaqueDialogContainer(
            onDismiss = { if (!isSyncing) onDismiss() },
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .imePadding()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSessionExpired) "Re-Verify Portal Session" else "Student Portal Sign In",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "sp.srmist.edu.in • Cached data remains available",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                    CircleGlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = { if (!isSyncing) onDismiss() },
                        size = 32.dp,
                        iconSize = 16.dp
                    )
                }

                if (hasSavedCreds && !showCredentialFields) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.inactivePillBg,
                        border = BorderStroke(1.dp, tokens.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NetID: ${registerId.trim()} · Credentials saved",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isSyncing) { showCredentialFields = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = registerId,
                        onValueChange = { registerId = it },
                        label = { Text("Register Number / NetID") },
                        placeholder = { Text("RA26... or netid") },
                        singleLine = true,
                        enabled = !isSyncing,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Portal Password") },
                        singleLine = true,
                        enabled = !isSyncing,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Crisp High-Contrast CAPTCHA Preview + 1-Tap Refresh
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(1.dp, tokens.subtleBorder, RoundedCornerShape(14.dp))
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isLoadingCaptcha -> {
                                SlateMorphLoader(size = 24.dp)
                            }
                            captchaBitmap != null -> {
                                Image(
                                    bitmap = captchaBitmap,
                                    contentDescription = "Portal CAPTCHA image",
                                    contentScale = ContentScale.Fit,
                                    filterQuality = FilterQuality.High,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                Text(
                                    text = captchaError ?: "Tap refresh to load CAPTCHA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF334155),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    CircleGlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh CAPTCHA",
                        onClick = {
                            if (!isSyncing && !isLoadingCaptcha) {
                                captchaText = ""
                                onClearSyncError()
                                onLoadCaptcha(true)
                            }
                        },
                        size = 44.dp,
                        iconSize = 20.dp
                    )
                }

                OutlinedTextField(
                    value = captchaText,
                    onValueChange = { captchaText = it },
                    label = { Text("Enter CAPTCHA") },
                    placeholder = { Text("Characters shown above") },
                    singleLine = true,
                    enabled = !isSyncing,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canSubmit) {
                                onSubmit(registerId.trim(), password, captchaText.trim())
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(captchaFocusRequester)
                )

                if (syncState is SyncState.Syncing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SlateMorphLoader(size = 18.dp)
                        Text(
                            text = syncState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.accent
                        )
                    }
                } else if (syncState is SyncState.Error) {
                    Text(
                        text = syncState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF87171)
                    )
                } else if (!captchaError.isNullOrBlank()) {
                    Text(
                        text = captchaError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF87171)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSyncing
                    ) {
                        Text(
                            text = "View Cached Data",
                            color = tokens.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { onSubmit(registerId.trim(), password, captchaText.trim()) },
                        enabled = canSubmit,
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        )
                    ) {
                        Text(
                            text = if (isSyncing) "Syncing..." else "Verify & Sync",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onSwitchToWebView,
                        enabled = !isSyncing,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("Full WebView Login", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                    }
                    TextButton(
                        onClick = onSwitchToAcademia,
                        enabled = !isSyncing,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("Use Academia (Zoho)", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AcademiaLoginDialog(
    initialIdentifier: String,
    initialPassword: String,
    onDismiss: () -> Unit,
    onSwitchToStudentPortal: () -> Unit,
    onCapturePortalCredentials: (netId: String, password: String) -> Unit,
    onPortalSyncing: (String) -> Unit,
    onPortalSyncError: (String) -> Unit,
    onAuthenticatedSnapshot: (loginId: String, snapshot: AcademiaSnapshot) -> Unit
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var identifier by remember { mutableStateOf(initialIdentifier) }
    var password by remember { mutableStateOf(initialPassword) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var showChallengeWebView by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        OpaqueDialogContainer(
            onDismiss = { if (!isBusy) onDismiss() },
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .imePadding()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SRM Academia Sign In",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "academia.srmist.edu.in • Long-lived session",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    CircleGlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = onDismiss
                    )
                }

                if (showChallengeWebView) {
                    Text(
                        text = "Complete one-time Zoho verification below. Slate will capture your session automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        val current = url.orEmpty()
                                        if (current.startsWith("https://academia.srmist.edu.in") &&
                                            !current.contains("/accounts/") &&
                                            !current.contains("signin")
                                        ) {
                                            val rawCookies = CookieManager.getInstance().getCookie(current).orEmpty()
                                            val sessionStore = PortalSessionStore(ctx)
                                            val httpUrl = current.toHttpUrlOrNull()
                                            if (httpUrl != null && rawCookies.isNotBlank()) {
                                                val parsed = PortalCookieHeaderMerger.parseMergedPairs(rawCookies)
                                                    .mapNotNull { (k, v) -> Cookie.parse(httpUrl, "$k=$v") }
                                                sessionStore.cookieJar.saveFromResponse(httpUrl, parsed)
                                            }
                                            showChallengeWebView = false
                                            isBusy = true
                                            statusText = "Syncing Academia tables..."
                                            onPortalSyncing("Syncing Academia tables...")
                                            scope.launch {
                                                val snap = runCatching {
                                                    ZohoAcademiaScraper(sessionStore.cookieJar, OkHttpClient()).tryScrapeSilent()
                                                }.getOrNull()
                                                isBusy = false
                                                if (snap != null) {
                                                    PreferencesManager(ctx).setPortalBackendMode(PortalBackendMode.ACADEMIA)
                                                    onCapturePortalCredentials(identifier.trim(), password)
                                                    onAuthenticatedSnapshot(identifier.trim(), snap)
                                                    onDismiss()
                                                } else {
                                                    onPortalSyncError("Verified session, but could not load Academia data.")
                                                }
                                            }
                                        }
                                    }
                                }
                                loadUrl("https://academia.srmist.edu.in/")
                            }
                        }
                    )
                } else {
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        label = { Text("SRMIST Email or NetID") },
                        placeholder = { Text("e.g. ab1234 or ab1234@srmist.edu.in") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Button(
                        onClick = {
                            if (isBusy) return@Button
                            isBusy = true
                            statusText = "Connecting to SRM Academia..."
                            onPortalSyncing("Connecting to SRM Academia...")
                            scope.launch {
                                val sessionStore = PortalSessionStore(context)
                                val jar = sessionStore.cookieJar
                                sessionStore.saveCredentials(identifier, password)
                                val scraper = ZohoAcademiaScraper(jar, OkHttpClient())
                                try {
                                    when (val outcome = scraper.loginAndScrape(identifier, password) { msg ->
                                        statusText = msg
                                        onPortalSyncing(msg)
                                    }) {
                                        is ScrapeOutcome.Success -> {
                                            PreferencesManager(context).setPortalBackendMode(PortalBackendMode.ACADEMIA)
                                            onCapturePortalCredentials(identifier.trim(), password)
                                            onAuthenticatedSnapshot(identifier.trim(), outcome.snapshot)
                                            isBusy = false
                                            onDismiss()
                                        }
                                        is ScrapeOutcome.Failure -> {
                                            val notOnAcademia = outcome.message.contains("Account not found", ignoreCase = true) ||
                                                outcome.message.contains("not available", ignoreCase = true)
                                            if (notOnAcademia) {
                                                statusText = "Account not on Academia; trying Student Portal (auto-CAPTCHA)..."
                                                onPortalSyncing(statusText!!)
                                                PreferencesManager(context).setPortalBackendMode(PortalBackendMode.STUDENT_PORTAL)
                                                try {
                                                    val netId = identifier.trim().substringBefore('@')
                                                    when (val spOutcome = SrmAcademiaScraper().syncWithStudentPortalAutoOcr(
                                                        registerOrNetId = netId,
                                                        password = password,
                                                        persistToCookieJar = jar
                                                    ) { msg ->
                                                        statusText = msg
                                                        onPortalSyncing(msg)
                                                    }) {
                                                        is ScrapeOutcome.Success -> {
                                                            onCapturePortalCredentials(netId, password)
                                                            onAuthenticatedSnapshot(netId, spOutcome.snapshot)
                                                            isBusy = false
                                                            onDismiss()
                                                        }
                                                        is ScrapeOutcome.Failure -> {
                                                            isBusy = false
                                                            statusText = spOutcome.message
                                                            onPortalSyncError(spOutcome.message)
                                                        }
                                                    }
                                                } catch (_: ManualCaptchaRequiredException) {
                                                    isBusy = false
                                                    onSwitchToStudentPortal()
                                                }
                                            } else {
                                                isBusy = false
                                                statusText = outcome.message
                                                onPortalSyncError(outcome.message)
                                            }
                                        }
                                    }
                                } catch (_: ZohoChallengeRequiredException) {
                                    isBusy = false
                                    showChallengeWebView = true
                                }
                            }
                        },
                        enabled = !isBusy && identifier.isNotBlank() && password.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isBusy) "Signing in..." else "Sign In with SRM Academia")
                    }
                    TextButton(
                        onClick = onSwitchToStudentPortal,
                        enabled = !isBusy,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = "Use Student Portal (sp.srmist.edu.in)",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility", "RestrictedApi")
@Composable
private fun VisibleStudentPortalDialog(
    fallbackRegisterId: String,
    emailHint: String = "",
    isSessionExpired: Boolean = false,
    savedPortalCredentials: Pair<String, String>,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onCapturePortalCredentials: (netId: String, password: String) -> Unit,
    onPortalSyncing: (String) -> Unit,
    onPortalSyncError: (String) -> Unit,
    onAuthenticatedSnapshot: (loginId: String, snapshot: AcademiaSnapshot) -> Unit = { _, _ -> },
    onAuthenticatedPortalData: (
        registerOrNetId: String,
        cookieHeader: String,
        portalHomeHtml: String,
        profileHtml: String,
        attendanceHtml: String,
        marksHtml: String,
        timetableHtml: String
    ) -> Unit
) {
    val tokens = LocalSrmTokens.current
    val json = remember { Json { ignoreUnknownKeys = true } }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val portalCookieJar = remember { PortalInMemoryCookieJar() }
    val portalOkHttpClient = remember {
        OkHttpClient.Builder()
            .cookieJar(portalCookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .configureSrmPortalSsl()
            .build()
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(PORTAL_LOGIN_URL) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var isAuthenticated by remember { mutableStateOf(false) }
    var hasAutoExtracted by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var lastTypedNetId by remember { mutableStateOf(fallbackRegisterId) }
    var webError by remember { mutableStateOf<String?>(null) }

    fun destroyPopupWebView(target: WebView?) {
        if (target == null) return
        mainHandler.post {
            runCatching {
                (target.parent as? ViewGroup)?.removeView(target)
                target.stopLoading()
                target.loadUrl("about:blank")
                target.destroy()
            }
        }
    }

    fun decodeEvalJsonString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching { json.decodeFromString<String>(raw) }.getOrNull()
    }

    fun triggerPortalExtraction(wv: WebView) {
        if (isExtracting) return
        isExtracting = true
        onPortalSyncing("Syncing portal data...")
        wv.evaluateJavascript(
            """
            (async function() {
                function collectDocs() {
                    var docs = [document];
                    var frames = document.querySelectorAll('frame, iframe');
                    for (var i = 0; i < frames.length; i++) {
                        try {
                            var fd = frames[i].contentDocument || (frames[i].contentWindow && frames[i].contentWindow.document);
                            if (fd) docs.push(fd);
                        } catch (e) {}
                    }
                    return docs;
                }

                var docs = collectDocs();
                var homeHtml = docs.map(function(d) {
                    return d.documentElement ? d.documentElement.outerHTML : '';
                }).join('\n');

                var candidateUrls = [];
                function addUrl(u) {
                    if (!u || typeof u !== 'string') return;
                    u = u.trim();
                    if (!u || u === '#' || u.indexOf('javascript:') === 0 || u.indexOf('mailto:') === 0) return;
                    try {
                        var abs = new URL(u, window.location.href).href;
                        if (abs.indexOf('sp.srmist.edu.in') !== -1 && candidateUrls.indexOf(abs) === -1) {
                            candidateUrls.push(abs);
                        }
                    } catch (e) {}
                }

                docs.forEach(function(d) {
                    var els = d.querySelectorAll('a[href], a[onclick], li[onclick], area[href], frame[src], iframe[src]');
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        addUrl(el.getAttribute('href'));
                        addUrl(el.getAttribute('src'));
                        addUrl(el.getAttribute('data-url'));
                        var oc = el.getAttribute('onclick') || '';
                        var matches = oc.match(/['"]([^'"]+\.jsp[^'"]*)['"]/gi) || [];
                        for (var m = 0; m < matches.length; m++) {
                            addUrl(matches[m].slice(1, -1));
                        }
                    }
                });

                function pickUrls(keywords, fallbacks) {
                    var matched = [];
                    for (var i = 0; i < candidateUrls.length; i++) {
                        var low = candidateUrls[i].toLowerCase();
                        for (var k = 0; k < keywords.length; k++) {
                            if (low.indexOf(keywords[k]) !== -1) {
                                matched.push(candidateUrls[i]);
                                break;
                            }
                        }
                    }
                    return matched.concat(fallbacks);
                }

                async function fetchFirst(urls) {
                    for (var i = 0; i < urls.length; i++) {
                        try {
                            var r = await fetch(urls[i], { credentials: 'include' });
                            if (r.ok) {
                                var txt = await r.text();
                                var low = txt.toLowerCase();
                                if (txt && low.indexOf('type="password"') === -1 && txt.indexOf('404 Not Found') === -1 && txt.length > 120) {
                                    return txt;
                                }
                            }
                        } catch (e) {}
                    }
                    return '';
                }

                var base = '/srmiststudentportal/students/report/';
                var profileUrls = pickUrls(['personal', 'profile', 'studentdetail'], [base + 'studentPersonalDetails.jsp', base + 'studentProfile.jsp']);
                var attUrls = pickUrls(['attendance', 'attn'], [base + 'studentAttendanceDetails.jsp', '/srmiststudentportal/students/transaction/studentAttendanceDetails.jsp']);
                var markUrls = pickUrls(['mark', 'internal'], [base + 'studentInternalMarkDetails.jsp', base + 'studentMarksDetails.jsp']);
                var ttUrls = pickUrls(['timetable', 'time_table', 'schedule'], [base + 'studentTimeTableDetails.jsp', base + 'studentTimeTable.jsp']);
                var courseUrls = pickUrls(['course', 'curriculum', 'credit'], []);

                var results = await Promise.all([
                    fetchFirst(profileUrls),
                    fetchFirst(attUrls),
                    fetchFirst(markUrls),
                    fetchFirst(ttUrls),
                    courseUrls.length ? fetchFirst(courseUrls) : Promise.resolve('')
                ]);

                var combinedHome = results[4] ? (homeHtml + '\n' + results[4]) : homeHtml;
                window.SrmPortalBridge.deliverPages('', combinedHome, results[0], results[1], results[2], results[3]);
            })();
            """.trimIndent(),
            null
        )
    }

    fun checkAuthAndAutoScrape(wv: WebView, navigatedUrl: String?) {
        if (isExtracting) return
        wv.evaluateJavascript(
            """
            (function() {
                var href = window.location.href || '';
                var host = window.location.hostname || '';
                var uInput = document.querySelector('#username, input[name="username"], input[name="login"]');
                var typedId = uInput ? (uInput.value || '') : '';
                var hasPwd = !!document.querySelector('#password, input[type="password"]');
                var bodyLen = (document.body && document.body.innerText) ? document.body.innerText.trim().length : 0;
                var frameCount = document.querySelectorAll('frame, iframe').length;
                var htmlLen = document.documentElement ? document.documentElement.innerHTML.length : 0;
                var isLoginUrl = href.indexOf('youLogin.jsp') !== -1 ||
                    href.indexOf('LoginServlet') !== -1 ||
                    href.indexOf('/slogin') !== -1;
                return JSON.stringify({
                    href: href,
                    host: host,
                    typedId: typedId,
                    hasPwd: hasPwd,
                    isLoginUrl: isLoginUrl,
                    bodyLen: bodyLen,
                    frameCount: frameCount,
                    htmlLen: htmlLen
                });
            })();
            """.trimIndent()
        ) { raw ->
            val text = decodeEvalJsonString(raw) ?: return@evaluateJavascript
            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: return@evaluateJavascript

            val href = obj["href"]?.jsonPrimitive?.content.orEmpty().ifBlank { navigatedUrl.orEmpty() }
            val host = obj["host"]?.jsonPrimitive?.content.orEmpty()
            val typedId = obj["typedId"]?.jsonPrimitive?.content.orEmpty()
            val hasPwd = obj["hasPwd"]?.jsonPrimitive?.content == "true"
            val isLoginUrl = obj["isLoginUrl"]?.jsonPrimitive?.content == "true"
            val bodyLen = obj["bodyLen"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            val frameCount = obj["frameCount"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            val htmlLen = obj["htmlLen"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0

            if (href.isNotBlank()) currentUrl = href
            if (typedId.isNotBlank()) lastTypedNetId = typedId

            val loggedInNow = host.contains("sp.srmist.edu.in", ignoreCase = true) &&
                !isLoginUrl &&
                !hasPwd &&
                (bodyLen > 40 || frameCount > 0 || htmlLen > 300)

            isAuthenticated = loggedInNow
            if (loggedInNow && !hasAutoExtracted) {
                hasAutoExtracted = true
                triggerPortalExtraction(wv)
            }
        }
    }

    LaunchedEffect(webViewRef) {
        while (true) {
            delay(800)
            val wv = webViewRef ?: continue
            if (!isExtracting) {
                checkAuthAndAutoScrape(wv, currentUrl)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val activePopup = popupWebView
            popupWebView = null
            destroyPopupWebView(activePopup)
            val mainWv = webViewRef
            webViewRef = null
            if (mainWv != null) {
                runCatching {
                    (mainWv.parent as? ViewGroup)?.removeView(mainWv)
                    mainWv.stopLoading()
                    mainWv.destroy()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isExtracting && syncState !is SyncState.Syncing) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Ensure the Dialog window allows soft keyboard (IME) input inside the WebView
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            window?.let { win ->
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(win, false)
                win.clearFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                )
            }
        }

        val layout = com.srm.academia.ui.theme.LocalSlateLayoutTokens.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(layout.cardRadius),
            color = tokens.modalSurface,
            border = BorderStroke(1.dp, tokens.modalBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
            ) {
                // Compact Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircleGlassIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = {
                            if (!isExtracting && syncState !is SyncState.Syncing) onDismiss()
                        },
                        size = 32.dp,
                        iconSize = 16.dp
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        val cleanEmailHint = emailHint.trim().takeIf { it.contains('@') }.orEmpty()
                        Text(
                            text = if (isSessionExpired || cleanEmailHint.isNotEmpty()) {
                                "Quick Google Re-Sync"
                            } else {
                                "Sync Student Portal"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            webError != null || syncState is SyncState.Error -> Color(0xFFEF4444)
                                            isAuthenticated -> Color(0xFF22C55E)
                                            else -> tokens.accent
                                        }
                                    )
                            )
                            Text(
                                text = when {
                                    syncState is SyncState.Syncing -> syncState.message
                                    syncState is SyncState.Error -> syncState.message
                                    webError != null -> webError!!
                                    isAuthenticated -> "Signed in • Syncing data..."
                                    isPageLoading -> "Loading sp.srmist.edu.in..."
                                    cleanEmailHint.isNotEmpty() -> "Tap Sign in with Google ($cleanEmailHint)"
                                    else -> "Log in directly below"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (webError != null || syncState is SyncState.Error) Color(0xFFF87171) else tokens.textSecondary,
                                maxLines = if (webError != null || syncState is SyncState.Error) 3 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    CircleGlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Reload",
                        onClick = {
                            webError = null
                            if (currentUrl.contains("youLogin.jsp", ignoreCase = true)) {
                                portalCookieJar.clear()
                                val cm = CookieManager.getInstance()
                                cm.setCookie(PORTAL_ENTRY_URL, "JSESSIONID=; Path=/srmiststudentportal; Max-Age=0")
                                cm.flush()
                                webViewRef?.loadUrl(PORTAL_LOGIN_URL)
                            } else {
                                webViewRef?.reload()
                            }
                        },
                        size = 32.dp,
                        iconSize = 15.dp
                    )

                    if (isAuthenticated) {
                        Button(
                            onClick = { webViewRef?.let { triggerPortalExtraction(it) } },
                            enabled = !isExtracting,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Extract",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isPageLoading && loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = tokens.accent,
                        trackColor = Color.Transparent
                    )
                }

                // Visible, scrollable, keyboard-focusable WebView filling the 88% height dialog
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, tokens.subtleBorder, RoundedCornerShape(16.dp))
                        .background(Color.White)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )

                                // Ensure touch and soft keyboard focus work inside Compose Dialog
                                isFocusable = true
                                isFocusableInTouchMode = true
                                setOnTouchListener { v, event ->
                                    when (event.action) {
                                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> {
                                            if (!v.hasFocus()) {
                                                v.requestFocus()
                                            }
                                        }
                                    }
                                    false
                                }

                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)

                                val standardChromeUa = WebSettings.getDefaultUserAgent(ctx)
                                    .replace("; wv", "")
                                    .replace("Version/4.0 ", "")
                                    .replace("Version/4.0", "")

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    @Suppress("DEPRECATION")
                                    databaseEnabled = false
                                    loadsImagesAutomatically = true
                                    blockNetworkImage = false
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    allowFileAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    allowUniversalAccessFromFileURLs = false
                                    javaScriptCanOpenWindowsAutomatically = true
                                    setSupportMultipleWindows(true)
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    userAgentString = standardChromeUa
                                }

                                // Prevent WebView from sending X-Requested-With: <packageName>
                                if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                    WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
                                }

                                addJavascriptInterface(
                                    PortalJsBridge(
                                        isTrustedOrigin = { PortalUrlSecurity.isTrustedPortalUrl(this@apply.url ?: currentUrl) },
                                        onCaptchaDiagnostic = { msg ->
                                            if (webError == null) {
                                                webError = msg
                                            }
                                        },
                                        onCaptureCredentials = { netId, password ->
                                            if (netId.isNotBlank()) {
                                                lastTypedNetId = netId.trim()
                                            }
                                            if (netId.isNotBlank() && password.isNotEmpty()) {
                                                onCapturePortalCredentials(netId.trim(), password)
                                            }
                                        },
                                        onDeliver = { detectedUser, home, prof, att, marks, tt ->
                                            isExtracting = false
                                            val cm = CookieManager.getInstance()
                                            cm.flush()
                                            PortalSessionStore(ctx).cookieJar.saveWebViewUserAgent(standardChromeUa)
                                            val cookies = PortalCookieHeaderMerger.mergeToHeader(
                                                portalCookieJar.toCookieHeader(),
                                                cm.getCookie(PORTAL_ROOT_URL).orEmpty(),
                                                cm.getCookie(PORTAL_ENTRY_URL).orEmpty(),
                                                cm.getCookie(PORTAL_HOME_URL).orEmpty(),
                                                cm.getCookie(currentUrl).orEmpty()
                                            )
                                            val userId = detectedUser.ifBlank { lastTypedNetId }.ifBlank { fallbackRegisterId }
                                            onAuthenticatedPortalData(
                                                userId,
                                                cookies,
                                                home,
                                                prof,
                                                att,
                                                marks,
                                                tt
                                            )
                                        }
                                    ),
                                    "SrmPortalBridge"
                                )

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                        isPageLoading = newProgress < 100
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message?
                                    ): Boolean {
                                        val parentWebView = view ?: return false
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

                                        val childWebView = WebView(parentWebView.context).apply {
                                            layoutParams = ViewGroup.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                            isFocusable = true
                                            isFocusableInTouchMode = true
                                            setOnTouchListener { v, event ->
                                                when (event.action) {
                                                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP -> {
                                                        if (!v.hasFocus()) {
                                                            v.requestFocus()
                                                        }
                                                    }
                                                }
                                                false
                                            }

                                            val cm = CookieManager.getInstance()
                                            cm.setAcceptCookie(true)
                                            cm.setAcceptThirdPartyCookies(this, true)

                                            val childChromeUa = WebSettings.getDefaultUserAgent(parentWebView.context)
                                                .replace("; wv", "")
                                                .replace("Version/4.0 ", "")
                                                .replace("Version/4.0", "")

                                            settings.apply {
                                                javaScriptEnabled = true
                                                domStorageEnabled = true
                                                @Suppress("DEPRECATION")
                                                databaseEnabled = false
                                                loadsImagesAutomatically = true
                                                blockNetworkImage = false
                                                allowFileAccess = false
                                                allowContentAccess = false
                                                @Suppress("DEPRECATION")
                                                allowFileAccessFromFileURLs = false
                                                @Suppress("DEPRECATION")
                                                allowUniversalAccessFromFileURLs = false
                                                javaScriptCanOpenWindowsAutomatically = false
                                                setSupportMultipleWindows(false)
                                                useWideViewPort = true
                                                loadWithOverviewMode = true
                                                builtInZoomControls = true
                                                displayZoomControls = false
                                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                                userAgentString = childChromeUa
                                            }

                                            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
                                            }

                                            webChromeClient = object : WebChromeClient() {
                                                override fun onCloseWindow(window: WebView?) {
                                                    CookieManager.getInstance().flush()
                                                    val closing = window ?: this@apply
                                                    if (popupWebView === closing) {
                                                        popupWebView = null
                                                    }
                                                    destroyPopupWebView(closing)
                                                    webViewRef?.let { mainWv ->
                                                        mainHandler.post { checkAuthAndAutoScrape(mainWv, currentUrl) }
                                                    }
                                                }
                                            }

                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    popupView: WebView?,
                                                    popupReq: WebResourceRequest?
                                                ): Boolean {
                                                    val targetUrl = popupReq?.url?.toString()
                                                    if (PortalUrlSecurity.isTrustedPortalUrl(targetUrl) || isTrustedGoogleAuthUrl(targetUrl)) {
                                                        return false
                                                    }
                                                    webError = "Blocked untrusted popup navigation: ${redactUrlForDisplay(targetUrl)}"
                                                    return true
                                                }

                                                override fun onReceivedSslError(
                                                    popupView: WebView?,
                                                    handler: SslErrorHandler?,
                                                    error: SslError?
                                                ) {
                                                    handler?.cancel()
                                                    webError = "SSL verification failed during Google Sign-In."
                                                }

                                                override fun onReceivedError(
                                                    popupView: WebView?,
                                                    popupReq: WebResourceRequest?,
                                                    error: WebResourceError?
                                                ) {
                                                    if (popupReq?.isForMainFrame == true) {
                                                        val reqUrl = redactUrlForDisplay(popupReq.url?.toString())
                                                        webError = "${error?.description ?: "Popup network error"} ($reqUrl)"
                                                    }
                                                }

                                                override fun onPageFinished(popupView: WebView?, popupUrl: String?) {
                                                    CookieManager.getInstance().flush()
                                                    if (popupView != null && popupUrl != null &&
                                                        popupUrl.contains("accounts.google.com", ignoreCase = true)
                                                    ) {
                                                        popupView.evaluateJavascript(
                                                            """
                                                            (function() {
                                                                var txt = (document.body && document.body.innerText) ? document.body.innerText : '';
                                                                return txt.indexOf('disallowed_useragent') !== -1 ||
                                                                       txt.indexOf('Error 403') !== -1;
                                                            })();
                                                            """.trimIndent()
                                                        ) { res ->
                                                            if (res == "true") {
                                                                mainHandler.post {
                                                                    webError = "Google blocked embedded WebView (403 disallowed_useragent)."
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        val previous = popupWebView
                                        popupWebView = childWebView
                                        if (previous != null && previous !== childWebView) {
                                            destroyPopupWebView(previous)
                                        }
                                        transport.webView = childWebView
                                        resultMsg.sendToTarget()
                                        return true
                                    }

                                    override fun onCloseWindow(window: WebView?) {
                                        val closing = window ?: return
                                        if (popupWebView === closing) {
                                            popupWebView = null
                                            destroyPopupWebView(closing)
                                        }
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        // Never intercept POST/non-GET requests so WebView preserves form bodies on submit
                                        if (request == null || !request.method.equals("GET", ignoreCase = true)) {
                                            return super.shouldInterceptRequest(view, request)
                                        }
                                        val isDoc = isLoginDocumentRequest(request)
                                        val isCaptcha = !isDoc && isCaptchaImageRequest(request)
                                        if (!isDoc && !isCaptcha) {
                                            return super.shouldInterceptRequest(view, request)
                                        }
                                        val reqUrl = request.url?.toString()
                                            ?: return super.shouldInterceptRequest(view, request)
                                        return fetchPortalResourceViaOkHttp(
                                            client = portalOkHttpClient,
                                            url = reqUrl,
                                            requestHeaders = request.requestHeaders,
                                            isDocument = isDoc,
                                            onNon200OrError = { detail ->
                                                mainHandler.post { webError = detail }
                                            }
                                        )
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString()
                                        if (PortalUrlSecurity.isTrustedPortalUrl(targetUrl) || isTrustedGoogleAuthUrl(targetUrl)) {
                                            return false
                                        }
                                        webError = "Blocked untrusted navigation request"
                                        return true
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        handler?.cancel()
                                        webError = "SSL verification failed for portal connection."
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        val reqUrl = request?.url?.toString().orEmpty()
                                        val status = errorResponse?.statusCode ?: 200
                                        if (status != 200 && status >= 400) {
                                            val stream = errorResponse?.data
                                            val snippet = if (stream != null && stream.markSupported()) {
                                                runCatching {
                                                    stream.mark(512)
                                                    val buf = ByteArray(512)
                                                    val read = stream.read(buf)
                                                    stream.reset()
                                                    if (read > 0) {
                                                        String(buf, 0, read, Charsets.UTF_8)
                                                            .replace(Regex("\\s+"), " ")
                                                            .trim()
                                                            .take(100)
                                                    } else ""
                                                }.getOrDefault("")
                                            } else {
                                                ""
                                            }
                                            val safeReqUrl = redactUrlForDisplay(reqUrl)
                                            val candidate = buildString {
                                                append("HTTP $status at $safeReqUrl")
                                                if (snippet.isNotBlank()) append(" • $snippet")
                                            }
                                            val existing = webError
                                            if (existing == null ||
                                                !existing.startsWith("HTTP $status at $safeReqUrl") ||
                                                snippet.isNotBlank()
                                            ) {
                                                webError = candidate
                                            }
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        val reqUrl = request?.url?.toString().orEmpty()
                                        if (request?.isForMainFrame == true || reqUrl.contains("captcha", ignoreCase = true)) {
                                            webError = "${error?.description ?: "Network error"} (${redactUrlForDisplay(reqUrl)})"
                                        }
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        webError = null
                                        isPageLoading = true
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView?,
                                        url: String?,
                                        isReload: Boolean
                                    ) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        if (view != null && !url.isNullOrBlank() &&
                                            !url.contains("youLogin.jsp", ignoreCase = true) &&
                                            !url.contains("LoginServlet", ignoreCase = true) &&
                                            !url.contains("/slogin", ignoreCase = true)
                                        ) {
                                            checkAuthAndAutoScrape(view, url)
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        isPageLoading = false
                                        CookieManager.getInstance().flush()
                                        if (view == null || url.isNullOrBlank()) return
                                        if (url.contains("accounts.google.com", ignoreCase = true)) {
                                            view.evaluateJavascript(
                                                """
                                                (function() {
                                                    var txt = (document.body && document.body.innerText) ? document.body.innerText : '';
                                                    return txt.indexOf('disallowed_useragent') !== -1 ||
                                                           txt.indexOf('Error 403') !== -1;
                                                })();
                                                """.trimIndent()
                                            ) { res ->
                                                if (res == "true") {
                                                    mainHandler.post {
                                                        webError = "Google blocked embedded WebView (403 disallowed_useragent)."
                                                    }
                                                }
                                            }
                                            return
                                        }
                                        if (!PortalUrlSecurity.isTrustedPortalUrl(url)) return

                                        if (url.contains("youLogin.jsp", ignoreCase = true)) {
                                            view.scrollTo(0, 0)
                                            view.postDelayed({ view.requestFocus() }, 200L)
                                        } else if (!url.contains("LoginServlet", ignoreCase = true) &&
                                            !url.contains("/slogin", ignoreCase = true)
                                        ) {
                                            checkAuthAndAutoScrape(view, url)
                                        }
                                    }
                                }

                                webViewRef = this
                                portalCookieJar.clear()
                                cookieManager.flush()
                                loadUrl(PORTAL_LOGIN_URL)
                            }
                        }
                    )

                    popupWebView?.let { activePopup ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF3F4F6))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Google Sign-In (@srmist.edu.in)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF111827)
                                )
                                TextButton(
                                    onClick = {
                                        popupWebView = null
                                        destroyPopupWebView(activePopup)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Close", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            androidx.compose.runtime.key(activePopup) {
                                AndroidView(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    factory = { activePopup }
                                )
                            }
                        }
                    }

                    if (isExtracting || syncState is SyncState.Syncing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            GlassCard(hasAmbientGlow = true) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SlateMorphLoader(
                                        size = 22.dp
                                    )
                                    Text(
                                        text = if (syncState is SyncState.Syncing) {
                                            syncState.message
                                        } else {
                                            "Syncing portal data..."
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CustomApiSyncDialog(
    initialRegisterId: String,
    customApiBaseUrl: String,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onSync: (registerOrNetId: String, password: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenJsonImport: () -> Unit
) {
    val tokens = LocalSrmTokens.current
    var registerId by remember(initialRegisterId) { mutableStateOf(initialRegisterId) }
    var password by remember { mutableStateOf("") }
    val isSyncing = syncState is SyncState.Syncing

    Dialog(
        onDismissRequest = { if (!isSyncing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        OpaqueDialogContainer(
            onDismiss = { if (!isSyncing) onDismiss() }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sync Custom JSON API",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    StatusPill(text = "Custom REST", tone = PillTone.ACCENT)
                }

                Text(
                    text = "Fetches JSON directly from $customApiBaseUrl and caches offline in Room.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.subtleBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    focusedLabelColor = tokens.accent,
                    unfocusedLabelColor = tokens.textSecondary
                )

                OutlinedTextField(
                    value = registerId,
                    onValueChange = { registerId = it },
                    label = { Text("NetID / Register Number") },
                    placeholder = { Text("netid@srmist.edu.in") },
                    singleLine = true,
                    enabled = !isSyncing,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Academia Password") },
                    singleLine = true,
                    enabled = !isSyncing,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                when (syncState) {
                    is SyncState.Syncing -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SlateMorphLoader(
                                size = 18.dp
                            )
                            Text(
                                text = syncState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.accent
                            )
                        }
                    }
                    is SyncState.Error -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(text = "Sync Failed", tone = PillTone.LOW)
                            Text(
                                text = syncState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    onDismiss()
                                    onOpenSettings()
                                }) {
                                    Text("Settings", color = tokens.accent, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = {
                                    onDismiss()
                                    onOpenJsonImport()
                                }) {
                                    Text("Import JSON", color = tokens.accent, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    else -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSyncing
                    ) {
                        Text("Cancel", color = tokens.textSecondary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSync(registerId, password) },
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(50),
                        contentPadding = OpaqueModalTokens.PrimaryActionPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        )
                    ) {
                        Text(
                            text = if (isSyncing) "Syncing..." else "Sync Now",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
