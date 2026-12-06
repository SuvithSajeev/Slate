/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.remote

import android.content.Context
import com.srm.academia.domain.FacultyProfile
import com.srm.academia.domain.FacultySearchEngine
import com.srm.academia.domain.PortalUrlSecurity
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup

data class FacultyLiveSearchResult(
    val profiles: List<FacultyProfile>,
    val errorMessage: String? = null
)

/**
 * Lightweight parser + on-demand client for SRMIST Staff Finder
 * (https://www.srmist.edu.in/staff-finder/ -> admin-ajax.php?action=list_faculties_default)
 * and single-profile detail hydration on tap.
 */
object FacultyDirectoryParser {

    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@(?:[A-Za-z0-9\-]+\.)*srmist\.edu\.in""", RegexOption.IGNORE_CASE)
    private val GENERIC_EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val NONCE_REGEX = Regex("""ajax_display\s*=\s*\{[^}]*"nonce"\s*:\s*"([^"]+)"""")
    private val HELPLINE_DIGITS = setOf("7026452645", "917026452645", "7026472647", "917026472647")

    private val LOC_REGEX = Regex("""<loc>\s*(?:<!\[CDATA\[)?\s*(https?://[^\]\s<]+)\s*(?:\]\]>)?\s*</loc>""", RegexOption.IGNORE_CASE)
    private val SLUG_PREFIXES = mapOf(
        "dr" to "Dr.",
        "prof" to "Prof.",
        "mr" to "Mr.",
        "mrs" to "Mrs.",
        "ms" to "Ms.",
        "miss" to "Miss",
        "er" to "Er.",
        "rev" to "Rev."
    )

    fun extractStaffFinderNonce(html: String): String {
        if (html.isBlank()) return ""
        return NONCE_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    fun parseSitemapIndexUrls(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        return LOC_REGEX.findAll(xml)
            .map { it.groupValues[1].trim() }
            .filter { url ->
                url.contains("faculties-sitemap", ignoreCase = true) &&
                    PortalUrlSecurity.isTrustedDirectoryUrl(url)
            }
            .distinct()
            .toList()
    }

    fun formatFacultyNameFromSlug(rawSlug: String): String {
        val cleanSlug = rawSlug.trim().trimEnd('/').substringAfterLast('/').trim()
        if (cleanSlug.length < 2) return ""
        val tokens = cleanSlug.split('-', '_').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ""
        return tokens.mapIndexed { index, raw ->
            val lower = raw.lowercase()
            if (index == 0 && SLUG_PREFIXES.containsKey(lower)) {
                SLUG_PREFIXES.getValue(lower)
            } else if (lower.length == 1 && lower[0].isLetter()) {
                lower.uppercase()
            } else {
                lower.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
            }
        }.joinToString(" ").trim()
    }

    fun parseFacultySitemapXml(xml: String): List<FacultyProfile> {
        if (xml.isBlank()) return emptyList()
        val found = ArrayList<FacultyProfile>(1024)
        val seenUrls = HashSet<String>(1024)
        for (match in LOC_REGEX.findAll(xml)) {
            val url = match.groupValues[1].trim()
            if (!PortalUrlSecurity.isTrustedDirectoryUrl(url)) continue
            if (!url.contains("/faculty/", ignoreCase = true) && !url.contains("/staff/", ignoreCase = true)) continue
            if (!seenUrls.add(url)) continue
            val slug = url.trimEnd('/').substringAfterLast('/')
            val displayName = formatFacultyNameFromSlug(slug)
            if (displayName.length < 3) continue
            found += FacultyProfile(
                id = "dir_${url.hashCode()}",
                name = displayName,
                campusCabin = "SRMIST",
                profileUrl = url,
                source = FacultyProfile.SOURCE_DIRECTORY
            )
        }
        return found
    }

    fun parseDirectoryHtml(html: String, maxResults: Int = MAX_LIVE_RESULTS): List<FacultyProfile> {
        if (html.isBlank() || maxResults <= 0) return emptyList()
        val doc = Jsoup.parse(html, "https://www.srmist.edu.in/")
        doc.select("script, style, nav, footer, header").remove()

        val found = mutableListOf<FacultyProfile>()
        val seenUrls = HashSet<String>()

        doc.select(".staff-card").forEach { card ->
            if (found.size >= maxResults) return@forEach
            val titleAnchor = card.selectFirst(".post-title a[href], h3 a[href], h2 a[href]")
                ?: card.selectFirst("a[href*=/faculty/], a[href*=/staff/]")
                ?: return@forEach
            val absHref = titleAnchor.absUrl("href").ifBlank { titleAnchor.attr("href") }
            if (!PortalUrlSecurity.isTrustedDirectoryUrl(absHref) || !seenUrls.add(absHref)) return@forEach

            val rawName = titleAnchor.text().replace(Regex("""\s+"""), " ").trim()
            if (rawName.length < 3) return@forEach

            val designation = card.selectFirst(".designation")?.text()?.trim().orEmpty()
            val department = card.selectFirst(".specialization_area, .department, .dept")?.text()?.trim().orEmpty()
            val email = card.selectFirst("a[href^=mailto:]")?.attr("href")
                ?.removePrefix("mailto:")?.substringBefore("?")?.trim()
                ?: EMAIL_REGEX.find(card.text())?.value.orEmpty()

            found += FacultyProfile(
                id = "dir_${absHref.hashCode()}",
                name = rawName,
                designation = designation,
                department = department,
                campusCabin = "SRMIST",
                email = email,
                profileUrl = absHref,
                source = FacultyProfile.SOURCE_DIRECTORY
            )
        }

        if (found.isNotEmpty()) return found.take(maxResults)

        doc.select("a[href*=/faculty/], a[href*=/staff/]").forEach { link ->
            if (found.size >= maxResults) return@forEach
            val absHref = link.absUrl("href").ifBlank { link.attr("href") }
            if (!PortalUrlSecurity.isTrustedDirectoryUrl(absHref) || !seenUrls.add(absHref)) return@forEach

            val container = link.closest("article, .card, .faculty-card, .staff-card, li, tr, div.wp-block-group, div")
            val rawName = link.selectFirst("h1, h2, h3, h4, .name, strong")?.text()?.trim()
                ?.ifBlank { link.text().trim() }
                ?: link.text().trim()
            val cleanName = rawName.replace(Regex("""\s+"""), " ").trim()
            if (cleanName.length < 3 || cleanName.equals("View Profile", true) || cleanName.equals("Read More", true)) {
                return@forEach
            }
            val blockText = container?.text()?.trim().orEmpty().ifBlank { cleanName }
            val email = container?.selectFirst("a[href^=mailto:]")?.attr("href")
                ?.removePrefix("mailto:")?.substringBefore("?")?.trim()
                ?: EMAIL_REGEX.find(blockText)?.value
                ?: ""

            found += FacultyProfile(
                id = "dir_${absHref.hashCode()}",
                name = cleanName,
                campusCabin = "SRMIST",
                email = email,
                profileUrl = absHref,
                source = FacultyProfile.SOURCE_DIRECTORY
            )
        }

        return found.take(maxResults)
    }

    private fun filterFacultyPhone(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        if (digits.length < 8) return ""
        if (HELPLINE_DIGITS.any { digits.endsWith(it) || digits == it }) return ""
        return raw.trim()
    }

    fun enrichProfileFromDetailHtml(base: FacultyProfile, html: String): FacultyProfile {
        if (html.isBlank()) return base
        val doc = Jsoup.parse(html, "https://www.srmist.edu.in/")

        val authorEmail = doc.selectFirst("meta[name=author]")?.attr("content")?.trim()
            ?.takeIf { EMAIL_REGEX.matches(it) }.orEmpty()

        val scopeRoot = doc.selectFirst(".elementor-location-single, main, article") ?: doc.body()
        scopeRoot?.select("script, style, nav, footer, header")?.remove()
        val bodyText = scopeRoot?.text().orEmpty()

        val headingName = scopeRoot?.selectFirst("h1, h2.elementor-heading-title")?.text()
            ?.replace(Regex("""\s+"""), " ")?.trim()
            ?.takeIf { it.length >= 3 && !it.contains("CAMPUS", true) && !it.contains("RESEARCH", true) }
            .orEmpty()

        val iconItems = scopeRoot?.select(".elementor-icon-list-item .elementor-icon-list-text")
            ?.map { it.text().trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        val mailto = scopeRoot?.selectFirst("a[href^=mailto:]")?.attr("href")
            ?.removePrefix("mailto:")?.substringBefore("?")?.trim().orEmpty()
        val iconEmail = iconItems.firstOrNull { EMAIL_REGEX.containsMatchIn(it) || GENERIC_EMAIL_REGEX.matches(it) }.orEmpty()
        val email = listOf(mailto, iconEmail, authorEmail, EMAIL_REGEX.find(bodyText)?.value.orEmpty(), GENERIC_EMAIL_REGEX.find(bodyText)?.value.orEmpty(), base.email)
            .firstOrNull { it.isNotBlank() && !it.contains("example.com", true) }
            .orEmpty()

        val tel = filterFacultyPhone(
            scopeRoot?.selectFirst("a[href^=tel:]")?.attr("href")?.removePrefix("tel:")?.trim().orEmpty()
        )
        val iconPhone = iconItems
            .firstOrNull { item -> !EMAIL_REGEX.containsMatchIn(item) && item.count(Char::isDigit) in 8..13 }
            ?.let(::filterFacultyPhone)
            .orEmpty()
        val phone = listOf(tel, iconPhone, base.phone).firstOrNull { it.isNotBlank() }.orEmpty()

        val baseDesignation = if (base.designation.equals("Course Faculty", ignoreCase = true)) "" else base.designation
        val designation = baseDesignation.ifBlank {
            iconItems.firstOrNull {
                it.length in 4..90 && (
                    it.contains("Professor", true) || it.contains("Lecturer", true) ||
                        it.contains("Head", true) || it.contains("Dean", true) || it.contains("Research", true)
                    )
            } ?: scopeRoot?.select("h2, h3, h4, p, span, li")
                ?.map { it.text().trim() }
                ?.firstOrNull {
                    it.length in 6..90 && (
                        it.contains("Professor", true) || it.contains("Lecturer", true) ||
                            it.contains("Head of", true) || it.contains("Dean", true)
                        )
                }.orEmpty()
        }.ifBlank { base.designation }

        val campusBlockRaw = Regex("""CAMPUS\s*:\s*([^\n\r]+)""", RegexOption.IGNORE_CASE)
            .find(scopeRoot?.text().orEmpty().replace("RESEARCH INTEREST", "\nRESEARCH INTEREST", ignoreCase = true))
            ?.groupValues?.getOrNull(1)
            ?.substringBefore("RESEARCH INTEREST")
            ?.trim()
            .orEmpty()

        val campusParts = campusBlockRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }

        val baseDept = if (base.department.equals("SRMIST KTR", ignoreCase = true) || base.department.equals("SRMIST", ignoreCase = true)) "" else base.department
        val department = baseDept.ifBlank {
            campusParts.firstOrNull {
                it.contains("Department", true) || it.contains("School", true) || it.contains("College", true)
            } ?: iconItems.firstOrNull {
                it != designation && !EMAIL_REGEX.containsMatchIn(it) && it.count(Char::isDigit) < 6 && it.length in 4..100
            }.orEmpty()
        }.ifBlank { base.department }

        val campusFromParts = campusParts.lastOrNull {
            it.contains("Chennai", true) || it.contains("Kattankulathur", true) ||
                it.contains("Ramapuram", true) || it.contains("Vadapalani", true) ||
                it.contains("Modinagar", true) || it.contains("Tiruchirappalli", true) ||
                it.contains("Baburayanpettai", true) || it.contains("Campus", true)
        }.orEmpty()

        val finalName = if (base.name.contains("Dr.", true) || base.name.contains("Prof.", true)) {
            if (headingName.length > base.name.length && !headingName.contains("CAMPUS", true)) headingName else base.name
        } else {
            headingName.ifBlank { base.name }
        }

        val updatedCabin = listOf(base.room, campusFromParts.ifBlank { base.campusCabin.ifBlank { "SRMIST KTR" } })
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        return base.copy(
            name = finalName,
            designation = designation,
            department = department,
            campusCabin = updatedCabin,
            email = email,
            phone = phone,
            normalizedKey = FacultySearchEngine.buildNormalizedKey(finalName, email, base.profileUrl, base.id)
        )
    }

    const val MAX_LIVE_RESULTS = 25
}

class FacultyDirectoryRepository(context: Context) {

    private val appContext = context.applicationContext
    private val directoryLock = Any()
    private val memoryDirectory = AtomicReference<List<FacultyProfile>?>(null)

    @Volatile
    private var cachedStaffFinderNonce: String = ""

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private suspend fun Call.awaitCancellableBody(): Result<String> = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) {
                    cont.resume(Result.failure(e))
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    val bodyResult = runCatching {
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        resp.body?.string().orEmpty()
                    }
                    if (!cont.isCancelled) {
                        cont.resume(bodyResult)
                    }
                }
            }
        })
    }

    private suspend fun fetchTrustedText(url: String): Result<String> {
        if (!PortalUrlSecurity.isTrustedDirectoryUrl(url)) {
            return Result.failure(IllegalArgumentException("Untrusted directory URL"))
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/xml,text/xml,text/html,*/*")
            .build()
        return client.newCall(req).awaitCancellableBody()
    }

    fun getEphemeralDirectory(): List<FacultyProfile> = memoryDirectory.get().orEmpty()

    fun clearEphemeralDirectory() {
        synchronized(directoryLock) {
            memoryDirectory.set(null)
            cachedStaffFinderNonce = ""
            // Ensure legacy persistent cache files do not linger across sessions
            runCatching {
                listOf("", ".bak", ".tmp").forEach { suffix ->
                    val legacy = File(appContext.filesDir, "$CACHE_STORE_NAME.json$suffix")
                    if (legacy.exists()) legacy.delete()
                }
            }
        }
    }

    private fun upsertEphemeralProfile(profile: FacultyProfile) {
        synchronized(directoryLock) {
            val current = memoryDirectory.get() ?: return
            val idx = current.indexOfFirst {
                (it.profileUrl.isNotBlank() && it.profileUrl == profile.profileUrl) ||
                    it.id == profile.id
            }
            if (idx >= 0) {
                val updated = current.toMutableList()
                updated[idx] = FacultySearchEngine.mergeAndDedupe(listOf(current[idx], profile))
                    .firstOrNull()
                    ?: profile
                memoryDirectory.set(updated)
            }
        }
    }

    suspend fun fetchFullDirectory(forceRefresh: Boolean = false): FacultyLiveSearchResult =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                val existing = memoryDirectory.get()
                if (!existing.isNullOrEmpty()) {
                    return@withContext FacultyLiveSearchResult(profiles = existing)
                }
            }

            val indexResult = fetchTrustedText(SITEMAP_INDEX_URL)
            if (indexResult.isFailure) {
                val msg = indexResult.exceptionOrNull()?.message?.ifBlank { null }
                    ?: "Offline or directory unreachable"
                return@withContext FacultyLiveSearchResult(
                    profiles = memoryDirectory.get().orEmpty(),
                    errorMessage = msg
                )
            }

            val discoveredSitemaps = FacultyDirectoryParser.parseSitemapIndexUrls(
                indexResult.getOrDefault("")
            ).ifEmpty { DEFAULT_FACULTY_SITEMAPS }

            val shardResults = coroutineScope {
                discoveredSitemaps.map { url ->
                    async { fetchTrustedText(url) }
                }.awaitAll()
            }

            val firstFailure = shardResults.firstOrNull { it.isFailure }?.exceptionOrNull()?.message
            val rawProfiles = shardResults
                .asSequence()
                .filter { it.isSuccess }
                .flatMap { res ->
                    FacultyDirectoryParser.parseFacultySitemapXml(res.getOrDefault("")).asSequence()
                }
                .toList()

            if (rawProfiles.isEmpty()) {
                return@withContext FacultyLiveSearchResult(
                    profiles = memoryDirectory.get().orEmpty(),
                    errorMessage = firstFailure ?: "Unable to load faculty directory"
                )
            }

            val merged = withContext(Dispatchers.Default) {
                FacultySearchEngine.mergeAndDedupe(rawProfiles)
            }
            synchronized(directoryLock) {
                memoryDirectory.set(merged)
            }
            FacultyLiveSearchResult(profiles = merged)
        }

    private suspend fun fetchStaffFinderNonce(): Result<String> {
        val url = "https://www.srmist.edu.in/staff-finder/"
        if (!PortalUrlSecurity.isTrustedDirectoryUrl(url)) {
            return Result.failure(IllegalArgumentException("Untrusted directory host"))
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,*/*")
            .build()
        return client.newCall(req).awaitCancellableBody().mapCatching { html ->
            val nonce = FacultyDirectoryParser.extractStaffFinderNonce(html)
            if (nonce.isBlank()) error("Missing directory token")
            cachedStaffFinderNonce = nonce
            nonce
        }
    }

    private suspend fun executeAjaxStaffSearch(cleanQuery: String, nonce: String): Result<String> {
        val ajaxUrl = "https://www.srmist.edu.in/wp-admin/admin-ajax.php"
        if (!PortalUrlSecurity.isTrustedDirectoryUrl(ajaxUrl)) {
            return Result.failure(IllegalArgumentException("Untrusted directory endpoint"))
        }
        val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
        val formBody = FormBody.Builder()
            .add("page", "1")
            .add("per_page", FacultyDirectoryParser.MAX_LIVE_RESULTS.toString())
            .add("formData", "campus=&college=&department=&faculty=$encodedQuery&facultyType=&designation=")
            .add("security", nonce)
            .add("action", "list_faculties_default")
            .build()
        val req = Request.Builder()
            .url(ajaxUrl)
            .post(formBody)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/json,*/*")
            .header("Referer", "https://www.srmist.edu.in/staff-finder/")
            .header("Origin", "https://www.srmist.edu.in")
            .build()
        return client.newCall(req).awaitCancellableBody()
    }

    suspend fun searchLiveDirectory(query: String): FacultyLiveSearchResult =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.length < MIN_LIVE_QUERY_LENGTH) {
                return@withContext FacultyLiveSearchResult(emptyList())
            }
            ensureActive()

            var nonce = cachedStaffFinderNonce.ifBlank {
                val nonceResult = fetchStaffFinderNonce()
                nonceResult.getOrElse { err ->
                    return@withContext FacultyLiveSearchResult(
                        profiles = emptyList(),
                        errorMessage = err.localizedMessage ?: "Offline or directory unreachable"
                    )
                }
            }
            ensureActive()

            var responseResult = executeAjaxStaffSearch(cleanQuery, nonce)
            var body = responseResult.getOrNull().orEmpty()

            if (responseResult.isFailure || body == "0" || body == "-1" || body.length < 20) {
                ensureActive()
                val refreshed = fetchStaffFinderNonce()
                if (refreshed.isSuccess) {
                    nonce = refreshed.getOrThrow()
                    responseResult = executeAjaxStaffSearch(cleanQuery, nonce)
                    body = responseResult.getOrNull().orEmpty()
                }
            }

            if (responseResult.isFailure) {
                return@withContext FacultyLiveSearchResult(
                    profiles = emptyList(),
                    errorMessage = responseResult.exceptionOrNull()?.localizedMessage ?: "Offline or directory unreachable"
                )
            }

            val parsed = withContext(Dispatchers.Default) {
                FacultyDirectoryParser.parseDirectoryHtml(body, FacultyDirectoryParser.MAX_LIVE_RESULTS)
                    .take(FacultyDirectoryParser.MAX_LIVE_RESULTS)
            }
            FacultyLiveSearchResult(profiles = parsed)
        }

    suspend fun fetchProfileDetailsIfNeeded(profile: FacultyProfile): FacultyProfile =
        withContext(Dispatchers.IO) {
            var working = profile
            if (working.profileUrl.isBlank()) {
                val directoryPool = memoryDirectory.get().orEmpty()
                val inMemoryBest = if (directoryPool.isNotEmpty()) {
                    FacultySearchEngine.rankMatches(working.name, directoryPool, limit = 5, alreadyDeduped = true).firstOrNull()
                } else {
                    null
                }
                if (inMemoryBest != null && inMemoryBest.profileUrl.isNotBlank()) {
                    working = FacultySearchEngine.mergeAndDedupe(listOf(working, inMemoryBest)).firstOrNull() ?: working
                } else {
                    val cleanNameQuery = FacultySearchEngine.stripHonorificsPreserveCase(working.name)
                    if (cleanNameQuery.length >= MIN_LIVE_QUERY_LENGTH) {
                        val liveMatches = searchLiveDirectory(cleanNameQuery).profiles
                        val best = FacultySearchEngine.rankMatches(working.name, liveMatches, limit = 5).firstOrNull()
                        if (best != null) {
                            working = FacultySearchEngine.mergeAndDedupe(listOf(working, best)).firstOrNull() ?: working
                        }
                    }
                }
            }

            val url = working.profileUrl
            if (url.isBlank() || !PortalUrlSecurity.isTrustedDirectoryUrl(url)) {
                return@withContext working
            }
            if (working.email.isNotBlank() &&
                working.department.isNotBlank() &&
                working.designation.isNotBlank() &&
                !working.designation.equals("Course Faculty", ignoreCase = true)
            ) {
                upsertEphemeralProfile(working)
                return@withContext working
            }

            val memoryMatch = memoryDirectory.get().orEmpty().firstOrNull {
                it.profileUrl == url && it.email.isNotBlank() && it.designation.isNotBlank()
            }
            if (memoryMatch != null) {
                return@withContext FacultySearchEngine.mergeAndDedupe(listOf(working, memoryMatch))
                    .firstOrNull()
                    ?: memoryMatch
            }

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Referer", "https://www.srmist.edu.in/staff-finder/")
                .build()
            val html = client.newCall(req).awaitCancellableBody().getOrDefault("")
            if (html.isBlank()) return@withContext working

            val enriched = withContext(Dispatchers.Default) {
                FacultyDirectoryParser.enrichProfileFromDetailHtml(working, html)
            }
            upsertEphemeralProfile(enriched)
            enriched
        }

    companion object {
        const val CACHE_STORE_NAME = "faculty_directory_cache"
        const val MIN_LIVE_QUERY_LENGTH = 3
        private const val SITEMAP_INDEX_URL = "https://www.srmist.edu.in/sitemap_index.xml"
        private val DEFAULT_FACULTY_SITEMAPS = listOf(
            "https://www.srmist.edu.in/faculties-sitemap.xml",
            "https://www.srmist.edu.in/faculties-sitemap2.xml",
            "https://www.srmist.edu.in/faculties-sitemap3.xml"
        )
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        fun cacheFile(context: Context): File = File(context.applicationContext.filesDir, "$CACHE_STORE_NAME.json")
    }
}
