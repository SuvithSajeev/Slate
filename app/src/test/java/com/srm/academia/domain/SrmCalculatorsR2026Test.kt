package com.srm.academia.domain

import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SubjectMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SrmCalculatorsR2026Test {

    @Test
    fun portalComponentScaling_usesHalfUpPrecision() {
        assertEquals(BigDecimal("14.20"), SrmCalculators.scaleTheoryCa20(BigDecimal("30.5"), BigDecimal("5.0")))
        assertEquals(BigDecimal("14.10"), SrmCalculators.scaleJointCa15(BigDecimal("36.5"), BigDecimal("5.0")))
        assertEquals(BigDecimal("13.95"), SrmCalculators.scaleLabComponent(BigDecimal("93"), BigDecimal("100"), BigDecimal("15")))
    }

    @Test
    fun boundaryRounding_strictVsCeiling() {
        assertEquals("A+", SrmCalculators.lookupGrade(BigDecimal("90.50"), useCeilingOnFinalTotal = false).letter)
        assertEquals("O", SrmCalculators.lookupGrade(BigDecimal("90.50"), useCeilingOnFinalTotal = true).letter)
        assertEquals("O", SrmCalculators.lookupGrade(BigDecimal("89.00"), normShift = BigDecimal("-2.0")).letter)
    }

    @Test
    fun testCase1A_theoryLegacy60_40PartialInternals() {
        val cfg = CourseGradingConfig(
            credits = BigDecimal("4"),
            internalWeight = BigDecimal("60.0"),
            externalWeight = BigDecimal("40.0"),
            rawEndSemMax = BigDecimal("75.0")
        )
        val iProj = SrmCalculators.resolveEffectiveInternal(
            publishedScored = BigDecimal("34.00"),
            publishedMax = BigDecimal("40.00"),
            internalWeight = cfg.internalWeight,
            projectionMode = InternalProjectionMode.CURRENT_PACE
        )
        assertEquals(0, BigDecimal("51.00").compareTo(iProj))
        assertEquals(BigDecimal("33.75"), SrmCalculators.minimumPassingEndSemRaw(iProj, cfg))

        val targetO = SrmCalculators.computeEndSemTarget(iProj, SrmGrade("O", 10), cfg)
        assertEquals(TargetStatus.ACHIEVABLE, targetO.status)
        assertEquals(BigDecimal("75.00"), targetO.requiredRawEndSem)
        assertEquals(BigDecimal("100.00"), targetO.requiredPercentage)

        val targetAPlus = SrmCalculators.computeEndSemTarget(iProj, SrmGrade("A+", 9), cfg)
        assertEquals(TargetStatus.ACHIEVABLE, targetAPlus.status)
        assertEquals(BigDecimal("56.25"), targetAPlus.requiredRawEndSem)
        assertEquals(57, targetAPlus.requiredIntEndSem)

        val targetA = SrmCalculators.computeEndSemTarget(iProj, SrmGrade("A", 8), cfg)
        assertEquals(TargetStatus.ACHIEVABLE, targetA.status)
        assertEquals(BigDecimal("37.50"), targetA.requiredRawEndSem)
        assertEquals(38, targetA.requiredIntEndSem)

        val eval = SrmCalculators.evaluateCourse(iProj, BigDecimal("60.0"), cfg)
        assertEquals(BigDecimal("83.00"), eval.finalTotal)
        assertEquals("A+", eval.grade.letter)
        assertEquals(0, BigDecimal("36").compareTo(eval.creditPoints))
    }

    @Test
    fun testCase1B_theoryR2026_26EEE1001T() {
        val cfg = CourseGradingConfig(
            credits = BigDecimal("3"),
            internalWeight = BigDecimal("50.0"),
            externalWeight = BigDecimal("50.0"),
            rawEndSemMax = BigDecimal("100.0")
        )
        val iTotal = BigDecimal("39.30")

        val targetO = SrmCalculators.computeEndSemTarget(iTotal, SrmGrade("O", 10), cfg)
        assertEquals(TargetStatus.IMPOSSIBLE, targetO.status)
        assertEquals(BigDecimal("103.40"), targetO.requiredRawEndSem)
        assertEquals(BigDecimal("89.30"), targetO.maxPossibleTotal)
        assertEquals(BigDecimal("3.40"), targetO.shortfallRaw)

        val targetAPlus = SrmCalculators.computeEndSemTarget(iTotal, SrmGrade("A+", 9), cfg)
        assertEquals(TargetStatus.ACHIEVABLE, targetAPlus.status)
        assertEquals(BigDecimal("83.40"), targetAPlus.requiredRawEndSem)
        assertEquals(84, targetAPlus.requiredIntEndSem)

        val targetA = SrmCalculators.computeEndSemTarget(iTotal, SrmGrade("A", 8), cfg)
        assertEquals(TargetStatus.ACHIEVABLE, targetA.status)
        assertEquals(BigDecimal("63.40"), targetA.requiredRawEndSem)
        assertEquals(64, targetA.requiredIntEndSem)

        val targetBPlus = SrmCalculators.computeEndSemTarget(iTotal, SrmGrade("B+", 7), cfg)
        assertEquals(TargetStatus.GUARANTEED_AT_PASS_FLOOR, targetBPlus.status)
        assertEquals(BigDecimal("45.00"), targetBPlus.requiredRawEndSem)

        val eval = SrmCalculators.evaluateCourse(iTotal, BigDecimal("84.0"), cfg)
        assertEquals(BigDecimal("81.30"), eval.finalTotal)
        assertEquals("A+", eval.grade.letter)
        assertEquals(0, BigDecimal("27").compareTo(eval.creditPoints))
    }

    @Test
    fun testCase2_jointCourseAndExternalFloorTrap_26PYB1002J() {
        val cfg = CourseGradingConfig(
            credits = BigDecimal("4"),
            internalWeight = BigDecimal("50.0"),
            externalWeight = BigDecimal("50.0"),
            rawEndSemMax = BigDecimal("100.0")
        )
        val iPub = BigDecimal("24.90")
        val wPub = BigDecimal("30.00")

        val pace = SrmCalculators.resolveEffectiveInternal(iPub, wPub, cfg.internalWeight, InternalProjectionMode.CURRENT_PACE)
        val opt = SrmCalculators.resolveEffectiveInternal(iPub, wPub, cfg.internalWeight, InternalProjectionMode.OPTIMISTIC)
        val override = SrmCalculators.resolveEffectiveInternal(
            iPub, wPub, cfg.internalWeight, InternalProjectionMode.USER_OVERRIDE, BigDecimal("17.60")
        )

        assertEquals(0, BigDecimal("41.50").compareTo(pace))
        assertEquals(0, BigDecimal("44.90").compareTo(opt))
        assertEquals(0, BigDecimal("42.50").compareTo(override))

        assertEquals(BigDecimal("97.00"), SrmCalculators.computeEndSemTarget(override, SrmGrade("O", 10), cfg).requiredRawEndSem)
        assertEquals(BigDecimal("77.00"), SrmCalculators.computeEndSemTarget(override, SrmGrade("A+", 9), cfg).requiredRawEndSem)
        assertEquals(BigDecimal("57.00"), SrmCalculators.computeEndSemTarget(override, SrmGrade("A", 8), cfg).requiredRawEndSem)

        val passEval = SrmCalculators.evaluateCourse(override, BigDecimal("78.0"), cfg)
        assertTrue(passEval.passedExternalFloor)
        assertEquals(BigDecimal("81.50"), passEval.finalTotal)
        assertEquals("A+", passEval.grade.letter)
        assertEquals(0, BigDecimal("36").compareTo(passEval.creditPoints))

        val trapEval = SrmCalculators.evaluateCourse(override, BigDecimal("42.0"), cfg)
        assertFalse(trapEval.passedExternalFloor)
        assertTrue(trapEval.passedAggregateFloor)
        assertEquals(BigDecimal("63.50"), trapEval.finalTotal)
        assertEquals("F", trapEval.grade.letter)
        assertEquals(0, trapEval.grade.points)
    }

    @Test
    fun testCase3_hundredPercentInternal_nonCreditAudit_andFullSgpaCgpaRollup() {
        val r2026 = { cr: String -> CourseGradingConfig(BigDecimal(cr), BigDecimal("50.0"), BigDecimal("50.0"), BigDecimal("100.0")) }
        val labCfg = CourseGradingConfig(BigDecimal("2"), BigDecimal("100.0"), BigDecimal.ZERO, BigDecimal.ZERO, includeInGpa = true)
        val uhvCfg = CourseGradingConfig(BigDecimal("3"), BigDecimal("100.0"), BigDecimal.ZERO, BigDecimal.ZERO, includeInGpa = false)

        val labTarget = SrmCalculators.computeEndSemTarget(BigDecimal("100.00"), SrmGrade("O", 10), labCfg)
        assertEquals(TargetStatus.NOT_APPLICABLE, labTarget.status)

        val evals = listOf(
            SrmCalculators.evaluateCourse(BigDecimal("47.00"), BigDecimal("88.0"), r2026("4")), // 26MAB1001T -> 91.00 O -> 40
            SrmCalculators.evaluateCourse(BigDecimal("42.50"), BigDecimal("78.0"), r2026("4")), // 26PYB1002J -> 81.50 A+ -> 36
            SrmCalculators.evaluateCourse(BigDecimal("39.30"), BigDecimal("84.0"), r2026("3")), // 26EEE1001T -> 81.30 A+ -> 27
            SrmCalculators.evaluateCourse(BigDecimal("38.80"), BigDecimal("85.0"), r2026("3")), // 26CSE1001T -> 81.30 A+ -> 27
            SrmCalculators.evaluateCourse(BigDecimal("44.45"), BigDecimal("75.0"), r2026("3")), // 26LCA1001J -> 81.95 A+ -> 27
            SrmCalculators.evaluateCourse(BigDecimal("100.00"), BigDecimal.ZERO, labCfg),       // 26MEE1002L -> 100.00 O -> 20
            SrmCalculators.evaluateCourse(BigDecimal("97.73"), BigDecimal.ZERO, uhvCfg)         // 26GNN1001T -> excluded (0 cr, 0 pts)
        )

        assertEquals("O", evals.last().grade.letter)
        assertEquals(0, BigDecimal.ZERO.compareTo(evals.last().gpaCredits))
        assertEquals(0, BigDecimal.ZERO.compareTo(evals.last().creditPoints))

        val sem1 = SrmCalculators.rollupSemesterGpa(evals)
        assertEquals(0, BigDecimal("177").compareTo(sem1.totalCreditPoints))
        assertEquals(0, BigDecimal("19").compareTo(sem1.totalGpaCredits))
        assertEquals(BigDecimal("9.32"), sem1.sgpa)

        val sem2Cgpa = SrmCalculators.calculateCgpaFromRawPoints(
            priorCreditPoints = sem1.totalCreditPoints,
            priorCredits = sem1.totalGpaCredits,
            currentCreditPoints = BigDecimal("199"),
            currentCredits = BigDecimal("21")
        )
        assertEquals(BigDecimal("9.40"), sem2Cgpa)
    }

    @Test
    fun maxAchievableSgpa_excludesZeroCreditUhvAndMatches19CreditRollup() {
        val subjects = listOf(
            SubjectMarks(
                courseCode = "26MAB1001T",
                courseTitle = "Calculus",
                courseType = "Theory",
                credits = 4.0,
                components = listOf(MarkComponent("CLA-1", 47.0, 50.0)) // max: 97 -> O(10) = 40; pace: 94% -> O(10)
            ),
            SubjectMarks(
                courseCode = "26PYB1002J",
                courseTitle = "Physics",
                courseType = "Joint",
                credits = 4.0,
                components = listOf(MarkComponent("CLA-1", 42.5, 50.0)) // max: 92.5 -> O(10) = 40; pace: 85% -> A+(9)
            ),
            SubjectMarks(
                courseCode = "26EEE1001T",
                courseTitle = "EEE",
                courseType = "Theory",
                credits = 3.0,
                components = listOf(MarkComponent("CLA-1", 39.3, 50.0)) // max: 89.3 -> A+(9) = 27; pace: 78.6% -> A(8)
            ),
            SubjectMarks(
                courseCode = "26CSE1001T",
                courseTitle = "DS & AI",
                courseType = "Theory",
                credits = 3.0,
                components = listOf(MarkComponent("CLA-1", 38.8, 50.0)) // max: 88.8 -> A+(9) = 27; pace: 77.6% -> A(8)
            ),
            SubjectMarks(
                courseCode = "26LCA1001J",
                courseTitle = "English",
                courseType = "Joint",
                credits = 3.0,
                components = listOf(MarkComponent("CLA-1", 44.45, 50.0)) // max: 94.45 -> O(10) = 30; pace: 88.9% -> A+(9)
            ),
            SubjectMarks(
                courseCode = "26MEE1002L",
                courseTitle = "Engineering Graphics",
                courseType = "Practical",
                credits = 2.0,
                components = listOf(MarkComponent("Final", 100.0, 100.0)) // O(10) = 20
            ),
            SubjectMarks(
                courseCode = "26GNN1001T",
                courseTitle = "Universal Human Values",
                courseType = "Theory",
                credits = 3.0,
                components = listOf(MarkComponent("Final", 97.73, 100.0)) // excluded (0 effective credits)
            )
        )
        // 40 + 40 + 27 + 27 + 30 + 20 = 184 / 19 = 9.6842 -> 9.68
        assertEquals(9.68, SrmCalculators.maxAchievableSgpa(subjects), 0.001)
        // Pace: 40 + 36 + 24 + 24 + 27 + 20 = 171 / 19 = 9.00
        assertEquals(9.00, SrmCalculators.currentPaceSgpa(subjects), 0.001)
    }
}