package com.srm.academia

import com.srm.academia.data.calendar.SyncedCalendarEvent
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.ui.theme.ThemePreset
import com.srm.academia.widgets.WidgetContentBuilder
import com.srm.academia.widgets.WidgetThemeResolver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStatesVerificationTest {

    @Test
    fun widgetThemeResolver_switchesDarkAndLightSurfacesAndInksCleanly() {
        val darkViolet = WidgetThemeResolver.resolveFromPreset(ThemePreset.ROYAL_VIOLET, isDark = true)
        assertTrue(darkViolet.isDark)
        assertEquals(R.drawable.widget_outer_bg, darkViolet.outerBgRes)
        assertEquals(R.drawable.widget_inner_bg, darkViolet.innerBgRes)
        assertEquals(R.drawable.widget_active_row_bg, darkViolet.activeRowBgRes)
        assertEquals(0xFFFFFFFF.toInt(), darkViolet.textPrimaryInt)

        val lightViolet = WidgetThemeResolver.resolveFromPreset(ThemePreset.ROYAL_VIOLET, isDark = false)
        assertFalse(lightViolet.isDark)
        assertEquals(R.drawable.widget_outer_bg_light, lightViolet.outerBgRes)
        assertEquals(R.drawable.widget_inner_bg_light, lightViolet.innerBgRes)
        assertEquals(R.drawable.widget_active_row_bg_light, lightViolet.activeRowBgRes)
        assertEquals(0xFF09090B.toInt(), lightViolet.textPrimaryInt)
        assertNotEquals(darkViolet.accentColorInt, lightViolet.accentColorInt)
    }

    @Test
    fun widgetThemeResolver_monochromeAndAutoKeepReadableContrast() {
        val darkMono = WidgetThemeResolver.resolveFromPreset(ThemePreset.MONOCHROME, isDark = true)
        assertEquals(0xFFFFFFFF.toInt(), darkMono.accentColorInt)
        // High-luminance white accent pill gets deep ink foreground
        assertEquals(0xFF09090B.toInt(), darkMono.onAccentColorInt)

        val lightMono = WidgetThemeResolver.resolveFromPreset(ThemePreset.MONOCHROME, isDark = false)
        assertEquals(0xFF18181B.toInt(), lightMono.accentColorInt)
        // Low-luminance charcoal accent pill gets white ink foreground
        assertEquals(0xFFFFFFFF.toInt(), lightMono.onAccentColorInt)

        val pastelWallpaper = WidgetThemeResolver.resolveFromPreset(
            preset = ThemePreset.AUTO,
            isDark = true,
            dynamicAccentInt = 0xFFA5F3FC.toInt()
        )
        assertEquals(0xFFA5F3FC.toInt(), pastelWallpaper.accentColorInt)
        assertEquals(0xFF09090B.toInt(), pastelWallpaper.onAccentColorInt)
    }

    @Test
    fun widgetThemeResolver_coversAllPresetsWithReadableAccentText() {
        ThemePreset.entries.forEach { preset ->
            val dark = WidgetThemeResolver.resolveFromPreset(preset, isDark = true)
            val light = WidgetThemeResolver.resolveFromPreset(preset, isDark = false)
            assertTrue(
                "Dark accentReadableText for $preset must stay readable on #15151A",
                WidgetThemeResolver.relativeLuminance(dark.accentReadableTextInt) >= 0.30
            )
            assertTrue(
                "Light accentReadableText for $preset must stay crisp on #F3F4F8",
                WidgetThemeResolver.relativeLuminance(light.accentReadableTextInt) <= 0.50
            )
        }
    }

    @Test
    fun dayOrderAndDashboardWidgets_highlightGoogleCalendarEventsAndHandleEmptyFallback() {
        val zone = ZoneId.of("Asia/Kolkata")
        val sundayDec6 = LocalDate.of(2026, 12, 6)
        val snapshot = AcademiaSnapshot(
            profile = StudentProfile("SUVITH R", "RA2611003010123", "B.Tech", "CSE", "1", "1"),
            attendance = listOf(SubjectAttendance("26CSE1001T", "Structured Programming", conductedHours = 40, absentHours = 4)),
            marks = emptyList(),
            timetable = emptyList(),
            calendarDays = emptyList(),
            timeline = SemesterTimeline("Aug 2026", "Dec 7", 3, 70, 68, 2),
            lastSyncedEpochMs = 1_700_000_000_000L,
            isSampleData = false
        )

        val sunStart = LocalDateTime.of(2026, 12, 6, 15, 0).atZone(zone).toInstant().toEpochMilli()
        val sunEnd = LocalDateTime.of(2026, 12, 6, 16, 30).atZone(zone).toInstant().toEpochMilli()
        val monStart = LocalDateTime.of(2026, 12, 7, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val monEnd = LocalDateTime.of(2026, 12, 7, 11, 0).atZone(zone).toInstant().toEpochMilli()

        val calendarEvents = listOf(
            SyncedCalendarEvent(
                id = 101L,
                title = "Tech Club Meetup",
                description = "TP 201",
                startEpochMs = sunStart,
                endEpochMs = sunEnd,
                allDay = false,
                displayColor = 0xFF8B5CF6.toInt(),
                calendarName = "Google Calendar"
            ),
            SyncedCalendarEvent(
                id = 102L,
                title = "Lab Submission",
                description = "",
                startEpochMs = monStart,
                endEpochMs = monEnd,
                allDay = false,
                displayColor = 0xFF10B981.toInt(),
                calendarName = "Google Calendar"
            )
        )

        val withCalendar = WidgetContentBuilder.buildDayOrderWidget(
            snapshot = snapshot,
            today = sundayDec6,
            nowTime = LocalTime.of(12, 0),
            zoneId = zone,
            calendarEvents = calendarEvents
        )
        assertNotNull(withCalendar.calendarHighlightLine)
        assertTrue(withCalendar.nextAccentLine.contains("Cal:"))
        assertTrue(withCalendar.nextAccentLine.contains("Tech Club Meetup"))
        assertTrue(withCalendar.metaLine.contains("Next: Mon"))
        assertTrue(withCalendar.outlookPills[0].hasCalendarEvent)
        assertFalse(withCalendar.outlookPills[1].hasCalendarEvent)
        assertFalse(withCalendar.outlookPills[2].hasCalendarEvent)

        val dashWithCalendar = WidgetContentBuilder.buildDashboardWidget(
            snapshot = snapshot,
            menu = SrmMessMenuProvider.defaultWeeklyMenu(),
            today = sundayDec6,
            nowTime = LocalTime.of(12, 0),
            zoneId = zone,
            calendarEvents = calendarEvents
        )
        assertTrue(dashWithCalendar.bannerSub.contains("Tech Club Meetup"))
        assertTrue(dashWithCalendar.scheduleLine1.contains("Tech Club Meetup"))

        // Fallback when calendar permission denied / zero synced events
        val emptyFallback = WidgetContentBuilder.buildDayOrderWidget(
            snapshot = snapshot,
            today = sundayDec6,
            nowTime = LocalTime.of(12, 0),
            zoneId = zone,
            calendarEvents = emptyList()
        )
        assertNull(emptyFallback.calendarHighlightLine)
        assertTrue(emptyFallback.nextAccentLine.contains("Next: Mon"))
        assertTrue(emptyFallback.outlookPills.none { it.hasCalendarEvent })
    }
}
