/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.domain

import com.srm.academia.data.model.AcademiaSnapshot
import java.util.Locale

data class CourseAttendanceDelta(
    val courseCode: String,
    val courseTitle: String,
    val conductedDelta: Int,
    val presentDelta: Int,
    val absentDelta: Int,
    val updatedPct: Double
) {
    fun formatSummaryLine(): String {
        val parts = mutableListOf<String>()
        if (presentDelta > 0) parts += "+$presentDelta Present"
        else if (presentDelta < 0) parts += "$presentDelta Present"
        if (absentDelta > 0) parts += "+$absentDelta Absent"
        else if (absentDelta < 0) parts += "$absentDelta Absent"
        if (parts.isEmpty() && conductedDelta != 0) {
            parts += if (conductedDelta > 0) "+$conductedDelta Held" else "$conductedDelta Held"
        }
        val pctLabel = String.format(Locale.US, "%.1f%%", updatedPct)
        return "$courseTitle: ${parts.joinToString(", ")} ($pctLabel)"
    }
}

data class AttendanceDiffSummary(
    val deltas: List<CourseAttendanceDelta>,
    val overallPct: Double,
    val title: String,
    val body: String
)

/**
 * Pure-Kotlin diff & gating policies for Academia Attendance Update alerts and
 * new SRM ID login verification alerts.
 */
object AttendanceDiffEngine {

    fun diffSnapshots(previous: AcademiaSnapshot?, current: AcademiaSnapshot): AttendanceDiffSummary? {
        if (previous == null || previous.isSampleData || current.isSampleData) return null
        if (previous.attendance.isEmpty() || current.attendance.isEmpty()) return null

        val prevReg = previous.profile.registerNumber.trim()
        val currReg = current.profile.registerNumber.trim()
        if (prevReg.isNotBlank() && currReg.isNotBlank() && !prevReg.equals(currReg, ignoreCase = true)) {
            return null
        }

        val prevByCode = previous.attendance.associateBy { it.courseCode.trim().uppercase(Locale.US) }
        val deltas = mutableListOf<CourseAttendanceDelta>()

        for (curr in current.attendance) {
            val codeKey = curr.courseCode.trim().uppercase(Locale.US)
            if (codeKey.isBlank()) continue
            val prev = prevByCode[codeKey] ?: continue

            val conductedDelta = curr.conductedHours - prev.conductedHours
            val absentDelta = curr.absentHours - prev.absentHours
            if (conductedDelta == 0 && absentDelta == 0) continue

            val presentDelta = curr.presentHours - prev.presentHours
            val updatedPct = SrmCalculators.attendancePercentage(curr.presentHours, curr.conductedHours)
            deltas += CourseAttendanceDelta(
                courseCode = curr.courseCode,
                courseTitle = curr.courseTitle.ifBlank { curr.courseCode },
                conductedDelta = conductedDelta,
                presentDelta = presentDelta,
                absentDelta = absentDelta,
                updatedPct = updatedPct
            )
        }

        if (deltas.isEmpty()) return null

        val overallPct = SrmCalculators.overallAttendancePercentage(current.attendance)
        val overallLabel = String.format(Locale.US, "%.1f%%", overallPct)
        val title = if (deltas.size == 1) {
            "Attendance Updated"
        } else {
            "Attendance Updated (${deltas.size} courses)"
        }
        val lines = deltas.map { it.formatSummaryLine() } + "Overall Attendance: $overallLabel"
        return AttendanceDiffSummary(
            deltas = deltas,
            overallPct = overallPct,
            title = title,
            body = lines.joinToString("\n")
        )
    }
}

object LoginVerificationPolicy {
    fun shouldScheduleLoginVerification(
        isSampleData: Boolean,
        registerNumber: String,
        lastWelcomedRegisterId: String
    ): Boolean {
        if (isSampleData) return false
        val normalizedNew = registerNumber.trim()
        if (normalizedNew.isBlank()) return false
        val normalizedLast = lastWelcomedRegisterId.trim()
        if (normalizedLast.isBlank()) return true
        return !normalizedNew.equals(normalizedLast, ignoreCase = true)
    }
}
