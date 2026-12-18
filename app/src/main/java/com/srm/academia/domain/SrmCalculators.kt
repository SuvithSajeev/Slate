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
import java.math.BigDecimal
import java.math.RoundingMode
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

enum class SrmRegulation(
    val label: String,
    val badgeLabel: String
) {
    REG_2026("2026 Regulation", "2026 Reg \u00B7 50:50"),
    REG_2021("2021 Regulation", "2021 Reg \u00B7 60:40")
}

enum class InternalProjectionMode {
    CURRENT_PACE,
    OPTIMISTIC,
    USER_OVERRIDE
}

enum class TargetStatus {
    NOT_APPLICABLE,
    IMPOSSIBLE,
    GUARANTEED_AT_PASS_FLOOR,
    ACHIEVABLE
}

data class CourseGradingConfig(
    val credits: BigDecimal,
    val internalWeight: BigDecimal = BigDecimal("50.0"),
    val externalWeight: BigDecimal = BigDecimal("50.0"),
    val rawEndSemMax: BigDecimal = BigDecimal("100.0"),
    val includeInGpa: Boolean = true,
    val normShift: BigDecimal = BigDecimal.ZERO,
    val useCeilingOnFinalTotal: Boolean = false
)

data class EndSemTargetResult(
    val targetGrade: SrmGrade,
    val effectiveCutoff: BigDecimal,
    val status: TargetStatus,
    val requiredScaledExternal: BigDecimal,
    val requiredRawEndSem: BigDecimal,
    val requiredIntEndSem: Int,
    val requiredPercentage: BigDecimal,
    val maxPossibleTotal: BigDecimal,
    val shortfallRaw: BigDecimal
)

data class CourseEvaluationResult(
    val effectiveInternal: BigDecimal,
    val scaledExternal: BigDecimal,
    val finalTotal: BigDecimal,
    val passedExternalFloor: Boolean,
    val passedAggregateFloor: Boolean,
    val grade: SrmGrade,
    val creditPoints: BigDecimal,
    val gpaCredits: BigDecimal
)

data class SemesterGpaRollup(
    val totalCreditPoints: BigDecimal,
    val totalGpaCredits: BigDecimal,
    val sgpa: BigDecimal
)

object SrmCalculators {

    private val BD_ZERO = BigDecimal.ZERO
    private val BD_100 = BigDecimal("100.0")
    private val BD_PASS_FLOOR_RATIO = BigDecimal("0.45")
    private val BD_AGGREGATE_PASS = BigDecimal("50.0")
    private const val INTERMEDIATE_SCALE = 6

    private fun bd(value: Double): BigDecimal = BigDecimal.valueOf(value)
    private fun bdMax(a: BigDecimal, b: BigDecimal): BigDecimal = if (a >= b) a else b
    private fun bdMin(a: BigDecimal, b: BigDecimal): BigDecimal = if (a <= b) a else b
    private fun bdClamp(v: BigDecimal, lo: BigDecimal, hi: BigDecimal): BigDecimal = bdMin(bdMax(v, lo), hi)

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
        return bd(scored)
            .multiply(BD_100)
            .divide(bd(maxMarks), 4, RoundingMode.HALF_UP)
            .toDouble()
            .coerceIn(0.0, 100.0)
    }

    // --- R2026 Per-Component Portal Scaling Helpers (HALF_UP) ---

    /** 20-mark Theory CA: roundHalfUp((r_i / 50) * 15, 1) + a_i */
    fun scaleTheoryCa20(rawOutOf50: BigDecimal, activityMark: BigDecimal): BigDecimal {
        val examPart = rawOutOf50
            .multiply(BigDecimal("15"))
            .divide(BigDecimal("50"), 1, RoundingMode.HALF_UP)
        return examPart.add(activityMark).setScale(2, RoundingMode.HALF_UP)
    }

    /** 15-mark Joint CA: roundHalfUp((r_i / 40) * 10, 1) + a_i */
    fun scaleJointCa15(rawOutOf40: BigDecimal, activityMark: BigDecimal): BigDecimal {
        val examPart = rawOutOf40
            .multiply(BigDecimal("10"))
            .divide(BigDecimal("40"), 1, RoundingMode.HALF_UP)
        return examPart.add(activityMark).setScale(2, RoundingMode.HALF_UP)
    }

    /** Lab record / continuous practical: roundHalfUp((raw / max) * weight, 2) */
    fun scaleLabComponent(rawScore: BigDecimal, rawMax: BigDecimal, weight: BigDecimal): BigDecimal {
        if (rawMax.compareTo(BD_ZERO) <= 0) return BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        return rawScore.multiply(weight).divide(rawMax, 2, RoundingMode.HALF_UP)
    }

    // --- R2026 Grading Scale & Core BigDecimal Engine ---

    fun gradeCutoff(letter: String): BigDecimal = when (letter.uppercase(Locale.US)) {
        "O" -> BigDecimal("91.0")
        "A+" -> BigDecimal("81.0")
        "A" -> BigDecimal("71.0")
        "B+" -> BigDecimal("61.0")
        "B" -> BigDecimal("56.0")
        "C" -> BigDecimal("50.0")
        else -> BigDecimal.ZERO
    }

    fun lookupGrade(
        finalTotal: BigDecimal,
        normShift: BigDecimal = BigDecimal.ZERO,
        useCeilingOnFinalTotal: Boolean = false
    ): SrmGrade {
        val effectiveScore = if (useCeilingOnFinalTotal) {
            finalTotal.setScale(0, RoundingMode.CEILING)
        } else {
            finalTotal
        }
        return when {
            effectiveScore >= BigDecimal("91.0").add(normShift) -> SrmGrade("O", 10)
            effectiveScore >= BigDecimal("81.0").add(normShift) -> SrmGrade("A+", 9)
            effectiveScore >= BigDecimal("71.0").add(normShift) -> SrmGrade("A", 8)
            effectiveScore >= BigDecimal("61.0").add(normShift) -> SrmGrade("B+", 7)
            effectiveScore >= BigDecimal("56.0").add(normShift) -> SrmGrade("B", 6)
            effectiveScore >= BigDecimal("50.0").add(normShift) -> SrmGrade("C", 5)
            else -> SrmGrade("F", 0)
        }
    }

    /**
     * Strict lower-bound grade mapping (default R2026: 90.50 -> A+, 91.0 -> O).
     */
    fun percentageToGrade(
        percentage: Double,
        normShift: Double = 0.0,
        useCeilingOnFinalTotal: Boolean = false
    ): SrmGrade = lookupGrade(
        finalTotal = bd(percentage),
        normShift = bd(normShift),
        useCeilingOnFinalTotal = useCeilingOnFinalTotal
    )

    fun resolveEffectiveInternal(
        publishedScored: BigDecimal,
        publishedMax: BigDecimal,
        internalWeight: BigDecimal,
        projectionMode: InternalProjectionMode = InternalProjectionMode.CURRENT_PACE,
        userRemainingEstimate: BigDecimal = BigDecimal.ZERO
    ): BigDecimal {
        if (internalWeight.compareTo(BD_ZERO) <= 0) return BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        if (publishedMax.compareTo(internalWeight) >= 0) {
            return if (publishedMax.compareTo(internalWeight) == 0) {
                bdClamp(publishedScored, BD_ZERO, internalWeight)
            } else {
                publishedScored
                    .multiply(internalWeight)
                    .divide(publishedMax, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
                    .let { bdClamp(it, BD_ZERO, internalWeight) }
            }
        }
        val remainingWeight = internalWeight.subtract(publishedMax)
        val projected = when (projectionMode) {
            InternalProjectionMode.CURRENT_PACE -> {
                if (publishedMax.compareTo(BD_ZERO) > 0) {
                    publishedScored
                        .multiply(internalWeight)
                        .divide(publishedMax, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
                } else {
                    BD_ZERO
                }
            }
            InternalProjectionMode.OPTIMISTIC -> publishedScored.add(remainingWeight)
            InternalProjectionMode.USER_OVERRIDE -> {
                val clampedRem = bdClamp(userRemainingEstimate, BD_ZERO, remainingWeight)
                publishedScored.add(clampedRem)
            }
        }
        return bdClamp(projected, BD_ZERO, internalWeight)
    }

    /**
     * Dual-condition minimum passing raw End-Sem score:
     * max(0.45 * E_max, ((50.0 - I_total) / W_ext) * E_max)
     */
    fun minimumPassingEndSemRaw(
        effectiveInternal: BigDecimal,
        config: CourseGradingConfig
    ): BigDecimal {
        if (config.externalWeight.compareTo(BD_ZERO) <= 0 || config.rawEndSemMax.compareTo(BD_ZERO) <= 0) {
            return BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        }
        val floorRaw = config.rawEndSemMax.multiply(BD_PASS_FLOOR_RATIO)
        val aggregateNeedRaw = BD_AGGREGATE_PASS
            .subtract(effectiveInternal)
            .multiply(config.rawEndSemMax)
            .divide(config.externalWeight, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
        return bdMax(floorRaw, aggregateNeedRaw).setScale(2, RoundingMode.HALF_UP)
    }

    /**
     * Computes required scaled/raw End-Sem score and TargetStatus for a target grade G.
     */
    fun computeEndSemTarget(
        effectiveInternal: BigDecimal,
        targetGrade: SrmGrade,
        config: CourseGradingConfig
    ): EndSemTargetResult {
        val effCutoff = gradeCutoff(targetGrade.letter).add(config.normShift)
        val maxPossible = effectiveInternal.add(config.externalWeight).setScale(2, RoundingMode.HALF_UP)

        if (config.externalWeight.compareTo(BD_ZERO) <= 0 || config.rawEndSemMax.compareTo(BD_ZERO) <= 0) {
            return EndSemTargetResult(
                targetGrade = targetGrade,
                effectiveCutoff = effCutoff,
                status = TargetStatus.NOT_APPLICABLE,
                requiredScaledExternal = BD_ZERO.setScale(2, RoundingMode.HALF_UP),
                requiredRawEndSem = BD_ZERO.setScale(2, RoundingMode.HALF_UP),
                requiredIntEndSem = 0,
                requiredPercentage = BD_ZERO.setScale(2, RoundingMode.HALF_UP),
                maxPossibleTotal = effectiveInternal.setScale(2, RoundingMode.HALF_UP),
                shortfallRaw = BD_ZERO.setScale(2, RoundingMode.HALF_UP)
            )
        }

        val passFloorScaled = config.externalWeight.multiply(BD_PASS_FLOOR_RATIO)
        val passFloorRaw = config.rawEndSemMax.multiply(BD_PASS_FLOOR_RATIO)
        val rawGapScaled = effCutoff.subtract(effectiveInternal)
        val reqScaledExact = bdMax(passFloorScaled, rawGapScaled)
        val reqRawFromCutoff = rawGapScaled
            .multiply(config.rawEndSemMax)
            .divide(config.externalWeight, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
        val reqRawExact = bdMax(passFloorRaw, reqRawFromCutoff)

        val status = when {
            reqRawExact.compareTo(config.rawEndSemMax) > 0 -> TargetStatus.IMPOSSIBLE
            reqRawExact.compareTo(passFloorRaw) == 0 -> TargetStatus.GUARANTEED_AT_PASS_FLOOR
            else -> TargetStatus.ACHIEVABLE
        }

        val shortfall = if (status == TargetStatus.IMPOSSIBLE) {
            reqRawExact.subtract(config.rawEndSemMax).setScale(2, RoundingMode.HALF_UP)
        } else {
            BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        }

        val reqPct = reqRawExact
            .multiply(BD_100)
            .divide(config.rawEndSemMax, 2, RoundingMode.HALF_UP)

        val reqInt = reqRawExact.stripTrailingZeros().setScale(0, RoundingMode.CEILING).toInt()

        return EndSemTargetResult(
            targetGrade = targetGrade,
            effectiveCutoff = effCutoff,
            status = status,
            requiredScaledExternal = reqScaledExact.setScale(2, RoundingMode.HALF_UP),
            requiredRawEndSem = reqRawExact.setScale(2, RoundingMode.HALF_UP),
            requiredIntEndSem = reqInt,
            requiredPercentage = reqPct,
            maxPossibleTotal = maxPossible,
            shortfallRaw = shortfall
        )
    }

    /**
     * Evaluates a course under dual-condition pass rules (45% external floor + 50 aggregate).
     */
    fun evaluateCourse(
        effectiveInternal: BigDecimal,
        predictedRawEndSem: BigDecimal,
        config: CourseGradingConfig
    ): CourseEvaluationResult {
        val gpaCredits = if (config.includeInGpa && config.credits.compareTo(BD_ZERO) > 0) {
            config.credits
        } else {
            BD_ZERO
        }

        if (config.externalWeight.compareTo(BD_ZERO) <= 0 || config.rawEndSemMax.compareTo(BD_ZERO) <= 0) {
            val finalTotal = effectiveInternal.setScale(2, RoundingMode.HALF_UP)
            val grade = lookupGrade(finalTotal, config.normShift, config.useCeilingOnFinalTotal)
            val creditPoints = gpaCredits.multiply(BigDecimal.valueOf(grade.points.toLong()))
            return CourseEvaluationResult(
                effectiveInternal = effectiveInternal.setScale(2, RoundingMode.HALF_UP),
                scaledExternal = BD_ZERO.setScale(2, RoundingMode.HALF_UP),
                finalTotal = finalTotal,
                passedExternalFloor = true,
                passedAggregateFloor = grade.points > 0,
                grade = grade,
                creditPoints = creditPoints,
                gpaCredits = gpaCredits
            )
        }

        val passFloorRaw = config.rawEndSemMax.multiply(BD_PASS_FLOOR_RATIO)
        val passedExternal = predictedRawEndSem.compareTo(passFloorRaw) >= 0
        val scaledExternalExact = predictedRawEndSem
            .multiply(config.externalWeight)
            .divide(config.rawEndSemMax, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
        val finalTotalExact = effectiveInternal.add(scaledExternalExact)
        val aggregateGrade = lookupGrade(finalTotalExact, config.normShift, config.useCeilingOnFinalTotal)
        val passedAggregate = aggregateGrade.points > 0
        val finalGrade = if (!passedExternal) SrmGrade("F", 0) else aggregateGrade
        val creditPoints = gpaCredits.multiply(BigDecimal.valueOf(finalGrade.points.toLong()))

        return CourseEvaluationResult(
            effectiveInternal = effectiveInternal.setScale(2, RoundingMode.HALF_UP),
            scaledExternal = scaledExternalExact.setScale(2, RoundingMode.HALF_UP),
            finalTotal = finalTotalExact.setScale(2, RoundingMode.HALF_UP),
            passedExternalFloor = passedExternal,
            passedAggregateFloor = passedAggregate,
            grade = finalGrade,
            creditPoints = creditPoints,
            gpaCredits = gpaCredits
        )
    }

    fun rollupSemesterGpa(evaluations: List<CourseEvaluationResult>): SemesterGpaRollup {
        val totalPts = evaluations.fold(BD_ZERO) { acc, e -> acc.add(e.creditPoints) }
        val totalCr = evaluations.fold(BD_ZERO) { acc, e -> acc.add(e.gpaCredits) }
        val sgpa = if (totalCr.compareTo(BD_ZERO) > 0) {
            totalPts.divide(totalCr, 2, RoundingMode.HALF_UP)
        } else {
            BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        }
        return SemesterGpaRollup(
            totalCreditPoints = totalPts,
            totalGpaCredits = totalCr,
            sgpa = sgpa
        )
    }

    /**
     * Exact Approximate CGPA using unrounded current-semester credit points.
     */
    fun calculateApproximateCgpaFromCreditPoints(
        prevCgpa: BigDecimal,
        prevCredits: BigDecimal,
        currentCreditPoints: BigDecimal,
        currentCredits: BigDecimal
    ): BigDecimal {
        val totalCredits = prevCredits.add(currentCredits)
        if (totalCredits.compareTo(BD_ZERO) <= 0) return BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        val prevPoints = prevCgpa.multiply(prevCredits)
        return prevPoints.add(currentCreditPoints).divide(totalCredits, 2, RoundingMode.HALF_UP)
    }

    /**
     * Exact multi-semester CGPA rollup when prior cumulative credit points are known.
     */
    fun calculateCgpaFromRawPoints(
        priorCreditPoints: BigDecimal,
        priorCredits: BigDecimal,
        currentCreditPoints: BigDecimal,
        currentCredits: BigDecimal
    ): BigDecimal {
        val totalCredits = priorCredits.add(currentCredits)
        if (totalCredits.compareTo(BD_ZERO) <= 0) return BD_ZERO.setScale(2, RoundingMode.HALF_UP)
        return priorCreditPoints.add(currentCreditPoints).divide(totalCredits, 2, RoundingMode.HALF_UP)
    }

    // --- SubjectMarks Helpers & App Integration ---

    fun isZeroCreditCourse(subject: SubjectMarks): Boolean {
        val code = subject.courseCode.trim().uppercase()
        return subject.credits <= 0.0 ||
            code.startsWith("26GNN") ||
            code.startsWith("GNN") ||
            subject.courseTitle.contains("universal human values", ignoreCase = true)
    }

    fun effectiveCredits(subject: SubjectMarks): Double =
        if (isZeroCreditCourse(subject)) 0.0 else subject.credits.coerceAtLeast(0.0)

    private fun isLabOnlyCourse(subject: SubjectMarks): Boolean {
        val code = subject.courseCode.trim().uppercase()
        val type = subject.courseType.trim().lowercase()
        return code.endsWith("L") ||
            ((type.contains("lab") || type.contains("practical")) && !type.contains("joint") && !code.endsWith("J"))
    }

    fun isHundredPercentInternal(subject: SubjectMarks): Boolean {
        val code = subject.courseCode.trim().uppercase()
        return subject.totalMax >= 99.5 ||
            isLabOnlyCourse(subject) ||
            code.startsWith("26GNN") ||
            code.startsWith("GNN") ||
            subject.courseTitle.contains("universal human values", ignoreCase = true)
    }

    fun isFinalizedCourse(subject: SubjectMarks): Boolean = subject.totalMax >= 100.0 - 1e-6

    fun remainingMarks(subject: SubjectMarks): Double =
        if (isFinalizedCourse(subject)) 0.0 else (100.0 - subject.totalMax).coerceAtLeast(0.0)

    fun calculateProjectedCgpa(
        prevCgpa: Double,
        prevCredits: Double,
        projectedSgpa: Double,
        currentCredits: Double
    ): Double {
        val prevCrBd = bd(prevCredits.coerceAtLeast(0.0))
        val currCrBd = bd(currentCredits.coerceAtLeast(0.0))
        val totalCredits = prevCrBd.add(currCrBd)
        if (totalCredits.compareTo(BD_ZERO) <= 0) {
            return bd(projectedSgpa).setScale(2, RoundingMode.HALF_UP).toDouble()
        }
        val currPoints = bd(projectedSgpa).multiply(currCrBd)
        return calculateApproximateCgpaFromCreditPoints(
            prevCgpa = bd(prevCgpa),
            prevCredits = prevCrBd,
            currentCreditPoints = currPoints,
            currentCredits = currCrBd
        ).toDouble()
    }

    fun detectRegulation(marks: List<SubjectMarks>): SrmRegulation {
        val has26Batch = marks.any { subject ->
            val code = subject.courseCode.trim().uppercase()
            val prefixNum = Regex("""^(\d{2})""").find(code)?.groupValues?.get(1)?.toIntOrNull()
            prefixNum != null && prefixNum >= 26
        }
        return if (has26Batch) SrmRegulation.REG_2026 else SrmRegulation.REG_2021
    }

    private fun effectiveCourseRegulation(
        subject: SubjectMarks,
        fallback: SrmRegulation
    ): SrmRegulation {
        val code = subject.courseCode.trim().uppercase()
        val prefixNum = Regex("""^(\d{2})""").find(code)?.groupValues?.get(1)?.toIntOrNull()
        return when {
            prefixNum != null && prefixNum >= 26 -> SrmRegulation.REG_2026
            prefixNum != null && prefixNum in 18..25 -> SrmRegulation.REG_2021
            else -> fallback
        }
    }

    private fun isJointCourse(subject: SubjectMarks): Boolean {
        val type = subject.courseType.trim().lowercase()
        val code = subject.courseCode.trim().uppercase()
        return type.contains("joint") || type.contains("theory cum") || code.endsWith("J")
    }

    fun courseGradingConfig(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026,
        normShift: BigDecimal = BigDecimal.ZERO,
        useCeilingOnFinalTotal: Boolean = false
    ): CourseGradingConfig {
        val includeInGpa = !isZeroCreditCourse(subject)
        val credits = bd(effectiveCredits(subject))
        if (isFinalizedCourse(subject) || isHundredPercentInternal(subject)) {
            return CourseGradingConfig(
                credits = credits,
                internalWeight = BD_100,
                externalWeight = BD_ZERO,
                rawEndSemMax = BD_ZERO,
                includeInGpa = includeInGpa,
                normShift = normShift,
                useCeilingOnFinalTotal = useCeilingOnFinalTotal
            )
        }
        val effReg = effectiveCourseRegulation(subject, regulation)
        val regInternal = when (effReg) {
            SrmRegulation.REG_2026 -> BigDecimal("50.0")
            SrmRegulation.REG_2021 -> if (isJointCourse(subject)) BigDecimal("50.0") else BigDecimal("60.0")
        }
        val wInt = bdMax(regInternal, bdMin(bd(subject.totalMax), BD_100))
        val wExt = bdMax(BD_ZERO, BD_100.subtract(wInt))
        val eMax = if (wExt.compareTo(BD_ZERO) > 0) BigDecimal("100.0") else BD_ZERO
        return CourseGradingConfig(
            credits = credits,
            internalWeight = wInt,
            externalWeight = wExt,
            rawEndSemMax = eMax,
            includeInGpa = includeInGpa,
            normShift = normShift,
            useCeilingOnFinalTotal = useCeilingOnFinalTotal
        )
    }

    fun fullInternalMax(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): Double = courseGradingConfig(subject, regulation).internalWeight.toDouble()

    fun endSemMax(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): Double = courseGradingConfig(subject, regulation).externalWeight.toDouble()

    fun remainingInternalMax(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): Double {
        if (isFinalizedCourse(subject) || isHundredPercentInternal(subject)) return 0.0
        return (fullInternalMax(subject, regulation) - subject.totalMax).coerceAtLeast(0.0)
    }

    fun projectedInternalTotal(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026,
        projectionMode: InternalProjectionMode = InternalProjectionMode.CURRENT_PACE,
        userRemainingEstimate: Double = 0.0
    ): Double {
        val cfg = courseGradingConfig(subject, regulation)
        if (isFinalizedCourse(subject) || isHundredPercentInternal(subject)) {
            return resolveEffectiveInternal(
                publishedScored = bd(subject.totalScored),
                publishedMax = bd(subject.totalMax),
                internalWeight = BD_100,
                projectionMode = projectionMode,
                userRemainingEstimate = bd(userRemainingEstimate)
            ).setScale(2, RoundingMode.HALF_UP).toDouble()
        }
        return resolveEffectiveInternal(
            publishedScored = bd(subject.totalScored),
            publishedMax = bd(subject.totalMax),
            internalWeight = cfg.internalWeight,
            projectionMode = projectionMode,
            userRemainingEstimate = bd(userRemainingEstimate)
        ).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    fun isInProgressInternal(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): Boolean =
        !isFinalizedCourse(subject) &&
            !isHundredPercentInternal(subject) &&
            subject.totalMax < fullInternalMax(subject, regulation) - 0.5

    fun defaultCourseSimulation(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): CourseMarkSimulation {
        val ratio = if (subject.totalMax > 0.0) {
            (subject.totalScored / subject.totalMax).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val remMax = remainingInternalMax(subject, regulation)
        val extMax = endSemMax(subject, regulation)
        return CourseMarkSimulation(
            remainingInternal = remMax * ratio,
            endSem = extMax * ratio
        )
    }

    /**
     * Final % out of 100 using exact R2026 scaling.
     */
    fun simulatedCoursePercentage(
        subject: SubjectMarks,
        simulation: CourseMarkSimulation? = null,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): Double {
        val cfg = courseGradingConfig(subject, regulation)
        if (cfg.externalWeight.compareTo(BD_ZERO) <= 0) {
            return projectedInternalTotal(subject, regulation)
        }
        val effective = simulation ?: defaultCourseSimulation(subject, regulation)
        val remMax = remainingInternalMax(subject, regulation)
        val extMax = cfg.externalWeight.toDouble()
        val rem = effective.remainingInternal.coerceIn(0.0, remMax)
        val extScaled = effective.endSem.coerceIn(0.0, extMax)
        return bd(subject.totalScored).add(bd(rem)).add(bd(extScaled))
            .let { bdClamp(it, BD_ZERO, BD_100) }
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun estimateSgpa(
        marks: List<SubjectMarks>,
        simulations: Map<String, CourseMarkSimulation> = emptyMap()
    ): Double {
        val reg = detectRegulation(marks)
        val evaluations = marks.map { subject ->
            val cfg = courseGradingConfig(subject, reg)
            if (cfg.externalWeight.compareTo(BD_ZERO) <= 0) {
                val effInt = resolveEffectiveInternal(
                    publishedScored = bd(subject.totalScored),
                    publishedMax = bd(subject.totalMax),
                    internalWeight = BD_100
                )
                evaluateCourse(effInt, BD_ZERO, cfg)
            } else {
                val sim = simulations[subject.courseCode] ?: defaultCourseSimulation(subject, reg)
                val effInt = resolveEffectiveInternal(
                    publishedScored = bd(subject.totalScored),
                    publishedMax = bd(subject.totalMax),
                    internalWeight = cfg.internalWeight,
                    projectionMode = InternalProjectionMode.USER_OVERRIDE,
                    userRemainingEstimate = bd(sim.remainingInternal)
                )
                val rawEndSem = bd(sim.endSem)
                    .multiply(cfg.rawEndSemMax)
                    .divide(cfg.externalWeight, INTERMEDIATE_SCALE, RoundingMode.HALF_UP)
                evaluateCourse(effInt, rawEndSem, cfg)
            }
        }
        return rollupSemesterGpa(evaluations).sgpa.toDouble()
    }

    fun currentPaceSgpa(marks: List<SubjectMarks>): Double {
        val creditCourses = marks.filter { effectiveCredits(it) > 0.0 }
        val totalCredits = creditCourses.fold(BD_ZERO) { acc, s -> acc.add(bd(effectiveCredits(s))) }
        if (totalCredits.compareTo(BD_ZERO) <= 0) return 0.0
        val weightedPoints = creditCourses.fold(BD_ZERO) { acc, subject ->
            val grade = paceGrade(subject)
            acc.add(bd(effectiveCredits(subject)).multiply(BigDecimal.valueOf(grade.points.toLong())))
        }
        return weightedPoints.divide(totalCredits, 2, RoundingMode.HALF_UP).toDouble()
    }

    fun projectedTrendSgpa(marks: List<SubjectMarks>): Double = estimateSgpa(marks)

    fun maxAchievableSgpa(marks: List<SubjectMarks>): Double {
        val reg = detectRegulation(marks)
        val creditCourses = marks.filter { effectiveCredits(it) > 0.0 }
        val totalCredits = creditCourses.fold(BD_ZERO) { acc, s -> acc.add(bd(effectiveCredits(s))) }
        if (totalCredits.compareTo(BD_ZERO) <= 0) return 0.0
        val weightedPoints = creditCourses.fold(BD_ZERO) { acc, subject ->
            val grade = bestCaseGrade(subject, reg)
            acc.add(bd(effectiveCredits(subject)).multiply(BigDecimal.valueOf(grade.points.toLong())))
        }
        return weightedPoints.divide(totalCredits, 2, RoundingMode.HALF_UP).toDouble()
    }

    fun totalPublishedScoredAndMax(marks: List<SubjectMarks>): Pair<Double, Double> {
        val scored = marks.fold(BD_ZERO) { acc, s -> acc.add(bd(s.totalScored)) }
            .setScale(2, RoundingMode.HALF_UP).toDouble()
        val max = marks.fold(BD_ZERO) { acc, s -> acc.add(bd(s.totalMax)) }
            .setScale(2, RoundingMode.HALF_UP).toDouble()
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

    val SELECTABLE_GRADES: List<SrmGrade> = listOf(
        SrmGrade("O", 10),
        SrmGrade("A+", 9),
        SrmGrade("A", 8),
        SrmGrade("B+", 7),
        SrmGrade("B", 6),
        SrmGrade("C", 5)
    )

    fun gradeMinPercentage(letter: String): Double = gradeCutoff(letter).toDouble()

    fun deduplicateMarks(marks: List<SubjectMarks>): List<SubjectMarks> {
        val byCode = LinkedHashMap<String, SubjectMarks>()
        marks.forEach { entry ->
            val key = entry.courseCode.trim().uppercase().replace(Regex("\\s+"), "")
                .ifBlank { entry.courseTitle.trim().uppercase() }
            val existing = byCode[key]
            if (existing == null ||
                entry.components.size > existing.components.size ||
                (entry.components.size == existing.components.size && entry.totalMax > existing.totalMax)
            ) {
                byCode[key] = entry
            }
        }
        return byCode.values.toList()
    }

    fun paceGrade(subject: SubjectMarks): SrmGrade {
        val pct = if (subject.totalMax > 0.0) marksPercentage(subject.totalScored, subject.totalMax) else 85.0
        return percentageToGrade(pct).let { if (it.points < 5) SrmGrade("C", 5) else it }
    }

    fun bestCaseGrade(
        subject: SubjectMarks,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): SrmGrade {
        val cfg = courseGradingConfig(subject, regulation)
        if (cfg.externalWeight.compareTo(BD_ZERO) <= 0) {
            val effInt = resolveEffectiveInternal(
                publishedScored = bd(subject.totalScored),
                publishedMax = bd(subject.totalMax),
                internalWeight = BD_100,
                projectionMode = InternalProjectionMode.OPTIMISTIC
            )
            return lookupGrade(effInt, cfg.normShift, cfg.useCeilingOnFinalTotal)
        }
        val optInt = resolveEffectiveInternal(
            publishedScored = bd(subject.totalScored),
            publishedMax = bd(subject.totalMax),
            internalWeight = cfg.internalWeight,
            projectionMode = InternalProjectionMode.OPTIMISTIC
        )
        return evaluateCourse(optInt, cfg.rawEndSemMax, cfg).grade
    }

    fun estimateSgpaFromGrades(
        marks: List<SubjectMarks>,
        grades: Map<String, SrmGrade>
    ): Double {
        val creditCourses = marks.filter { effectiveCredits(it) > 0.0 }
        val totalCredits = creditCourses.fold(BD_ZERO) { acc, s -> acc.add(bd(effectiveCredits(s))) }
        if (totalCredits.compareTo(BD_ZERO) <= 0) return 0.0
        val weighted = creditCourses.fold(BD_ZERO) { acc, subject ->
            val g = grades[subject.courseCode] ?: paceGrade(subject)
            acc.add(bd(effectiveCredits(subject)).multiply(BigDecimal.valueOf(g.points.toLong())))
        }
        return weighted.divide(totalCredits, 2, RoundingMode.HALF_UP).toDouble()
    }

    data class PlannerStatusBadge(
        val label: String,
        val isSecured: Boolean = false,
        val isCapped: Boolean = false,
        val needsClimb: Boolean = false
    )

    fun plannerStatusInfo(
        subject: SubjectMarks,
        targetGrade: SrmGrade,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): PlannerStatusBadge {
        if (isZeroCreditCourse(subject)) {
            return PlannerStatusBadge("0 Cr \u00B7 Excluded")
        }
        val cfg = courseGradingConfig(subject, regulation)
        if (cfg.externalWeight.compareTo(BD_ZERO) <= 0) {
            val finalizedGrade = percentageToGrade(marksPercentage(subject.totalScored, subject.totalMax))
            val prefix = if (isFinalizedCourse(subject)) "Finalized" else "100% Int"
            return PlannerStatusBadge("$prefix \u00B7 ${finalizedGrade.letter}", isSecured = true)
        }

        // Check theoretical ceiling (OPTIMISTIC remaining internals + 100% End-Sem)
        val optimisticInt = resolveEffectiveInternal(
            publishedScored = bd(subject.totalScored),
            publishedMax = bd(subject.totalMax),
            internalWeight = cfg.internalWeight,
            projectionMode = InternalProjectionMode.OPTIMISTIC
        )
        val optimisticTarget = computeEndSemTarget(optimisticInt, targetGrade, cfg)
        if (optimisticTarget.status == TargetStatus.IMPOSSIBLE) {
            val best = bestCaseGrade(subject, regulation)
            return PlannerStatusBadge("Max ${best.letter}", isCapped = true)
        }

        val paceInt = resolveEffectiveInternal(
            publishedScored = bd(subject.totalScored),
            publishedMax = bd(subject.totalMax),
            internalWeight = cfg.internalWeight,
            projectionMode = InternalProjectionMode.CURRENT_PACE
        )
        val paceTarget = computeEndSemTarget(paceInt, targetGrade, cfg)

        return when (paceTarget.status) {
            TargetStatus.NOT_APPLICABLE -> PlannerStatusBadge("100% Internal", isSecured = true)
            TargetStatus.GUARANTEED_AT_PASS_FLOOR -> PlannerStatusBadge(
                "Pass End-Sem (${paceTarget.requiredIntEndSem}/100)",
                isSecured = true
            )
            TargetStatus.ACHIEVABLE -> PlannerStatusBadge(
                "Need ${paceTarget.requiredIntEndSem}/${cfg.rawEndSemMax.toInt()} End-Sem"
            )
            TargetStatus.IMPOSSIBLE -> {
                val remIntMax = remainingInternalMax(subject, regulation)
                val combinedRemMax = (remIntMax + cfg.externalWeight.toDouble()).coerceAtLeast(1.0)
                val threshold = gradeCutoff(targetGrade.letter).add(cfg.normShift).toDouble()
                val combinedPct = ceil(((threshold - subject.totalScored) / combinedRemMax) * 100.0)
                    .toInt()
                    .coerceIn(0, 100)
                PlannerStatusBadge("Need $combinedPct% Rem+End", needsClimb = true)
            }
        }
    }

    fun courseGradeInsight(
        subject: SubjectMarks,
        targetGrade: SrmGrade,
        regulation: SrmRegulation = SrmRegulation.REG_2026
    ): String {
        val cfg = courseGradingConfig(subject, regulation)
        if (cfg.externalWeight.compareTo(BD_ZERO) <= 0) {
            val pct = String.format(Locale.US, "%.2f", marksPercentage(subject.totalScored, subject.totalMax))
            val label = if (isZeroCreditCourse(subject)) "Non-credit audit" else "100% internal"
            return "$label ($pct / 100)."
        }

        val optimisticInt = resolveEffectiveInternal(
            publishedScored = bd(subject.totalScored),
            publishedMax = bd(subject.totalMax),
            internalWeight = cfg.internalWeight,
            projectionMode = InternalProjectionMode.OPTIMISTIC
        )
        val optimisticTarget = computeEndSemTarget(optimisticInt, targetGrade, cfg)
        if (optimisticTarget.status == TargetStatus.IMPOSSIBLE) {
            val best = bestCaseGrade(subject, regulation)
            return "Impossible for ${targetGrade.letter} (max ${optimisticTarget.maxPossibleTotal}/100 \u00B7 Best: ${best.letter})."
        }

        val paceInt = resolveEffectiveInternal(
            publishedScored = bd(subject.totalScored),
            publishedMax = bd(subject.totalMax),
            internalWeight = cfg.internalWeight,
            projectionMode = InternalProjectionMode.CURRENT_PACE
        )
        val paceTarget = computeEndSemTarget(paceInt, targetGrade, cfg)
        val intLabel = "${paceInt.setScale(2, RoundingMode.HALF_UP)}/${cfg.internalWeight.toInt()}"
        val prefix = if (isInProgressInternal(subject, regulation)) "Pace gives $intLabel internals" else "Internals $intLabel"

        return when (paceTarget.status) {
            TargetStatus.NOT_APPLICABLE -> "$prefix."
            TargetStatus.GUARANTEED_AT_PASS_FLOOR ->
                "$prefix \u00B7 ${targetGrade.letter} guaranteed on passing End-Sem (\u2265${paceTarget.requiredIntEndSem}/${cfg.rawEndSemMax.toInt()})."
            TargetStatus.ACHIEVABLE ->
                "$prefix \u00B7 ${targetGrade.letter} needs ${paceTarget.requiredRawEndSem}/${cfg.rawEndSemMax.toInt()} (${paceTarget.requiredIntEndSem} marks) in End-Sem."
            TargetStatus.IMPOSSIBLE -> {
                val remIntMax = remainingInternalMax(subject, regulation)
                val combinedRemMax = (remIntMax + cfg.externalWeight.toDouble()).coerceAtLeast(1.0)
                val threshold = gradeCutoff(targetGrade.letter).add(cfg.normShift).toDouble()
                val combinedPct = ceil(((threshold - subject.totalScored) / combinedRemMax) * 100.0)
                    .toInt()
                    .coerceIn(0, 100)
                "$prefix \u00B7 Raise remaining internals + End-Sem to $combinedPct% for ${targetGrade.letter}."
            }
        }
    }

    fun solveTargetGrades(
        marks: List<SubjectMarks>,
        targetSgpa: Double,
        regulation: SrmRegulation = detectRegulation(marks)
    ): Pair<Map<String, SrmGrade>, Boolean> {
        val creditCourses = marks.filter { effectiveCredits(it) > 0.0 }
        if (creditCourses.isEmpty()) return emptyMap<String, SrmGrade>() to true
        val grades = LinkedHashMap<String, SrmGrade>()
        creditCourses.forEach { subject -> grades[subject.courseCode] = paceGrade(subject) }
        val maxGrades = creditCourses.associate { it.courseCode to bestCaseGrade(it, regulation) }
        if (estimateSgpaFromGrades(creditCourses, grades) >= targetSgpa - 0.001) {
            return grades to true
        }
        while (estimateSgpaFromGrades(creditCourses, grades) < targetSgpa - 0.001) {
            val upgradeCandidate = creditCourses
                .filter { subject ->
                    val currentPts = grades[subject.courseCode]?.points ?: 0
                    val maxPts = maxGrades[subject.courseCode]?.points ?: 10
                    currentPts < maxPts
                }
                .minWithOrNull(
                    compareBy<SubjectMarks> { grades[it.courseCode]?.points ?: 0 }
                        .thenByDescending { effectiveCredits(it) }
                ) ?: break

            val currentPts = grades[upgradeCandidate.courseCode]?.points ?: 5
            val nextGrade = SELECTABLE_GRADES.lastOrNull { it.points > currentPts } ?: break
            grades[upgradeCandidate.courseCode] = nextGrade
        }
        val reached = estimateSgpaFromGrades(creditCourses, grades) >= targetSgpa - 0.001
        return grades to reached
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
