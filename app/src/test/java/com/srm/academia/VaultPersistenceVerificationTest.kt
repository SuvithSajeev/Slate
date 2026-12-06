package com.srm.academia

import com.srm.academia.data.local.SlateAtomicFileStore
import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.local.SlateVaultCodec.toDto
import com.srm.academia.data.local.SlateVaultCodec.toDomain
import com.srm.academia.data.local.SlateUnifiedVaultPayload
import com.srm.academia.data.local.VaultTaskListDto
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.DayMessMenu
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.SubtaskItem
import com.srm.academia.data.model.TaskItem
import com.srm.academia.data.model.TaskList
import com.srm.academia.data.model.TaskRecurrence
import com.srm.academia.data.model.TaskSortOption
import com.srm.academia.data.model.WalletBalances
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultPersistenceVerificationTest {

    @Test
    fun atomicFileStore_writesAndRecoversFromBackupWhenLiveCorrupted() {
        val tempDir = Files.createTempDirectory("slate_vault_test_").toFile()
        try {
            val store = SlateAtomicFileStore(tempDir)

            val payloadV1 = """{"version":1,"item":"first"}"""
            assertTrue(store.writeAtomic("tasks_store", payloadV1))
            val readV1 = store.readValidated("tasks_store", SlateVaultCodec::isValidJsonElement)
            assertEquals(payloadV1, readV1)

            val payloadV2 = """{"version":2,"item":"second"}"""
            assertTrue(store.writeAtomic("tasks_store", payloadV2))

            // Simulate sudden mid-write corruption of live file
            val liveFile = File(tempDir, "tasks_store.json")
            liveFile.writeText("{corrupted-json", Charsets.UTF_8)

            // Recovery should fall back seamlessly to .json.bak (payloadV1) and heal liveFile
            val recovered = store.readValidated("tasks_store", SlateVaultCodec::isValidJsonElement)
            assertEquals(payloadV1, recovered)
            assertEquals(payloadV1, liveFile.readText(Charsets.UTF_8))

            // If both live & bak are blank/corrupt, validator rejects cleanly
            liveFile.writeText("{bad", Charsets.UTF_8)
            File(tempDir, "tasks_store.json.bak").writeText("{also-bad", Charsets.UTF_8)
            assertNull(store.readValidated("tasks_store", SlateVaultCodec::isValidJsonElement))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun unifiedVaultCodec_roundTripsTasksMoneyBalancesAndMessMenu() {
        val lists = listOf(
            TaskList("my_tasks", "My Tasks", TaskSortOption.DATE, 100L),
            TaskList("sem_exams", "Exams", TaskSortOption.STARRED_RECENTLY, 200L)
        )
        val tasks = listOf(
            TaskItem(
                id = "t1",
                listId = "sem_exams",
                title = "OS Viva",
                details = "Modules 1-4",
                isCompleted = false,
                isStarred = true,
                starredAt = 500L,
                dueDateMillis = 1_796_601_600_000L,
                reminderTimeMinutes = 9 * 60 + 30,
                recurrence = TaskRecurrence.WEEKLY,
                sortOrder = 0,
                subtasks = listOf(SubtaskItem("sub1", "Prepare slides", isCompleted = true)),
                createdAt = 300L
            )
        )
        val expenses = listOf(
            ExpenseItem(
                id = "e1",
                title = "Foodys Lunch",
                amount = 180.0,
                category = ExpenseCategory.FOOD_CANTEEN,
                paymentMode = PaymentMode.UPI,
                timestamp = 1_796_600_000_000L,
                deductedFromWallet = true
            )
        )
        val splits = listOf(
            SplitItem(
                id = "sp1",
                friendName = "Rohan",
                description = "Printouts",
                amount = 90.0,
                direction = SplitDirection.OWED_TO_ME,
                isSettled = false,
                createdAt = 1_796_500_000_000L,
                dueDateMillis = 1_796_700_000_000L,
                reminderEnabled = true,
                reminderTimeMinutes = 18 * 60
            )
        )
        val bills = listOf(
            BillReminderItem(
                id = "b1",
                title = "Hostel WiFi",
                amount = 499.0,
                type = FinancialReminderType.PAY_BILL,
                dueDateMillis = 1_796_800_000_000L,
                reminderTimeMinutes = 10 * 60,
                recurrence = BillRecurrence.MONTHLY,
                isPaidOrCompleted = false,
                createdAt = 1_796_400_000_000L
            )
        )
        val customMenu = listOf(
            DayMessMenu(
                dayOfWeek = 1,
                breakfast = listOf("Masala Dosa", "Filter Coffee"),
                lunch = listOf("Veg Biryani"),
                snacks = listOf("Samosa"),
                dinner = listOf("Paneer Butter Masala")
            )
        )

        val payload = SlateUnifiedVaultPayload(
            schemaVersion = 2,
            updatedAt = 9_999L,
            lists = lists.map { VaultTaskListDto(it.id, it.name, it.sortOption.name, it.createdAt) },
            tasks = with(SlateVaultCodec) { tasks.map { it.toDto() } },
            selectedListId = "sem_exams",
            expenses = with(SlateVaultCodec) { expenses.map { it.toDto() } },
            splits = with(SlateVaultCodec) { splits.map { it.toDto() } },
            billReminders = with(SlateVaultCodec) { bills.map { it.toDto() } },
            upiBalance = 3250.5,
            cashBalance = 750.0,
            monthlyBudget = 8500.0,
            messMenu = customMenu
        )

        val raw = SlateVaultCodec.encodeUnifiedVault(payload)
        val decoded = SlateVaultCodec.decodeUnifiedVault(raw)
        assertNotNull(decoded)
        decoded!!

        assertEquals("sem_exams", decoded.selectedListId)
        assertEquals(3250.5, decoded.upiBalance, 0.001)
        assertEquals(750.0, decoded.cashBalance, 0.001)
        assertEquals(4000.5, WalletBalances(decoded.upiBalance, decoded.cashBalance).totalBalance, 0.001)
        assertEquals(8500.0, decoded.monthlyBudget ?: 0.0, 0.001)

        val decodedTask = with(SlateVaultCodec) { decoded.tasks.single().toDomain() }!!
        assertEquals("OS Viva", decodedTask.title)
        assertEquals(TaskRecurrence.WEEKLY, decodedTask.recurrence)
        assertEquals(1, decodedTask.subtasks.size)
        assertTrue(decodedTask.subtasks.first().isCompleted)

        val decodedExpense = with(SlateVaultCodec) { decoded.expenses.single().toDomain() }!!
        assertEquals(PaymentMode.UPI, decodedExpense.paymentMode)
        assertEquals(180.0, decodedExpense.amount, 0.001)

        val decodedSplit = with(SlateVaultCodec) { decoded.splits.single().toDomain() }!!
        assertEquals("Rohan", decodedSplit.friendName)
        assertEquals(SplitDirection.OWED_TO_ME, decodedSplit.direction)

        val decodedBill = with(SlateVaultCodec) { decoded.billReminders.single().toDomain() }!!
        assertEquals(BillRecurrence.MONTHLY, decodedBill.recurrence)

        assertEquals(1, decoded.messMenu.size)
        assertEquals("Masala Dosa", decoded.messMenu.first().breakfast.first())
    }
}
