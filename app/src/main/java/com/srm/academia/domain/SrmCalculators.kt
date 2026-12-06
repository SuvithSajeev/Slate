/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.domain

import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.MessMealType
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.ui.components.DayOrderScheduleMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

enum class AttendanceTier {
    SAFE,       // >= 80%
    BORDERLINE, // 75% .. 79.99%
    LOW         // < 75%
}

data class AttendanceMetrics(
    val percentage: Double,
    val tier: AttendanceTier,
    val marginClasses: Int,   // floor(P / 0.75 - T) when >= 75%
    val requiredClasses: Int  // ceil(3 * T - 4 * P) when < 75%
)

data class SrmGrade(
    val letter: String,
    val points: Int
)

data class CourseMarkSimulation(
    val remainingInternal: Double,
    val endSem: Double
)

object SrmCalculators {

    fun attendancePercentage(present: Int, total: Int): Double {
        if (total <= 0) return 0.0
        return (present.toDouble() / total.toDouble()) * 100.0
    }

    /**
     * Exact SRM attendance margin formula when >= 75%:
     * floor(Present / 0.75 - Total)
     */
    fun safeBunkMargin(present: Int, total: Int): Int {
        if (total <= 0) return 0
        val pct = attendancePercentage(present, total)
        if (pct < 75.0) return 0
        return floor(present.toDouble() / 0.75 - total.toDouble()).toInt().coerceAtLeast(0)
    }

    /**
     * Exact SRM recovery formula when < 75%:
     * ceil(3 * Total - 4 * Present)
     */
    fun classesRequiredFor75(present: Int, total: Int): Int {
        if (total <= 0) return 0
        val pct = attendancePercentage(present, total)
        if (pct >= 75.0) return 0
        return ceil(3.0 * total.toDouble() - 4.0 * present.toDouble()).toInt().coerceAtLeast(0)
    }

    fun evaluateSubject(subject: SubjectAttendance, extraSkipped: Int = 0): AttendanceMetrics {
        val simulatedTotal = subject.conductedHours + extraSkipped.coerceAtLeast(0)
        val present = subject.presentHours
        val pct = attendancePercentage(present, simulatedTotal)
        val tier = when {
            pct >= 80.0 -> AttendanceTier.SAFE
            pct >= 75.0 -> AttendanceTier.BORDERLINE
            else -> AttendanceTier.LOW
        }
        return AttendanceMetrics(
            percentage = pct,
            tier = tier,
            marginClasses = safeBunkMargin(present, simulatedTotal),
            requiredClasses = classesRequiredFor75(present, simulatedTotal)
        )
    }

    fun overallAttendancePercentage(subjects: List<SubjectAttendance>, extraSkippedPerSubject: Int = 0): Double {
        val totalConducted = subjects.sumOf { it.conductedHours + extraSkippedPerSubject.coerceAtLeast(0) }
        val totalPresent = subjects.sumOf { it.presentHours }
        return attendancePercentage(totalPresent, totalConducted)
    }

    fun marksPercentage(scored: Double, maxMarks: Double): Double {
        if (maxMarks <= 0.0) return 0.0
        return ((scored / maxMarks) * 100.0).coerceIn(0.0, 100.0)
    }

    /**
     * SRM Grade point mapping:
     * O = 10 (>= 91%), A+ = 9 (>= 81%), A = 8 (>= 71%),
     * B+ = 7 (>= 61%), B = 6 (>= 56%), C = 5 (>= 50%), F = 0 (< 50%)
     */
    fun percentageToGrade(percentage: Double): SrmGrade {
        return when {
            percentage >= 91.0 -> SrmGrade("O", 10)
            percentage >= 81.0 -> SrmGrade("A+", 9)
            percentage >= 71.0 -> SrmGrade("A", 8)
            percentage >= 61.0 -> SrmGrade("B+", 7)
            percentage >= 56.0 -> SrmGrade("B", 6)
            percentage >= 50.0 -> SrmGrade("C", 5)
            else -> SrmGrade("F", 0)
        }
    }

    /**
     * Credit-weighted SGPA = sum(Credits_i * GradePoint_i) / sum(Credits_i).
     * For courses with an End-Sem exam (totalMax < 99.5), Final % = Actual Internal + Simulated End-Sem (0..40) out of 100.
     * For 100%-internal courses (totalMax >= 99.5), Final % = Actual Scored / Max * 100.
     */
    fun isHundredPercentInternal(subject: SubjectMarks): Boolean = subject.totalMax >= 99.5

    fun remainingInternalMax(subject: SubjectMarks): Double =
        if (isHundredPercentInternal(subject)) 0.0 else (60.0 - subject.totalMax).coerceAtLeast(0.0)

    fun isInProgressInternal(subject: SubjectMarks): Boolean =
        !isHundredPercentInternal(subject) && subject.totalMax < 59.5

    fun defaultCourseSimulation(subject: SubjectMarks): CourseMarkSimulation {
        val ratio = (subject.totalScored / subject.totalMax.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
        val remMax = remainingInternalMax(subject)
        val endSemMax = if (isHundredPercentInternal(subject)) 0.0 else 40.0
        return CourseMarkSimulation(
            remainingInternal = remMax * ratio,
            endSem = endSemMax * ratio
        )
    }

    /**
     * Final % out of 100:
     * - 100% internal courses (totalMax >= 99.5): scored / totalMax * 100
     * - Courses with End-Sem: Published Internal + Simulated Remaining Internal (0..60-max) + Simulated End-Sem (0..40)
     */
    fun simulatedCoursePercentage(
        subject: SubjectMarks,
        simulation: CourseMarkSimulation? = null
    ): Double {
        if (isHundredPercentInternal(subject)) {
            return marksPercentage(subject.totalScored, subject.totalMax)
        }
        val effective = simulation ?: defaultCourseSimulation(subject)
        val rem = effective.remainingInternal.coerceIn(0.0, remainingInternalMax(subject))
        val endSem = effective.endSem.coerceIn(0.0, 40.0)
        return (subject.totalScored + rem + endSem).coerceIn(0.0, 100.0)
    }

    fun estimateSgpa(
        marks: List<SubjectMarks>,
        simulations: Map<String, CourseMarkSimulation> = emptyMap()
    ): Double {
        val totalCredits = marks.sumOf { it.credits }
        if (totalCredits <= 0.0) return 0.0
        val weightedPoints = marks.sumOf { subject ->
            val pct = simulatedCoursePercentage(subject, simulations[subject.courseCode])
            val grade = percentageToGrade(pct)
            subject.credits * grade.points.toDouble()
        }
        return weightedPoints / totalCredits
    }

    fun totalPublishedScoredAndMax(marks: List<SubjectMarks>): Pair<Double, Double> {
        val scored = marks.sumOf { it.totalScored }
        val max = marks.sumOf { it.totalMax }
        return scored to max
    }

    fun overallPublishedMarksPercentage(marks: List<SubjectMarks>): Double {
        val (totalScored, totalMax) = totalPublishedScoredAndMax(marks)
        return marksPercentage(totalScored, totalMax)
    }

    fun formatShortCourseLabel(courseCode: String): String {
        val clean = courseCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val srmMatch = Regex("""^\d{2}([A-Z]{2,5}\d{3,4})[A-Z]?$""").find(clean)
        return srmMatch?.groupValues?.get(1) ?: clean.take(7)
    }
}

data class CourseLookupEntry(
    val courseCode: String,
    val courseTitle: String,
    val slotRaw: String = "",
    val room: String = "",
    val credits: Double? = null,
    val courseType: String = "",
    val facultyName: String = ""
)

data class CourseLookupIndex(
    val byCode: Map<String, CourseLookupEntry>,
    val bySlot: Map<String, CourseLookupEntry>
) {
    val hasCourses: Boolean get() = byCode.isNotEmpty() || bySlot.isNotEmpty()
}

/**
 * Shared course-code and SRM slot-to-subject resolver used by both the HTML scraper
 * and UI layer so raw slot letters (A, F, P6-P10) or bare course codes always resolve
 * to full subject names and unassigned periods are cleanly filtered or labeled.
 */
object TimetableCourseResolver {
    private val SRM_COURSE_CODE_REGEX = Regex("""\b(\d{2}[A-Z]{2,6}\d{3,4}[A-Z]?|[A-Z]{3,6}\d{3,4}[A-Z]?)\b""", RegexOption.IGNORE_CASE)
    private val SLOT_RANGE_REGEX = Regex("""\b([A-Z]{1,2})(\d{1,2})\s*[\u2013\u2014\-]\s*([A-Z]{0,2})(\d{1,2})\b""")
    private val SINGLE_LETTER_SLOT_REGEX = Regex("""^[A-GX](\s*[/,+&]\s*[A-GX])*$""")
    private val PRACTICAL_SLOT_REGEX = Regex("""^[PL]\d{1,2}(\s*[/,+&\-]\s*[PL]?\d{1,2})*$""")
    private val HOUR_SLOT_REGEX = Regex("""^H\d{1,2}$""")
    private val PLACEHOLDER_SLOT_REGEX = Regex("""^(-+|X|N/?A|FREE(\s*PERIOD)?|LUNCH|BREAK|RECESS|HOLIDAY)$""")
    private val SUMMARY_ROW_REGEX = Regex("""^(TOTAL|GRAND\s*TOTAL|SUB\s*TOTAL|SUBTOTAL|OVERALL|AVERAGE|AVG|SUM|N/?A)$""", RegexOption.IGNORE_CASE)

    fun isSummaryCourse(code: String, title: String = ""): Boolean {
        val cleanCode = code.trim()
        val cleanTitle = title.trim()
        if (cleanCode.isBlank()) return true
        if (!cleanCode.any { it.isLetterOrDigit() }) return true
        if (SUMMARY_ROW_REGEX.matches(cleanCode)) return true
        if (cleanTitle.isNotBlank() && SUMMARY_ROW_REGEX.matches(cleanTitle)) return true
        // Reject pure numeric "codes" (e.g., S.No or summary total count)
        if (cleanCode.all { it.isDigit() }) return true
        return false
    }

    fun extractCourseCode(text: String): String? {
        if (text.isBlank()) return null
        return SRM_COURSE_CODE_REGEX.find(text.trim())?.groupValues?.get(1)?.uppercase()
    }

    fun looksLikeCourseCodeOnly(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return false
        val matched = extractCourseCode(trimmed) ?: return false
        return trimmed.replace(Regex("[^A-Za-z0-9]"), "").equals(matched, ignoreCase = true)
    }

    fun looksLikeRawSlotCode(text: String): Boolean {
        val norm = text.trim().uppercase()
            .replace('–', '-')
            .replace('—', '-')
            .replace(Regex("\\s+"), " ")
        if (norm.isBlank()) return true
        return SINGLE_LETTER_SLOT_REGEX.matches(norm) ||
            PRACTICAL_SLOT_REGEX.matches(norm) ||
            HOUR_SLOT_REGEX.matches(norm) ||
            PLACEHOLDER_SLOT_REGEX.matches(norm)
    }

    fun expandSlotTokens(rawSlot: String): List<String> {
        if (rawSlot.isBlank()) return emptyList()
        val norm = rawSlot.uppercase()
            .replace('–', '-')
            .replace('—', '-')
        val tokens = linkedSetOf<String>()

        for (match in SLOT_RANGE_REGEX.findAll(norm)) {
            val prefix1 = match.groupValues[1]
            val start = match.groupValues[2].toIntOrNull() ?: continue
            val prefix2 = match.groupValues[3]
            val end = match.groupValues[4].toIntOrNull() ?: continue
            if ((prefix2.isEmpty() || prefix2 == prefix1) && end >= start && (end - start) <= 15) {
                for (n in start..end) {
                    tokens += "$prefix1$n"
                }
            }
        }

        norm.split(Regex("""[/,+&;\s()]+"""))
            .map { it.trim() }
            .filter { token ->
                token.isNotBlank() &&
                    (token.matches(Regex("""^[A-GX]$""")) ||
                        token.matches(Regex("""^[PL]\d{1,2}$""")) ||
                        token.matches(Regex("""^[A-Z]{1,2}\d{1,2}-[A-Z]{0,2}\d{1,2}$""")))
            }
            .forEach { token ->
                if (!token.contains("-")) {
                    tokens += token
                }
            }
        return tokens.toList()
    }

    private fun isBetterTitle(candidate: String, existing: String, code: String): Boolean {
        if (candidate.isBlank()) return false
        val candIsCode = looksLikeCourseCodeOnly(candidate) || looksLikeRawSlotCode(candidate) ||
            candidate.equals(code, ignoreCase = true)
        if (candIsCode) return false
        if (existing.isBlank()) return true
        val existingIsCode = looksLikeCourseCodeOnly(existing) || looksLikeRawSlotCode(existing) ||
            existing.equals(code, ignoreCase = true)
        if (existingIsCode) return true
        return candidate.length > existing.length
    }

    fun buildCourseLookup(
        legendEntries: List<CourseLookupEntry> = emptyList(),
        attendance: List<SubjectAttendance> = emptyList(),
        marks: List<SubjectMarks> = emptyList(),
        existingSlots: List<TimetableSlot> = emptyList()
    ): CourseLookupIndex {
        val mergedByCode = linkedMapOf<String, CourseLookupEntry>()

        fun upsert(entry: CourseLookupEntry) {
            val normCode = (extractCourseCode(entry.courseCode) ?: entry.courseCode.trim()).uppercase()
            if (normCode.isBlank()) return
            val existing = mergedByCode[normCode]
            if (existing == null) {
                mergedByCode[normCode] = entry.copy(courseCode = normCode)
            } else {
                val chosenTitle = if (isBetterTitle(entry.courseTitle, existing.courseTitle, normCode)) {
                    entry.courseTitle.trim()
                } else {
                    existing.courseTitle
                }
                val chosenSlot = existing.slotRaw.ifBlank { entry.slotRaw }
                val chosenRoom = existing.room.ifBlank { entry.room }
                val chosenFaculty = existing.facultyName.ifBlank { entry.facultyName }
                mergedByCode[normCode] = CourseLookupEntry(
                    courseCode = normCode,
                    courseTitle = chosenTitle,
                    slotRaw = chosenSlot,
                    room = chosenRoom,
                    credits = existing.credits ?: entry.credits,
                    courseType = existing.courseType.ifBlank { entry.courseType },
                    facultyName = chosenFaculty
                )
            }
        }

        legendEntries.forEach(::upsert)
        attendance.forEach { att ->
            upsert(
                CourseLookupEntry(
                    courseCode = att.courseCode,
                    courseTitle = att.courseTitle,
                    slotRaw = att.slot,
                    room = att.room,
                    facultyName = att.resolvedFaculty
                )
            )
        }
        marks.forEach { m ->
            upsert(
                CourseLookupEntry(
                    courseCode = m.courseCode,
                    courseTitle = m.courseTitle,
                    facultyName = m.facultyName
                )
            )
        }
        existingSlots.forEach { slot ->
            val code = extractCourseCode(slot.courseCode) ?: extractCourseCode(slot.courseTitle)
            if (!code.isNullOrBlank() &&
                slot.courseTitle.isNotBlank() &&
                !looksLikeCourseCodeOnly(slot.courseTitle) &&
                !looksLikeRawSlotCode(slot.courseTitle) &&
                !slot.courseTitle.equals("Free Period", ignoreCase = true)
            ) {
                upsert(
                    CourseLookupEntry(
                        courseCode = code,
                        courseTitle = slot.courseTitle,
                        slotRaw = if (HOUR_SLOT_REGEX.matches(slot.slotCode.uppercase())) "" else slot.slotCode,
                        room = if (slot.room == "SRM Campus") "" else slot.room
                    )
                )
            }
        }

        val bySlot = linkedMapOf<String, CourseLookupEntry>()
        mergedByCode.values.forEach { entry ->
            expandSlotTokens(entry.slotRaw).forEach { token ->
                val current = bySlot[token]
                if (current == null || isBetterTitle(entry.courseTitle, current.courseTitle, entry.courseCode)) {
                    bySlot[token] = entry
                }
            }
        }
        // Also index legend rows that carried a slot without a formal course code
        legendEntries.forEach { entry ->
            if (entry.courseCode.isBlank() && entry.courseTitle.isNotBlank() && entry.slotRaw.isNotBlank()) {
                expandSlotTokens(entry.slotRaw).forEach { token ->
                    bySlot.putIfAbsent(token, entry)
                }
            }
        }

        return CourseLookupIndex(byCode = mergedByCode, bySlot = bySlot)
    }

    fun resolveEntryForCell(cellText: String, index: CourseLookupIndex): CourseLookupEntry? {
        val code = extractCourseCode(cellText)
        if (!code.isNullOrBlank()) {
            index.byCode[code]?.let { return it }
        }
        val slotTokens = expandSlotTokens(cellText)
        for (token in slotTokens) {
            index.bySlot[token]?.let { return it }
        }
        return null
    }

    /**
     * Enriches already-cached or newly parsed timetable slots with full subject names and hides
     * unassigned afternoon/lab slot placeholders (e.g. P6-P10) when course data is present.
     */
    fun resolveSlotsForDisplay(
        timetable: List<TimetableSlot>,
        attendance: List<SubjectAttendance>,
        marks: List<SubjectMarks>
    ): List<TimetableSlot> {
        if (timetable.isEmpty()) return emptyList()
        val index = buildCourseLookup(
            attendance = attendance,
            marks = marks,
            existingSlots = timetable
        )
        return timetable.mapNotNull { slot ->
            val candidateText = listOf(slot.courseCode, slot.courseTitle, slot.slotCode)
                .filter { it.isNotBlank() && !HOUR_SLOT_REGEX.matches(it.trim().uppercase()) }
                .joinToString(" ")
            val matched = resolveEntryForCell(candidateText, index)

            if (matched != null) {
                val resolvedTitle = matched.courseTitle
                    .takeIf { it.isNotBlank() && !looksLikeCourseCodeOnly(it) && !looksLikeRawSlotCode(it) }
                    ?: slot.courseTitle.takeIf { !looksLikeRawSlotCode(it) }
                    ?: matched.courseCode
                val resolvedCode = matched.courseCode.ifBlank {
                    extractCourseCode(candidateText) ?: ""
                }
                val resolvedRoom = if (slot.room.isBlank() || slot.room == "SRM Campus") {
                    matched.room.ifBlank { "SRM Campus" }
                } else {
                    slot.room
                }
                val resolvedFaculty = slot.facultyName.ifBlank { matched.facultyName }
                slot.copy(
                    courseCode = resolvedCode,
                    courseTitle = resolvedTitle,
                    room = resolvedRoom,
                    facultyName = resolvedFaculty
                )
            } else {
                val rawTitle = slot.courseTitle.trim()
                val rawCode = slot.courseCode.trim()
                if (looksLikeRawSlotCode(rawTitle) || rawTitle.isBlank()) {
                    if (index.hasCourses) {
                        // Hide unassigned afternoon/empty slots (e.g., P6-P10)
                        null
                    } else {
                        slot.copy(courseCode = "", courseTitle = "Free Period")
                    }
                } else if (looksLikeCourseCodeOnly(rawTitle)) {
                    val codeOnly = extractCourseCode(rawTitle) ?: rawCode.ifBlank { rawTitle }
                    slot.copy(courseCode = codeOnly, courseTitle = rawTitle)
                } else {
                    slot
                }
            }
        }
    }
}

data class TodayDayOrderStatus(
    val dayOrder: Int?,
    val headlineLabel: String,
    val subtitleLabel: String,
    val isLastWorkingDay: Boolean = false,
    val isPostTermEnded: Boolean = false
)

/**
 * Exact SRMIST 1st-year Day Order calculation engine anchored to:
 * - Friday, December 4, 2026 = Day Order 2
 * - Saturday, December 5 & Sunday, December 6, 2026 = null (Weekend)
 * - Monday, December 7, 2026 = Day Order 3 ("Last Working Day (1st Year)")
 * - Tuesday, December 8, 2026 onward = null (Classes Ended) until a new Semester Start Date is set.
 */
object SrmDayOrderEngine {
    val ANCHOR_DATE: LocalDate = LocalDate.of(2026, 12, 4) // Friday = Day Order 2
    const val ANCHOR_DAY_ORDER: Int = 2
    val FIRST_YEAR_CUTOFF_DATE: LocalDate = LocalDate.of(2026, 12, 7) // Monday = Day Order 3

    fun parseIsoDateOrNull(raw: String?): LocalDate? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        return runCatching { LocalDate.parse(trimmed) }.getOrNull()
    }

    fun isWeekend(date: LocalDate): Boolean =
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    /**
     * Computes the Day Order (1..5) for [date], or null if weekend, holiday, or outside active term.
     */
    fun computeDayOrderForDate(
        date: LocalDate,
        semesterStartDate: LocalDate? = null,
        holidayDates: Set<LocalDate> = emptySet(),
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4
    ): Int? {
        if (isWeekend(date) || date in holidayDates) return null

        // If a new Semester Start Date (>= Dec 8, 2026) is configured in Settings:
        if (semesterStartDate != null) {
            if (scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 &&
                date.isAfter(FIRST_YEAR_CUTOFF_DATE) &&
                date.isBefore(semesterStartDate)
            ) {
                return null
            }
            if (!date.isBefore(semesterStartDate)) {
                return stepDayOrderBetween(
                    anchorDate = semesterStartDate,
                    anchorDo = 1,
                    targetDate = date,
                    holidayDates = holidayDates
                )
            }
        }

        // 1st-Year Fall 2026 term ends after Monday, Dec 7, 2026
        if (scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 && date.isAfter(FIRST_YEAR_CUTOFF_DATE)) {
            return null
        }

        return stepDayOrderBetween(
            anchorDate = ANCHOR_DATE,
            anchorDo = ANCHOR_DAY_ORDER,
            targetDate = date,
            holidayDates = holidayDates
        )
    }

    private fun stepDayOrderBetween(
        anchorDate: LocalDate,
        anchorDo: Int,
        targetDate: LocalDate,
        holidayDates: Set<LocalDate>
    ): Int {
        if (targetDate == anchorDate) return anchorDo
        var cursor = anchorDate
        var currentDo = anchorDo
        if (targetDate.isAfter(anchorDate)) {
            while (cursor.isBefore(targetDate)) {
                cursor = cursor.plusDays(1)
                if (!isWeekend(cursor) && cursor !in holidayDates) {
                    currentDo = if (currentDo == 5) 1 else currentDo + 1
                }
            }
        } else {
            while (cursor.isAfter(targetDate)) {
                if (!isWeekend(cursor) && cursor !in holidayDates) {
                    currentDo = if (currentDo == 1) 5 else currentDo - 1
                }
                cursor = cursor.minusDays(1)
            }
        }
        return currentDo
    }

    fun resolveTodayStatus(
        today: LocalDate = LocalDate.now(),
        semesterStartDate: LocalDate? = null,
        holidayDates: Set<LocalDate> = emptySet(),
        livePortalDayOrder: Int? = null,
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4
    ): TodayDayOrderStatus {
        val weekend = isWeekend(today)
        val holiday = today in holidayDates
        val afterCutoffWithoutNewSem = scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 &&
            today.isAfter(FIRST_YEAR_CUTOFF_DATE) &&
            (semesterStartDate == null || today.isBefore(semesterStartDate))

        if (weekend) {
            return TodayDayOrderStatus(
                dayOrder = null,
                headlineLabel = "No Day Order • Weekend",
                subtitleLabel = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
            )
        }
        if (holiday) {
            return TodayDayOrderStatus(
                dayOrder = null,
                headlineLabel = "No Day Order • Holiday",
                subtitleLabel = "University Holiday"
            )
        }
        if (afterCutoffWithoutNewSem) {
            return TodayDayOrderStatus(
                dayOrder = null,
                headlineLabel = "Classes Ended • Exam Period",
                subtitleLabel = "Classes Ended (Dec 7) • Study / Exam Period",
                isPostTermEnded = true
            )
        }

        val computed = computeDayOrderForDate(today, semesterStartDate, holidayDates, scheduleMode)
        // Cross-check live portal Day Order ONLY on valid instructional weekdays
        val verifiedDo = if (computed != null && livePortalDayOrder != null && livePortalDayOrder in 1..5) {
            livePortalDayOrder
        } else {
            computed
        }

        if (scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 && today == FIRST_YEAR_CUTOFF_DATE) {
            return TodayDayOrderStatus(
                dayOrder = verifiedDo ?: 3,
                headlineLabel = "Last Working Day (1st Year)",
                subtitleLabel = "Day Order ${verifiedDo ?: 3} • Last Working Day (1st Year)",
                isLastWorkingDay = true
            )
        }

        return TodayDayOrderStatus(
            dayOrder = verifiedDo,
            headlineLabel = verifiedDo?.let { "Day Order $it" } ?: "No Day Order",
            subtitleLabel = verifiedDo?.let { "Active Day Order $it" } ?: "No classes scheduled"
        )
    }

    fun buildMonthCalendar(
        targetMonth: YearMonth = YearMonth.from(LocalDate.now()),
        today: LocalDate = LocalDate.now(),
        semesterStartDate: LocalDate? = null,
        existingDays: List<CalendarDayOrder> = emptyList(),
        livePortalTodayDo: Int? = null,
        scheduleMode: DayOrderScheduleMode = DayOrderScheduleMode.FIRST_YEAR_DEC4
    ): List<CalendarDayOrder> {
        val holidayDates = existingDays
            .filter { it.isHoliday }
            .mapNotNull { runCatching { LocalDate.of(it.year, it.month, it.dayOfMonth) }.getOrNull() }
            .toMutableSet()
        // Default 1st-year December has no holidays before Dec 7 unless explicitly marked; ignore Dec 25 holiday bloat after term ends if unneeded or keep Christmas
        if (targetMonth.year == 2026 && targetMonth.monthValue == 12) {
            holidayDates.remove(LocalDate.of(2026, 12, 4))
            holidayDates.remove(LocalDate.of(2026, 12, 7))
        }

        val monthShort = targetMonth.month.getDisplayName(TextStyle.SHORT, Locale.US)
        val todayStatus = resolveTodayStatus(today, semesterStartDate, holidayDates, livePortalTodayDo, scheduleMode)

        return (1..targetMonth.lengthOfMonth()).map { day ->
            val date = targetMonth.atDay(day)
            val weekend = isWeekend(date)
            val isHoliday = !weekend && date in holidayDates
            val isAfterCutoff = scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 &&
                date.isAfter(FIRST_YEAR_CUTOFF_DATE) &&
                (semesterStartDate == null || date.isBefore(semesterStartDate))

            val computedDo = if (date == today && !weekend && !isHoliday && !isAfterCutoff && todayStatus.dayOrder != null) {
                todayStatus.dayOrder
            } else {
                computeDayOrderForDate(date, semesterStartDate, holidayDates, scheduleMode)
            }

            val note = when {
                weekend -> "${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)} • No Day Order"
                isHoliday -> existingDays.firstOrNull { it.dayOfMonth == day && it.month == date.monthValue }
                    ?.note?.takeIf { it.isNotBlank() } ?: "University Holiday"
                scheduleMode == DayOrderScheduleMode.FIRST_YEAR_DEC4 && date == FIRST_YEAR_CUTOFF_DATE ->
                    "Last Working Day (1st Year) • Day Order ${computedDo ?: 3}"
                isAfterCutoff -> "Classes Ended (Dec 7) • Study / Exam Period"
                computedDo != null -> "Day Order $computedDo"
                else -> "No Day Order"
            }

            CalendarDayOrder(
                dayOfMonth = day,
                monthLabel = monthShort,
                dayOrder = computedDo,
                isHoliday = isHoliday,
                isWeekend = weekend,
                isToday = date == today,
                note = note,
                year = date.year,
                month = date.monthValue
            )
        }
    }
}

data class ActiveMessWindow(
    val mealType: MessMealType,
    val menuDayOfWeek: Int,
    val isLiveNow: Boolean,
    val badgeText: String,
    val isTomorrow: Boolean = false
)

/**
 * Complete Monday-Sunday SRMIST Kattankulathur Hostel Mess Menu + live meal window resolver.
 */
object SrmMessMenuProvider {

    fun resolveActiveMealWindow(
        nowTime: LocalTime = LocalTime.now(),
        todayDayOfWeek: Int = LocalDate.now().dayOfWeek.value
    ): ActiveMessWindow {
        val mins = nowTime.hour * 60 + nowTime.minute
        val tomorrowDow = if (todayDayOfWeek == 7) 1 else todayDayOfWeek + 1

        return when {
            mins in (7 * 60)..(9 * 60 + 30) -> ActiveMessWindow(
                mealType = MessMealType.BREAKFAST,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = true,
                badgeText = "Live Now • 07:00 – 09:30"
            )
            mins in (12 * 60)..(14 * 60 + 15) -> ActiveMessWindow(
                mealType = MessMealType.LUNCH,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = true,
                badgeText = "Live Now • 12:00 – 14:15"
            )
            mins in (16 * 60 + 15)..(17 * 60 + 30) -> ActiveMessWindow(
                mealType = MessMealType.SNACKS,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = true,
                badgeText = "Live Now • 16:15 – 17:30"
            )
            mins in (19 * 60 + 15)..(21 * 60 + 30) -> ActiveMessWindow(
                mealType = MessMealType.DINNER,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = true,
                badgeText = "Live Now • 19:15 – 21:30"
            )
            mins < 7 * 60 -> ActiveMessWindow(
                mealType = MessMealType.BREAKFAST,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = false,
                badgeText = "Up Next • Breakfast at 07:00"
            )
            mins < 12 * 60 -> ActiveMessWindow(
                mealType = MessMealType.LUNCH,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = false,
                badgeText = "Up Next • Lunch at 12:00"
            )
            mins < 16 * 60 + 15 -> ActiveMessWindow(
                mealType = MessMealType.SNACKS,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = false,
                badgeText = "Up Next • Snacks at 16:15"
            )
            mins < 19 * 60 + 15 -> ActiveMessWindow(
                mealType = MessMealType.DINNER,
                menuDayOfWeek = todayDayOfWeek,
                isLiveNow = false,
                badgeText = "Up Next • Dinner at 19:15"
            )
            else -> ActiveMessWindow(
                mealType = MessMealType.BREAKFAST,
                menuDayOfWeek = tomorrowDow,
                isLiveNow = false,
                badgeText = "Up Next • Tomorrow's Breakfast at 07:00",
                isTomorrow = true
            )
        }
    }

    fun dayName(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Monday"
        2 -> "Tuesday"
        3 -> "Wednesday"
        4 -> "Thursday"
        5 -> "Friday"
        6 -> "Saturday"
        else -> "Sunday"
    }

    fun defaultWeeklyMenu(): List<DayMessMenu> = listOf(
        DayMessMenu(
            dayOfWeek = 1,
            breakfast = listOf("Idli", "Medu Vada", "Sambar & Coconut Chutney", "Bread, Butter & Jam", "Tea / Coffee / Milk"),
            lunch = listOf("Steamed Rice", "Chapati", "Dal Tadka", "Aloo Gobi Masala", "Sambar", "Curd & Papad"),
            snacks = listOf("Veg Puff / Samosa", "Mint Chutney", "Masala Tea / Filter Coffee"),
            dinner = listOf("Chapati", "Veg Fried Rice", "Gobi Manchurian", "Dal Fry", "Warm Milk")
        ),
        DayMessMenu(
            dayOfWeek = 2,
            breakfast = listOf("Poori", "Aloo Bhaji", "Semolina Upma", "Chutney", "Tea / Coffee / Milk"),
            lunch = listOf("Steamed Rice", "Phulka", "Rajma Masala", "Rasam", "Bhindi Fry", "Buttermilk"),
            snacks = listOf("Onion Bajji / Pakoda", "Tomato Sauce", "Ginger Tea / Coffee"),
            dinner = listOf("Chapati", "Veg Pulao", "Paneer Butter Masala", "Mixed Dal", "Banana")
        ),
        DayMessMenu(
            dayOfWeek = 3,
            breakfast = listOf("Masala Dosa", "Sambar & Tomato Chutney", "Boiled Egg / Sprouts", "Tea / Coffee / Milk"),
            lunch = listOf("Steamed Rice", "Chapati", "Chicken Curry / Paneer Kadai", "Moong Dal", "Rasam", "Curd"),
            snacks = listOf("Sweet Corn / Chana Sundal", "Biscuits", "Tea / Coffee"),
            dinner = listOf("Chapati", "Jeera Rice", "Chana Masala", "Toor Dal", "Gulab Jamun")
        ),
        DayMessMenu(
            dayOfWeek = 4,
            breakfast = listOf("Ven Pongal", "Medu Vada", "Sambar & Chutney", "Cornflakes & Milk", "Tea / Coffee"),
            lunch = listOf("Steamed Rice", "Chapati", "Kara Kuzhambu", "Kootu", "Dal Fry", "Curd & Pickle"),
            snacks = listOf("Bread Bajji / Vada Pav", "Green Chutney", "Tea / Coffee"),
            dinner = listOf("Chapati", "Veg Hakka Noodles", "Chilli Paneer / Egg Bhurji", "Tomato Soup", "Milk")
        ),
        DayMessMenu(
            dayOfWeek = 5,
            breakfast = listOf("Aloo Paratha", "Curd & Pickle", "Poha", "Bread Toast", "Tea / Coffee / Milk"),
            lunch = listOf("Veg Biryani / Kuska", "Raita", "Brinjal Gravy", "Chapati", "Dal Makhani", "Papad"),
            snacks = listOf("Pani Puri / Bhel Puri", "Sweet Chutney", "Filter Coffee / Tea"),
            dinner = listOf("Chapati", "Steamed Rice", "Egg Curry / Matar Paneer", "Sambar", "Semiya Payasam")
        ),
        DayMessMenu(
            dayOfWeek = 6,
            breakfast = listOf("Rava Dosa / Uttapam", "Sambar & Chutney", "Omelette / Fruit", "Tea / Coffee / Milk"),
            lunch = listOf("Steamed Rice", "Chapati", "Chole Masala", "Vatha Kuzhambu", "Cabbage Poriyal", "Curd"),
            snacks = listOf("Samosa / Cutlet", "Ketchup", "Masala Tea / Coffee"),
            dinner = listOf("Chapati", "Fried Rice", "Aloo Matar Gravy", "Rasam", "Ice Cream / Sweet")
        ),
        DayMessMenu(
            dayOfWeek = 7,
            breakfast = listOf("Chole Bhature", "Onion Salad", "Idli & Chutney", "Bread & Jam", "Tea / Coffee / Milk"),
            lunch = listOf("Chicken Biryani / Paneer Biryani", "Boiled Egg", "Onion Raita", "Salan", "Sweet"),
            snacks = listOf("Masala Maggi / Cake Slice", "Tea / Filter Coffee"),
            dinner = listOf("Chapati", "Steamed Rice", "Dal Tadka", "Mixed Veg Kurma", "Curd & Fruit")
        )
    )
}
