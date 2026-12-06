package com.srm.academia

import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.domain.AttendanceDiffEngine
import com.srm.academia.domain.LoginVerificationPolicy
import com.srm.academia.domain.SrmDayOrderEngine
import com.srm.academia.notifications.ClassNotificationScheduler
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlateAcademiaNotificationsTest {

    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")

    private fun sampleSnapshot(
        reg: String = "RA2611003010123",
        isSample: Boolean = false,
        attendance: List<SubjectAttendance>
    ) = AcademiaSnapshot(
        profile = StudentProfile(
            name = "Test Student",
            registerNumber = reg,
            program = "B.Tech",
            department = "CSE",
            semester = "Sem 1",
            batch = "B1",
            email = "test@srmist.edu.in"
        ),
        attendance = attendance,
        marks = emptyList(),
        timetable = emptyList(),
        calendarDays = emptyList(),
        timeline = SemesterTimeline("Sem Start", "Dec 7", 1, 90, 60, 0),
        lastSyncedEpochMs = 1_765_000_000_000L,
        isSampleData = isSample
    )

    @Test
    fun mergeDaySlotsToBlocks_mergesConsecutiveSameCourseAndPreservesFaculty() {
        val date = LocalDate.of(2026, 12, 4) // Friday DO2
        val slots = listOf(
            TimetableSlot(
                id = "h1",
                dayOrder = 2,
                hourOrder = 1,
                timeSlot = "08:00 - 08:50",
                courseCode = "26CSE1001T",
                courseTitle = "Data Structures",
                room = "TP 404",
                slotCode = "A",
                status = ClassStatus.UPCOMING,
                facultyName = "Dr. S. Anand"
            ),
            TimetableSlot(
                id = "h2",
                dayOrder = 2,
                hourOrder = 2,
                timeSlot = "08:50 - 09:40",
                courseCode = "26CSE1001T",
                courseTitle = "Data Structures",
                room = "TP 404",
                slotCode = "B",
                status = ClassStatus.UPCOMING,
                facultyName = "Dr. S. Anand"
            ),
            TimetableSlot(
                id = "h3",
                dayOrder = 2,
                hourOrder = 3,
                timeSlot = "09:45 - 10:35",
                courseCode = "26MAT1002T",
                courseTitle = "Calculus",
                room = "UB 302",
                slotCode = "C",
                status = ClassStatus.UPCOMING,
                facultyName = "Dr. Meena K"
            )
        )

        val merged = ClassNotificationScheduler.mergeDaySlotsToBlocks(date, 2, slots, istZone)
        assertEquals(2, merged.size)

        val labBlock = merged[0]
        assertEquals("26CSE1001T", labBlock.courseCode)
        assertEquals("A–B", labBlock.slotBadge)
        assertEquals("08:00 AM", labBlock.formattedStart)
        assertEquals("09:40 AM", labBlock.formattedEnd)
        assertEquals("Dr. S. Anand", labBlock.facultyName)

        val mathBlock = merged[1]
        assertEquals("26MAT1002T", mathBlock.courseCode)
        assertEquals("Dr. Meena K", mathBlock.facultyName)
    }

    @Test
    fun dayOrderAndHolidaySkipping_skipsWeekendHolidayAndPostDec7() {
        val weekendStatus = SrmDayOrderEngine.resolveTodayStatus(
            today = LocalDate.of(2026, 12, 6) // Sunday
        )
        assertNull(weekendStatus.dayOrder)

        val holidayStatus = SrmDayOrderEngine.resolveTodayStatus(
            today = LocalDate.of(2026, 12, 7),
            holidayDates = setOf(LocalDate.of(2026, 12, 7))
        )
        assertNull(holidayStatus.dayOrder)

        val activeStatus = SrmDayOrderEngine.resolveTodayStatus(
            today = LocalDate.of(2026, 12, 7) // Monday DO3
        )
        assertEquals(3, activeStatus.dayOrder)

        val classesEndedStatus = SrmDayOrderEngine.resolveTodayStatus(
            today = LocalDate.of(2026, 12, 8)
        )
        assertNull(classesEndedStatus.dayOrder)
    }

    @Test
    fun liveTimerWindow_activatesOnlyDuringClassAndTracksProgress() {
        val date = LocalDate.of(2026, 12, 4)
        val block = ClassNotificationScheduler.mergeDaySlotsToBlocks(
            date = date,
            dayOrder = 2,
            slots = listOf(
                TimetableSlot(
                    id = "s1",
                    dayOrder = 2,
                    hourOrder = 1,
                    timeSlot = "09:00 - 10:00",
                    courseCode = "26CSE1001T",
                    courseTitle = "OS",
                    room = "TP 404",
                    slotCode = "A",
                    status = ClassStatus.UPCOMING
                )
            ),
            zoneId = istZone
        ).single()

        assertFalse(ClassNotificationScheduler.isBlockActiveNow(block, block.startEpochMs - 1_000L))
        assertTrue(ClassNotificationScheduler.isBlockActiveNow(block, block.startEpochMs))
        assertTrue(ClassNotificationScheduler.isBlockActiveNow(block, block.startEpochMs + 30 * 60_000L))
        assertFalse(ClassNotificationScheduler.isBlockActiveNow(block, block.endEpochMs))

        assertEquals(
            50,
            ClassNotificationScheduler.computeLiveTimerProgressPercent(
                block.startEpochMs,
                block.endEpochMs,
                block.startEpochMs + (block.endEpochMs - block.startEpochMs) / 2
            )
        )
    }

    @Test
    fun attendanceDiffEngine_ignoresGuestAndUnchanged_andFormatsChanges() {
        val osOld = SubjectAttendance(
            courseCode = "26CSE2001T",
            courseTitle = "Operating Systems",
            faculty = "Dr. A",
            slot = "A",
            room = "TP 101",
            conductedHours = 20,
            absentHours = 2,
            credits = 4.0
        )
        val dbmsOld = SubjectAttendance(
            courseCode = "26CSE2002T",
            courseTitle = "DBMS",
            faculty = "Dr. B",
            slot = "B",
            room = "TP 102",
            conductedHours = 20,
            absentHours = 4,
            credits = 4.0
        )

        val guestSnap = sampleSnapshot(isSample = true, attendance = listOf(osOld))
        val realSnap1 = sampleSnapshot(isSample = false, attendance = listOf(osOld, dbmsOld))

        // Initial login from Guest Mode -> must NOT fire
        assertNull(AttendanceDiffEngine.diffSnapshots(guestSnap, realSnap1))
        assertNull(AttendanceDiffEngine.diffSnapshots(null, realSnap1))

        // Unchanged sync -> must NOT fire
        assertNull(AttendanceDiffEngine.diffSnapshots(realSnap1, realSnap1.copy()))

        // Changed attendance (+1 Present in OS, +1 Absent in DBMS) -> fires concise summary
        val osNew = osOld.copy(conductedHours = 21, absentHours = 2)
        val dbmsNew = dbmsOld.copy(conductedHours = 21, absentHours = 5)
        val realSnap2 = sampleSnapshot(isSample = false, attendance = listOf(osNew, dbmsNew))

        val diff = AttendanceDiffEngine.diffSnapshots(realSnap1, realSnap2)
        assertNotNull(diff)
        assertEquals(2, diff!!.deltas.size)
        assertTrue(diff.body.contains("Operating Systems: +1 Present"))
        assertTrue(diff.body.contains("DBMS: +1 Absent"))
        assertTrue(diff.body.contains("Overall Attendance:"))
    }

    @Test
    fun loginVerificationPolicy_triggersOnNewIdOrWipeOnly() {
        // Guest mode never triggers
        assertFalse(LoginVerificationPolicy.shouldScheduleLoginVerification(true, "RA2611003010123", ""))
        // First login triggers
        assertTrue(LoginVerificationPolicy.shouldScheduleLoginVerification(false, "RA2611003010123", ""))
        // Same ID on subsequent background/start sync does NOT re-trigger
        assertFalse(LoginVerificationPolicy.shouldScheduleLoginVerification(false, "ra2611003010123", "RA2611003010123"))
        // Different SRM ID triggers
        assertTrue(LoginVerificationPolicy.shouldScheduleLoginVerification(false, "RA2611003010999", "RA2611003010123"))
        // After Sign Out & Wipe (lastWelcomedRegisterId cleared to ""), same ID triggers again
        assertTrue(LoginVerificationPolicy.shouldScheduleLoginVerification(false, "RA2611003010123", ""))
    }
}
