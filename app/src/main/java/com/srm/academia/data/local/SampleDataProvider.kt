/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.local

import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.domain.SrmDayOrderEngine
import java.time.LocalDate

/**
 * Clean neutral SRM Guest state shown on fresh install or after Sign Out & Wipe Portal Data.
 * Contains zero hardcoded personal names, register numbers, NetIDs, or dummy marks/attendance.
 */
object SampleDataProvider {

    const val GUEST_NAME = "SRM Student"
    const val GUEST_REGISTER = "Not Signed In"
    const val GUEST_DEPARTMENT = "B.Tech • SRMIST KTR"

    fun createGuestSnapshot(): AcademiaSnapshot {
        val profile = StudentProfile(
            name = GUEST_NAME,
            registerNumber = GUEST_REGISTER,
            program = "B.Tech",
            department = "SRMIST KTR",
            semester = "SRMIST Kattankulathur",
            batch = "",
            email = ""
        )

        val today = LocalDate.now()
        val calendarDays = SrmDayOrderEngine.buildMonthCalendar(today = today)
        val todayStatus = SrmDayOrderEngine.resolveTodayStatus(today = today)

        val timeline = SemesterTimeline(
            semesterStartLabel = "Sem Start",
            lastWorkingDayLabel = "Dec 7",
            currentDayOrder = todayStatus.dayOrder ?: 0,
            totalInstructionalDays = 90,
            completedInstructionalDays = 66,
            remainingHolidays = calendarDays.count { it.isHoliday }
        )

        return AcademiaSnapshot(
            profile = profile,
            attendance = emptyList(),
            marks = emptyList(),
            timetable = emptyList(),
            calendarDays = calendarDays,
            timeline = timeline,
            lastSyncedEpochMs = 0L,
            isSampleData = true
        )
    }

    fun createSampleSnapshot(): AcademiaSnapshot = createGuestSnapshot()
}
