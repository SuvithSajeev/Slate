/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.remote

import com.srm.academia.data.local.PersistentPortalCookieJar
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.TimetableSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

class ZohoChallengeRequiredException(message: String) : Exception(message)

/**
 * On-device Zoho IAM + Zoho Creator scraper for SRM Academia (https://academia.srmist.edu.in).
 */
class ZohoAcademiaScraper(
    private val cookieJar: PersistentPortalCookieJar,
    private val baseClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val client: OkHttpClient by lazy {
        baseClient.newBuilder()
            .cookieJar(cookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun loginAndScrape(
        rawIdentifier: String,
        password: String,
        onProgress: (String) -> Unit = {}
    ): ScrapeOutcome = withContext(Dispatchers.IO) {
        val email = normalizeAcademiaEmail(rawIdentifier)
        if (email.isBlank() || password.isBlank()) {
            return@withContext ScrapeOutcome.Failure("Enter your SRMIST email/NetID and password.")
        }

        try {
            onProgress("Connecting to SRM Academia...")
            val initReq = Request.Builder()
                .url(ACADEMIA_ORIGIN)
                .header("User-Agent", DESKTOP_UA)
                .get()
                .build()

            val signinUrl: String
            client.newCall(initReq).execute().use { resp ->
                signinUrl = resp.request.url.toString()
            }

            // If already authenticated, skip login and scrape directly
            if (!signinUrl.contains("/accounts/", ignoreCase = true) &&
                !signinUrl.contains("signin", ignoreCase = true)
            ) {
                val direct = tryScrapeAuthenticated(onProgress)
                if (direct != null) return@withContext ScrapeOutcome.Success(direct)
            }

            val iamOrigin = signinUrl.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" } ?: ACADEMIA_ORIGIN
            val iamCsr = cookieJar.loadForRequest(signinUrl.toHttpUrlOrNull() ?: ACADEMIA_ORIGIN.toHttpUrlOrNull()!!)
                .firstOrNull { it.name.equals("iamcsr", ignoreCase = true) }
                ?.value
                .orEmpty()

            if (iamCsr.isBlank()) {
                return@withContext ScrapeOutcome.Failure("Could not initialize Zoho IAM CSRF token.")
            }

            onProgress("Looking up SRMIST account...")
            val encodedEmail = URLEncoder.encode(email, "UTF-8")
            val lookupReq = Request.Builder()
                .url("$iamOrigin/accounts/p/40-10002227248/signin/v2/lookup/$encodedEmail".let {
                    if (signinUrl.contains("/accounts/p/")) {
                        val prefix = signinUrl.substringBefore("/signin")
                        "$prefix/signin/v2/lookup/$encodedEmail"
                    } else {
                        it
                    }
                })
                .header("User-Agent", DESKTOP_UA)
                .header("X-ZCSRF-TOKEN", "iamcsrcoo=$iamCsr")
                .header("Referer", signinUrl)
                .post(
                    FormBody.Builder()
                        .add("mode", "primary")
                        .add("cli_time", System.currentTimeMillis().toString())
                        .add("servicename", "ZohoCreator")
                        .add("serviceurl", ACADEMIA_ORIGIN)
                        .build()
                )
                .build()

            val lookupBody = client.newCall(lookupReq).execute().use { it.body?.string().orEmpty() }
            if (lookupBody.contains("captcha", ignoreCase = true) || lookupBody.contains("HIP", ignoreCase = false)) {
                throw ZohoChallengeRequiredException("Zoho requested CAPTCHA verification.")
            }

            val lookupJson = runCatching { json.parseToJsonElement(lookupBody).jsonObject }.getOrNull()
            val lookupObj = lookupJson?.get("lookup")?.jsonObject
            val identifier = lookupObj?.get("identifier")?.jsonPrimitive?.content
                ?: return@withContext ScrapeOutcome.Failure("Account not found on SRM Academia. Check your @srmist.edu.in email.")
            val digest = lookupObj["digest"]?.jsonPrimitive?.content.orEmpty()

            onProgress("Verifying password...")
            val pwPrefix = if (signinUrl.contains("/accounts/p/")) {
                signinUrl.substringBefore("/signin")
            } else {
                "$iamOrigin/accounts/p/40-10002227248"
            }
            val pwPayload = """{"passwordauth":{"password":"${escapeJson(password)}"}}"""
            val pwUrl = buildString {
                append("$pwPrefix/signin/v2/primary/$identifier/password")
                if (digest.isNotBlank()) {
                    append("?digest=${URLEncoder.encode(digest, "UTF-8")}")
                }
            }
            val pwReq = Request.Builder()
                .url(pwUrl)
                .header("User-Agent", DESKTOP_UA)
                .header("X-ZCSRF-TOKEN", "iamcsrcoo=$iamCsr")
                .header("Referer", signinUrl)
                .post(pwPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val pwBody = client.newCall(pwReq).execute().use { it.body?.string().orEmpty() }
            if (pwBody.contains("captcha", ignoreCase = true) ||
                pwBody.contains("mfa", ignoreCase = true) ||
                pwBody.contains("otp", ignoreCase = true)
            ) {
                throw ZohoChallengeRequiredException("Zoho requested one-time verification.")
            }
            if (pwBody.contains("INVALID_PASSWORD", ignoreCase = true) ||
                pwBody.contains("Incorrect password", ignoreCase = true)
            ) {
                return@withContext ScrapeOutcome.Failure("Incorrect password for SRM Academia.")
            }

            onProgress("Syncing Academia tables...")
            val snapshot = tryScrapeAuthenticated(onProgress)
                ?: return@withContext ScrapeOutcome.Failure("Signed in, but could not parse SRM Academia pages.")
            ScrapeOutcome.Success(snapshot)
        } catch (challenge: ZohoChallengeRequiredException) {
            throw challenge
        } catch (ex: Exception) {
            ScrapeOutcome.Failure(ex.localizedMessage ?: "Network error connecting to SRM Academia.")
        }
    }

    suspend fun tryScrapeSilent(onProgress: (String) -> Unit = {}): AcademiaSnapshot? = withContext(Dispatchers.IO) {
        tryScrapeAuthenticated(onProgress)
    }

    private fun tryScrapeAuthenticated(onProgress: (String) -> Unit): AcademiaSnapshot? {
        val shellReq = Request.Builder()
            .url(ACADEMIA_ORIGIN)
            .header("User-Agent", DESKTOP_UA)
            .get()
            .build()
        val shellHtml: String
        val finalUrl: String
        client.newCall(shellReq).execute().use { resp ->
            finalUrl = resp.request.url.toString()
            shellHtml = resp.body?.string().orEmpty()
        }
        if (finalUrl.contains("/accounts/", ignoreCase = true) ||
            finalUrl.contains("signin", ignoreCase = true) ||
            shellHtml.isBlank()
        ) {
            return null
        }

        val routes = discoverRoutes(shellHtml)
        onProgress("Fetching timetable & credits...")
        val timetableHtml = fetchSanitizedPage(routes.myTimeTable)
        val unifiedHtml = fetchSanitizedPage(routes.unifiedTimeTable)
        onProgress("Fetching attendance & marks...")
        val attendanceHtml = fetchSanitizedPage(routes.myAttendance)
        onProgress("Fetching academic planner...")
        val plannerHtml = fetchSanitizedPage(routes.academicPlanner)

        val parsedTimetable = parseMyTimeTable(timetableHtml)
        val profile = parsedTimetable.profile
        val creditsByCode = parsedTimetable.creditsByCode
        val facultyByCode = parsedTimetable.facultyByCode

        val (attendanceList, marksList) = parseMyAttendance(attendanceHtml, creditsByCode, facultyByCode)
        val timetableSlots = buildTimetableSlots(parsedTimetable, unifiedHtml)
        val (calendarDays, timeline) = parseAcademicPlanner(plannerHtml)

        if (attendanceList.isEmpty() && marksList.isEmpty() && timetableSlots.isEmpty()) {
            return null
        }

        return AcademiaSnapshot(
            profile = profile,
            attendance = attendanceList,
            marks = marksList,
            timetable = timetableSlots,
            calendarDays = calendarDays,
            timeline = timeline ?: SemesterTimeline("", "", 0, 0, 0, 0),
            lastSyncedEpochMs = System.currentTimeMillis(),
            isSampleData = false
        )
    }

    private data class AcademiaRoutes(
        val myAttendance: String,
        val myTimeTable: String,
        val unifiedTimeTable: String,
        val academicPlanner: String
    )

    private fun discoverRoutes(shellHtml: String): AcademiaRoutes {
        fun findSlug(prefix: String, fallback: String): String {
            val regex = Regex("""#Page:(${Regex.escape(prefix)}[A-Za-z0-9_.\-]*)""")
            return regex.find(shellHtml)?.groupValues?.getOrNull(1) ?: fallback
        }
        return AcademiaRoutes(
            myAttendance = findSlug("My_Attendance", "My_Attendance"),
            myTimeTable = findSlug("My_Time_Table", "My_Time_Table_2025_26_EVEN"),
            unifiedTimeTable = findSlug("Unified_Time_Table", "Unified_Time_Table_2025_26_EVEN"),
            academicPlanner = findSlug("Academic_Planner", "Academic_Planner_2025_26_EVEN")
        )
    }

    private fun fetchSanitizedPage(pageSlug: String): String {
        val url = "$ACADEMIA_PAGE_BASE/$pageSlug"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", ACADEMIA_ORIGIN)
            .get()
            .build()
        val raw = client.newCall(req).execute().use { it.body?.string().orEmpty() }
        return unescapePageSanitizer(raw)
    }

    internal fun unescapePageSanitizer(raw: String): String {
        val marker = "pageSanitizer.sanitize('"
        val start = raw.indexOf(marker)
        if (start < 0) return raw
        val contentStart = start + marker.length
        val end = raw.indexOf("');", contentStart).takeIf { it > contentStart } ?: raw.length
        val escaped = raw.substring(contentStart, end)
        val hexRegex = Regex("""\\x([0-9A-Fa-f]{2})""")
        return hexRegex.replace(escaped) { match ->
            match.groupValues[1].toInt(16).toChar().toString()
        }
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }

    private data class ParsedCourseRow(
        val code: String,
        val title: String,
        val credits: Double,
        val faculty: String,
        val slot: String,
        val room: String
    )

    private data class ParsedTimeTable(
        val profile: StudentProfile,
        val courses: List<ParsedCourseRow>,
        val creditsByCode: Map<String, Double>,
        val facultyByCode: Map<String, String>
    )

    private fun parseMyTimeTable(html: String): ParsedTimeTable {
        if (html.isBlank()) {
            return ParsedTimeTable(
                profile = StudentProfile("SRM Student", "", "", "", "", "1"),
                courses = emptyList(),
                creditsByCode = emptyMap(),
                facultyByCode = emptyMap()
            )
        }
        val doc = Jsoup.parse(html)
        var name = "SRM Student"
        var regNo = ""
        var program = ""
        var dept = ""
        var semester = ""
        var batch = "1"

        doc.select("table tr").forEach { row ->
            val cells = row.select("td, th").map { it.text().trim() }
            for (i in 0 until cells.size - 1) {
                val label = cells[i].lowercase()
                val value = cells[i + 1]
                when {
                    label.contains("registration number") -> if (value.isNotBlank()) regNo = value
                    label == "name:" || label == "name" -> if (value.isNotBlank()) name = value
                    label.contains("program") -> if (value.isNotBlank()) program = value
                    label.contains("department") -> if (value.isNotBlank()) dept = value
                    label.contains("semester") -> if (value.isNotBlank()) semester = value
                    label.contains("batch") -> if (value.isNotBlank()) batch = value.filter { it.isDigit() }.ifBlank { "1" }
                }
            }
        }

        val courses = mutableListOf<ParsedCourseRow>()
        val creditsByCode = mutableMapOf<String, Double>()
        val facultyByCode = mutableMapOf<String, String>()

        val courseTable = doc.select("table.course_tbl, table").firstOrNull { tbl ->
            val header = tbl.select("tr").firstOrNull()?.text()?.lowercase().orEmpty()
            header.contains("course code") && header.contains("credit")
        }

        courseTable?.select("tr")?.drop(1)?.forEach { row ->
            val cols = row.select("td").map { it.text().trim() }
            if (cols.size >= 8) {
                val code = cols.getOrNull(1).orEmpty()
                val title = cols.getOrNull(2).orEmpty()
                val credit = cols.getOrNull(3)?.toDoubleOrNull() ?: 3.0
                val faculty = cols.getOrNull(7).orEmpty()
                val slot = cols.getOrNull(8).orEmpty()
                val room = cols.getOrNull(10).orEmpty()
                if (code.isNotBlank()) {
                    courses += ParsedCourseRow(code, title, credit, faculty, slot, room)
                    creditsByCode[code] = credit
                    if (faculty.isNotBlank()) facultyByCode[code] = faculty
                }
            }
        }

        return ParsedTimeTable(
            profile = StudentProfile(
                name = name,
                registerNumber = regNo,
                program = program,
                department = dept,
                semester = semester,
                batch = batch
            ),
            courses = courses,
            creditsByCode = creditsByCode,
            facultyByCode = facultyByCode
        )
    }

    private fun parseMyAttendance(
        html: String,
        creditsByCode: Map<String, Double>,
        facultyByCode: Map<String, String>
    ): Pair<List<SubjectAttendance>, List<SubjectMarks>> {
        if (html.isBlank()) return emptyList<SubjectAttendance>() to emptyList()
        val doc = Jsoup.parse(html)
        val attendanceList = mutableListOf<SubjectAttendance>()
        val marksList = mutableListOf<SubjectMarks>()

        val attTable = doc.select("table").firstOrNull { tbl ->
            val header = tbl.select("tr").firstOrNull()?.text()?.lowercase().orEmpty()
            header.contains("course code") && header.contains("hours conducted")
        }
        attTable?.select("tr")?.drop(1)?.forEach { row ->
            val cols = row.select("td").map { it.text().trim() }
            if (cols.size >= 8) {
                val code = cols[0].substringBefore(" ").trim()
                val title = cols.getOrNull(1).orEmpty()
                val category = cols.getOrNull(2).orEmpty()
                val faculty = cols.getOrNull(3).orEmpty().ifBlank { facultyByCode[code].orEmpty() }
                val slot = cols.getOrNull(4).orEmpty()
                val room = cols.getOrNull(5).orEmpty()
                val conducted = cols.getOrNull(6)?.toIntOrNull() ?: 0
                val absent = cols.getOrNull(7)?.toIntOrNull() ?: 0
                if (code.isNotBlank() && conducted > 0) {
                    attendanceList += SubjectAttendance(
                        courseCode = code,
                        courseTitle = title,
                        category = category,
                        faculty = faculty,
                        slot = slot,
                        room = room,
                        conductedHours = conducted,
                        absentHours = absent,
                        credits = creditsByCode[code] ?: 3.0,
                        facultyName = faculty
                    )
                }
            }
        }

        val marksTable = doc.select("table").firstOrNull { tbl ->
            val header = tbl.select("tr").firstOrNull()?.text()?.lowercase().orEmpty()
            header.contains("course code") && header.contains("test performance")
        }
        marksTable?.select("tr")?.drop(1)?.forEach { row ->
            val tds = row.select("td")
            if (tds.size >= 3) {
                val code = tds[0].text().trim()
                val type = tds[1].text().trim()
                val components = mutableListOf<MarkComponent>()
                tds[2].select("table td").forEach { cell ->
                    val txt = cell.text().trim()
                    val slash = txt.indexOf('/')
                    if (slash > 0) {
                        val label = txt.substringBefore(" ").trim()
                        val scored = txt.substringAfterLast(" ").substringBefore("/").toDoubleOrNull() ?: 0.0
                        val max = txt.substringAfter("/").toDoubleOrNull() ?: 0.0
                        if (max > 0) components += MarkComponent(label, scored, max)
                    }
                }
                if (code.isNotBlank()) {
                    marksList += SubjectMarks(
                        courseCode = code,
                        courseTitle = type,
                        credits = creditsByCode[code] ?: 3.0,
                        components = components,
                        facultyName = facultyByCode[code].orEmpty()
                    )
                }
            }
        }

        return attendanceList to marksList
    }

    private fun buildTimetableSlots(
        parsed: ParsedTimeTable,
        unifiedHtml: String
    ): List<TimetableSlot> {
        if (parsed.courses.isEmpty() || unifiedHtml.isBlank()) return emptyList()
        val doc = Jsoup.parse(unifiedHtml)
        val slots = mutableListOf<TimetableSlot>()
        val timeHeader = doc.select("table tr").firstOrNull()?.select("td, th")?.map { it.text().trim() }.orEmpty()

        doc.select("table tr").drop(1).forEach { row ->
            val cols = row.select("td").map { it.text().trim() }
            val dayOrder = cols.firstOrNull()?.filter { it.isDigit() }?.toIntOrNull() ?: return@forEach
            if (dayOrder !in 1..5) return@forEach
            for (i in 1 until cols.size) {
                val slotToken = cols[i].substringBefore("/").trim()
                val matched = parsed.courses.firstOrNull { course ->
                    course.slot.split("-", "+", " ").any { it.trim().equals(slotToken, ignoreCase = true) }
                } ?: continue
                val timeRange = timeHeader.getOrNull(i).orEmpty()
                slots += TimetableSlot(
                    id = "do${dayOrder}_h${i}_${matched.code}",
                    dayOrder = dayOrder,
                    hourOrder = i,
                    timeSlot = timeRange.ifBlank { "08:00 - 08:50" },
                    courseCode = matched.code,
                    courseTitle = matched.title,
                    room = matched.room,
                    slotCode = slotToken,
                    status = ClassStatus.UPCOMING,
                    facultyName = matched.faculty
                )
            }
        }
        return slots
    }

    private fun parseAcademicPlanner(html: String): Pair<List<CalendarDayOrder>, SemesterTimeline?> {
        if (html.isBlank()) return emptyList<CalendarDayOrder>() to null
        val doc = Jsoup.parse(html)
        val days = mutableListOf<CalendarDayOrder>()
        val year = LocalDate.now().year
        val formatter = DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH)

        doc.select("table tr").drop(1).forEach { row ->
            val cols = row.select("td").map { it.text().trim() }
            if (cols.size >= 4) {
                val dateNum = cols[0].toIntOrNull()
                val event = cols[2]
                val dayOrder = cols[3].toIntOrNull() ?: 0
                if (dateNum != null && dayOrder in 0..5) {
                    val nowDate = LocalDate.now()
                    days += CalendarDayOrder(
                        dayOfMonth = dateNum,
                        monthLabel = nowDate.month.name.take(3),
                        dayOrder = dayOrder.takeIf { it in 1..5 },
                        isHoliday = dayOrder == 0,
                        isWeekend = false,
                        isToday = dateNum == nowDate.dayOfMonth,
                        note = event,
                        year = year,
                        month = nowDate.monthValue
                    )
                }
            }
        }
        return days to null
    }

    private fun normalizeAcademiaEmail(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.contains('@')) trimmed else "$trimmed@srmist.edu.in"
    }

    private fun escapeJson(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    companion object {
        private const val ACADEMIA_ORIGIN = "https://academia.srmist.edu.in"
        private const val ACADEMIA_PAGE_BASE = "$ACADEMIA_ORIGIN/srm_university/academia-academic-services/page"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
