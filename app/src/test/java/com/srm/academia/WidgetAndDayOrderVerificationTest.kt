package com.srm.academia

import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.SubtaskItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TasksEngine
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.data.model.WalletBalances
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.domain.SrmMessMenuProvider
import com.srm.academia.widgets.WidgetContentBuilder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAndDayOrderVerificationTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun dayOrderEngine_respectsDec4Dec5Dec6Dec7Dec8Anchors() {
        val dec4 = SrmDayOrderEngine.resolveTodayStatus(LocalDate.of(2026, 12, 4))
        assertEquals(2, dec4.dayOrder)
        assertFalse(dec4.isPostTermEnded)

        val dec5 = SrmDayOrderEngine.resolveTodayStatus(LocalDate.of(2026, 12, 5))
        assertNull(dec5.dayOrder)
        assertTrue(dec5.headlineLabel.contains("Weekend"))

        val dec6 = SrmDayOrderEngine.resolveTodayStatus(LocalDate.of(2026, 12, 6))
        assertNull(dec6.dayOrder)

        val dec7 = SrmDayOrderEngine.resolveTodayStatus(LocalDate.of(2026, 12, 7))
        assertEquals(3, dec7.dayOrder)
        assertTrue(dec7.isLastWorkingDay)

        val dec8 = SrmDayOrderEngine.resolveTodayStatus(LocalDate.of(2026, 12, 8))
        assertNull(dec8.dayOrder)
        assertTrue(dec8.isPostTermEnded)
        assertTrue(dec8.headlineLabel.contains("Classes Ended"))
    }

    @Test
    fun messWidget_stacksAllFourMealsAndHighlightsActiveWindow() {
        val menu = SrmMessMenuProvider.defaultWeeklyMenu()
        val monday = LocalDate.of(2026, 12, 7)

        val lunchLive = WidgetContentBuilder.buildMessWidget(menu, nowTime = LocalTime.of(12, 30), today = monday)
        assertEquals("LIVE", lunchLive.badgeShort)
        assertEquals(4, lunchLive.rows.size)
        assertEquals(1, lunchLive.activeIndex)
        assertTrue(lunchLive.rows[1].isHighlighted)
        assertTrue(lunchLive.rows[1].dishesSummary.contains("Steamed Rice"))

        val lateNight = WidgetContentBuilder.buildMessWidget(menu, nowTime = LocalTime.of(22, 15), today = monday)
        assertEquals("NEXT", lateNight.badgeShort)
        assertEquals(0, lateNight.activeIndex)
        assertTrue(lateNight.headerLabel.contains("TOMORROW"))
    }

    @Test
    fun dayOrderAndDashboardWidgets_renderOutlookPillsMetricsAndNextClass() {
        val snapshot = AcademiaSnapshot(
            profile = StudentProfile(
                name = "SUVITH R",
                registerNumber = "RA2611003010123",
                program = "B.Tech",
                department = "CSE",
                semester = "1",
                batch = "1"
            ),
            attendance = listOf(
                SubjectAttendance("26CSE1001T", "Structured Programming", conductedHours = 40, absentHours = 4),
                SubjectAttendance("26EEE1001T", "Basic EEE", conductedHours = 40, absentHours = 6)
            ),
            marks = listOf(
                SubjectMarks(
                    courseCode = "26CSE1001T",
                    courseTitle = "Structured Programming",
                    components = listOf(MarkComponent("CA-1", 18.0, 20.0))
                )
            ),
            timetable = listOf(
                TimetableSlot(
                    id = "s1",
                    dayOrder = 2,
                    hourOrder = 1,
                    timeSlot = "08:00 AM - 08:50 AM",
                    courseCode = "26CSE1001T",
                    courseTitle = "Structured Programming",
                    room = "TP 404",
                    slotCode = "A"
                )
            ),
            calendarDays = emptyList(),
            timeline = SemesterTimeline("Aug 2026", "Dec 7", currentDayOrder = 2, 70, 68, 2),
            lastSyncedEpochMs = 1_700_000_000_000L,
            isSampleData = false
        )

        val sundayDec6 = LocalDate.of(2026, 12, 6)
        val sunDo = WidgetContentBuilder.buildDayOrderWidget(
            snapshot = snapshot,
            today = sundayDec6,
            nowTime = LocalTime.of(12, 0),
            zoneId = zone
        )
        assertEquals("6", sunDo.dayNumberWatermark)
        assertEquals("No classes today", sunDo.headline)
        assertTrue(sunDo.nextAccentLine.contains("Day"))
        assertEquals(3, sunDo.outlookPills.size)
        assertEquals("DO3", sunDo.outlookPills[0].valueLabel)

        val fridayDec4 = LocalDate.of(2026, 12, 4)
        val dashWidget = WidgetContentBuilder.buildDashboardWidget(
            snapshot = snapshot,
            menu = SrmMessMenuProvider.defaultWeeklyMenu(),
            today = fridayDec4,
            nowTime = LocalTime.of(7, 30),
            nowEpochMs = 1_700_000_060_000L,
            zoneId = zone
        )
        assertEquals("SLATE • SUVITH", dashWidget.studentFirstName)
        assertEquals("Just synced", dashWidget.syncLabel)
        assertEquals("87.5%", dashWidget.overallPctStr)
        assertEquals("2", dashWidget.subjectCountStr)
        assertEquals("0", dashWidget.below75CountStr)
        assertFalse(dashWidget.hasBelow75)
        assertTrue(dashWidget.scheduleLine1.contains("Structured Programming"))
    }

    @Test
    fun tasksAndMoneyWidgets_formatBalancesSplitsAndSubtaskProgress() {
        val today = LocalDate.of(2026, 12, 6)
        val tasks = listOf(
            TaskItem(
                id = "t1",
                listId = "l1",
                title = "EEE Lab Record",
                isStarred = true,
                dueDateMillis = TasksEngine.dateStartMillis(today, zone),
                subtasks = listOf(
                    SubtaskItem("s1", "Graph", isCompleted = true),
                    SubtaskItem("s2", "Conclusion", isCompleted = false)
                )
            )
        )
        val tasksWidget = WidgetContentBuilder.buildTasksWidget(tasks, today = today, zoneId = zone)
        assertEquals(1, tasksWidget.totalPendingCount)
        assertEquals(1, tasksWidget.rows.size)
        assertEquals("EEE Lab Record", tasksWidget.rows.first().title)
        assertEquals("1/2 • Today", tasksWidget.rows.first().metaLabel)

        val wallets = WalletBalances(upiBalance = 2400.0, cashBalance = 600.0)
        val splits = listOf(
            SplitItem("sp1", "Karan", "Dinner", 350.0, SplitDirection.OWED_TO_ME, isSettled = false, createdAt = 1L),
            SplitItem("sp2", "Dev", "Cab", 120.0, SplitDirection.I_OWE, isSettled = false, createdAt = 2L)
        )
        val moneyWidget = WidgetContentBuilder.buildMoneyWidget(wallets, splits)
        assertEquals("₹3,000", moneyWidget.totalFormatted)
        assertEquals("₹2,400", moneyWidget.upiFormatted)
        assertEquals("₹600", moneyWidget.cashFormatted)
        assertEquals("+₹350", moneyWidget.collectFormatted)
        assertEquals("-₹120", moneyWidget.payFormatted)
        assertEquals("Karan +₹350", moneyWidget.topCollectFriend)
        assertEquals("Dev -₹120", moneyWidget.topPayFriend)
    }
}
