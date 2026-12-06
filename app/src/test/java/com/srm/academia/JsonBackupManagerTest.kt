package com.srm.academia

import com.srm.academia.data.local.JsonBackupManager
import com.srm.academia.data.local.SlateAtomicFileStore
import com.srm.academia.data.local.SlatePreferencesBackup
import com.srm.academia.data.local.SlateUnifiedVaultPayload
import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.local.VaultBillReminderDto
import com.srm.academia.data.local.VaultExpenseDto
import com.srm.academia.data.local.VaultSplitDto
import com.srm.academia.data.local.VaultSubtaskDto
import com.srm.academia.data.local.VaultTaskItemDto
import com.srm.academia.data.local.VaultTaskListDto
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.domain.ReminderCadenceConfig
import com.srm.academia.domain.ReminderCadenceMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonBackupManagerTest {

    private fun buildSampleSnapshot(): AcademiaSnapshot = AcademiaSnapshot(
        profile = StudentProfile(
            name = "Test Student",
            registerNumber = "RA2611003010999",
            program = "B.Tech",
            department = "CSE",
            semester = "Sem 1",
            batch = "B1",
            email = "test@srmist.edu.in"
        ),
        attendance = listOf(
            SubjectAttendance(
                courseCode = "26CSE1001T",
                courseTitle = "Programming for Problem Solving",
                faculty = "Dr. S. Anand",
                slot = "A",
                room = "TP-301",
                conductedHours = 30,
                absentHours = 3,
                credits = 4.0,
                facultyName = "Dr. S. Anand"
            )
        ),
        marks = listOf(
            SubjectMarks(
                courseCode = "26CSE1001T",
                courseTitle = "Programming for Problem Solving",
                credits = 4.0,
                components = listOf(MarkComponent("CLA-1", 18.0, 20.0)),
                facultyName = "Dr. S. Anand"
            )
        ),
        timetable = listOf(
            TimetableSlot(
                id = "s1",
                dayOrder = 1,
                hourOrder = 1,
                timeSlot = "08:00 - 08:50",
                courseCode = "26CSE1001T",
                courseTitle = "Programming for Problem Solving",
                room = "TP-301",
                slotCode = "A",
                status = ClassStatus.UPCOMING,
                facultyName = "Dr. S. Anand"
            )
        ),
        calendarDays = listOf(
            CalendarDayOrder(
                dayOfMonth = 6,
                monthLabel = "Dec",
                dayOrder = 2,
                isHoliday = false,
                isWeekend = false,
                isToday = true,
                year = 2026,
                month = 12
            )
        ),
        timeline = SemesterTimeline("Sem Start", "Dec 7", 1, 90, 60, 0),
        lastSyncedEpochMs = 1_765_000_000_000L,
        isSampleData = false
    )

    @Test
    fun legacyAcademiaOnlyBackup_remainsBackwardsCompatible() {
        val sample = buildSampleSnapshot()
        val rawJson = JsonBackupManager.exportToJson(sample)
        val importedResult = JsonBackupManager.importFromJson(rawJson)

        assertTrue(importedResult.isSuccess)
        val imported = importedResult.getOrThrow()
        assertEquals(sample.profile.registerNumber, imported.profile.registerNumber)
        assertEquals(sample.attendance.size, imported.attendance.size)
        assertEquals("Dr. S. Anand", imported.attendance.first().facultyName)
        assertEquals(sample.marks.size, imported.marks.size)
        assertEquals(sample.timetable.size, imported.timetable.size)
        assertFalse(imported.isSampleData)

        val fullBundleMeta = JsonBackupManager.importFullBackupFromJson(rawJson).getOrThrow()
        assertFalse(fullBundleMeta.isUnifiedBundle)
        assertNull(fullBundleMeta.vault)
        assertNull(fullBundleMeta.preferences)
    }

    @Test
    fun unifiedFullBackup_strictRoundTripExportWipeAndImportRestoresAllFourModules() {
        val academia = buildSampleSnapshot()
        val vault = SlateUnifiedVaultPayload(
            schemaVersion = 2,
            updatedAt = 1_765_000_123_000L,
            lists = listOf(
                VaultTaskListDto(id = "default", name = "My Tasks", sortOption = TaskSortOption.DATE.name, createdAt = 100L),
                VaultTaskListDto(id = "exams", name = "Exams", sortOption = TaskSortOption.STARRED_RECENTLY.name, createdAt = 200L)
            ),
            tasks = listOf(
                VaultTaskItemDto(
                    id = "t1",
                    listId = "exams",
                    title = "Submit EEE Assignment",
                    details = "Chapter 4 problems",
                    isCompleted = false,
                    isStarred = true,
                    dueDateMillis = 1_766_500_000_000L,
                    reminderTimeMinutes = 570,
                    recurrence = TaskRecurrence.WEEKLY.name,
                    subtasks = listOf(VaultSubtaskDto(id = "sub1", title = "Scan PDF", isCompleted = true)),
                    createdAt = 300L,
                    reminderCadenceOverride = ReminderCadenceConfig(
                        mode = ReminderCadenceMode.REPEATING_INTERVAL,
                        repeatIntervalHours = 4
                    )
                )
            ),
            selectedListId = "exams",
            expenses = listOf(
                VaultExpenseDto(
                    id = "e1",
                    title = "Java Cafe",
                    amount = 140.0,
                    category = ExpenseCategory.FOOD_CANTEEN.name,
                    paymentMode = PaymentMode.UPI.name,
                    timestamp = 400L,
                    deductedFromWallet = true
                )
            ),
            splits = listOf(
                VaultSplitDto(
                    id = "s1",
                    friendName = "Hanzel",
                    description = "Mandi",
                    amount = 199.0,
                    direction = SplitDirection.OWED_TO_ME.name,
                    isSettled = false,
                    createdAt = 500L,
                    dueDateMillis = 1_766_700_000_000L,
                    reminderEnabled = true,
                    reminderTimeMinutes = 1080,
                    reminderCadenceOverride = ReminderCadenceConfig(
                        mode = ReminderCadenceMode.OFF_AT_DEADLINE_ONLY
                    )
                )
            ),
            billReminders = listOf(
                VaultBillReminderDto(
                    id = "b1",
                    title = "WiFi Recharge",
                    amount = 799.0,
                    type = FinancialReminderType.PAY_BILL.name,
                    dueDateMillis = 1_766_000_000_000L,
                    reminderTimeMinutes = 540,
                    recurrence = BillRecurrence.MONTHLY.name,
                    isPaidOrCompleted = false,
                    createdAt = 600L,
                    reminderCadenceOverride = ReminderCadenceConfig(
                        mode = ReminderCadenceMode.MILESTONE_OFFSETS,
                        milestoneOffsetMinutes = listOf(720, 60)
                    )
                )
            ),
            upiBalance = 2450.0,
            cashBalance = 600.0,
            monthlyBudget = 8000.0,
            messMenu = listOf(
                DayMessMenu(
                    dayOfWeek = 7,
                    breakfast = listOf("Chole Bhature", "Idli"),
                    lunch = listOf("Veg Biryani"),
                    snacks = listOf("Samosa"),
                    dinner = listOf("Chapati")
                )
            ),
            globalReminderCadence = ReminderCadenceConfig(
                mode = ReminderCadenceMode.MILESTONE_OFFSETS,
                milestoneOffsetMinutes = listOf(1440, 360, 60)
            ),
            preClassRemindersEnabled = true,
            ongoingClassNotificationEnabled = false,
            attendanceUpdatesEnabled = true,
            taskMoneyDeadlinesEnabled = true
        )
        val preferences = SlatePreferencesBackup(
            appearanceMode = "DARK",
            themePreset = "ROYAL_VIOLET",
            inAppLogoMode = "DARK_BADGE",
            launcherIconMode = "LIGHT",
            hapticFeedbackEnabled = false,
            dayOrderScheduleMode = "STANDARD_MANUAL",
            semesterStartDateIso = "2026-08-03",
            customApiBaseUrl = "https://custom.example.com",
            globalReminderCadence = vault.globalReminderCadence,
            preClassRemindersEnabled = true,
            ongoingClassNotificationEnabled = false,
            attendanceUpdatesEnabled = true,
            taskMoneyDeadlinesEnabled = true
        )

        // 1. Export full slate_backup.json
        val exportedJson = JsonBackupManager.exportFullBackupToJson(academia, vault, preferences)
        assertTrue(exportedJson.contains("\"academia\""))
        assertTrue(exportedJson.contains("\"vault\""))
        assertTrue(exportedJson.contains("\"preferences\""))
        assertTrue(exportedJson.contains("Submit EEE Assignment"))
        assertTrue(exportedJson.contains("Hanzel"))
        assertTrue(exportedJson.contains("ROYAL_VIOLET"))

        // 2. Simulate wiping local atomic vault directory cleanly
        val tempDir = File(System.getProperty("java.io.tmpdir"), "slate_backup_roundtrip_${System.nanoTime()}")
        try {
            val store = SlateAtomicFileStore(tempDir)
            assertNull(store.readValidated("unified_vault", SlateVaultCodec::isValidJsonElement))

            // 3. Re-import exported JSON and verify all 4 sections + nested domain conversions
            val imported = JsonBackupManager.importFullBackupFromJson(exportedJson).getOrThrow()
            assertTrue(imported.isUnifiedBundle)
            assertNotNull(imported.vault)
            assertNotNull(imported.preferences)

            // Academia checks
            assertEquals("RA2611003010999", imported.academia.profile.registerNumber)
            assertEquals(1, imported.academia.attendance.size)
            assertEquals(1, imported.academia.marks.size)
            assertEquals(1, imported.academia.timetable.size)
            assertEquals(1, imported.academia.calendarDays.size)
            assertEquals("Dr. S. Anand", imported.academia.marks.first().facultyName)
            assertFalse(imported.academia.isSampleData)

            // Tasks & Reminders checks (including domain conversion)
            val restoredVault = imported.vault!!
            assertEquals(2, restoredVault.lists.size)
            assertEquals("exams", restoredVault.selectedListId)
            val domainTask = with(SlateVaultCodec) { restoredVault.tasks.first().toDomain() }
            assertNotNull(domainTask)
            assertEquals("Submit EEE Assignment", domainTask!!.title)
            assertEquals("Chapter 4 problems", domainTask.details)
            assertTrue(domainTask.isStarred)
            assertEquals(1_766_500_000_000L, domainTask.dueDateMillis)
            assertEquals(570, domainTask.reminderTimeMinutes)
            assertEquals(1, domainTask.subtasks.size)
            assertEquals(ReminderCadenceMode.REPEATING_INTERVAL, domainTask.reminderCadenceOverride?.mode)
            assertEquals(4, domainTask.reminderCadenceOverride?.repeatIntervalHours)

            // Money & Splits checks (including domain conversion)
            assertEquals(2450.0, restoredVault.upiBalance, 0.001)
            assertEquals(600.0, restoredVault.cashBalance, 0.001)
            assertEquals(8000.0, restoredVault.monthlyBudget!!, 0.001)
            val domainExpense = with(SlateVaultCodec) { restoredVault.expenses.first().toDomain() }
            assertEquals("Java Cafe", domainExpense!!.title)
            assertEquals(140.0, domainExpense.amount, 0.001)
            val domainSplit = with(SlateVaultCodec) { restoredVault.splits.first().toDomain() }
            assertEquals("Hanzel", domainSplit!!.friendName)
            assertEquals(199.0, domainSplit.amount, 0.001)
            assertEquals(1_766_700_000_000L, domainSplit.dueDateMillis)
            assertTrue(domainSplit.reminderEnabled)
            assertEquals(ReminderCadenceMode.OFF_AT_DEADLINE_ONLY, domainSplit.reminderCadenceOverride?.mode)
            val domainBill = with(SlateVaultCodec) { restoredVault.billReminders.first().toDomain() }
            assertEquals("WiFi Recharge", domainBill!!.title)
            assertEquals(listOf(720, 60), domainBill.reminderCadenceOverride?.milestoneOffsetMinutes)

            // Mess Menu check
            assertEquals("Chole Bhature", restoredVault.messMenu.first().breakfast.first())

            // App Preferences checks
            val restoredPrefs = imported.preferences!!
            assertEquals("DARK", restoredPrefs.appearanceMode)
            assertEquals("ROYAL_VIOLET", restoredPrefs.themePreset)
            assertEquals("DARK_BADGE", restoredPrefs.inAppLogoMode)
            assertEquals("LIGHT", restoredPrefs.launcherIconMode)
            assertEquals(false, restoredPrefs.hapticFeedbackEnabled)
            assertEquals("STANDARD_MANUAL", restoredPrefs.dayOrderScheduleMode)
            assertEquals("2026-08-03", restoredPrefs.semesterStartDateIso)
            assertEquals("https://custom.example.com", restoredPrefs.customApiBaseUrl)
            assertEquals(listOf(1440, 360, 60), restoredPrefs.globalReminderCadence?.milestoneOffsetMinutes)
            assertEquals(true, restoredPrefs.preClassRemindersEnabled)
            assertEquals(false, restoredPrefs.ongoingClassNotificationEnabled)
            assertEquals(true, restoredPrefs.attendanceUpdatesEnabled)
            assertEquals(true, restoredPrefs.taskMoneyDeadlinesEnabled)

            // Verify atomic disk store accepts encoded unified vault cleanly after wipe
            assertTrue(store.writeAtomic("unified_vault", SlateVaultCodec.encodeUnifiedVault(restoredVault)))
            val reloaded = SlateVaultCodec.decodeUnifiedVault(
                store.readValidated("unified_vault", SlateVaultCodec::isValidJsonElement)!!
            )
            assertNotNull(reloaded)
            assertEquals(1, reloaded!!.tasks.size)
            assertEquals(1, reloaded.splits.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
