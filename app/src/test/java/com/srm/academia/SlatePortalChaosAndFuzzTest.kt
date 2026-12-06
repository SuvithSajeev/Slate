package com.srm.academia

import com.srm.academia.data.local.JsonBackupManager
import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.remote.SrmAcademiaScraper
import com.srm.academia.domain.SlateVaultSanitizer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlatePortalChaosAndFuzzTest {

    @Test
    fun malformedAndTruncatedPortalHtmlNeverCrashesParser() {
        val chaosInputs = listOf(
            "",
            "   \n\t ",
            "<html><body><table><tr><td>",
            "<tr><th>Course Code</th><td>ONLY_ONE_COL</td></tr>",
            """<html><body><table><tr><th>Course Code</th><th>Course Title</th><th>Hours Conducted</th><th>Hours Absent</th></tr>
               <tr><td>26CSE1001T</td><td>PPS <script>xss()</script></td><td>-10</td><td>999</td></tr>
               <tr><td>TOTAL</td><td>Grand Total</td><td>100</td><td>10</td></tr></table></body></html>""",
            """<html><body>Wi-Fi Captive Portal Login - Sign in to SRM Network</body></html>""",
            "{" + "\"broken\": [1, 2, "
        )

        chaosInputs.forEach { html ->
            val att = SrmAcademiaScraper.parseAttendanceHtml(html)
            att.forEach { subject ->
                assertTrue("Conducted hours must never be negative", subject.conductedHours >= 0)
                assertTrue("Absent hours must be clamped <= conductedHours", subject.absentHours in 0..subject.conductedHours)
                assertFalse("Faculty/title must not contain script tags", subject.facultyName.contains("<script>"))
            }
            val marks = SrmAcademiaScraper.parseMarksHtml(html)
            marks.forEach { m ->
                assertTrue(m.totalMax >= 0.0)
                assertTrue(m.totalScored >= 0.0)
            }
            SrmAcademiaScraper.parseProfileHtml(html, "")
        }
    }

    @Test
    fun fuzzInvalidVaultAndBackupJsonPayloadsSafelyRejected() {
        val fuzzJson = listOf(
            "",
            "{}",
            "not json at all",
            """{"upiBalance": -500.0, "cashBalance": "NaN", "expenses": [{"id":"1","amount":-20.0}]}""",
            """{"upiBalance": 1e309, "cashBalance": -10.0, "expenses": [{"id":"","title":"bad","amount":100.0}]}""",
            """{"expenses":[{"id":"e1","title":"${"A".repeat(3000)}","amount":9999999999.0}]}"""
        )

        fuzzJson.forEach { raw ->
            val decoded = SlateVaultCodec.decodeUnifiedVault(raw)
            if (decoded != null) {
                assertTrue(decoded.upiBalance >= 0.0 && decoded.upiBalance <= SlateVaultSanitizer.MAX_MONETARY_VALUE)
                assertTrue(decoded.cashBalance >= 0.0 && decoded.cashBalance <= SlateVaultSanitizer.MAX_MONETARY_VALUE)
                decoded.expenses.forEach { dto ->
                    val domain = with(SlateVaultCodec) { dto.toDomain() }
                    if (domain != null) {
                        assertTrue(domain.amount > 0.0 && domain.amount <= SlateVaultSanitizer.MAX_MONETARY_VALUE)
                        assertTrue(domain.title.length <= 256)
                    }
                }
            }
            val backupResult = JsonBackupManager.importFromJson(raw)
            assertTrue(backupResult.isFailure)
        }
    }

    @Test
    fun oversizedVaultStringOverTwoMegabytesIsRejectedCleanly() {
        val huge = "{\"expenses\":[{\"id\":\"1\",\"title\":\"" + "z".repeat(2_200_000) + "\"}]}"
        assertNull(SlateVaultCodec.decodeUnifiedVault(huge))
    }
}
