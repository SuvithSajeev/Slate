package com.srm.academia

import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.domain.AttendanceTier
import com.srm.academia.domain.CourseMarkSimulation
import com.srm.academia.domain.SrmCalculators
import org.junit.Assert.assertEquals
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
        // (4*10 + 2*8) / 6 = 56 / 6 = 9.3333
        assertEquals(9.3333, SrmCalculators.estimateSgpa(marks), 0.001)

        // Override CS102 to 45 + 0 + 40 = 85% (A+ = 9) => (4*10 + 2*9) / 6 = 58/6 = 9.6667
        val simulated = SrmCalculators.estimateSgpa(
            marks,
            mapOf("CS102" to CourseMarkSimulation(remainingInternal = 0.0, endSem = 40.0))
        )
        assertEquals(9.6667, simulated, 0.001)
    }
}
