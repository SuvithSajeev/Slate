/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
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
import com.srm.academia.data.local.PortalCookieHeaderMerger
import com.srm.academia.domain.PortalUrlSecurity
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val PORTAL_ROOT_URL = "https://sp.srmist.edu.in/"
private const val PORTAL_ENTRY_URL = "https://sp.srmist.edu.in/srmiststudentportal/"
private const val PORTAL_HOME_URL = "https://sp.srmist.edu.in/srmiststudentportal/students/template/HRDSystem.jsp"
private const val PORTAL_LOGIN_URL = "https://sp.srmist.edu.in/srmiststudentportal/students/loginManager/youLogin.jsp"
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

private fun isLoginDocumentRequest(request: WebResourceRequest?): Boolean {
    if (request == null || !request.method.equals("GET", ignoreCase = true)) return false
    val uri = request.url ?: return false
    val host = uri.host.orEmpty()
    if (!host.equals("sp.srmist.edu.in", ignoreCase = true)) return false
    val path = uri.path.orEmpty()
    return path.endsWith("youLogin.jsp", ignoreCase = true) ||
        uri.toString().contains("youLogin.jsp", ignoreCase = true)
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
                    append("HTTP ${resp.code} at $url")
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
        onNon200OrError("$label at $url${if (msg.isNotBlank()) " • $msg" else ""}")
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

@Composable
fun LoginSyncDialog(
    initialRegisterId: String,
    savedPortalCredentials: Pair<String, String> = "" to "",
    customApiBaseUrl: String,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onCapturePortalCredentials: (netId: String, password: String) -> Unit = { _, _ -> },
    onSyncCustomApi: (registerOrNetId: String, password: String) -> Unit,
    onPortalSyncing: (String) -> Unit,
    onPortalSyncError: (String) -> Unit,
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
        VisibleStudentPortalDialog(
            fallbackRegisterId = initialRegisterId,
            savedPortalCredentials = savedPortalCredentials,
            syncState = syncState,
            onDismiss = onDismiss,
            onCapturePortalCredentials = onCapturePortalCredentials,
            onPortalSyncing = onPortalSyncing,
            onPortalSyncError = onPortalSyncError,
            onAuthenticatedPortalData = onAuthenticatedPortalData
        )
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility", "RestrictedApi")
@Composable
private fun VisibleStudentPortalDialog(
    fallbackRegisterId: String,
    savedPortalCredentials: Pair<String, String>,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onCapturePortalCredentials: (netId: String, password: String) -> Unit,
    onPortalSyncing: (String) -> Unit,
    onPortalSyncError: (String) -> Unit,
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
    var currentUrl by remember { mutableStateOf(PORTAL_LOGIN_URL) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var isAuthenticated by remember { mutableStateOf(false) }
    var hasAutoExtracted by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var lastTypedNetId by remember { mutableStateOf(fallbackRegisterId) }
    var webError by remember { mutableStateOf<String?>(null) }
    val hasSavedCredsAtOpen = remember(savedPortalCredentials) {
        savedPortalCredentials.first.isNotBlank() && savedPortalCredentials.second.isNotEmpty()
    }
    var showFullPage by remember(hasSavedCredsAtOpen) { mutableStateOf(!hasSavedCredsAtOpen) }

    fun applyLoginFocusJs(wv: WebView, focusMode: Boolean) {
        val enabledFlag = if (focusMode) "true" else "false"
        wv.evaluateJavascript(
            """
            (function() {
                var focusMode = $enabledFlag;
                var styleId = 'slate-focus-style';
                var existing = document.getElementById(styleId);
                if (!focusMode) {
                    if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
                    var marked = document.querySelectorAll('[data-slate-keep]');
                    for (var i = 0; i < marked.length; i++) marked[i].removeAttribute('data-slate-keep');
                    var collapsed = document.querySelectorAll('[data-slate-collapsed]');
                    for (var j = 0; j < collapsed.length; j++) collapsed[j].removeAttribute('data-slate-collapsed');
                    return;
                }
                var form = document.querySelector('form#login_form') ||
                           (function() {
                               var forms = document.querySelectorAll('form');
                               for (var i = 0; i < forms.length; i++) {
                                   if (forms[i].querySelector('input[type="password"]')) return forms[i];
                               }
                               return forms[0] || null;
                           })();
                var uInput = document.querySelector('#username, input[name="username"], input[name="login"], input[type="text"]:not([name*="captcha" i]):not([id*="captcha" i])');
                var pInput = document.querySelector('#password, input[type="password"]');
                var capInput = document.querySelector('#captcha, input[name="captcha"], input[id*="captcha" i], input[placeholder*="captcha" i]');
                var cImg = document.querySelector('img[alt*="captcha" i], #secure_captcha, #capimg');
                if (!form || !capInput || !cImg) return;

                var el = form;
                while (el && el !== document.documentElement) {
                    el.setAttribute('data-slate-keep', '1');
                    el = el.parentElement;
                }
                function markCollapse(inputEl) {
                    if (!inputEl || !inputEl.value) return;
                    var row = inputEl.closest('.form-group, .input-group, .field-row, tr, p, div');
                    if (row && row !== form && !row.contains(capInput) && !row.contains(cImg)) {
                        row.setAttribute('data-slate-collapsed', '1');
                    }
                }
                if (uInput && uInput.value && pInput && pInput.value) {
                    markCollapse(uInput);
                    markCollapse(pInput);
                }

                var css = [
                    'body > *:not([data-slate-keep="1"]):not(script):not(style) { display: none !important; }',
                    'header, footer, nav, .navbar, .carousel, .banner, .instructions, .alert-info { display: none !important; }',
                    '[data-slate-collapsed="1"] { max-height: 0 !important; min-height: 0 !important; overflow: hidden !important; opacity: 0 !important; margin: 0 !important; padding: 0 !important; border: 0 !important; pointer-events: none !important; }',
                    '#secure_captcha, #capimg, img[alt*="captcha" i] { display: block !important; margin: 6px auto 10px auto !important; min-height: 52px !important; max-width: 100% !important; object-fit: contain !important; transform: scale(1.08); transform-origin: center; }',
                    'form#login_form, [data-slate-keep="1"] { padding-top: 4px !important; padding-bottom: 14px !important; margin-top: 0 !important; }'
                ].join('\n');
                if (!existing) {
                    existing = document.createElement('style');
                    existing.id = styleId;
                    (document.head || document.documentElement).appendChild(existing);
                }
                existing.textContent = css;

                setTimeout(function() {
                    try {
                        capInput.focus();
                        var rect = cImg.getBoundingClientRect();
                        window.scrollBy({ top: rect.top - 10, behavior: 'smooth' });
                    } catch (e) {
                        cImg.scrollIntoView({ behavior: 'smooth', block: 'start' });
                    }
                }, 140);
            })();
            """.trimIndent(),
            null
        )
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
                var isLoginUrl = href.indexOf('youLogin.jsp') !== -1 || href.indexOf('LoginServlet') !== -1;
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

    LaunchedEffect(showFullPage, currentUrl, isPageLoading) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!isPageLoading && hasSavedCredsAtOpen && currentUrl.contains("youLogin.jsp", ignoreCase = true)) {
            applyLoginFocusJs(wv, focusMode = !showFullPage)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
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
                win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
        }

        val modalSurface = if (tokens.isDark) OpaqueModalTokens.DarkSurface else OpaqueModalTokens.LightSurface
        val modalBorder = if (tokens.isDark) OpaqueModalTokens.DarkBorder else OpaqueModalTokens.LightBorder
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(24.dp),
            color = modalSurface,
            border = BorderStroke(1.dp, modalBorder)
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
                        Text(
                            text = "Sync Student Portal",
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
                                    else -> "Log in directly below"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (webError != null || syncState is SyncState.Error) Color(0xFFF87171) else tokens.textSecondary,
                                maxLines = if (webError != null || syncState is SyncState.Error) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Clip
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
                                cm.removeSessionCookies {
                                    cm.flush()
                                    mainHandler.post {
                                        webViewRef?.loadUrl(PORTAL_LOGIN_URL)
                                    }
                                }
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

                if (hasSavedCredsAtOpen && !isAuthenticated && currentUrl.contains("youLogin.jsp", ignoreCase = true)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showFullPage) "Full login page" else "Focused CAPTCHA • Auto-filled",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tokens.inactivePillBg,
                            border = BorderStroke(1.dp, tokens.subtleBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showFullPage = !showFullPage }
                        ) {
                            Text(
                                text = if (showFullPage) "Focus CAPTCHA" else "Show full page",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.accent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
                                    javaScriptCanOpenWindowsAutomatically = false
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
                                        if (PortalUrlSecurity.isTrustedPortalUrl(targetUrl)) {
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
                                            val candidate = buildString {
                                                append("HTTP $status at $reqUrl")
                                                if (snippet.isNotBlank()) append(" • $snippet")
                                            }
                                            val existing = webError
                                            if (existing == null ||
                                                !existing.startsWith("HTTP $status at $reqUrl") ||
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
                                            webError = "${error?.description ?: "Network error"} ($reqUrl)"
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
                                            !url.contains("LoginServlet", ignoreCase = true)
                                        ) {
                                            checkAuthAndAutoScrape(view, url)
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        isPageLoading = false
                                        CookieManager.getInstance().flush()
                                        if (view == null || url.isNullOrBlank()) return
                                        if (!PortalUrlSecurity.isTrustedPortalUrl(url)) return

                                        if (url.contains("youLogin.jsp", ignoreCase = true)) {
                                            val savedId = savedPortalCredentials.first
                                            val savedPwd = savedPortalCredentials.second
                                            val hasSavedCreds = savedId.isNotBlank() && savedPwd.isNotEmpty()
                                            val quotedId = JSONObject.quote(savedId)
                                            val quotedPwd = JSONObject.quote(savedPwd)

                                            if (!hasSavedCreds) {
                                                view.scrollTo(0, 0)
                                                view.postDelayed({ view.scrollTo(0, 0) }, 150L)
                                            } else {
                                                view.postDelayed({ view.requestFocus() }, 250L)
                                            }

                                            view.evaluateJavascript(
                                                """
                                                (function() {
                                                    var savedId = $quotedId;
                                                    var savedPwd = $quotedPwd;
                                                    var uInput = document.querySelector('#username, input[name="username"], input[name="login"], input[type="text"]:not([name*="captcha" i]):not([id*="captcha" i])');
                                                    var pInput = document.querySelector('#password, input[type="password"]');
                                                    var capInput = document.querySelector('#captcha, input[name="captcha"], input[id*="captcha" i], input[placeholder*="captcha" i]');

                                                    function pushCreds() {
                                                        var u = uInput ? (uInput.value || '').trim() : '';
                                                        var p = pInput ? (pInput.value || '') : '';
                                                        if (u && p && window.SrmPortalBridge && window.SrmPortalBridge.captureCredentials) {
                                                            window.SrmPortalBridge.captureCredentials(u, p);
                                                        }
                                                    }

                                                    if (!window.__srmCredHooksAttached) {
                                                        window.__srmCredHooksAttached = true;
                                                        function ensureCaptchaVisible(targetEl) {
                                                            var cImg = document.querySelector('img[alt*="captcha" i], #secure_captcha, #capimg');
                                                            if (cImg && targetEl === capInput) {
                                                                setTimeout(function() {
                                                                    try {
                                                                        var rect = cImg.getBoundingClientRect();
                                                                        var delta = rect.top - 12;
                                                                        window.scrollBy({ top: delta, behavior: 'smooth' });
                                                                    } catch (e) {
                                                                        cImg.scrollIntoView({ behavior: 'smooth', block: 'start' });
                                                                    }
                                                                }, 180);
                                                            } else if (targetEl && targetEl.scrollIntoView) {
                                                                setTimeout(function() {
                                                                    targetEl.scrollIntoView({ behavior: 'smooth', block: 'center' });
                                                                }, 180);
                                                            }
                                                        }
                                                        if (capInput) {
                                                            capInput.addEventListener('focus', function() { ensureCaptchaVisible(capInput); });
                                                        }
                                                        window.addEventListener('resize', function() {
                                                            if (document.activeElement === capInput) {
                                                                ensureCaptchaVisible(capInput);
                                                            }
                                                        });
                                                        if (uInput) {
                                                            uInput.addEventListener('input', pushCreds);
                                                            uInput.addEventListener('change', pushCreds);
                                                        }
                                                        if (pInput) {
                                                            pInput.addEventListener('input', pushCreds);
                                                            pInput.addEventListener('change', pushCreds);
                                                        }
                                                        var forms = document.querySelectorAll('form');
                                                        for (var i = 0; i < forms.length; i++) {
                                                            forms[i].addEventListener('submit', pushCreds);
                                                        }
                                                        var btns = document.querySelectorAll('button, input[type="submit"], a.btn');
                                                        for (var j = 0; j < btns.length; j++) {
                                                            btns[j].addEventListener('click', pushCreds);
                                                        }
                                                    }

                                                    if (savedId && savedPwd && uInput && pInput) {
                                                        uInput.value = savedId;
                                                        uInput.dispatchEvent(new Event('input', { bubbles: true }));
                                                        uInput.dispatchEvent(new Event('change', { bubbles: true }));
                                                        pInput.value = savedPwd;
                                                        pInput.dispatchEvent(new Event('input', { bubbles: true }));
                                                        pInput.dispatchEvent(new Event('change', { bubbles: true }));
                                                        if (capInput) {
                                                            capInput.focus();
                                                            var cImgInit = document.querySelector('img[alt*="captcha" i], #secure_captcha, #capimg');
                                                            if (cImgInit) {
                                                                cImgInit.scrollIntoView({ behavior: 'smooth', block: 'start' });
                                                            } else {
                                                                capInput.scrollIntoView({ behavior: 'smooth', block: 'center' });
                                                            }
                                                        }
                                                    } else {
                                                        window.scrollTo(0, 0);
                                                    }

                                                    var img = document.querySelector('img[alt*="captcha" i]') ||
                                                              document.querySelector('#secure_captcha') ||
                                                              document.querySelector('#capimg');
                                                    if (!img) return;
                                                    var rawSrc = img.getAttribute('src') || '';
                                                    if (rawSrc.toLowerCase().indexOf('http://') === 0) {
                                                        img.src = rawSrc.replace(/^http:\/\//i, 'https://');
                                                    } else if (img.src && img.src.toLowerCase().indexOf('http://') === 0) {
                                                        img.src = img.src.replace(/^http:\/\//i, 'https://');
                                                    }
                                                })();
                                                """.trimIndent(),
                                                null
                                            )
                                            view.postDelayed({
                                                if (hasSavedCredsAtOpen && !showFullPage) {
                                                    applyLoginFocusJs(view, focusMode = true)
                                                }
                                            }, 180L)
                                            // Report exact CAPTCHA src if still broken after 1600ms (passive diagnostic only)
                                            view.postDelayed({
                                                view.evaluateJavascript(
                                                    """
                                                    (function() {
                                                        var img = document.querySelector('img[alt*="captcha" i]') ||
                                                                  document.querySelector('#secure_captcha') ||
                                                                  document.querySelector('#capimg');
                                                        if (!img) {
                                                            window.SrmPortalBridge.deliverCaptchaDiagnostic('CAPTCHA <img> missing on page');
                                                            return;
                                                        }
                                                        if (img.naturalWidth === 0) {
                                                            var s = img.src || img.getAttribute('src') || img.getAttribute('data-src') || '(empty src)';
                                                            window.SrmPortalBridge.deliverCaptchaDiagnostic('CAPTCHA failed (w=0): ' + s);
                                                        }
                                                    })();
                                                    """.trimIndent(),
                                                    null
                                                )
                                            }, 1600L)
                                        } else if (!url.contains("LoginServlet", ignoreCase = true)) {
                                            checkAuthAndAutoScrape(view, url)
                                        }
                                    }
                                }

                                webViewRef = this
                                portalCookieJar.clear()
                                cookieManager.removeSessionCookies {
                                    cookieManager.flush()
                                    mainHandler.post {
                                        if (webViewRef === this@apply) {
                                            loadUrl(PORTAL_LOGIN_URL)
                                        }
                                    }
                                }
                            }
                        }
                    )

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
