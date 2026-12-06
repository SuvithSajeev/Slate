/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

@Keep
@Serializable
data class StudentProfile(
    val name: String,
    val registerNumber: String,
    val program: String,
    val department: String,
    val semester: String,
    val batch: String,
    val email: String = "",
    val gender: String = "",
    val dateOfBirth: String = "",
    val institutionName: String = "",
    val classSection: String = "",
    val facultyAdvisor: String = "",
    val phoneNumber: String = "",
    val parentName: String = "",
    val parentPhone: String = ""
)

@Keep
@Serializable
data class SubjectAttendance(
    val courseCode: String,
    val courseTitle: String,
    val category: String = "Theory",
    val faculty: String = "",
    val slot: String = "",
    val room: String = "",
    val conductedHours: Int,
    val absentHours: Int,
    val credits: Double = 3.0,
    val facultyName: String = faculty
) {
    val presentHours: Int get() = (conductedHours - absentHours).coerceAtLeast(0)
    val resolvedFaculty: String get() = facultyName.ifBlank { faculty }
}

@Keep
@Serializable
data class MarkComponent(
    val name: String,
    val scored: Double,
    val maxMarks: Double
)

@Keep
@Serializable
data class SubjectMarks(
    val courseCode: String,
    val courseTitle: String,
    val courseType: String = "Theory",
    val credits: Double = 3.0,
    val components: List<MarkComponent>,
    val facultyName: String = ""
) {
    val totalScored: Double get() = components.sumOf { it.scored }
    val totalMax: Double get() = components.sumOf { it.maxMarks }
}

@Keep
@Serializable
enum class ClassStatus {
    PRESENT,
    UPCOMING,
    HOLIDAY,
    ABSENT
}

@Keep
@Serializable
data class TimetableSlot(
    val id: String,
    val dayOrder: Int,
    val hourOrder: Int,
    val timeSlot: String,
    val courseCode: String,
    val courseTitle: String,
    val room: String,
    val slotCode: String,
    val status: ClassStatus = ClassStatus.UPCOMING,
    val facultyName: String = ""
)

@Keep
@Serializable
data class CalendarDayOrder(
    val dayOfMonth: Int,
    val monthLabel: String,
    val dayOrder: Int?, // null = holiday/weekend
    val isHoliday: Boolean = false,
    val isWeekend: Boolean = false,
    val isToday: Boolean = false,
    val note: String = "",
    val year: Int = 2026,
    val month: Int = 12
)

@Keep
@Serializable
data class SemesterTimeline(
    val semesterStartLabel: String,
    val lastWorkingDayLabel: String,
    val currentDayOrder: Int,
    val totalInstructionalDays: Int,
    val completedInstructionalDays: Int,
    val remainingHolidays: Int
)

@Keep
@Serializable
data class AcademiaSnapshot(
    val profile: StudentProfile,
    val attendance: List<SubjectAttendance>,
    val marks: List<SubjectMarks>,
    val timetable: List<TimetableSlot>,
    val calendarDays: List<CalendarDayOrder>,
    val timeline: SemesterTimeline,
    val lastSyncedEpochMs: Long = 0L,
    val isSampleData: Boolean = true
)

enum class AppTab(val label: String) {
    DASHBOARD("Dashboard"),
    ATTENDANCE("Attendance"),
    PLANNER("Planner"),
    MARKS("Marks"),
    MESS_MENU("Mess Menu")
}

@Keep
@Serializable
enum class MessMealType(val label: String, val timeWindowLabel: String, val startLabel: String) {
    BREAKFAST("Breakfast", "07:00 – 09:30", "07:00"),
    LUNCH("Lunch", "12:00 – 14:15", "12:00"),
    SNACKS("Snacks", "16:15 – 17:30", "16:15"),
    DINNER("Dinner", "19:15 – 21:30", "19:15")
}

@Keep
@Serializable
data class DayMessMenu(
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val breakfast: List<String>,
    val lunch: List<String>,
    val snacks: List<String>,
    val dinner: List<String>
)

sealed interface SyncState {
    data object Idle : SyncState
    data class Syncing(val message: String) : SyncState
    data class Success(val message: String) : SyncState
    data class Error(val message: String, val isCaptchaBlocked: Boolean = false) : SyncState
}
