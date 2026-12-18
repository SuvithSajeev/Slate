package com.srm.academia

import com.srm.academia.data.local.GuardedSilentCookieJar
import com.srm.academia.ui.screens.isTrustedGoogleAuthUrl
import com.srm.academia.ui.screens.redactUrlForDisplay
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPersistenceAndGoogleAuthTest {

    private class InMemoryDelegateCookieJar : CookieJar {
        val stored = linkedMapOf<String, Cookie>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (c in cookies) {
                stored["${c.domain}|${c.name}"] = c
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            stored.values.filter { it.matches(url) }
    }

    @Test
    fun silentCookieJarGuardSkipsLoginRedirectsAnd401403WhileKeepingValidRefreshes() {
        val delegate = InMemoryDelegateCookieJar()
        val guarded = GuardedSilentCookieJar(delegate)

        val homeUrl = "https://sp.srmist.edu.in/srmiststudentportal/students/template/HRDSystem.jsp".toHttpUrl()
        val loginUrl = "https://sp.srmist.edu.in/srmiststudentportal/students/loginManager/youLogin.jsp".toHttpUrl()
        val servletUrl = "https://sp.srmist.edu.in/srmiststudentportal/LoginServlet".toHttpUrl()
        val sloginUrl = "https://sp.srmist.edu.in/srmiststudentportal/slogin".toHttpUrl()
        val zohoUrl = "https://accounts.zoho.in/signin".toHttpUrl()

        val validSession = Cookie.Builder()
            .name("JSESSIONID")
            .value("AUTH_SESSION_VALID")
            .hostOnlyDomain("sp.srmist.edu.in")
            .path("/")
            .secure()
            .build()
        val rotatedWaf = Cookie.Builder()
            .name("TS01840e13")
            .value("FRESH_WAF_TOKEN")
            .hostOnlyDomain("sp.srmist.edu.in")
            .path("/")
            .secure()
            .build()

        // Valid 200 OK authenticated portal refresh persists both cookies
        guarded.saveFromResponse(homeUrl, listOf(validSession, rotatedWaf))
        assertEquals("AUTH_SESSION_VALID", delegate.stored["sp.srmist.edu.in|JSESSIONID"]?.value)
        assertEquals("FRESH_WAF_TOKEN", delegate.stored["sp.srmist.edu.in|TS01840e13"]?.value)

        // Login / SSO redirect URLs must NOT overwrite existing authenticated session cookies
        val deadSession = Cookie.Builder()
            .name("JSESSIONID")
            .value("UNAUTH_LOGIN_SESSION")
            .hostOnlyDomain("sp.srmist.edu.in")
            .path("/")
            .secure()
            .build()

        guarded.saveFromResponse(loginUrl, listOf(deadSession))
        guarded.saveFromResponse(servletUrl, listOf(deadSession))
        guarded.saveFromResponse(sloginUrl, listOf(deadSession))
        guarded.saveFromResponse(zohoUrl, listOf(deadSession))

        assertEquals("AUTH_SESSION_VALID", delegate.stored["sp.srmist.edu.in|JSESSIONID"]?.value)
        assertEquals("AUTH_SESSION_VALID", guarded.loadForRequest(homeUrl).first { it.name == "JSESSIONID" }.value)

        // Status-code helper checks for 401/403 vs 200 OK
        assertTrue(GuardedSilentCookieJar.shouldSkipResponseCookies(homeUrl.toString(), statusCode = 401))
        assertTrue(GuardedSilentCookieJar.shouldSkipResponseCookies(homeUrl.toString(), statusCode = 403))
        assertTrue(GuardedSilentCookieJar.shouldSkipResponseCookies(loginUrl.toString(), statusCode = 200))
        assertFalse(GuardedSilentCookieJar.shouldSkipResponseCookies(homeUrl.toString(), statusCode = 200))
    }

    @Test
    fun trustedGoogleAuthUrlAllowsRegionalCcTldsAndRejectsSpoofsAndRedactsQueryTokens() {
        // Legitimate Google SSO and regional ccTLD SetSID hops
        assertTrue(isTrustedGoogleAuthUrl("https://accounts.google.com/o/oauth2/v2/auth?client_id=123"))
        assertTrue(isTrustedGoogleAuthUrl("https://accounts.google.com.om/accounts/SetSID?sidt=SECRET_TOKEN"))
        assertTrue(isTrustedGoogleAuthUrl("https://accounts.google.co.in/accounts/SetSID?sidt=SECRET"))
        assertTrue(isTrustedGoogleAuthUrl("https://accounts.google.de/accounts/SetSID"))
        assertTrue(isTrustedGoogleAuthUrl("https://ssl.gstatic.com/accounts/static/_/js/foo.js"))
        assertTrue(isTrustedGoogleAuthUrl("https://lh3.googleusercontent.com/a/avatar"))

        // Spoofed domains, userinfo tricks, and non-HTTPS must be rejected
        assertFalse(isTrustedGoogleAuthUrl("https://accounts.google.evil.com/accounts/SetSID"))
        assertFalse(isTrustedGoogleAuthUrl("https://accounts.google.com.om.evil.com/accounts/SetSID"))
        assertFalse(isTrustedGoogleAuthUrl("https://evilgoogle.com/accounts/SetSID"))
        assertFalse(isTrustedGoogleAuthUrl("https://accounts.google.com@evil.com/login"))
        assertFalse(isTrustedGoogleAuthUrl("http://accounts.google.com/accounts/SetSID"))
        assertFalse(isTrustedGoogleAuthUrl("javascript:alert(1)"))

        // Query strings and fragments must be redacted for error banner display
        val sensitive = "https://accounts.google.com.om/accounts/SetSID?sidt=TOP_SECRET_123&continue=https%3A%2F%2Fsp.srmist.edu.in#frag"
        val redacted = redactUrlForDisplay(sensitive)
        assertEquals("https://accounts.google.com.om/accounts/SetSID", redacted)
        assertFalse(redacted.contains("sidt"))
        assertFalse(redacted.contains("TOP_SECRET"))
        assertFalse(redacted.contains("#frag"))
    }
}
