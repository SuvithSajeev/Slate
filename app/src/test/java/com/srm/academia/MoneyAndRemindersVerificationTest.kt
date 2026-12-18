package com.srm.academia

import com.srm.academia.data.local.SlateVaultCodec
import com.srm.academia.data.model.AllowanceEntry
import com.srm.academia.data.model.BillRecurrence
import com.srm.academia.data.model.BillReminderItem
import com.srm.academia.data.model.ExpenseCategory
import com.srm.academia.data.model.ExpenseItem
import com.srm.academia.data.model.FinancialReminderType
import com.srm.academia.data.model.MoneyEngine
import com.srm.academia.data.model.PaymentMode
import com.srm.academia.data.model.SplitDirection
import com.srm.academia.data.model.SplitItem
import com.srm.academia.data.model.WalletBalances
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyAndRemindersVerificationTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun payBillOneTime_marksPaidAndLogsExactExpense() {
        val due = MoneyEngine.dateStartMillis(LocalDate.of(2026, 12, 10), zone)
        val bill = BillReminderItem(
            id = "b1",
            title = "Hostel Laundry",
            amount = 450.0,
            type = FinancialReminderType.PAY_BILL,
            dueDateMillis = due,
            reminderTimeMinutes = 10 * 60,
            recurrence = BillRecurrence.NONE
        )

        val (updated, expense) = MoneyEngine.markReminderPaidAndBuildExpense(
            reminder = bill,
            paymentMode = PaymentMode.UPI,
            nowMillis = 123_456L,
            expenseId = "exp_1",
            zoneId = zone
        )

        assertTrue(updated.isPaidOrCompleted)
        assertNotNull(expense)
        assertEquals("exp_1", expense!!.id)
        assertEquals("Hostel Laundry", expense.title)
        assertEquals(450.0, expense.amount, 0.001)
        assertEquals(PaymentMode.UPI, expense.paymentMode)
    }

    @Test
    fun monthlyRecurringBill_advancesNextMonthAndStaysActive() {
        val dec5 = MoneyEngine.dateStartMillis(LocalDate.of(2026, 12, 5), zone)
        val wifiBill = BillReminderItem(
            id = "b2",
            title = "Hostel Wi-Fi Plan",
            amount = 799.0,
            type = FinancialReminderType.PAY_BILL,
            dueDateMillis = dec5,
            reminderTimeMinutes = 9 * 60,
            recurrence = BillRecurrence.MONTHLY
        )

        val (updated, expense) = MoneyEngine.markReminderPaidAndBuildExpense(
            reminder = wifiBill,
            paymentMode = PaymentMode.CASH,
            zoneId = zone
        )

        assertFalse(updated.isPaidOrCompleted)
        assertEquals(LocalDate.of(2027, 1, 5), MoneyEngine.toLocalDate(updated.dueDateMillis, zone))
        assertNotNull(expense)
        assertEquals(799.0, expense!!.amount, 0.001)
    }

    @Test
    fun collectSplitReminder_doesNotLogExpenseWhenMarkedComplete() {
        val dec8 = MoneyEngine.dateStartMillis(LocalDate.of(2026, 12, 8), zone)
        val collect = BillReminderItem(
            id = "b3",
            title = "Collect Mess Share from Arjun",
            amount = 320.0,
            type = FinancialReminderType.COLLECT_SPLIT,
            dueDateMillis = dec8,
            recurrence = BillRecurrence.NONE,
            linkedFriendName = "Arjun"
        )

        val (updated, expense) = MoneyEngine.markReminderPaidAndBuildExpense(collect, zoneId = zone)
        assertTrue(updated.isPaidOrCompleted)
        assertNull(expense)

        val triggerMs = MoneyEngine.computeBillTriggerEpochMillis(dec8, 9 * 60 + 30, zone)
        assertTrue(MoneyEngine.isBillOverdue(collect.copy(reminderTimeMinutes = 9 * 60 + 30), nowMillis = triggerMs + 1000L, zoneId = zone))
        assertFalse(MoneyEngine.isBillOverdue(collect.copy(reminderTimeMinutes = 9 * 60 + 30), nowMillis = triggerMs - 1000L, zoneId = zone))
    }

    @Test
    fun walletBalances_autoDeductRevertTopUpSettleAndHomeSnapshotWorkAccurately() {
        val initial = WalletBalances(upiBalance = 1500.0, cashBalance = 500.0)
        assertEquals(2000.0, initial.totalBalance, 0.001)

        val upiExpense = ExpenseItem(
            id = "e1",
            title = "Canteen",
            amount = 220.0,
            category = ExpenseCategory.FOOD_CANTEEN,
            paymentMode = PaymentMode.UPI,
            timestamp = 1000L,
            deductedFromWallet = true
        )
        val afterSpend = MoneyEngine.applyExpenseToWallets(initial, upiExpense)
        assertEquals(1280.0, afterSpend.upiBalance, 0.001)
        assertEquals(500.0, afterSpend.cashBalance, 0.001)
        assertEquals(1780.0, afterSpend.totalBalance, 0.001)

        val reverted = MoneyEngine.revertExpenseFromWallets(afterSpend, upiExpense)
        assertEquals(1500.0, reverted.upiBalance, 0.001)
        assertEquals(2000.0, reverted.totalBalance, 0.001)

        val toppedUp = MoneyEngine.topUpWallet(reverted, PaymentMode.CASH, 300.0)
        assertEquals(800.0, toppedUp.cashBalance, 0.001)

        val settledCredit = MoneyEngine.applySplitSettlementToWallets(toppedUp, netBalance = 450.0, walletMode = PaymentMode.UPI)
        assertEquals(1950.0, settledCredit.upiBalance, 0.001)

        val settledDebit = MoneyEngine.applySplitSettlementToWallets(settledCredit, netBalance = -200.0, walletMode = PaymentMode.CASH)
        assertEquals(600.0, settledDebit.cashBalance, 0.001)

        val splits = listOf(
            SplitItem("s1", "Aarav", "Lunch", 300.0, SplitDirection.OWED_TO_ME, isSettled = false, createdAt = 1L),
            SplitItem("s2", "Rohan", "Notes", 150.0, SplitDirection.I_OWE, isSettled = false, createdAt = 2L)
        )
        val snap = MoneyEngine.buildHomeMoneySnapshot(settledDebit, splits)
        assertEquals(300.0, snap.totalOwedToMe, 0.001)
        assertEquals(150.0, snap.totalIOwe, 0.001)
        assertEquals("Aarav", snap.topCollectFriends.first().name)
        assertEquals("Rohan", snap.topPayFriends.first().name)
    }

    @Test
    fun allowance_creditsRevertsAndVaultRoundtripWork() {
        val base = WalletBalances(upiBalance = 500.0, cashBalance = 200.0)
        val dec1 = MoneyEngine.dateStartMillis(LocalDate.of(2026, 12, 1), zone)
        val entry = AllowanceEntry(
            id = "alw_1",
            amount = 5000.0,
            dateSentMillis = dec1,
            paymentMode = PaymentMode.UPI,
            note = "Mom Monthly Transfer",
            creditedToWallet = true,
            createdAt = 10_000L
        )

        val credited = MoneyEngine.applyAllowanceToWallets(base, entry)
        assertEquals(5500.0, credited.upiBalance, 0.001)
        assertEquals(200.0, credited.cashBalance, 0.001)

        val reverted = MoneyEngine.revertAllowanceFromWallets(credited, entry)
        assertEquals(500.0, reverted.upiBalance, 0.001)

        val encoded = SlateVaultCodec.toMoneyStoreJson(
            expenses = emptyList(),
            splits = emptyList(),
            billReminders = emptyList(),
            wallets = credited,
            monthlyBudget = null,
            allowances = listOf(entry)
        )
        val decoded = SlateVaultCodec.parseMoneyStoreJson(encoded)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.allowances.size)
        val roundtrip = with(SlateVaultCodec) { decoded.allowances.first().toDomain() }
        assertNotNull(roundtrip)
        assertEquals(5000.0, roundtrip!!.amount, 0.001)
        assertEquals(PaymentMode.UPI, roundtrip.paymentMode)
        assertEquals("Mom Monthly Transfer", roundtrip.note)
        assertEquals(dec1, roundtrip.dateSentMillis)
    }
}
