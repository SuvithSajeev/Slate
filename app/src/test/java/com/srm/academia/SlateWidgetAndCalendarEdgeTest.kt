package com.srm.academia

import com.srm.academia.data.local.SampleDataProvider
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.ui.components.DayOrderScheduleMode
import com.srm.academia.widgets.SlateWidgetUpdater
import com.srm.academia.widgets.WidgetContentBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SlateWidgetAndCalendarEdgeTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        if (dir.name == "app") dir = dir.parentFile ?: dir
        return dir
    }

    @Test
    fun dayOrderEngineHonorsFirstYearAnchorAndStandardMode() {
        val dec4 = LocalDate.of(2026, 12, 4)
        val dec5 = LocalDate.of(2026, 12, 5)
        val dec7 = LocalDate.of(2026, 12, 7)
        val dec8 = LocalDate.of(2026, 12, 8)

        assertEquals(2, SrmDayOrderEngine.resolveTodayStatus(dec4, scheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4).dayOrder)
        assertNull(SrmDayOrderEngine.resolveTodayStatus(dec5, scheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4).dayOrder)
        assertEquals(3, SrmDayOrderEngine.resolveTodayStatus(dec7, scheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4).dayOrder)
        assertNull(SrmDayOrderEngine.resolveTodayStatus(dec8, scheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4).dayOrder)

        // In Standard/Manual mode with explicit semester start date Dec 1 (DO 1), Dec 8 advances without 1st-year cutoff
        val manualSemStart = LocalDate.of(2026, 12, 1)
        val dec8Manual = SrmDayOrderEngine.resolveTodayStatus(
            today = dec8,
            semesterStartDate = manualSemStart,
            scheduleMode = DayOrderScheduleMode.STANDARD_MANUAL
        )
        assertTrue("Standard/Manual mode should stay active past Dec 7", dec8Manual.dayOrder != null)
    }

    @Test
    fun guestDashboardWidgetUsesNeutralSrmStudentCopy() {
        val guest = SampleDataProvider.createGuestSnapshot()
        val model = WidgetContentBuilder.buildDashboardWidget(
            snapshot = guest,
            menu = emptyList(),
            today = LocalDate.of(2026, 12, 6),
            nowTime = LocalTime.of(10, 0)
        )
        assertEquals("SLATE • SRM STUDENT", model.studentFirstName)
        assertEquals("--%", model.overallPctStr)
        assertTrue(model.bannerTitle.contains("Connect SRM Academia") || model.syncLabel == "Not Signed In")
        assertFalse(model.studentFirstName.contains("Aarav", ignoreCase = true))
    }

    @Test
    fun messWidgetMidnightWrapAndTasksMoneyWidgetsComputeCleanly() {
        val messNight = WidgetContentBuilder.buildMessWidget(
            menu = emptyList(),
            nowTime = LocalTime.of(23, 15),
            today = LocalDate.of(2026, 12, 6)
        )
        assertEquals("MESS MENU • TOMORROW", messNight.headerLabel)
        assertEquals("NEXT", messNight.badgeShort)

        val today = LocalDate.of(2026, 12, 6)
        val tasks = listOf(
            TaskItem(id = "t1", listId = "l1", title = "Starred Urgent", isStarred = true, isCompleted = false),
            TaskItem(id = "t2", listId = "l1", title = "Done Item", isCompleted = true)
        )
        val tasksModel = WidgetContentBuilder.buildTasksWidget(
            tasks = tasks,
            today = today,
            nowEpochMs = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            zoneId = ZoneId.systemDefault()
        )
        assertEquals(1, tasksModel.totalPendingCount)
        assertEquals(1, tasksModel.rows.size)
        assertEquals("Starred Urgent", tasksModel.rows.first().title)

        val moneyModel = WidgetContentBuilder.buildMoneyWidget(
            wallets = WalletBalances(upiBalance = 1500.0, cashBalance = 500.0),
            splits = listOf(
                SplitItem(
                    id = "s1",
                    friendName = "Riya",
                    description = "Dinner",
                    amount = 250.0,
                    direction = SplitDirection.OWED_TO_ME,
                    isSettled = false,
                    createdAt = 100L
                )
            )
        )
        assertTrue(moneyModel.totalFormatted.contains("2,000"))
        assertTrue(moneyModel.topCollectFriend.contains("Riya"))
    }

    @Test
    fun widgetDashboardHasOneTapRefreshIntentWiredInLayoutAndManifest() {
        val root = projectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val layout = File(root, "app/src/main/res/layout/widget_portal_dashboard.xml").readText()
        val updater = File(root, "app/src/main/java/com/srm/academia/widgets/SlateAppWidgets.kt").readText()

        assertTrue(
            manifest.contains("\${applicationId}.action.WIDGET_REFRESH_PORTAL") ||
                manifest.contains(SlateWidgetUpdater.ACTION_WIDGET_REFRESH_PORTAL)
        )
        assertTrue(SlateWidgetUpdater.ACTION_WIDGET_REFRESH_PORTAL.startsWith("com.suvith.slate."))
        assertTrue(layout.contains("widget_dash_refresh_btn"))
        assertTrue(updater.contains("ACTION_WIDGET_REFRESH_PORTAL"))
    }
}
