package com.srm.academia

import com.srm.academia.data.local.AcademiaDao
import com.srm.academia.data.local.AttendanceEntity
import com.srm.academia.data.local.CalendarDayEntity
import com.srm.academia.data.local.MarksEntity
import com.srm.academia.data.local.SampleDataProvider
import com.srm.academia.data.local.StudentEntity
import com.srm.academia.data.local.TimetableSlotEntity
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.TimetableSlot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartialSyncPreservationTest {

    private class FakeAcademiaDao : AcademiaDao {
        private val profileFlow = MutableStateFlow<StudentEntity?>(null)
        private val attendanceFlow = MutableStateFlow<List<AttendanceEntity>>(emptyList())
        private val marksFlow = MutableStateFlow<List<MarksEntity>>(emptyList())
        private val timetableFlow = MutableStateFlow<List<TimetableSlotEntity>>(emptyList())
        private val calendarFlow = MutableStateFlow<List<CalendarDayEntity>>(emptyList())

        override fun observeProfile(): Flow<StudentEntity?> = profileFlow
        override fun observeAttendance(): Flow<List<AttendanceEntity>> = attendanceFlow
        override fun observeMarks(): Flow<List<MarksEntity>> = marksFlow
        override fun observeTimetable(): Flow<List<TimetableSlotEntity>> = timetableFlow
        override fun observeCalendarDays(): Flow<List<CalendarDayEntity>> = calendarFlow

        override suspend fun getProfileOnce(): StudentEntity? = profileFlow.value
        override suspend fun profileCount(): Int = if (profileFlow.value != null) 1 else 0

        override suspend fun insertProfile(profile: StudentEntity) {
            profileFlow.value = profile
        }

        override suspend fun insertAttendance(items: List<AttendanceEntity>) {
            attendanceFlow.value = items
        }

        override suspend fun insertMarks(items: List<MarksEntity>) {
            marksFlow.value = items
        }

        override suspend fun insertTimetable(items: List<TimetableSlotEntity>) {
            timetableFlow.value = items
        }

        override suspend fun insertCalendarDays(items: List<CalendarDayEntity>) {
            calendarFlow.value = items
        }

        override suspend fun clearProfile() {
            profileFlow.value = null
        }

        override suspend fun clearAttendance() {
            attendanceFlow.value = emptyList()
        }

        override suspend fun clearMarks() {
            marksFlow.value = emptyList()
        }

        override suspend fun clearTimetable() {
            timetableFlow.value = emptyList()
        }

        override suspend fun clearCalendarDays() {
            calendarFlow.value = emptyList()
        }
    }

    @Test
    fun marksOnlySyncPreservesCachedAttendanceAndExplicitWipeClearsAll() = runBlocking {
        val dao = FakeAcademiaDao()
        val initialSnapshot = AcademiaSnapshot(
            profile = StudentProfile(
                name = "Suvith Sajeev Nair",
                registerNumber = "RA2611003010001",
                program = "B.Tech",
                department = "C.Tech",
                semester = "Semester 1",
                batch = "Batch 1",
                email = "sn1234@srmist.edu.in"
            ),
            attendance = listOf(
                SubjectAttendance(
                    courseCode = "26CSE1001T",
                    courseTitle = "Data Science & AI",
                    conductedHours = 24,
                    absentHours = 2,
                    credits = 3.0
                ),
                SubjectAttendance(
                    courseCode = "26MAB1001T",
                    courseTitle = "Calculus & Linear Algebra",
                    conductedHours = 30,
                    absentHours = 3,
                    credits = 4.0
                )
            ),
            marks = listOf(
                SubjectMarks(
                    courseCode = "26CSE1001T",
                    courseTitle = "Data Science & AI",
                    credits = 3.0,
                    components = listOf(MarkComponent("CLA-1", 11.2, 20.0))
                )
            ),
            timetable = listOf(
                TimetableSlot(
                    id = "1_1",
                    dayOrder = 1,
                    hourOrder = 1,
                    timeSlot = "08:00 - 08:50",
                    courseCode = "26CSE1001T",
                    courseTitle = "Data Science & AI",
                    room = "TP401",
                    slotCode = "A",
                    status = ClassStatus.UPCOMING
                )
            ),
            calendarDays = listOf(
                CalendarDayOrder(
                    dayOfMonth = 17,
                    monthLabel = "Dec 2026",
                    dayOrder = 2,
                    isHoliday = false,
                    isWeekend = false,
                    isToday = true,
                    note = "",
                    year = 2026,
                    month = 12
                )
            ),
            timeline = SemesterTimeline(
                semesterStartLabel = "Aug 1",
                lastWorkingDayLabel = "Dec 7",
                currentDayOrder = 2,
                totalInstructionalDays = 90,
                completedInstructionalDays = 70,
                remainingHolidays = 2
            ),
            lastSyncedEpochMs = 1_765_000_000_000L,
            isSampleData = false
        )

        dao.replaceSnapshot(initialSnapshot)

        // Simulate a partial portal sync where marks returned updated data but attendance/timetable/profile HTML failed/empty
        val marksOnlySync = AcademiaSnapshot(
            profile = StudentProfile(
                name = SampleDataProvider.GUEST_NAME,
                registerNumber = "sn1234",
                program = "B.Tech",
                department = "SRMIST",
                semester = "Current Semester",
                batch = "Batch 1"
            ),
            attendance = emptyList(),
            marks = listOf(
                SubjectMarks(
                    courseCode = "26CSE1001T",
                    courseTitle = "Data Science & AI",
                    credits = 3.0,
                    components = listOf(
                        MarkComponent("CLA-1", 11.2, 20.0),
                        MarkComponent("CLA-2", 16.0, 20.0)
                    )
                )
            ),
            timetable = emptyList(),
            calendarDays = emptyList(),
            timeline = SemesterTimeline("", "", 0, 0, 0, 0),
            lastSyncedEpochMs = 1_765_000_600_000L,
            isSampleData = false
        )

        dao.replaceSnapshot(marksOnlySync)

        val preserved = dao.observeSnapshot().first()
        assertNotNull(preserved)
        preserved!!
        assertFalse(preserved.isSampleData)
        assertEquals("Suvith Sajeev Nair", preserved.profile.name)
        assertEquals("RA2611003010001", preserved.profile.registerNumber)
        assertEquals(2, preserved.attendance.size)
        assertEquals("26CSE1001T", preserved.attendance[0].courseCode)
        assertEquals(1, preserved.marks.size)
        assertEquals(2, preserved.marks[0].components.size)
        assertEquals(1, preserved.timetable.size)
        assertEquals(1, preserved.calendarDays.size)
        assertEquals(1_765_000_600_000L, preserved.lastSyncedEpochMs)

        // Explicit Sign Out / Wipe clears all portal sections back to guest snapshot
        dao.wipeAndReplaceSnapshot(SampleDataProvider.createGuestSnapshot())
        val wiped = dao.observeSnapshot().first()
        assertNotNull(wiped)
        wiped!!
        assertTrue(wiped.isSampleData)
        assertEquals(SampleDataProvider.GUEST_NAME, wiped.profile.name)
        assertEquals(SampleDataProvider.GUEST_REGISTER, wiped.profile.registerNumber)
        assertTrue(wiped.attendance.isEmpty())
        assertTrue(wiped.marks.isEmpty())
        assertTrue(wiped.timetable.isEmpty())
    }
}
