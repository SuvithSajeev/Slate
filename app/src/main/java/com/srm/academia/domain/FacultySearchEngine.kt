/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.domain

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.srm.academia.data.model.AcademiaSnapshot
import kotlinx.serialization.Serializable

@Immutable
@Keep
@Serializable
data class FacultyProfile(
    val id: String,
    val name: String,
    val designation: String = "",
    val department: String = "",
    val campusCabin: String = "",
    val email: String = "",
    val phone: String = "",
    val profileUrl: String = "",
    val source: String = SOURCE_DIRECTORY,
    val courseContext: String = "",
    val courseCode: String = "",
    val courseTitle: String = "",
    val slot: String = "",
    val room: String = "",
    val normalizedKey: String = FacultySearchEngine.buildNormalizedKey(name, email, profileUrl, id)
) {
    val isYourCourse: Boolean
        get() = source == SOURCE_YOUR_COURSE || source == LEGACY_SOURCE_MY_COURSES

    companion object {
        const val SOURCE_YOUR_COURSE = "Your Course"
        const val SOURCE_DIRECTORY = "SRMIST Directory"
        const val LEGACY_SOURCE_MY_COURSES = "My Courses"
    }
}

/**
 * Pure-Kotlin fuzzy faculty search, normalization & deduplication engine.
 * Normalizes honorifics (Dr./Prof./Mr./Ms.), punctuation, initials, and tolerates spelling typos.
 */
object FacultySearchEngine {

    private val HONORIFIC_REGEX = Regex(
        """\b(?:dr|prof|professor|mr|mrs|ms|miss|shri|smt|er|rev|sir|madam)\.?(?=\s|$)""",
        RegexOption.IGNORE_CASE
    )

    fun normalizePersonName(raw: String): String {
        if (raw.isBlank()) return ""
        val withoutHonorifics = HONORIFIC_REGEX.replace(raw.lowercase(), " ")
        return withoutHonorifics
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun stripHonorificsPreserveCase(raw: String): String {
        if (raw.isBlank()) return ""
        return HONORIFIC_REGEX.replace(raw, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun stripSingleLetterInitials(normalizedName: String): String {
        return normalizedName
            .split(' ')
            .filter { it.length > 1 }
            .joinToString(" ")
    }

    fun canonicalPersonKey(cleanName: String): String {
        val norm = normalizePersonName(cleanName)
        if (norm.isBlank()) return ""
        return norm.split(' ')
            .filter { it.isNotBlank() }
            .sorted()
            .joinToString(" ")
    }

    fun buildNormalizedKey(
        name: String,
        email: String = "",
        profileUrl: String = "",
        fallbackId: String = ""
    ): String {
        val emailKey = email.trim().lowercase()
        val urlKey = profileUrl.trim().lowercase().trimEnd('/')
        val canonical = canonicalPersonKey(name)
        return when {
            emailKey.isNotBlank() -> emailKey
            canonical.isNotBlank() && urlKey.isNotBlank() -> "$canonical|$urlKey"
            canonical.isNotBlank() -> canonical
            urlKey.isNotBlank() -> urlKey
            else -> fallbackId.trim().lowercase()
        }
    }

    fun damerauLevenshteinDistance(source: String, target: String): Int {
        val a = source
        val b = target
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) dp[i][0] = i
        for (j in 0..m) dp[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[n][m]
    }

    fun isSubsequence(query: String, target: String): Boolean {
        if (query.isEmpty()) return true
        var qi = 0
        for (ch in target) {
            if (ch == query[qi]) {
                qi++
                if (qi == query.length) return true
            }
        }
        return false
    }

    fun scoreMatch(query: String, profile: FacultyProfile): Int {
        val qNorm = normalizePersonName(query)
        if (qNorm.length < 2) {
            return if (profile.isYourCourse) 100 else 0
        }
        val qNoInit = stripSingleLetterInitials(qNorm).ifBlank { qNorm }
        val qCompact = qNoInit.replace(" ", "")

        val nameNorm = normalizePersonName(profile.name)
        val nameNoInit = stripSingleLetterInitials(nameNorm).ifBlank { nameNorm }
        val nameTokens = nameNoInit.split(' ').filter { it.isNotBlank() }
        val deptNorm = normalizePersonName(profile.department)
        val designationNorm = normalizePersonName(profile.designation)
        val cabinNorm = normalizePersonName(profile.campusCabin)
        val courseNorm = normalizePersonName(
            listOf(profile.courseCode, profile.courseTitle, profile.courseContext, profile.slot, profile.room)
                .filter { it.isNotBlank() }
                .joinToString(" ")
        )
        val emailNorm = profile.email.lowercase()
        val phoneDigits = profile.phone.filter(Char::isDigit)
        val qRawLower = query.trim().lowercase()
        val qDigits = qRawLower.filter(Char::isDigit)

        var score = 0
        val courseBoost = if (profile.isYourCourse) 40 else 0

        if (nameNoInit == qNoInit || nameNorm == qNorm) {
            return 2000 + courseBoost
        }
        if (nameNoInit.startsWith(qNoInit) || nameNorm.startsWith(qNorm)) {
            score = maxOf(score, 1400)
        }
        if (nameTokens.any { it.startsWith(qNoInit) }) {
            score = maxOf(score, 1200)
        }
        if (nameNoInit.contains(qNoInit) || nameNorm.contains(qNorm)) {
            score = maxOf(score, 900)
        }
        val combinedMeta = listOf(deptNorm, designationNorm, cabinNorm, courseNorm)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val metaQueryTokens = qNoInit.split(' ').filter { it.length >= 2 }
        if (deptNorm.contains(qNoInit) ||
            designationNorm.contains(qNoInit) ||
            cabinNorm.contains(qNoInit) ||
            courseNorm.contains(qNoInit) ||
            (emailNorm.isNotBlank() && (emailNorm.contains(qCompact) || emailNorm.contains(qRawLower))) ||
            (qDigits.length >= 4 && phoneDigits.contains(qDigits)) ||
            (metaQueryTokens.size >= 2 && metaQueryTokens.all { token ->
                nameNoInit.contains(token) || combinedMeta.contains(token) || emailNorm.contains(token)
            })
        ) {
            score = maxOf(score, 520)
        }

        // Token & full-name typo tolerance (Damerau-Levenshtein)
        val qTokens = qNoInit.split(' ').filter { it.length >= 2 }
        if (qTokens.isNotEmpty() && nameTokens.isNotEmpty()) {
            var tokenScoreSum = 0
            var matchedTokens = 0
            for (qt in qTokens) {
                var bestTokenScore = 0
                val maxAllowedDist = when {
                    qt.length <= 4 -> 1
                    qt.length <= 8 -> 2
                    else -> 3
                }
                for (nt in nameTokens) {
                    if (nt.startsWith(qt)) {
                        bestTokenScore = maxOf(bestTokenScore, 420)
                    } else if (nt.contains(qt)) {
                        bestTokenScore = maxOf(bestTokenScore, 340)
                    } else {
                        val candidateSlice = if (nt.length > qt.length + 2) nt.take(qt.length + 1) else nt
                        val distFull = damerauLevenshteinDistance(qt, nt)
                        val distSlice = damerauLevenshteinDistance(qt, candidateSlice)
                        val minDist = minOf(distFull, distSlice)
                        if (minDist <= maxAllowedDist) {
                            bestTokenScore = maxOf(bestTokenScore, 360 - minDist * 70)
                        }
                    }
                }
                if (bestTokenScore > 0) {
                    matchedTokens++
                    tokenScoreSum += bestTokenScore
                }
            }
            if (matchedTokens > 0 && matchedTokens >= (qTokens.size + 1) / 2) {
                score = maxOf(score, tokenScoreSum)
            }
        }

        // Fallback compact subsequence (e.g. missing multiple letters "sbrmn" -> "subramanian")
        val targetCompact = nameNoInit.replace(" ", "")
        if (score == 0 && qCompact.length >= 3 && isSubsequence(qCompact, targetCompact)) {
            score = 260
        }

        return if (score > 0) score + courseBoost else 0
    }

    fun rankMatches(
        query: String,
        candidates: List<FacultyProfile>,
        limit: Int = 80,
        alreadyDeduped: Boolean = false
    ): List<FacultyProfile> {
        val trimmed = query.trim()
        val deduped = if (alreadyDeduped) candidates else mergeAndDedupe(candidates)
        if (trimmed.length < 2) {
            val yourCourses = deduped.filter { it.isYourCourse }
                .sortedBy { normalizePersonName(it.name) }
            val others = deduped.filterNot { it.isYourCourse }
                .sortedBy { normalizePersonName(it.name) }
            return (yourCourses + others).take(limit)
        }
        return deduped
            .mapNotNull { profile ->
                val s = scoreMatch(trimmed, profile)
                if (s > 0) profile to s else null
            }
            .sortedWith(
                compareByDescending<Pair<FacultyProfile, Int>> { it.second }
                    .thenByDescending { it.first.isYourCourse }
                    .thenBy { normalizePersonName(it.first.name) }
            )
            .map { it.first }
            .take(limit)
    }

    private fun normalizeSourceLabel(rawSource: String): String {
        return if (rawSource == FacultyProfile.SOURCE_YOUR_COURSE || rawSource == FacultyProfile.LEGACY_SOURCE_MY_COURSES) {
            FacultyProfile.SOURCE_YOUR_COURSE
        } else {
            rawSource.ifBlank { FacultyProfile.SOURCE_DIRECTORY }
        }
    }

    private fun joinDistinctTokens(first: String, second: String, separator: String = " • "): String {
        return listOf(first, second)
            .flatMap { it.split(separator) }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(separator)
    }

    private fun pickRicherDesignation(a: String, b: String): String {
        val cleanA = a.trim()
        val cleanB = b.trim()
        if (cleanA.equals("Course Faculty", ignoreCase = true) && cleanB.isNotBlank() && !cleanB.equals("Course Faculty", ignoreCase = true)) {
            return cleanB
        }
        if (cleanB.equals("Course Faculty", ignoreCase = true) && cleanA.isNotBlank() && !cleanA.equals("Course Faculty", ignoreCase = true)) {
            return cleanA
        }
        return cleanA.ifBlank { cleanB }
    }

    private fun pickRicherDepartment(
        existing: FacultyProfile,
        incoming: FacultyProfile
    ): String {
        val cleanA = existing.department.trim()
        val cleanB = incoming.department.trim()
        val aIsGeneric = cleanA.equals("SRMIST KTR", ignoreCase = true) || cleanA.equals("SRMIST", ignoreCase = true)
        val bIsGeneric = cleanB.equals("SRMIST KTR", ignoreCase = true) || cleanB.equals("SRMIST", ignoreCase = true)
        return when {
            cleanA.isBlank() -> cleanB
            cleanB.isBlank() -> cleanA
            // Official SRMIST Directory department always overrides the student-profile fallback on Tier 1
            existing.isYourCourse && !incoming.isYourCourse && !bIsGeneric -> cleanB
            !existing.isYourCourse && incoming.isYourCourse && !aIsGeneric -> cleanA
            aIsGeneric && !bIsGeneric -> cleanB
            else -> cleanA
        }
    }

    private fun mergeTwoProfiles(existing: FacultyProfile, incoming: FacultyProfile): FacultyProfile {
        val mergedSource = if (existing.isYourCourse || incoming.isYourCourse) {
            FacultyProfile.SOURCE_YOUR_COURSE
        } else {
            normalizeSourceLabel(existing.source)
        }
        val mergedName = if (existing.name.trim().length >= incoming.name.trim().length) {
            existing.name.trim()
        } else {
            incoming.name.trim()
        }
        val mergedEmail = existing.email.trim().ifBlank { incoming.email.trim() }
        val mergedUrl = existing.profileUrl.trim().ifBlank { incoming.profileUrl.trim() }
        val mergedCabin = joinDistinctTokens(existing.campusCabin, incoming.campusCabin)

        return existing.copy(
            name = mergedName,
            designation = pickRicherDesignation(existing.designation, incoming.designation),
            department = pickRicherDepartment(existing, incoming),
            campusCabin = mergedCabin,
            email = mergedEmail,
            phone = existing.phone.trim().ifBlank { incoming.phone.trim() },
            profileUrl = mergedUrl,
            source = mergedSource,
            courseContext = joinDistinctTokens(existing.courseContext, incoming.courseContext),
            courseCode = joinDistinctTokens(existing.courseCode, incoming.courseCode, ", "),
            courseTitle = joinDistinctTokens(existing.courseTitle, incoming.courseTitle, ", "),
            slot = joinDistinctTokens(existing.slot, incoming.slot, ", "),
            room = joinDistinctTokens(existing.room, incoming.room, ", "),
            normalizedKey = buildNormalizedKey(mergedName, mergedEmail, mergedUrl, existing.id)
        )
    }

    fun mergeAndDedupe(profiles: List<FacultyProfile>): List<FacultyProfile> {
        val entries = ArrayList<FacultyProfile>(profiles.size)
        val emailIndex = HashMap<String, Int>(profiles.size)
        val urlIndex = HashMap<String, Int>(profiles.size)
        val nameBuckets = HashMap<String, MutableList<Int>>(profiles.size)

        fun registerEntryIndices(idx: Int, p: FacultyProfile) {
            val eKey = p.email.trim().lowercase().takeIf { it.isNotBlank() }
            val uKey = p.profileUrl.trim().lowercase().trimEnd('/').takeIf { it.isNotBlank() }
            val nKey = canonicalPersonKey(p.name)
            if (eKey != null) emailIndex.putIfAbsent(eKey, idx)
            if (uKey != null) urlIndex.putIfAbsent(uKey, idx)
            if (nKey.isNotBlank()) {
                val bucket = nameBuckets.getOrPut(nKey) { ArrayList(2) }
                if (idx !in bucket) bucket.add(idx)
            }
        }

        for (raw in profiles) {
            val cleanName = raw.name.trim()
            if (cleanName.isBlank()) continue

            val item = raw.copy(
                name = cleanName,
                source = normalizeSourceLabel(raw.source),
                normalizedKey = buildNormalizedKey(cleanName, raw.email, raw.profileUrl, raw.id)
            )
            val urlKey = item.profileUrl.trim().lowercase().trimEnd('/').takeIf { it.isNotBlank() }
            val emailKey = item.email.trim().lowercase().takeIf { it.isNotBlank() }
            val nameKey = canonicalPersonKey(cleanName)

            val emailHit = if (emailKey != null) emailIndex[emailKey] else null
            val urlHit = if (emailHit == null && urlKey != null) {
                urlIndex[urlKey]?.takeIf { existingIdx ->
                    val exEmail = entries[existingIdx].email.trim().lowercase().takeIf { it.isNotBlank() }
                    emailKey == null || exEmail == null || emailKey == exEmail
                }
            } else {
                null
            }
            val matchIndex = emailHit ?: urlHit ?: if (nameKey.isNotBlank()) {
                nameBuckets[nameKey]?.firstOrNull { existingIdx ->
                    val existing = entries[existingIdx]
                    val exEmail = existing.email.trim().lowercase().takeIf { it.isNotBlank() }
                    val exUrl = existing.profileUrl.trim().lowercase().trimEnd('/').takeIf { it.isNotBlank() }
                    val urlConflict = urlKey != null && exUrl != null && urlKey != exUrl
                    val emailConflict = emailKey != null && exEmail != null && emailKey != exEmail
                    !urlConflict && !emailConflict
                } ?: -1
            } else {
                -1
            }

            if (matchIndex < 0) {
                val newIdx = entries.size
                entries += item
                registerEntryIndices(newIdx, item)
            } else {
                val merged = mergeTwoProfiles(entries[matchIndex], item)
                entries[matchIndex] = merged
                registerEntryIndices(matchIndex, merged)
            }
        }

        // Guarantee strictly unique "${source}_${normalizedKey}" across all returned entries for Compose LazyColumn safety
        val seenComposeKeys = HashSet<String>(entries.size)
        return entries.mapIndexed { idx, profile ->
            val baseKey = profile.normalizedKey.ifBlank { profile.id.trim().lowercase() }
            var uniqueKey = baseKey
            if (!seenComposeKeys.add("${profile.source}_$uniqueKey")) {
                val urlSuffix = profile.profileUrl.trim().lowercase().trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() }
                uniqueKey = listOfNotNull(baseKey, urlSuffix, profile.id.ifBlank { idx.toString() }).joinToString("_")
                while (!seenComposeKeys.add("${profile.source}_$uniqueKey")) {
                    uniqueKey = "${uniqueKey}_$idx"
                }
                profile.copy(normalizedKey = uniqueKey)
            } else if (profile.normalizedKey != uniqueKey) {
                profile.copy(normalizedKey = uniqueKey)
            } else {
                profile
            }
        }
    }

    private fun cleanCourseText(raw: String): String =
        raw.replace(Regex("""\s+"""), " ").trim()

    fun seedFromSnapshot(snapshot: AcademiaSnapshot): List<FacultyProfile> {
        val results = mutableListOf<FacultyProfile>()

        val slotsByCode = snapshot.timetable
            .filter { it.courseCode.isNotBlank() }
            .groupBy { it.courseCode.uppercase() }

        val roomByCode = slotsByCode.mapValues { (_, list) ->
            list.map { it.room.trim() }
                .filter { it.isNotBlank() && !it.equals("SRM Campus", ignoreCase = true) }
                .distinct()
                .joinToString(", ")
        }

        val slotCodeByCode = slotsByCode.mapValues { (_, list) ->
            list.map { it.slotCode.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")
        }

        snapshot.attendance.forEach { att ->
            val fac = cleanCourseText(att.resolvedFaculty)
            if (fac.isNotBlank()) {
                val code = cleanCourseText(att.courseCode)
                val title = cleanCourseText(att.courseTitle)
                val slot = cleanCourseText(att.slot).ifBlank { slotCodeByCode[code.uppercase()].orEmpty() }
                val room = cleanCourseText(att.room)
                    .takeIf { it.isNotBlank() && !it.equals("SRM Campus", ignoreCase = true) }
                    ?: roomByCode[code.uppercase()].orEmpty()
                results += FacultyProfile(
                    id = "att_${code}_${normalizePersonName(fac)}",
                    name = fac,
                    designation = "Course Faculty",
                    department = snapshot.profile.department.ifBlank { "SRMIST KTR" },
                    campusCabin = room.ifBlank { "SRMIST KTR" },
                    source = FacultyProfile.SOURCE_YOUR_COURSE,
                    courseContext = "$code • $title",
                    courseCode = code,
                    courseTitle = title,
                    slot = slot,
                    room = room
                )
            }
        }

        snapshot.marks.forEach { m ->
            val fac = cleanCourseText(m.facultyName)
            if (fac.isNotBlank()) {
                val code = cleanCourseText(m.courseCode)
                val title = cleanCourseText(m.courseTitle)
                val slot = slotCodeByCode[code.uppercase()].orEmpty()
                val room = roomByCode[code.uppercase()].orEmpty()
                results += FacultyProfile(
                    id = "marks_${code}_${normalizePersonName(fac)}",
                    name = fac,
                    designation = "Course Faculty",
                    department = snapshot.profile.department.ifBlank { "SRMIST KTR" },
                    campusCabin = room.ifBlank { "SRMIST KTR" },
                    source = FacultyProfile.SOURCE_YOUR_COURSE,
                    courseContext = "$code • $title",
                    courseCode = code,
                    courseTitle = title,
                    slot = slot,
                    room = room
                )
            }
        }

        snapshot.timetable.forEach { tt ->
            val fac = cleanCourseText(tt.facultyName)
            if (fac.isNotBlank()) {
                val code = cleanCourseText(tt.courseCode)
                val title = cleanCourseText(tt.courseTitle)
                val slot = cleanCourseText(tt.slotCode)
                val room = cleanCourseText(tt.room)
                    .takeIf { it.isNotBlank() && !it.equals("SRM Campus", ignoreCase = true) }
                    .orEmpty()
                results += FacultyProfile(
                    id = "tt_${code}_${normalizePersonName(fac)}",
                    name = fac,
                    designation = "Course Faculty",
                    department = snapshot.profile.department.ifBlank { "SRMIST KTR" },
                    campusCabin = room.ifBlank { "SRMIST KTR" },
                    source = FacultyProfile.SOURCE_YOUR_COURSE,
                    courseContext = "$code • $title",
                    courseCode = code,
                    courseTitle = title,
                    slot = slot,
                    room = room
                )
            }
        }

        val rawAdvisor = cleanCourseText(snapshot.profile.facultyAdvisor)
        if (rawAdvisor.isNotBlank() && rawAdvisor != "—" && rawAdvisor != "-") {
            val inlineEmail = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
                .find(rawAdvisor)?.value.orEmpty()
            val cleanedAdvisorName = rawAdvisor
                .replace(inlineEmail, "")
                .replace(Regex("""[\(\)\[\],;/]+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cleanedAdvisorName.length >= 2) {
                results += FacultyProfile(
                    id = "fa_${normalizePersonName(cleanedAdvisorName)}",
                    name = cleanedAdvisorName,
                    designation = "Faculty Advisor",
                    department = snapshot.profile.department.ifBlank { "SRMIST KTR" },
                    campusCabin = "SRMIST KTR",
                    email = inlineEmail,
                    source = FacultyProfile.SOURCE_YOUR_COURSE,
                    courseContext = "Faculty Advisor"
                )
            }
        }

        return mergeAndDedupe(results)
    }
}
