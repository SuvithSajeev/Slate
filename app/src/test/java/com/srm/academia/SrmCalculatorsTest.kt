package com.srm.academia

import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.domain.AttendanceTier
import com.srm.academia.domain.CourseMarkSimulation
import com.srm.academia.domain.SrmCalculators
import com.srm.academia.domain.SrmGrade
import com.srm.academia.domain.SrmRegulation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SrmCalculatorsTest {

    @Test
    fun safeBunkMargin_matchesExactFloorFormula() {
        // Present = 37, Total = 42 => 37/0.75 - 42 = 49.333 - 42 = 7.333 => floor = 7
        assertEquals(7, SrmCalculators.safeBunkMargin(present = 37, total = 42))

        // Exact 75%: Present = 30, Total = 40 => 30/0.75 - 40 = 0
        assertEquals(0, SrmCalculators.safeBunkMargin(present = 30, total = 40))

        // Below 75%: Present = 22, Total = 32 => 0 margin
        assertEquals(0, SrmCalculators.safeBunkMargin(present = 22, total = 32))
    }

    @Test
    fun classesRequiredFor75_matchesExactCeilFormula() {
        // Present = 22, Total = 32 => 3*32 - 4*22 = 96 - 88 = 8 consecutive classes needed
        // Verify: (22 + 8) / (32 + 8) = 30 / 40 = 75.0%
        assertEquals(8, SrmCalculators.classesRequiredFor75(present = 22, total = 32))

        // Already >= 75% => 0 required
        assertEquals(0, SrmCalculators.classesRequiredFor75(present = 30, total = 40))
        assertEquals(0, SrmCalculators.classesRequiredFor75(present = 37, total = 42))
    }

    @Test
    fun evaluateSubject_handlesZeroAndTierBoundaries() {
        val zeroSubject = SubjectAttendance("TEST101", "Zero", conductedHours = 0, absentHours = 0)
        val zeroMetrics = SrmCalculators.evaluateSubject(zeroSubject)
        assertEquals(0.0, zeroMetrics.percentage, 0.001)
        assertEquals(AttendanceTier.LOW, zeroMetrics.tier)

        val borderline = SubjectAttendance("TEST102", "Border", conductedHours = 40, absentHours = 10)
        val borderMetrics = SrmCalculators.evaluateSubject(borderline)
        assertEquals(75.0, borderMetrics.percentage, 0.001)
        assertEquals(AttendanceTier.BORDERLINE, borderMetrics.tier)
        assertEquals(0, borderMetrics.marginClasses)
        assertEquals(0, borderMetrics.requiredClasses)
    }

    @Test
    fun sgpaEstimator_computesWeightedCreditAverageAndWhatIfOverrides() {
        val marks = listOf(
            SubjectMarks(
                courseCode = "CS101",
                courseTitle = "Algo",
                credits = 4.0,
                components = listOf(MarkComponent("CA1", 92.0, 100.0)) // O = 10
            ),
            SubjectMarks(
                courseCode = "CS102",
                courseTitle = "OS",
                credits = 2.0,
                components = listOf(MarkComponent("CA1", 45.0, 60.0)) // default ratio 45/60=75% => A=8
            )
        )
        // (4*10 + 2*8) / 6 = 56 / 6 = 9.33 (HALF_UP 2 decimals)
        assertEquals(9.33, SrmCalculators.estimateSgpa(marks), 0.001)

        // Override CS102 to 45 + 0 + 40 = 85% (A+ = 9) => (4*10 + 2*9) / 6 = 58/6 = 9.67 (HALF_UP 2 decimals)
        val simulated = SrmCalculators.estimateSgpa(
            marks,
            mapOf("CS102" to CourseMarkSimulation(remainingInternal = 0.0, endSem = 40.0))
        )
        assertEquals(9.67, simulated, 0.001)
    }

    @Test
    fun partialInternals_2026Reg_uses5050SplitAndDoesNotCapReachableGrades() {
        val dsAi = SubjectMarks(
            courseCode = "26CSE1001T",
            courseTitle = "Data Science & AI",
            credits = 3.0,
            components = listOf(MarkComponent("CLA-1", 11.2, 20.0))
        )
        val english = SubjectMarks(
            courseCode = "26LCA1001J",
            courseTitle = "Professional English",
            credits = 3.0,
            components = listOf(MarkComponent("CLA-1", 12.45, 15.0))
        )
        val reg = SrmCalculators.detectRegulation(listOf(dsAi, english))
        assertEquals(SrmRegulation.REG_2026, reg)
        assertEquals(50.0, SrmCalculators.fullInternalMax(dsAi, reg), 0.001)
        assertEquals(50.0, SrmCalculators.endSemMax(dsAi, reg), 0.001)
        assertEquals(30.0, SrmCalculators.remainingInternalMax(dsAi, reg), 0.001)

        // 11.2 / 20 = 56% pace -> projected 28.0 / 50 internals; max possible = 11.2 + 30 + 50 = 91.2 >= 91 -> O is reachable!
        assertEquals("O", SrmCalculators.bestCaseGrade(dsAi, reg).letter)
        assertEquals(28.0, SrmCalculators.projectedInternalTotal(dsAi, reg), 0.001)

        // For 26CSE1001T targeting A (71.0): (71 - 28) / 50 * 100 = 86% end-sem (NOT capped!)
        val statusA = SrmCalculators.plannerStatusInfo(dsAi, SrmGrade("A", 8), reg)
        assertFalse(statusA.isCapped)
        assertEquals("Need 86/100 End-Sem", statusA.label)

        // For 26CSE1001T targeting O (91.0): reachable via remaining CLAs + end-sem (ceil((91 - 11.2)/80*100) = 100%)
        val statusO = SrmCalculators.plannerStatusInfo(dsAi, SrmGrade("O", 10), reg)
        assertFalse(statusO.isCapped)
        assertTrue(statusO.needsClimb)
        assertEquals("Need 100% Rem+End", statusO.label)

        // For 26LCA1001J (12.45/15 = 83% -> projected 41.5/50 internals): targeting O requires (91 - 41.5)/50*100 = 99% end-sem!
        val engO = SrmCalculators.plannerStatusInfo(english, SrmGrade("O", 10), reg)
        assertFalse(engO.isCapped)
        assertFalse(engO.needsClimb)
        assertEquals("Need 99/100 End-Sem", engO.label)
    }

    @Test
    fun partialInternals_2021Reg_uses6040TheoryAnd5050Joint() {
        val theory21 = SubjectMarks(
            courseCode = "21CSC201J".replace("J", "T"),
            courseTitle = "Data Structures",
            courseType = "Theory",
            credits = 3.0,
            components = listOf(MarkComponent("CT-1", 15.0, 20.0))
        )
        val joint21 = SubjectMarks(
            courseCode = "21CSC202J",
            courseTitle = "OS Joint",
            courseType = "Joint",
            credits = 4.0,
            components = listOf(MarkComponent("CT-1", 15.0, 20.0))
        )
        val reg = SrmCalculators.detectRegulation(listOf(theory21, joint21))
        assertEquals(SrmRegulation.REG_2021, reg)
        assertEquals(60.0, SrmCalculators.fullInternalMax(theory21, reg), 0.001)
        assertEquals(40.0, SrmCalculators.endSemMax(theory21, reg), 0.001)
        assertEquals(50.0, SrmCalculators.fullInternalMax(joint21, reg), 0.001)
        assertEquals(50.0, SrmCalculators.endSemMax(joint21, reg), 0.001)
    }
}
