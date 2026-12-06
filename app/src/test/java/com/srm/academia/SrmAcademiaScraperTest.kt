package com.srm.academia

import com.srm.academia.data.remote.SrmAcademiaScraper
import org.junit.Assert.assertEquals
import org.junit.Test

class SrmAcademiaScraperTest {

    @Test
    fun parseHtmlModules_extractsProfileAttendanceMarksAndTimetable() {
        val attendanceHtml = """
            <html><body>
            <table>
                <tr><td>Name:</td><td>Priya Sharma</td><td>Registration Number:</td><td>RA2311003010999</td></tr>
                <tr><td>Program:</td><td>B.Tech</td><td>Semester:</td><td>5</td></tr>
            </table>
            <table>
                <tr>
                    <th>Course Code</th><th>Course Title</th><th>Category</th>
                    <th>Faculty Name</th><th>Slot</th><th>Room No</th>
                    <th>Hours Conducted</th><th>Hours Absent</th><th>Attn %</th>
                </tr>
                <tr>
                    <td>21CSC301T Regular</td><td>Automata Theory</td><td>Theory</td>
                    <td>Dr. Kumar</td><td>A</td><td>TP 401</td>
                    <td>40</td><td>4</td><td>90.00</td>
                </tr>
            </table>
            <table>
                <tr><th>Course Code</th><th>Course Type</th><th>Test Performance</th></tr>
                <tr>
                    <td>21CSC301T</td><td>Theory</td>
                    <td><table><tr><td><strong>FT-I/20.00</strong><br>18.50</td><td><strong>FT-II/20.00</strong><br>17.00</td></tr></table></td>
                </tr>
            </table>
            </body></html>
        """.trimIndent()

        val timetableHtml = """
            <html><body>
            <table>
                <tr><th>Course Code</th><th>Course Title</th><th>Credit</th><th>Faculty Name</th><th>Slot</th><th>Room No.</th></tr>
                <tr><td>21CSC301T</td><td>Automata Theory</td><td>4</td><td>Dr. Kumar</td><td>A</td><td>TP 401</td></tr>
            </table>
            <table>
                <tr><th>Day Order</th><th>08:00-08:50</th><th>08:50-09:40</th></tr>
                <tr><td>Day 1</td><td>21CSC301T (A)</td><td>-</td></tr>
                <tr><td>Day 2</td><td>-</td><td>21CSC301T (A)</td></tr>
            </table>
            </body></html>
        """.trimIndent()

        val profile = SrmAcademiaScraper.parseProfileHtml(attendanceHtml, "RA2311003010999")
        val attendance = SrmAcademiaScraper.parseAttendanceHtml(attendanceHtml)
        val marks = SrmAcademiaScraper.parseMarksHtml(attendanceHtml)
        val timetable = SrmAcademiaScraper.parseTimetableHtml(timetableHtml, attendance, marks)

        assertEquals("Priya Sharma", profile.name)
        assertEquals("RA2311003010999", profile.registerNumber)
        assertEquals(1, attendance.size)
        assertEquals("21CSC301T", attendance.first().courseCode)
        assertEquals(36, attendance.first().presentHours)

        assertEquals(1, marks.size)
        assertEquals(2, marks.first().components.size)
        assertEquals(35.5, marks.first().totalScored, 0.01)

        assertEquals(2, timetable.size)
        assertEquals(1, timetable[0].dayOrder)
        assertEquals(2, timetable[1].dayOrder)
    }
}
