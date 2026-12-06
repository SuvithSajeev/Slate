package com.srm.academia

import androidx.compose.ui.graphics.luminance
import com.srm.academia.data.local.SampleDataProvider
import com.srm.academia.data.local.SlateUnifiedVaultPayload
import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.local.VaultExpenseDto
import com.srm.academia.data.local.VaultTaskItemDto
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.ui.theme.buildSurfaceTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SlateExtremeUiAndAccessibilityTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        if (dir.name == "app") dir = dir.parentFile ?: dir
        return dir
    }

    @Test
    fun guestModeZeroDummyDataAuditAcrossProductionCode() {
        val guest = SampleDataProvider.createGuestSnapshot()
        assertEquals("SRM Student", guest.profile.name)
        assertEquals("Not Signed In", guest.profile.registerNumber)
        assertEquals("", guest.profile.email)
        assertEquals("B.Tech", guest.profile.program)
        assertEquals("SRMIST KTR", guest.profile.department)
        assertTrue(guest.isSampleData)
        assertTrue(guest.attendance.isEmpty())
        assertTrue(guest.marks.isEmpty())
        assertTrue(guest.timetable.isEmpty())

        val root = projectRoot()
        val prodDir = File(root, "app/src/main/java")
        val dummyHits = prodDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("Aarav", ignoreCase = true) ||
                    text.contains("RA2611003010482", ignoreCase = true) ||
                    text.contains("RA2611003010000", ignoreCase = true)
            }
            .map { it.name }
            .toList()
        assertTrue("Dummy student identities must not exist in production code: $dummyHits", dummyHits.isEmpty())
    }

    @Test
    fun unicodeEmojiAndLongTitlesRoundTripThroughVaultCodec() {
        val unicodeTaskTitle = "Submit Lab Record 📚 தமிழ் हिंदी 日本語 👨‍👩‍👧‍👦 — " + "x".repeat(200)
        val payload = SlateUnifiedVaultPayload(
            tasks = listOf(VaultTaskItemDto(id = "u1", title = unicodeTaskTitle, isStarred = true)),
            expenses = listOf(VaultExpenseDto(id = "e1", title = "Filter Coffee ☕ & Snacks", amount = 45.5))
        )
        val encoded = SlateVaultCodec.encodeUnifiedVault(payload)
        val decoded = SlateVaultCodec.decodeUnifiedVault(encoded)
        assertNotNull(decoded)
        val task = with(SlateVaultCodec) { decoded!!.tasks.first().toDomain() }
        assertNotNull(task)
        assertTrue(task!!.title.contains("📚"))
        assertTrue(task.title.length <= 256)
    }

    @Test
    fun allThemePalettesMaintainContrastAcrossLightAndDarkHeroSurfaces() {
        ThemePreset.entries.forEach { preset ->
            listOf(true, false).forEach { isDark ->
                val tokens = buildSurfaceTokens(isDark = isDark, preset = preset)
                val canvasRatio = contrastRatio(tokens.textPrimary.luminance(), tokens.canvasBackground.luminance())
                assertTrue(
                    "Theme ${preset.name} (isDark=$isDark) primary text vs canvas contrast too low: $canvasRatio",
                    canvasRatio >= 10.0
                )
                val bgLum = (tokens.heroGradientStart.luminance() + tokens.heroGradientEnd.luminance()) / 2f
                val fgLum = tokens.heroOnGradient.luminance()
                val heroRatio = contrastRatio(bgLum, fgLum)
                assertTrue(
                    "Theme ${preset.name} (isDark=$isDark) hero contrast ratio too low: $heroRatio",
                    heroRatio >= 2.2
                )
            }
        }
    }

    private fun contrastRatio(l1: Float, l2: Float): Double {
        val hi = maxOf(l1, l2) + 0.05
        val lo = minOf(l1, l2) + 0.05
        return hi / lo
    }
}
