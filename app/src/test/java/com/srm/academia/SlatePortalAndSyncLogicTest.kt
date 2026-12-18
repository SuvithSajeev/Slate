package com.srm.academia

import com.srm.academia.data.local.PersistedCookieDto
import com.srm.academia.data.local.PortalCookieHeaderMerger
import com.srm.academia.data.local.PortalSessionDiagnostics
import com.srm.academia.data.remote.SrmAcademiaScraper
import com.srm.academia.domain.AttendanceTier
import com.srm.academia.domain.PortalSyncPolicy
import com.srm.academia.domain.SrmCalculators
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SlatePortalAndSyncLogicTest {

    @Test
    fun hybridSyncCooldownAndDaytimeWindowWorkAccurately() {
        val now = 1_765_000_000_000L
        val nineMinAgo = now - (9 * 60 * 1000L)
        val tenMinAgo = now - (10 * 60 * 1000L)

        assertFalse(PortalSyncPolicy.shouldTriggerOnStartSync(nineMinAgo, now, hasSignedInSession = true, isSyncInProgress = false))
        assertTrue(PortalSyncPolicy.shouldTriggerOnStartSync(tenMinAgo, now, hasSignedInSession = true, isSyncInProgress = false))
        assertFalse(PortalSyncPolicy.shouldTriggerOnStartSync(0L, now, hasSignedInSession = false, isSyncInProgress = false))
        assertFalse(PortalSyncPolicy.shouldTriggerOnStartSync(0L, now, hasSignedInSession = true, isSyncInProgress = true))

        assertFalse(PortalSyncPolicy.isDaytimeSyncWindow(LocalTime.of(7, 59)))
        assertTrue(PortalSyncPolicy.isDaytimeSyncWindow(LocalTime.of(8, 0)))
        assertTrue(PortalSyncPolicy.isDaytimeSyncWindow(LocalTime.of(14, 30)))
        assertTrue(PortalSyncPolicy.isDaytimeSyncWindow(LocalTime.of(20, 59)))
        assertFalse(PortalSyncPolicy.isDaytimeSyncWindow(LocalTime.of(21, 0)))
        assertFalse(PortalSyncPolicy.isDaytimeSyncWindow(LocalTime.of(2, 15)))

        val eightMinAgo = now - (8 * 60 * 1000L)
        val keepAliveDueAt = now - (9 * 60 * 1000L)
        assertFalse(PortalSyncPolicy.shouldRunForegroundKeepAlive(eightMinAgo, now, hasSignedInSession = true, isSessionExpired = false, isSyncInProgress = false))
        assertTrue(PortalSyncPolicy.shouldRunForegroundKeepAlive(keepAliveDueAt, now, hasSignedInSession = true, isSessionExpired = false, isSyncInProgress = false))
        assertFalse(PortalSyncPolicy.shouldRunForegroundKeepAlive(keepAliveDueAt, now, hasSignedInSession = true, isSessionExpired = true, isSyncInProgress = false))
        assertFalse(PortalSyncPolicy.shouldRunForegroundKeepAlive(keepAliveDueAt, now, hasSignedInSession = false, isSessionExpired = false, isSyncInProgress = false))
        assertFalse(PortalSyncPolicy.shouldRunForegroundKeepAlive(keepAliveDueAt, now, hasSignedInSession = true, isSessionExpired = false, isSyncInProgress = true))

        // Class-end opportunistic sync requires warm session (<= 15m), valid instructional day, and daytime hours
        val fourteenMinAgo = now - (14 * 60 * 1000L)
        val sixteenMinAgo = now - (16 * 60 * 1000L)
        val afternoon = LocalTime.of(14, 0)
        val lateNight = LocalTime.of(22, 0)
        assertTrue(PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(fourteenMinAgo, now, hasSavedSession = true, isValidInstructionalDay = true, localTime = afternoon))
        assertFalse(PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(sixteenMinAgo, now, hasSavedSession = true, isValidInstructionalDay = true, localTime = afternoon))
        assertFalse(PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(0L, now, hasSavedSession = true, isValidInstructionalDay = true, localTime = afternoon))
        assertFalse(PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(fourteenMinAgo, now, hasSavedSession = false, isValidInstructionalDay = true, localTime = afternoon))
        assertFalse(PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(fourteenMinAgo, now, hasSavedSession = true, isValidInstructionalDay = false, localTime = afternoon))
        assertFalse(PortalSyncPolicy.shouldScheduleClassEndOpportunisticSync(fourteenMinAgo, now, hasSavedSession = true, isValidInstructionalDay = true, localTime = lateNight))
    }

    @Test
    fun facultyExtractionParsesEntitiesAndMergesAcrossAttendanceMarksTimetable() {
        val attendanceHtml = """
            <html><body>
            <table>
              <tr>
                <th>Course Code</th><th>Course Title</th><th>Category</th><th>Faculty Name</th><th>Slot</th>
                <th>Hours Conducted</th><th>Hours Absent</th><th>Attn %</th>
              </tr>
              <tr>
                <td>26CSE1001T</td><td>Programming for Problem Solving</td><td>Theory</td>
                <td>Dr. R. Subramanian &amp; Ms. K. Priya</td><td>A</td><td>40</td><td>4</td><td>90.0</td>
              </tr>
              <tr>
                <td>26EEE1001T</td><td>Basic Electrical Engineering</td><td>Theory</td>
                <td>-</td><td>F</td><td>30</td><td>3</td><td>90.0</td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()

        val parsed = SrmAcademiaScraper.parseAttendanceHtml(attendanceHtml)
        assertEquals(2, parsed.size)
        assertEquals("Dr. R. Subramanian & Ms. K. Priya", parsed[0].facultyName)
        assertEquals("", parsed[1].facultyName)
    }

    @Test
    fun expiredSessionDetectorDistinguishesAuthRedirectsFromTransientErrors() {
        assertTrue(SrmAcademiaScraper.isExpiredSessionResponse(401, "https://sp.srmist.edu.in/", ""))
        assertTrue(SrmAcademiaScraper.isExpiredSessionResponse(403, "https://sp.srmist.edu.in/", ""))
        assertTrue(
            SrmAcademiaScraper.isExpiredSessionResponse(
                200,
                "https://sp.srmist.edu.in/srmiststudentportal/students/loginManager/youLogin.jsp",
                "<html><form><input type='password'/></form></html>"
            )
        )
        assertTrue(
            SrmAcademiaScraper.isExpiredSessionResponse(
                200,
                "https://accounts.zoho.in/signin?servicename=ZohoCreator",
                "<html><body>Sign in</body></html>"
            )
        )
        assertTrue(
            SrmAcademiaScraper.isExpiredSessionResponse(
                200,
                "https://sp.srmist.edu.in/srmiststudentportal/students/template/HRDSystem.jsp",
                "<html><body><div>Session Expired. Please login again.</div></body></html>"
            )
        )

        // 5xx, blank responses, and valid portal tables must NOT trigger session expiry / logout
        assertFalse(SrmAcademiaScraper.isExpiredSessionResponse(503, "https://sp.srmist.edu.in/", "<html>Service Unavailable</html>"))
        assertFalse(SrmAcademiaScraper.isExpiredSessionResponse(500, "https://sp.srmist.edu.in/", ""))
        assertFalse(SrmAcademiaScraper.isExpiredSessionResponse(200, "https://sp.srmist.edu.in/srmiststudentportal/students/template/HRDSystem.jsp", ""))
        assertFalse(
            SrmAcademiaScraper.isExpiredSessionResponse(
                200,
                "https://sp.srmist.edu.in/srmiststudentportal/students/report/studentAttendanceDetails.jsp",
                "<html><body><table><tr><th>studentAttendance</th></tr></table></body></html>"
            )
        )

        assertTrue(SrmAcademiaScraper.hasExplicitInvalidCredentials("<html><body>Invalid password or username</body></html>"))
        assertFalse(SrmAcademiaScraper.hasExplicitInvalidCredentials("<html><body>502 Bad Gateway</body></html>"))

        // Cookie DTO JSON round-trip stays R8-safe with @Keep
        val cookieJson = Json { ignoreUnknownKeys = true }
        val dto = PersistedCookieDto(
            name = "JSESSIONID",
            value = "ABC123XYZ",
            expiresAt = 2_000_000_000_000L,
            domain = "sp.srmist.edu.in",
            path = "/srmiststudentportal",
            secure = true,
            httpOnly = true,
            hostOnly = true
        )
        val decoded = cookieJson.decodeFromString<List<PersistedCookieDto>>(cookieJson.encodeToString(listOf(dto)))
        assertEquals(listOf(dto), decoded)

        // Multi-URL CookieManager header merge preserves root + subpath cookies & deduplicates latest JSESSIONID
        val merged = PortalCookieHeaderMerger.mergeToHeader(
            "JSESSIONID=OLD_ROOT; AWSALB=abc123",
            "JSESSIONID=FRESH_PORTAL; srm_token=xyz789",
            "JSESSIONID=FRESH_PORTAL; sub=1"
        )
        assertTrue(merged.contains("JSESSIONID=FRESH_PORTAL"))
        assertFalse(merged.contains("OLD_ROOT"))
        assertTrue(merged.contains("AWSALB=abc123"))
        assertTrue(merged.contains("srm_token=xyz789"))
        assertTrue(merged.contains("sub=1"))
    }

    @Test
    fun captivePortalAndErrorHtmlDetectorPreservesCacheOnOutages() {
        assertTrue(SrmAcademiaScraper.isLikelyPortalErrorOrCaptiveHtml(""))
        assertTrue(SrmAcademiaScraper.isLikelyPortalErrorOrCaptiveHtml("<html><body><h1>503 Service Unavailable</h1></body></html>"))
        assertTrue(SrmAcademiaScraper.isLikelyPortalErrorOrCaptiveHtml("<html><title>Wi-Fi Login Portal</title><body>Captive Portal Authentication</body></html>"))
        assertTrue(SrmAcademiaScraper.isLikelyPortalErrorOrCaptiveHtml("<html><body>HTTP Status 401 - Unauthorized</body></html>"))

        val validAttendanceDoc = "<html><body><table><tr><th>Course Code</th><th>Course Title</th><th>Hours Conducted</th><th>Hours Absent</th></tr><tr><td>26CSE1001T</td><td>PPS</td><td>30</td><td>3</td></tr></table></body></html>"
        assertFalse(SrmAcademiaScraper.isLikelyPortalErrorOrCaptiveHtml(validAttendanceDoc))
    }

    @Test
    fun attendanceMarginAndRecoveryFormulasHoldStrictly() {
        assertEquals(80.0, SrmCalculators.attendancePercentage(16, 20), 0.001)
        assertEquals(1, SrmCalculators.safeBunkMargin(16, 20))
        assertEquals(0, SrmCalculators.classesRequiredFor75(16, 20))

        // Below 75%: present=14, total=20 -> 70%, needs ceil(3*20 - 4*14) = 4 consecutive classes -> 18/24 = 75%
        assertEquals(4, SrmCalculators.classesRequiredFor75(14, 20))
        assertEquals(0, SrmCalculators.safeBunkMargin(14, 20))
        assertEquals(AttendanceTier.LOW, SrmCalculators.evaluateSubject(
            com.srm.academia.data.model.SubjectAttendance(
                courseCode = "CS",
                courseTitle = "Test",
                conductedHours = 20,
                absentHours = 6
            )
        ).tier)
    }

    @Test
    fun cleanCourseTitleStripsTrailingAttendanceAndMarksRowArtifacts() {
        val attPolluted = "Engineering Chemistry - 43 - 34 - 9 - 79.07 - 0.00 - 79.07"
        val marksPolluted = "Calculus - 97.73 / 100.00 - View Details"
        val realRomanTitle = "Physics - I"

        assertEquals("Engineering Chemistry", SrmAcademiaScraper.cleanCourseTitle(attPolluted, "26CHY1001T"))
        assertEquals("Calculus", SrmAcademiaScraper.cleanCourseTitle(marksPolluted, "26MAT1001T"))
        assertEquals("Physics - I", SrmAcademiaScraper.cleanCourseTitle(realRomanTitle, "26PHY1001T"))

        // Also ensure Timetable fallback HTML scraping with combined attendance/marks tables yields clean titles
        val cleanAttendance = listOf(
            com.srm.academia.data.model.SubjectAttendance(
                courseCode = "26CHY1001T",
                courseTitle = "Engineering Chemistry",
                slot = "A",
                conductedHours = 43,
                absentHours = 9
            ),
            com.srm.academia.data.model.SubjectAttendance(
                courseCode = "26MAT1001T",
                courseTitle = "Calculus",
                slot = "B",
                conductedHours = 40,
                absentHours = 4
            )
        )
        val extraLegendHtml = """
            <html><body>
              <table>
                <tr><td>26CHY1001T</td><td>Engineering Chemistry</td><td>43</td><td>34</td><td>9</td><td>79.07</td><td>0.00</td><td>79.07</td></tr>
                <tr><td>26MAT1001T</td><td>Calculus</td><td>97.73 / 100.00</td><td>View Details</td></tr>
              </table>
            </body></html>
        """.trimIndent()
        val timetableHtml = """
            <html><body>
              <table>
                <tr><th>Day</th><th>Hour 1</th><th>Hour 2</th></tr>
                <tr><td>DO 1</td><td>26CHY1001T</td><td>26MAT1001T</td></tr>
              </table>
            </body></html>
        """.trimIndent()

        val slots = SrmAcademiaScraper.parseTimetableHtml(
            html = timetableHtml,
            attendance = cleanAttendance,
            extraLegendHtml = extraLegendHtml
        )
        assertEquals(2, slots.size)
        assertEquals("Engineering Chemistry", slots[0].courseTitle)
        assertEquals("Calculus", slots[1].courseTitle)
    }

    @Test
    fun workerKeepAliveIntervalAndBackgroundStalenessPolicyWork() {
        assertEquals(15L, PortalSyncPolicy.WORKER_KEEP_ALIVE_INTERVAL_MINUTES)
        val now = 1_765_000_000_000L
        val thirtyFiveMinAgo = now - (35 * 60 * 1000L)
        val sixtyMinAgo = now - (60 * 60 * 1000L)

        // Never synced -> full scrape needed
        assertTrue(PortalSyncPolicy.shouldFetchFullSnapshotInBackground(0L, now))
        // Synced 35m ago -> lightweight keep-alive ping only (not stale yet)
        assertFalse(PortalSyncPolicy.shouldFetchFullSnapshotInBackground(thirtyFiveMinAgo, now))
        // Synced >= 60m ago -> stale, refresh full snapshot
        assertTrue(PortalSyncPolicy.shouldFetchFullSnapshotInBackground(sixtyMinAgo, now))
        // Forced refresh (e.g. class-end trigger) -> always refresh full snapshot
        assertTrue(PortalSyncPolicy.shouldFetchFullSnapshotInBackground(thirtyFiveMinAgo, now, forceRefresh = true))
    }

    @Test
    fun keepAlivePauseOnExpiryManualSyncFastPathAndDiagnosticsSanitizationWork() {
        // Keep-alive schedules & runs only when signed in, opted-in, daytime, and NOT expired
        assertTrue(PortalSyncPolicy.shouldScheduleBackgroundKeepAlive(hasSignedInSession = true, keepAliveEnabled = true, isSessionExpired = false))
        assertFalse(PortalSyncPolicy.shouldScheduleBackgroundKeepAlive(hasSignedInSession = true, keepAliveEnabled = false, isSessionExpired = false))
        assertFalse(PortalSyncPolicy.shouldScheduleBackgroundKeepAlive(hasSignedInSession = true, keepAliveEnabled = true, isSessionExpired = true))
        assertFalse(PortalSyncPolicy.shouldScheduleBackgroundKeepAlive(hasSignedInSession = false, keepAliveEnabled = true, isSessionExpired = false))

        assertTrue(PortalSyncPolicy.shouldRunWorkerKeepAlive(isDaytime = true, keepAliveEnabled = true, hasSignedInSession = true, isSessionExpired = false))
        assertFalse(PortalSyncPolicy.shouldRunWorkerKeepAlive(isDaytime = false, keepAliveEnabled = true, hasSignedInSession = true, isSessionExpired = false))
        assertFalse(PortalSyncPolicy.shouldRunWorkerKeepAlive(isDaytime = true, keepAliveEnabled = false, hasSignedInSession = true, isSessionExpired = false))
        assertFalse(PortalSyncPolicy.shouldRunWorkerKeepAlive(isDaytime = true, keepAliveEnabled = true, hasSignedInSession = true, isSessionExpired = true))

        // Manual sync skips doomed silent fetch when Google SSO session is already known expired
        assertTrue(
            PortalSyncPolicy.shouldOpenLoginDirectlyOnManualSync(
                isSampleData = false,
                hasResumableAuth = true,
                isKnownExpired = true,
                hasCustomApiUrl = false,
                hasSavedCredentials = false
            )
        )
        // While active session tries silent fetch first
        assertFalse(
            PortalSyncPolicy.shouldOpenLoginDirectlyOnManualSync(
                isSampleData = false,
                hasResumableAuth = true,
                isKnownExpired = false,
                hasCustomApiUrl = false,
                hasSavedCredentials = false
            )
        )
        // Guest with no resumable auth opens login immediately
        assertTrue(
            PortalSyncPolicy.shouldOpenLoginDirectlyOnManualSync(
                isSampleData = true,
                hasResumableAuth = false,
                isKnownExpired = false,
                hasCustomApiUrl = false,
                hasSavedCredentials = false
            )
        )

        // Diagnostics whitelist rejects raw tokens/URLs
        assertEquals("200 OK", PortalSessionDiagnostics.sanitizeOutcome("200 OK"))
        assertEquals("youLogin.jsp", PortalSessionDiagnostics.sanitizeOutcome("youLogin.jsp"))
        assertEquals("network", PortalSessionDiagnostics.sanitizeOutcome("JSESSIONID=SECRET_COOKIE"))
        assertEquals("Wi-Fi", PortalSessionDiagnostics.sanitizeNetworkType("Wi-Fi"))
        assertEquals("Other", PortalSessionDiagnostics.sanitizeNetworkType("unknown_net"))
    }
}
