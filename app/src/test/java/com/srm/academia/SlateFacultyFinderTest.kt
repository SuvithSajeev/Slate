package com.srm.academia

import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.data.remote.FacultyDirectoryParser
import com.srm.academia.data.remote.FacultyLiveSearchResult
import com.srm.academia.domain.FacultyFinderPipeline
import com.srm.academia.domain.FacultyProfile
import com.srm.academia.domain.FacultySearchEngine
import com.srm.academia.domain.PortalUrlSecurity
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlateFacultyFinderTest {

    @Test
    fun honorificAndInitialNormalizationHandlesPunctuationCleanly() {
        assertEquals("r subramanian", FacultySearchEngine.normalizePersonName("Dr. R. Subramanian"))
        assertEquals("subramanian", FacultySearchEngine.stripSingleLetterInitials(FacultySearchEngine.normalizePersonName("Prof. S. P. Subramanian")))
        assertEquals("k priya", FacultySearchEngine.normalizePersonName("Ms. K. Priya"))
    }

    @Test
    fun fuzzySearchRanksPrefixExactAndSpellingTyposFirst_andPreservesDistinctInitials() {
        val pool = listOf(
            FacultyProfile(id = "1", name = "Dr. M. Venkatesh", department = "ECE", source = FacultyProfile.SOURCE_DIRECTORY),
            FacultyProfile(
                id = "2",
                name = "Dr. R. Subramanian",
                department = "CSE",
                source = FacultyProfile.SOURCE_YOUR_COURSE,
                courseContext = "26CSE1001T • PPS",
                courseCode = "26CSE1001T",
                courseTitle = "PPS",
                slot = "A",
                room = "TP 402"
            ),
            FacultyProfile(id = "3", name = "Prof. Anitha Kumari", department = "Math", source = FacultyProfile.SOURCE_DIRECTORY),
            FacultyProfile(
                id = "idx_mr-a-sriram",
                name = "A Sriram",
                profileUrl = "https://www.srmist.edu.in/faculty/mr-a-sriram/",
                source = FacultyProfile.SOURCE_DIRECTORY
            ),
            FacultyProfile(
                id = "idx_dr-m-sriram",
                name = "Dr. M Sriram",
                profileUrl = "https://www.srmist.edu.in/faculty/dr-m-sriram/",
                source = FacultyProfile.SOURCE_DIRECTORY
            )
        )

        val exact = FacultySearchEngine.rankMatches("subramanian", pool)
        assertEquals("Dr. R. Subramanian", exact.first().name)

        val sriramMatches = FacultySearchEngine.rankMatches("sriram", pool)
        assertEquals(2, sriramMatches.size)

        val typoSub = FacultySearchEngine.rankMatches("subramanyan", pool)
        assertTrue(typoSub.isNotEmpty())
        assertEquals("Dr. R. Subramanian", typoSub.first().name)

        val typoVenk = FacultySearchEngine.rankMatches("venkatsh", pool)
        assertTrue(typoVenk.isNotEmpty())
        assertEquals("Dr. M. Venkatesh", typoVenk.first().name)

        val typoAni = FacultySearchEngine.rankMatches("antiha", pool)
        assertTrue(typoAni.isNotEmpty())
        assertEquals("Prof. Anitha Kumari", typoAni.first().name)
    }

    @Test
    fun tier1Tier2AndTier3MergeAndDedupeEnrichesEnrolledCourseCard() {
        val snapshot = AcademiaSnapshot(
            profile = StudentProfile(
                name = "Suvith",
                registerNumber = "RA2611003010001",
                program = "B.Tech",
                department = "Computing Technologies",
                semester = "Sem 1",
                batch = "1"
            ),
            attendance = listOf(
                SubjectAttendance(
                    courseCode = "21CSC101T",
                    courseTitle = "Object Oriented Design",
                    faculty = "Dr. Sriram A",
                    slot = "A",
                    room = "TP 504",
                    conductedHours = 20,
                    absentHours = 1
                )
            ),
            marks = emptyList(),
            timetable = listOf(
                TimetableSlot(
                    id = "1",
                    dayOrder = 1,
                    hourOrder = 1,
                    timeSlot = "08:00 - 08:50",
                    courseCode = "21CSC101T",
                    courseTitle = "Object Oriented Design",
                    room = "TP 504",
                    slotCode = "A",
                    facultyName = "Dr. Sriram A"
                )
            ),
            calendarDays = emptyList(),
            timeline = SemesterTimeline("Aug", "Dec", 1, 90, 20, 4)
        )

        val tier1 = FacultySearchEngine.seedFromSnapshot(snapshot)
        assertEquals(1, tier1.size)
        assertEquals(FacultyProfile.SOURCE_YOUR_COURSE, tier1.first().source)
        assertEquals("21CSC101T", tier1.first().courseCode)
        assertEquals("Object Oriented Design", tier1.first().courseTitle)
        assertEquals("A", tier1.first().slot)
        assertEquals("TP 504", tier1.first().room)

        // Cached / live SRMIST directory match using reversed initial ("A Sriram")
        val directoryEntry = FacultyProfile(
            id = "dir_1",
            name = "Prof. A. Sriram",
            designation = "Assistant Professor",
            department = "Electronics and Communication Engineering",
            campusCabin = "Kattankulathur - Chennai",
            email = "srirama@srmist.edu.in",
            phone = "044-12345678",
            profileUrl = "https://www.srmist.edu.in/faculty/mr-a-sriram/",
            source = FacultyProfile.SOURCE_DIRECTORY
        )

        val merged = FacultySearchEngine.mergeAndDedupe(tier1 + listOf(directoryEntry))
        assertEquals("Same professor from Tier 1 and Tier 2/3 must merge into 1 enriched card", 1, merged.size)
        val unified = merged.first()
        assertTrue(unified.isYourCourse)
        assertEquals(FacultyProfile.SOURCE_YOUR_COURSE, unified.source)
        assertEquals("Assistant Professor", unified.designation)
        assertEquals("Electronics and Communication Engineering", unified.department)
        assertEquals("srirama@srmist.edu.in", unified.email)
        assertEquals("https://www.srmist.edu.in/faculty/mr-a-sriram/", unified.profileUrl)
        assertEquals("21CSC101T", unified.courseCode)
        assertEquals("A", unified.slot)
        assertEquals("TP 504", unified.room)
    }

    @Test
    fun directoryUrlSecurityAndLiveHtmlCappingAt25Work() {
        assertTrue(PortalUrlSecurity.isTrustedDirectoryUrl("https://www.srmist.edu.in/staff-finder/"))
        assertTrue(PortalUrlSecurity.isTrustedDirectoryUrl("https://www.srmist.edu.in/wp-admin/admin-ajax.php"))
        assertTrue(PortalUrlSecurity.isTrustedDirectoryUrl("https://www.srmist.edu.in/faculty/mr-a-sriram/"))

        assertFalse(PortalUrlSecurity.isTrustedDirectoryUrl("http://www.srmist.edu.in/staff-finder/"))
        assertFalse(PortalUrlSecurity.isTrustedDirectoryUrl("https://www.srmist.edu.in.evil.com/faculty/test"))
        assertFalse(PortalUrlSecurity.isTrustedDirectoryUrl("https://www.srmist.edu.in@evil.com/phish"))
        assertFalse(PortalUrlSecurity.isTrustedDirectoryUrl("javascript:alert(1)"))

        // Verify strict 25-result cap on live directory HTML parsing
        val cardsHtml = buildString {
            append("<section class=\"staff-section\">")
            for (i in 1..40) {
                append(
                    """
                    <div class="staff-card">
                      <h3 class="post-title"><a href="https://www.srmist.edu.in/faculty/prof-$i/">Dr. Faculty $i</a></h3>
                      <div class="designation">Assistant Professor</div>
                      <div class="specialization_area">CSE</div>
                    </div>
                    """.trimIndent()
                )
            }
            append("</section>")
        }
        val parsedCapped = FacultyDirectoryParser.parseDirectoryHtml(cardsHtml)
        assertEquals(25, parsedCapped.size)
        assertEquals(25, FacultyDirectoryParser.MAX_LIVE_RESULTS)

        // Verify detail hydration ignores admission helpline and extracts clean metadata
        val realDetailHtml = """
            <html>
              <head><meta name="author" content="srirama@srmist.edu.in"/></head>
              <body>
                <header><a href="tel:+917026452645">+91 70 2645 2645</a></header>
                <div class="elementor-location-single">
                  <h2 class="elementor-heading-title">Dr. Sriram A</h2>
                  <ul class="elementor-icon-list-items">
                    <li class="elementor-icon-list-item"><span class="elementor-icon-list-text">Assistant Professor</span></li>
                    <li class="elementor-icon-list-item"><span class="elementor-icon-list-text">Electronics and Communication Engineering</span></li>
                    <li class="elementor-icon-list-item"><span class="elementor-icon-list-text">srirama@srmist.edu.in</span></li>
                  </ul>
                  <p>CAMPUS: Department of Electronics &amp; Communication, Faculty of Engineering &amp; Technology, Kattankulathur - Chennai</p>
                </div>
              </body>
            </html>
        """.trimIndent()

        val hydrated = FacultyDirectoryParser.enrichProfileFromDetailHtml(
            FacultyProfile(id = "idx_mr-a-sriram", name = "A Sriram", profileUrl = "https://www.srmist.edu.in/faculty/mr-a-sriram/"),
            realDetailHtml
        )
        assertEquals("Dr. Sriram A", hydrated.name)
        assertEquals("Assistant Professor", hydrated.designation)
        assertEquals("srirama@srmist.edu.in", hydrated.email)
        assertEquals("Kattankulathur - Chennai", hydrated.campusCabin)
        assertEquals("", hydrated.phone)
    }

    @Test
    fun sitemapParserExtractsAllFacultyProfilesAndFiltersUntrustedUrls() {
        val indexXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sitemapindex xmlns="http://www.srmist.edu.in">
              <sitemap><loc><![CDATA[https://www.srmist.edu.in/post-sitemap.xml]]></loc></sitemap>
              <sitemap><loc><![CDATA[https://www.srmist.edu.in/faculties-sitemap.xml]]></loc></sitemap>
              <sitemap><loc><![CDATA[https://www.srmist.edu.in/faculties-sitemap2.xml]]></loc></sitemap>
              <sitemap><loc>https://evil.com/faculties-sitemap3.xml</loc></sitemap>
            </sitemapindex>
        """.trimIndent()
        val sitemaps = FacultyDirectoryParser.parseSitemapIndexUrls(indexXml)
        assertEquals(
            listOf(
                "https://www.srmist.edu.in/faculties-sitemap.xml",
                "https://www.srmist.edu.in/faculties-sitemap2.xml"
            ),
            sitemaps
        )

        val sitemapXml = """
            <urlset>
              <url><loc><![CDATA[https://www.srmist.edu.in/faculty/dr-a-robert-singh/]]></loc></url>
              <url><loc><![CDATA[https://www.srmist.edu.in/faculty/prof-v-chitra/]]></loc></url>
              <url><loc>https://evil.com/faculty/phish-user/</loc></url>
            </urlset>
        """.trimIndent()
        val parsed = FacultyDirectoryParser.parseFacultySitemapXml(sitemapXml)
        assertEquals(2, parsed.size)
        assertEquals("Dr. A Robert Singh", parsed[0].name)
        assertEquals("Prof. V Chitra", parsed[1].name)
    }

    @Test
    fun seedFromSnapshotIncludesFacultyAdvisorAndMergesWithCourseFaculty() {
        val snapshot = AcademiaSnapshot(
            profile = StudentProfile(
                name = "Suvith",
                registerNumber = "RA2611003010001",
                program = "B.Tech",
                department = "Computing Technologies",
                semester = "Sem 1",
                batch = "1",
                facultyAdvisor = "Dr. Sriram A"
            ),
            attendance = listOf(
                SubjectAttendance(
                    courseCode = "21CSC101T",
                    courseTitle = "Object Oriented Design",
                    faculty = "Dr. Sriram A",
                    slot = "A",
                    room = "TP 504",
                    conductedHours = 20,
                    absentHours = 1
                ),
                SubjectAttendance(
                    courseCode = "21CSC102T",
                    courseTitle = "Computer Networks",
                    faculty = "Dr. Meena K",
                    slot = "B",
                    room = "UB 201",
                    conductedHours = 18,
                    absentHours = 0
                )
            ),
            marks = emptyList(),
            timetable = emptyList(),
            calendarDays = emptyList(),
            timeline = SemesterTimeline("Aug", "Dec", 1, 90, 20, 4)
        )

        val seeded = FacultySearchEngine.seedFromSnapshot(snapshot)
        assertEquals(2, seeded.size)
        val faCourse = seeded.first { it.name.contains("Sriram") }
        assertTrue(faCourse.courseContext.contains("Faculty Advisor"))
        assertEquals("21CSC101T", faCourse.courseCode)

        // Dedicated non-teaching FA still appears in Tier 1
        val separateFaSnapshot = snapshot.copy(
            profile = snapshot.profile.copy(facultyAdvisor = "Prof. Kavitha R")
        )
        val seededSeparate = FacultySearchEngine.seedFromSnapshot(separateFaSnapshot)
        assertEquals(3, seededSeparate.size)
        assertTrue(seededSeparate.any { it.name == "Prof. Kavitha R" && it.designation == "Faculty Advisor" })
    }

    @Test
    fun pipelineLoadsFullDirectoryOnDemandFiltersClientSideAndClearsOnStop() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val tier1Flow = MutableStateFlow(
                listOf(
                    FacultyProfile(
                        id = "t1_anand",
                        name = "Dr. S. Anand",
                        department = "CSE",
                        campusCabin = "UB 302",
                        source = FacultyProfile.SOURCE_YOUR_COURSE,
                        courseContext = "21CSC201J • Data Structures",
                        courseCode = "21CSC201J",
                        courseTitle = "Data Structures",
                        slot = "B",
                        room = "UB 302"
                    ),
                    FacultyProfile(
                        id = "fa_kavitha",
                        name = "Prof. Kavitha R",
                        designation = "Faculty Advisor",
                        department = "Computing Technologies",
                        campusCabin = "TP 410",
                        email = "kavithar@srmist.edu.in",
                        source = FacultyProfile.SOURCE_YOUR_COURSE,
                        courseContext = "Faculty Advisor"
                    )
                )
            )

            val fullFetchCount = AtomicInteger(0)
            val repoClearedCount = AtomicInteger(0)
            val fetchGate = CompletableDeferred<Unit>()
            val allSixty = (1..60).map { idx ->
                FacultyProfile(
                    id = "dir_$idx",
                    name = if (idx == 42) "Dr. Subramanian K" else "Dr. Directory Faculty $idx",
                    designation = if (idx == 42) "Associate Professor" else "",
                    department = if (idx == 42) "Biotechnology" else "ECE",
                    campusCabin = if (idx == 42) "Bio Block 204" else "SRMIST KTR",
                    email = if (idx == 42) "subramaniank@srmist.edu.in" else "",
                    profileUrl = "https://www.srmist.edu.in/faculty/doc-$idx/",
                    source = FacultyProfile.SOURCE_DIRECTORY
                )
            }

            val pipeline = FacultyFinderPipeline(
                scope = scope,
                tier1ProfilesFlow = tier1Flow.map { it },
                fetchFullDirectory = {
                    fullFetchCount.incrementAndGet()
                    fetchGate.await()
                    FacultyLiveSearchResult(profiles = allSixty)
                },
                fetchProfileDetails = { p ->
                    p.copy(email = "details@srmist.edu.in", designation = "Professor")
                },
                clearRepositoryEphemeral = { repoClearedCount.incrementAndGet() },
                ioDispatcher = Dispatchers.Default,
                defaultDispatcher = Dispatchers.Default,
                debounceMs = 0L
            )

            // Tier 1 course faculty + FA are available immediately before directory opens
            withTimeoutPoll { pipeline.uiState.value.results.size == 2 }
            assertEquals(2, pipeline.uiState.value.enrolledCount)

            // Opening Faculty Finder loads full directory in memory
            pipeline.ensureDirectoryLoaded()
            withTimeoutPoll { pipeline.uiState.value.isLoadingDirectory }
            // Tier 1 stays visible while loading
            assertEquals(2, pipeline.uiState.value.results.size)

            fetchGate.complete(Unit)
            withTimeoutPoll {
                !pipeline.uiState.value.isLoadingDirectory &&
                    pipeline.uiState.value.isDirectoryLoaded &&
                    pipeline.uiState.value.results.size == 62
            }
            assertEquals(1, fullFetchCount.get())
            assertEquals(60, pipeline.uiState.value.directoryCount)

            // Subsequent reopen in same session reuses in-memory directory without re-fetching
            pipeline.ensureDirectoryLoaded()
            delay(40L)
            assertEquals(1, fullFetchCount.get())

            // Instant client-side filtering across name, dept, cabin, email without hitting network
            pipeline.updateQuery("Biotechnology")
            withTimeoutPoll { pipeline.uiState.value.results.size == 1 && pipeline.uiState.value.results.first().name == "Dr. Subramanian K" }

            pipeline.updateQuery("Bio Block 204")
            withTimeoutPoll { pipeline.uiState.value.results.size == 1 && pipeline.uiState.value.results.first().name == "Dr. Subramanian K" }

            pipeline.updateQuery("kavithar@srmist.edu.in")
            withTimeoutPoll { pipeline.uiState.value.results.size == 1 && pipeline.uiState.value.results.first().name == "Prof. Kavitha R" }

            assertEquals("Client-side search must not trigger extra network fetches", 1, fullFetchCount.get())

            // Detail tap enriches profile
            pipeline.updateQuery("Faculty 1")
            withTimeoutPoll { pipeline.uiState.value.results.any { it.name == "Dr. Directory Faculty 1" } }
            val tapped = pipeline.uiState.value.results.first { it.name == "Dr. Directory Faculty 1" }
            pipeline.selectFaculty(tapped)
            withTimeoutPoll { !pipeline.uiState.value.isLoadingDetails && pipeline.uiState.value.selectedFaculty?.email == "details@srmist.edu.in" }
            assertNotNull(pipeline.uiState.value.selectedFaculty)
            assertEquals("Professor", pipeline.uiState.value.selectedFaculty?.designation)

            // Verify every card has a unique Compose key "${source}_${normalizedKey}"
            val keys = pipeline.uiState.value.results.map { "${it.source}_${it.normalizedKey}" }
            assertEquals(keys.size, keys.distinct().size)

            // Simulate ON_STOP -> clears ephemeral full directory while preserving Tier 1 (course + FA)
            pipeline.clearEphemeralDirectory()
            withTimeoutPoll {
                !pipeline.uiState.value.isDirectoryLoaded &&
                    pipeline.uiState.value.directoryCount == 0 &&
                    pipeline.uiState.value.results.size == 2
            }
            assertEquals(1, repoClearedCount.get())

            // Next open fetches fresh again
            pipeline.ensureDirectoryLoaded()
            withTimeoutPoll { pipeline.uiState.value.isDirectoryLoaded }
            assertEquals(2, fullFetchCount.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun offlineDirectoryFailurePreservesCourseFacultyAndFaAndAllowsRetry() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val tier1Flow = MutableStateFlow(
                listOf(
                    FacultyProfile(
                        id = "fa_meena",
                        name = "Dr. Meena K",
                        designation = "Faculty Advisor",
                        source = FacultyProfile.SOURCE_YOUR_COURSE,
                        courseContext = "Faculty Advisor"
                    )
                )
            )
            var shouldFail = true
            val pipeline = FacultyFinderPipeline(
                scope = scope,
                tier1ProfilesFlow = tier1Flow.map { it },
                fetchFullDirectory = {
                    if (shouldFail) {
                        FacultyLiveSearchResult(emptyList(), errorMessage = "Offline")
                    } else {
                        FacultyLiveSearchResult(
                            profiles = listOf(
                                FacultyProfile(
                                    id = "dir_99",
                                    name = "Dr. Rajesh P",
                                    profileUrl = "https://www.srmist.edu.in/faculty/dr-rajesh-p/",
                                    source = FacultyProfile.SOURCE_DIRECTORY
                                )
                            )
                        )
                    }
                },
                fetchProfileDetails = { it },
                ioDispatcher = Dispatchers.Default,
                defaultDispatcher = Dispatchers.Default,
                debounceMs = 0L
            )

            pipeline.ensureDirectoryLoaded()
            withTimeoutPoll {
                !pipeline.uiState.value.isLoadingDirectory &&
                    pipeline.uiState.value.directoryLoadError != null &&
                    pipeline.uiState.value.results.size == 1
            }
            assertEquals("Dr. Meena K", pipeline.uiState.value.results.first().name)

            shouldFail = false
            pipeline.retryDirectoryLoad()
            withTimeoutPoll {
                pipeline.uiState.value.isDirectoryLoaded &&
                    pipeline.uiState.value.directoryLoadError == null &&
                    pipeline.uiState.value.results.size == 2
            }
        } finally {
            scope.cancel()
        }
    }

    private suspend fun withTimeoutPoll(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Condition did not become true within ${timeoutMs}ms")
            }
            delay(15L)
        }
    }
}
